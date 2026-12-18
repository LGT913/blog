package com.blog.blog.vo;

import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 管理看板统计结果
 * 字段固定，避免前端绑定数据库实体内结构
 */
@Data
public class DashboardStatsVO {

    private long articleTotal;

    private long articlePublished;

    private long articleDraft;

    private long articleOffline;

    private long articleDeleted;

    private long userTotal;

    private long userNewToday;

    private long commentTotal;

    private long commentPending;

    private long reportPending;

    private long announcementPublished;

    private long totalViews;

    private long totalLikes;

    private long favoriteTotal;

    /** 近 7 天新增文章（按日期，key 为 yyyy-MM-dd） */
    private Map<String, Long> articleTrend;

    /** 近 7 天新增评论（按日期） */
    private Map<String, Long> commentTrend;

    /** 分类文章分布（key 为分类 ID，空串代表未分类） */
    private Map<String, Long> categoryDistribution;

    /** 热门文章 TOP10（按浏览量） */
    private List<TopArticleVO> topArticles;

    /** 待处理事项汇总 */
    private List<PendingItemVO> pendingItems;

    @Data
    public static class TopArticleVO {
        private Long id;
        private String title;
        private Integer viewCount;
        private Integer likeCount;
    }

    @Data
    public static class PendingItemVO {
        private String label;
        private long count;
        private String path;
    }
}
