package com.blog.blog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 文章每日统计（增量口径）。
 * <p>
 * 每行表示"某篇文章在某一天新增的浏览/点赞/收藏数"，由定时任务从
 * article_view_batch、article_like、user_favorite 聚合写入，
 * 主键 (stat_date, article_id) 保证重复汇总幂等、支持按日期区间重建。
 */
@Data
@Entity
@Table(name = "article_daily_stats")
public class ArticleDailyStats {

    @EmbeddedId
    private Key id;

    @Column(nullable = false)
    private Integer viewCount = 0;

    @Column(nullable = false)
    private Integer likeCount = 0;

    @Column(nullable = false)
    private Integer favoriteCount = 0;

    @Column(nullable = false)
    private LocalDateTime createTime;

    /** 复合主键：统计日期 + 文章ID */
    @Data
    @Embeddable
    public static class Key implements Serializable {
        @Column(name = "stat_date", nullable = false)
        private LocalDate statDate;

        @Column(name = "article_id", nullable = false)
        private Long articleId;
    }
}
