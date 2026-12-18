package com.blog.blog.service;

import com.blog.blog.common.constant.BlogCacheConstants;
import com.blog.blog.common.util.CacheCleaner;
import com.blog.blog.common.util.RedisRateLimiter;
import com.blog.blog.common.util.RedisUtil;
import com.blog.blog.dto.SummaryGenerateMessage;
import com.blog.blog.entity.Article;
import com.blog.blog.entity.ArticleStatus;
import com.blog.blog.repository.ArticleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 摘要消费的幂等键行为验证：
 * 失败必须释放幂等键，成功必须保留，非公开文章直接终止。
 */
@ExtendWith(MockitoExtension.class)
class SummaryConsumerTest {

    private static final Long ARTICLE_ID = 1L;
    private static final String DONE_KEY = BlogCacheConstants.SUMMARY_DONE_PREFIX + ARTICLE_ID;

    @Mock
    private ArticleRepository articleRepository;
    @Mock
    private DeepSeekService deepSeekService;
    @Mock
    private RedisRateLimiter rateLimiter;
    @Mock
    private RedisUtil redisUtil;
    @Mock
    private CacheCleaner cacheCleaner;
    @Mock
    private ArticleSummaryService articleSummaryService;

    @InjectMocks
    private SummaryConsumer summaryConsumer;

    private SummaryGenerateMessage message() {
        SummaryGenerateMessage message = new SummaryGenerateMessage();
        message.setArticleId(ARTICLE_ID);
        return message;
    }

    private Article article(ArticleStatus status, boolean deleted) {
        Article article = new Article();
        article.setId(ARTICLE_ID);
        article.setContent("正文内容");
        article.setStatus(status);
        article.setDeleted(deleted);
        return article;
    }

    private void givenFirstConsumeAndRateAllowed() {
        when(redisUtil.setIfAbsent(anyString(), any(), anyLong())).thenReturn(true);
        when(rateLimiter.tryAcquire(anyString(), anyInt(), anyInt())).thenReturn(true);
    }

    @Test
    void aiFailureReleasesIdempotentKey() {
        givenFirstConsumeAndRateAllowed();
        when(articleRepository.findById(ARTICLE_ID))
                .thenReturn(Optional.of(article(ArticleStatus.PUBLISHED, false)));
        when(deepSeekService.generateSummary("正文内容")).thenThrow(new RuntimeException("AI 超时"));

        assertThrows(RuntimeException.class, () -> summaryConsumer.handleSummaryGeneration(message()));

        // 关键断言：失败后必须释放幂等键，否则重投会被误判为已完成
        verify(redisUtil).delete(DONE_KEY);
    }

    @Test
    void failedSummaryWriteReleasesIdempotentKey() {
        givenFirstConsumeAndRateAllowed();
        when(articleRepository.findById(ARTICLE_ID))
                .thenReturn(Optional.of(article(ArticleStatus.PUBLISHED, false)));
        when(deepSeekService.generateSummary("正文内容")).thenReturn("生成的摘要");
        org.mockito.Mockito.doThrow(new RuntimeException("数据库写入失败"))
                .when(articleSummaryService).updateSummary(ARTICLE_ID, "生成的摘要");

        assertThrows(RuntimeException.class, () -> summaryConsumer.handleSummaryGeneration(message()));

        verify(redisUtil).delete(DONE_KEY);
    }

    @Test
    void nonPublicArticleTerminatesWithoutCallingAi() {
        givenFirstConsumeAndRateAllowed();
        when(articleRepository.findById(ARTICLE_ID))
                .thenReturn(Optional.of(article(ArticleStatus.DRAFT, false)));

        summaryConsumer.handleSummaryGeneration(message());

        verifyNoInteractions(deepSeekService);
        verify(redisUtil).delete(DONE_KEY);
    }

    @Test
    void successKeepsIdempotentKey() {
        givenFirstConsumeAndRateAllowed();
        when(articleRepository.findById(ARTICLE_ID))
                .thenReturn(Optional.of(article(ArticleStatus.PUBLISHED, false)));
        when(deepSeekService.generateSummary("正文内容")).thenReturn("生成的摘要");

        summaryConsumer.handleSummaryGeneration(message());

        verify(articleSummaryService).updateSummary(ARTICLE_ID, "生成的摘要");
        verify(cacheCleaner).clearArticleRelatedCaches(ARTICLE_ID);
        verify(redisUtil, never()).delete(anyString());
    }
}
