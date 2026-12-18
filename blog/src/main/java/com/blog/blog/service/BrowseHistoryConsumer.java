package com.blog.blog.service;

import com.blog.blog.common.constant.BlogCacheConstants;
import com.blog.blog.common.util.RedisUtil;
import com.blog.blog.dto.BrowseHistoryMessage;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * 浏览历史消费者
 * 幂等键防止重复投递，落库时按 (userId, articleId) 去重更新
 */
@Component
@RequiredArgsConstructor
public class BrowseHistoryConsumer {
    private static final Logger log = LoggerFactory.getLogger(BrowseHistoryConsumer.class);

    private final BrowseHistoryService browseHistoryService;
    private final RedisUtil redisUtil;

    @RabbitListener(queues = com.blog.blog.config.RabbitMQConfig.HISTORY_QUEUE)
    public void handleBrowseHistory(BrowseHistoryMessage message) {
        String doneKey = BlogCacheConstants.HISTORY_DONE_PREFIX
                + message.getUserId() + ":" + message.getArticleId()
                + ":" + message.getTimestamp();
        Boolean isFirst = redisUtil.setIfAbsent(doneKey, "1", 86400);
        if (!Boolean.TRUE.equals(isFirst)) {
            return;
        }

        try {
            browseHistoryService.record(message.getUserId(), message.getArticleId());
        } catch (Exception e) {
            log.error("浏览记录持久化失败, userId={}, articleId={}",
                    message.getUserId(), message.getArticleId(), e);
            throw new RuntimeException("浏览记录持久化失败,进入死信队列", e);
        }
    }
}
