package com.blog.blog.service;

import com.blog.blog.common.constant.BlogCacheConstants;
import com.blog.blog.common.util.RedisUtil;
import com.blog.blog.repository.ArticleLikeRepository;
import com.blog.blog.repository.ArticleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 文章点赞
 * 数据库是点赞状态与计数的唯一真相源：
 * 关系表新增/删除与 article.like_count 增减在同一事务内完成，
 * 不再依赖 Redis 计数 + MQ 异步落库 + 定时覆盖三套机制，避免计数竞争。
 */
@Service
@RequiredArgsConstructor
public class ArticleLikeService {

    private static final String ACTION_LIKE = "like";
    private static final String ACTION_UNLIKE = "unlike";

    private final ArticleService articleService;
    private final ArticleRepository articleRepository;
    private final ArticleLikeRepository articleLikeRepository;
    private final RedisUtil redisUtil;

    @Transactional
    public Map<String, Object> toggle(Long articleId, Long userId, String action) {
        if (!ACTION_LIKE.equals(action) && !ACTION_UNLIKE.equals(action)) {
            throw new IllegalArgumentException("action 只能是 like 或 unlike");
        }
        // 只能对公开可见文章点赞：草稿/下架/已删除文章一律按不存在处理
        articleService.getArticle(articleId);

        if (ACTION_LIKE.equals(action)) {
            int inserted = articleLikeRepository.insertIgnore(articleId, userId, LocalDateTime.now());
            // 只有确实新增关系才加计数，重复点赞不重复累加
            if (inserted > 0) {
                articleRepository.incrementLikeCount(articleId, 1);
            }
        } else {
            int deleted = articleLikeRepository.deleteByArticleIdAndUserId(articleId, userId);
            if (deleted > 0) {
                articleRepository.decrementLikeCount(articleId);
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("liked", ACTION_LIKE.equals(action));
        result.put("likeCount", articleLikeRepository.countByArticleId(articleId));
        // 事务提交后再清详情缓存，避免读到提交前的旧点赞数
        evictDetailCacheAfterCommit(articleId);
        return result;
    }

    public Map<String, Object> status(Long articleId, Long userId) {
        Map<String, Object> result = new HashMap<>();
        result.put("liked", articleLikeRepository.existsByArticleIdAndUserId(articleId, userId));
        result.put("likeCount", articleLikeRepository.countByArticleId(articleId));
        return result;
    }

    // 点赞状态变化后清理文章详情缓存，保证详情页点赞数与数据库一致
    private void evictDetailCacheAfterCommit(Long articleId) {
        String key = BlogCacheConstants.ARTICLE_DETAIL_KEY + articleId;
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            redisUtil.delete(key);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                redisUtil.delete(key);
            }
        });
    }
}
