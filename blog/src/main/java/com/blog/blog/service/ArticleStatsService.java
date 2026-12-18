package com.blog.blog.service;

import com.blog.blog.repository.ArticleDailyStatsRepository;
import com.blog.blog.vo.DailyStatsPoint;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 文章每日统计汇总。
 * <p>
 * 浏览、点赞、收藏都从各自的明细表（批次账本、关系表）增量聚合到 article_daily_stats，
 * 不直接使用文章表上的累计字段，避免"累计值只能看当前、无法看趋势"。
 * 三个指标的聚合语句互相独立且带主键幂等，因此支持任意日期区间重跑。
 */
@Service
@RequiredArgsConstructor
public class ArticleStatsService {

    private static final Logger log = LoggerFactory.getLogger(ArticleStatsService.class);

    private static final int DEFAULT_TREND_DAYS = 30;
    private static final int MAX_TREND_DAYS = 365;

    private final ArticleDailyStatsRepository statsRepository;

    /**
     * 每天 00:10 汇总前一天。
     * 必须早于阅读量批次清理（批次只保留 7 天），否则昨天的浏览明细会被清掉。
     */
    @Scheduled(cron = "0 10 0 * * ?")
    public void aggregateYesterday() {
        try {
            rebuild(LocalDate.now().minusDays(1), LocalDate.now().minusDays(1));
        } catch (Exception e) {
            log.error("每日统计汇总失败，可稍后用 /api/admin/dashboard/trend/rebuild 重建", e);
        }
    }

    /**
     * 按日期区间重建统计，重复执行结果一致；不会汇总未来日期。
     *
     * @return 实际汇总的天数
     */
    @Transactional
    public int rebuild(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null || startDate.isAfter(endDate)) {
            return 0;
        }
        LocalDate today = LocalDate.now();
        int days = 0;
        for (LocalDate day = startDate; !day.isAfter(endDate) && !day.isAfter(today); day = day.plusDays(1)) {
            LocalDateTime start = day.atStartOfDay();
            LocalDateTime end = day.plusDays(1).atStartOfDay();
            int views = statsRepository.upsertViews(day, start, end);
            int likes = statsRepository.upsertLikes(day, start, end);
            int favorites = statsRepository.upsertFavorites(day, start, end);
            log.info("统计汇总 date={} rows(views/likes/favorites)={}/{}/{}", day, views, likes, favorites);
            days++;
        }
        return days;
    }

    /** 最近 N 天的全站指标趋势 */
    public List<DailyStatsPoint> trend(int days) {
        int safeDays = days <= 0 ? DEFAULT_TREND_DAYS : Math.min(days, MAX_TREND_DAYS);
        LocalDate startDate = LocalDate.now().minusDays(safeDays - 1L);

        List<Object[]> rows = statsRepository.sumByDateFrom(startDate);
        List<DailyStatsPoint> points = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            points.add(DailyStatsPoint.of(
                    toLocalDate(row[0]),
                    toLong(row[1]),
                    toLong(row[2]),
                    toLong(row[3])));
        }
        return points;
    }

    private static LocalDate toLocalDate(Object value) {
        if (value instanceof LocalDate date) {
            return date;
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate();
        }
        return LocalDate.parse(String.valueOf(value));
    }

    private static long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }
}
