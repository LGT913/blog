package com.blog.blog.service;

import com.blog.blog.common.constant.BlogCacheConstants;
import com.blog.blog.common.util.RedisUtil;
import com.blog.blog.entity.Article;
import com.blog.blog.entity.ArticleStatus;
import com.blog.blog.entity.BrowseHistory;
import com.blog.blog.repository.ArticleRepository;
import com.blog.blog.repository.BrowseHistoryRepository;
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
 * 浏览历史服务
 * 同一用户同一文章只保留一条记录，重复浏览只更新时间；
 * Redis 列表仅作快速读写缓冲，权威数据在数据库。
 */
@Service
@RequiredArgsConstructor
public class BrowseHistoryService {

    private final BrowseHistoryRepository browseHistoryRepository;
    private final ArticleRepository articleRepository;
    private final RedisUtil redisUtil;

    /** 幂等写入：已存在则更新浏览时间 */
    @Transactional
    public void record(Long userId, Long articleId) {
        if (userId == null || articleId == null) return;
        BrowseHistory history = browseHistoryRepository
                .findByUserIdAndArticleId(userId, articleId)
                .orElseGet(() -> {
                    BrowseHistory created = new BrowseHistory();
                    created.setUserId(userId);
                    created.setArticleId(articleId);
                    return created;
                });
        history.setBrowseTime(LocalDateTime.now());
        browseHistoryRepository.save(history);
    }

    public PageResult<ArticleBriefVO> page(Long userId, int page, int size) {
        Page<BrowseHistory> histories = browseHistoryRepository.findByUserIdOrderByBrowseTimeDesc(
                userId, PageRequest.of(Math.max(page, 0), clampSize(size)));

        List<ArticleBriefVO> items = new ArrayList<>();
        for (BrowseHistory history : histories.getContent()) {
            ArticleBriefVO vo = toBrief(history);
            if (vo != null) items.add(vo);
        }
        return PageResult.of(items, histories.getTotalElements(), histories.getNumber(), histories.getSize());
    }

    @Transactional
    public void deleteOne(Long userId, Long articleId) {
        browseHistoryRepository.deleteByUserIdAndArticleId(userId, articleId);
    }

    @Transactional
    public void clear(Long userId) {
        browseHistoryRepository.deleteByUserId(userId);
        // 同步清理 Redis 缓冲，避免旧数据在缓存中残留
        try {
            redisUtil.delete(BlogCacheConstants.USER_HISTORY_KEY + userId);
            redisUtil.srem(BlogCacheConstants.USER_HISTORY_DIRTY_KEY, userId);
        } catch (Exception e) {
            // Redis 不可用不影响清空历史主流程
        }
    }

    private ArticleBriefVO toBrief(BrowseHistory history) {
        Article article = articleRepository.findById(history.getArticleId()).orElse(null);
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
        vo.setTime(history.getBrowseTime());
        return vo;
    }

    private int clampSize(int size) {
        if (size <= 0) return 10;
        return Math.min(size, 50);
    }
}
