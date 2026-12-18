package com.blog.blog.service;

import com.blog.blog.common.util.RedisUtil;
import com.blog.blog.entity.Article;
import com.blog.blog.repository.ArticleLikeRepository;
import com.blog.blog.repository.ArticleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/**
 * 点赞计数一致性回归测试
 * 重点验证：只有关系真实变化时才调整 article.like_count，重复请求不重复累加
 */
class ArticleLikeServiceTest {

    private ArticleService articleService;
    private ArticleRepository articleRepository;
    private ArticleLikeRepository articleLikeRepository;
    private ArticleLikeService articleLikeService;

    @BeforeEach
    void setUp() {
        articleService = mock(ArticleService.class);
        articleRepository = mock(ArticleRepository.class);
        articleLikeRepository = mock(ArticleLikeRepository.class);
        RedisUtil redisUtil = mock(RedisUtil.class);
        articleLikeService = new ArticleLikeService(articleService, articleRepository,
                articleLikeRepository, redisUtil);
        when(articleService.getArticle(anyLong())).thenReturn(new Article());
        when(articleLikeRepository.countByArticleId(anyLong())).thenReturn(1L);
    }

    @Test
    void likeNewRelationIncrementsOnce() {
        when(articleLikeRepository.insertIgnore(eq(1L), eq(9L), any())).thenReturn(1);

        Map<String, Object> result = articleLikeService.toggle(1L, 9L, "like");

        assertEquals(Boolean.TRUE, result.get("liked"));
        verify(articleRepository, times(1)).incrementLikeCount(1L, 1);
        verify(articleRepository, never()).decrementLikeCount(anyLong());
    }

    @Test
    void likeRepeatedDoesNotIncrementAgain() {
        when(articleLikeRepository.insertIgnore(eq(1L), eq(9L), any())).thenReturn(0);

        Map<String, Object> result = articleLikeService.toggle(1L, 9L, "like");

        assertEquals(Boolean.TRUE, result.get("liked"));
        verify(articleRepository, never()).incrementLikeCount(anyLong(), anyInt());
    }

    @Test
    void unlikeExistingRelationDecrementsOnce() {
        when(articleLikeRepository.deleteByArticleIdAndUserId(1L, 9L)).thenReturn(1);

        Map<String, Object> result = articleLikeService.toggle(1L, 9L, "unlike");

        assertEquals(Boolean.FALSE, result.get("liked"));
        verify(articleRepository, times(1)).decrementLikeCount(1L);
    }

    @Test
    void unlikeMissingRelationDoesNotDecrement() {
        when(articleLikeRepository.deleteByArticleIdAndUserId(1L, 9L)).thenReturn(0);

        articleLikeService.toggle(1L, 9L, "unlike");

        verify(articleRepository, never()).decrementLikeCount(anyLong());
    }

    @Test
    void invalidActionIsRejectedWithoutTouchingDatabase() {
        assertThrows(IllegalArgumentException.class,
                () -> articleLikeService.toggle(1L, 9L, "collect"));

        verifyNoInteractions(articleLikeRepository);
        verify(articleRepository, never()).incrementLikeCount(anyLong(), anyInt());
        verify(articleRepository, never()).decrementLikeCount(anyLong());
    }
}
