package com.blog.blog.service;

import com.blog.blog.entity.AnnouncementStatus;
import com.blog.blog.entity.Article;
import com.blog.blog.entity.ArticleStatus;
import com.blog.blog.entity.CommentStatus;
import com.blog.blog.entity.ReportStatus;
import com.blog.blog.repository.ArticleRepository;
import com.blog.blog.repository.CommentRepository;
import com.blog.blog.repository.ContentReportRepository;
import com.blog.blog.repository.NoticeRepository;
import com.blog.blog.repository.UserFavoriteRepository;
import com.blog.blog.repository.UserRepository;
import com.blog.blog.vo.DashboardStatsVO;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 管理看板统计
 * 第一版直接聚合业务库，先保证口径清晰；数据量增大后再引入日汇总表
 */
@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final int TREND_DAYS = 7;

    private final ArticleRepository articleRepository;
    private final CommentRepository commentRepository;
    private final UserRepository userRepository;
    private final ContentReportRepository reportRepository;
    private final NoticeRepository noticeRepository;
    private final UserFavoriteRepository favoriteRepository;

    public DashboardStatsVO stats() {
        DashboardStatsVO vo = new DashboardStatsVO();

        vo.setArticleTotal(articleRepository.countByDeletedFalse());
        vo.setArticlePublished(articleRepository.countByDeletedFalseAndStatus(ArticleStatus.PUBLISHED));
        vo.setArticleDraft(articleRepository.countByDeletedFalseAndStatus(ArticleStatus.DRAFT));
        vo.setArticleOffline(articleRepository.countByDeletedFalseAndStatus(ArticleStatus.OFFLINE));
        vo.setArticleDeleted(articleRepository.countByDeletedTrue());

        vo.setUserTotal(userRepository.count());
        vo.setUserNewToday(userRepository.countByCreateTimeAfter(LocalDate.now().atStartOfDay()));

        long pending = commentRepository.countByStatus(CommentStatus.PENDING);
        vo.setCommentPending(pending);
        vo.setCommentTotal(commentRepository.count()
                - commentRepository.countByStatus(CommentStatus.DELETED));

        vo.setReportPending(reportRepository.countByStatus(ReportStatus.PENDING));
        vo.setAnnouncementPublished(noticeRepository.countByStatus(AnnouncementStatus.PUBLISHED));

        vo.setTotalViews(articleRepository.sumViewCount());
        vo.setTotalLikes(articleRepository.sumLikeCount());
        vo.setFavoriteTotal(favoriteRepository.count());

        LocalDateTime since = LocalDate.now().minusDays(TREND_DAYS - 1L).atStartOfDay();
        vo.setArticleTrend(toTrend(articleRepository.findCreateTimesAfter(since)));
        vo.setCommentTrend(toTrend(commentRepository.findCreateTimesAfter(since)));
        vo.setCategoryDistribution(toCategoryDistribution());
        vo.setTopArticles(toTopArticles());
        vo.setPendingItems(toPendingItems(pending, vo.getReportPending()));
        return vo;
    }

    private Map<String, Long> toTrend(List<LocalDateTime> times) {
        Map<String, Long> trend = new LinkedHashMap<>();
        for (int i = TREND_DAYS - 1; i >= 0; i--) {
            trend.put(LocalDate.now().minusDays(i).format(DAY_FORMAT), 0L);
        }
        for (LocalDateTime time : times) {
            if (time == null) continue;
            String key = time.toLocalDate().format(DAY_FORMAT);
            trend.computeIfPresent(key, (k, v) -> v + 1);
        }
        return trend;
    }

    private Map<String, Long> toCategoryDistribution() {
        Map<String, Long> distribution = new LinkedHashMap<>();
        for (Object[] row : articleRepository.countGroupByCategory(ArticleStatus.PUBLISHED)) {
            String categoryId = row[0] == null ? "" : row[0].toString();
            long count = row[1] == null ? 0L : ((Number) row[1]).longValue();
            distribution.put(categoryId, count);
        }
        return distribution;
    }

    private List<DashboardStatsVO.TopArticleVO> toTopArticles() {
        List<DashboardStatsVO.TopArticleVO> items = new ArrayList<>();
        for (Article article : articleRepository.findTopPublicByViews(
                ArticleStatus.PUBLISHED, PageRequest.of(0, 10))) {
            DashboardStatsVO.TopArticleVO item = new DashboardStatsVO.TopArticleVO();
            item.setId(article.getId());
            item.setTitle(article.getTitle());
            item.setViewCount(article.getViewCount());
            item.setLikeCount(article.getLikeCount());
            items.add(item);
        }
        return items;
    }

    private List<DashboardStatsVO.PendingItemVO> toPendingItems(long pendingComments, long pendingReports) {
        List<DashboardStatsVO.PendingItemVO> items = new ArrayList<>();
        items.add(pendingItem("待审核评论", pendingComments, "/admin/comments"));
        items.add(pendingItem("待处理举报", pendingReports, "/admin/reports"));
        items.add(pendingItem("草稿文章", articleRepository.countByDeletedFalseAndStatus(ArticleStatus.DRAFT),
                "/admin/articles"));
        return items;
    }

    private DashboardStatsVO.PendingItemVO pendingItem(String label, long count, String path) {
        DashboardStatsVO.PendingItemVO item = new DashboardStatsVO.PendingItemVO();
        item.setLabel(label);
        item.setCount(count);
        item.setPath(path);
        return item;
    }
}
