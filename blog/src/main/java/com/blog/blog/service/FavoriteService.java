package com.blog.blog.service;

import com.blog.blog.entity.Article;
import com.blog.blog.entity.ArticleStatus;
import com.blog.blog.entity.UserFavorite;
import com.blog.blog.repository.ArticleRepository;
import com.blog.blog.repository.UserFavoriteRepository;
import com.blog.blog.vo.ArticleBriefVO;
import com.blog.blog.vo.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 文章收藏服务
 * 唯一约束 + 幂等写入，重复收藏不会产生脏数据
 */
@Service
@RequiredArgsConstructor
public class FavoriteService {

    private final UserFavoriteRepository favoriteRepository;
    private final ArticleRepository articleRepository;

    @Transactional
    public void add(Long userId, Long articleId) {
        articleRepository.findByIdAndDeletedFalseAndStatus(articleId, ArticleStatus.PUBLISHED)
                .orElseThrow(() -> new RuntimeException("文章不存在或不可收藏"));
        if (favoriteRepository.findByUserIdAndArticleId(userId, articleId).isPresent()) {
            return;
        }
        UserFavorite favorite = new UserFavorite();
        favorite.setUserId(userId);
        favorite.setArticleId(articleId);
        favorite.setCreateTime(LocalDateTime.now());
        favoriteRepository.save(favorite);
    }

    @Transactional
    public void remove(Long userId, Long articleId) {
        favoriteRepository.findByUserIdAndArticleId(userId, articleId)
                .ifPresent(favoriteRepository::delete);
    }

    public boolean isFavorited(Long userId, Long articleId) {
        return favoriteRepository.findByUserIdAndArticleId(userId, articleId).isPresent();
    }

    public PageResult<ArticleBriefVO> page(Long userId, int page, int size) {
        Page<UserFavorite> favorites = favoriteRepository.findByUserIdOrderByCreateTimeDesc(
                userId, PageRequest.of(Math.max(page, 0), clampSize(size)));

        List<ArticleBriefVO> items = new ArrayList<>();
        for (UserFavorite favorite : favorites.getContent()) {
            ArticleBriefVO vo = toBrief(favorite.getArticleId(), favorite.getCreateTime());
            if (vo != null) items.add(vo);
        }
        return PageResult.of(items, favorites.getTotalElements(), favorites.getNumber(), favorites.getSize());
    }

    private ArticleBriefVO toBrief(Long articleId, LocalDateTime time) {
        Article article = articleRepository.findById(articleId).orElse(null);
        if (article == null) return null;

        ArticleBriefVO vo = new ArticleBriefVO();
        vo.setArticleId(article.getId());
        vo.setTitle(article.getTitle());
        vo.setSummary(article.getSummary());
        vo.setViewCount(article.getViewCount());
        vo.setLikeCount(article.getLikeCount());
        vo.setStatus(article.getStatus() == null ? null : article.getStatus().name());
        vo.setAvailable(!Boolean.TRUE.equals(article.getDeleted())
                && article.getStatus() == ArticleStatus.PUBLISHED);
        vo.setTime(time);
        return vo;
    }

    private int clampSize(int size) {
        if (size <= 0) return 10;
        return Math.min(size, 50);
    }
}
