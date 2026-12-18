package com.blog.blog.repository;

import com.blog.blog.entity.ArticleDailyStats;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 文章每日统计读写。
 * <p>
 * 三个 upsert 语句各自只更新自己负责的指标列，因此可以按任意顺序重复执行
 * （同一日期重跑不会把其他指标清零），满足"可重建"要求。
 */
public interface ArticleDailyStatsRepository extends JpaRepository<ArticleDailyStats, ArticleDailyStats.Key> {

    /** 汇总某天的浏览增量：来源是阅读量批次账本 */
    @Modifying
    @Transactional
    @Query(value = "INSERT INTO article_daily_stats(stat_date, article_id, view_count, like_count, favorite_count, create_time) " +
                   "SELECT :statDate, article_id, SUM(delta), 0, 0, NOW() FROM article_view_batch " +
                   "WHERE create_time >= :startTime AND create_time < :endTime " +
                   "GROUP BY article_id " +
                   "ON DUPLICATE KEY UPDATE view_count = VALUES(view_count), create_time = NOW()",
           nativeQuery = true)
    int upsertViews(@Param("statDate") LocalDate statDate,
                    @Param("startTime") LocalDateTime startTime,
                    @Param("endTime") LocalDateTime endTime);

    /** 汇总某天的点赞增量：来源是点赞关系表 */
    @Modifying
    @Transactional
    @Query(value = "INSERT INTO article_daily_stats(stat_date, article_id, view_count, like_count, favorite_count, create_time) " +
                   "SELECT :statDate, article_id, 0, COUNT(*), 0, NOW() FROM article_like " +
                   "WHERE create_time >= :startTime AND create_time < :endTime " +
                   "GROUP BY article_id " +
                   "ON DUPLICATE KEY UPDATE like_count = VALUES(like_count), create_time = NOW()",
           nativeQuery = true)
    int upsertLikes(@Param("statDate") LocalDate statDate,
                    @Param("startTime") LocalDateTime startTime,
                    @Param("endTime") LocalDateTime endTime);

    /** 汇总某天的收藏增量：来源是收藏关系表 */
    @Modifying
    @Transactional
    @Query(value = "INSERT INTO article_daily_stats(stat_date, article_id, view_count, like_count, favorite_count, create_time) " +
                   "SELECT :statDate, article_id, 0, 0, COUNT(*), NOW() FROM user_favorite " +
                   "WHERE create_time >= :startTime AND create_time < :endTime " +
                   "GROUP BY article_id " +
                   "ON DUPLICATE KEY UPDATE favorite_count = VALUES(favorite_count), create_time = NOW()",
           nativeQuery = true)
    int upsertFavorites(@Param("statDate") LocalDate statDate,
                        @Param("startTime") LocalDateTime startTime,
                        @Param("endTime") LocalDateTime endTime);

    /** 按天汇总全部文章指标，供趋势图使用（返回 Object[]{stat_date, views, likes, favorites}） */
    @Query(value = "SELECT stat_date, SUM(view_count), SUM(like_count), SUM(favorite_count) " +
                   "FROM article_daily_stats WHERE stat_date >= :startDate " +
                   "GROUP BY stat_date ORDER BY stat_date",
           nativeQuery = true)
    List<Object[]> sumByDateFrom(@Param("startDate") LocalDate startDate);
}
