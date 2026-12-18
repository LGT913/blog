package com.blog.blog.service;

import com.blog.blog.common.constant.BlogCacheConstants;
import com.blog.blog.common.util.CacheCleaner;
import com.blog.blog.common.util.RedisRateLimiter;
import com.blog.blog.common.util.RedisUtil;
import com.blog.blog.config.RabbitMQConfig;
import com.blog.blog.dto.SummaryGenerateMessage;
import com.blog.blog.entity.Article;
import com.blog.blog.entity.ArticleStatus;
import com.blog.blog.repository.ArticleRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SummaryConsumer {
    private static final Logger log = LoggerFactory.getLogger(SummaryConsumer.class);

    private final ArticleRepository articleRepository;
    private final DeepSeekService deepSeekService;
    private final RedisRateLimiter rateLimiter;
    private final RedisUtil redisUtil;
    private final CacheCleaner cacheCleaner;
    private final ArticleSummaryService articleSummaryService;

    /**
     * 异步生成文章摘要。
     * <p>
     * 幂等键只在摘要真正落库成功后才保留：任何失败路径都必须清理幂等键，
     * 否则消息重投会被误判为“已生成”而永久跳过，文章摘要将停留在占位文案。
     */
    @RabbitListener(queues = RabbitMQConfig.SUMMARY_QUEUE, concurrency = "2-5")
    public void handleSummaryGeneration(SummaryGenerateMessage message) {
        Long articleId = message.getArticleId();
        log.info("开始异步生成文章摘要, articleId={}", articleId);

        // ① 幂等性检查：只有成功过的文章才会留下该键
        String doneKey = BlogCacheConstants.SUMMARY_DONE_PREFIX + articleId;
        Boolean isFirst = redisUtil.setIfAbsent(doneKey, "1", 86400);
        if (!Boolean.TRUE.equals(isFirst)) {
            log.info("摘要已生成, 跳过重复消费, articleId={}", articleId);
            return;
        }

        // ② 限流检查：未拿到令牌必须释放幂等键，交由 MQ 重试
        boolean allowed = rateLimiter.tryAcquire("deepseek:summary", 5, 3);
        if (!allowed) {
            redisUtil.delete(doneKey);
            log.warn("AI API 限流, articleId={}, 稍后重试", articleId);
            throw new RuntimeException("AI API 限流, 进入死信队列");
        }

        // ③ 文章已删除或不再公开：终止本次生成，不保留幂等键
        Article article = articleRepository.findById(articleId).orElse(null);
        if (article == null) {
            redisUtil.delete(doneKey);
            log.info("文章已不存在，终止摘要生成, articleId={}", articleId);
            return;
        }
        if (Boolean.TRUE.equals(article.getDeleted()) || article.getStatus() != ArticleStatus.PUBLISHED) {
            redisUtil.delete(doneKey);
            log.info("文章非公开状态，跳过摘要生成, articleId={}, status={}, deleted={}",
                    articleId, article.getStatus(), article.getDeleted());
            return;
        }

        // ④ 调用 AI：失败必须清理幂等键，保证下一次重投真的会重试
        String summary;
        try {
            summary = deepSeekService.generateSummary(article.getContent());
        } catch (Exception e) {
            redisUtil.delete(doneKey);
            log.error("AI 摘要生成失败(可重试), articleId={}", articleId, e);
            throw new RuntimeException("摘要生成失败, 进入死信队列", e);
        }

        // ⑤ 落库 + 清缓存：落库失败同样清理幂等键
        try {
            articleSummaryService.updateSummary(articleId, summary);
            cacheCleaner.clearArticleRelatedCaches(articleId);
        } catch (Exception e) {
            redisUtil.delete(doneKey);
            log.error("摘要写入失败, articleId={}", articleId, e);
            throw new RuntimeException("摘要写入失败, 进入死信队列", e);
        }

        log.info("文章摘要生成完成, articleId={}", articleId);
    }
}
