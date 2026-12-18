package com.blog.blog.vo;

import lombok.Data;

import java.time.LocalDate;

/**
 * 每日运营指标点：某一天全站新增浏览、点赞、收藏
 */
@Data
public class DailyStatsPoint {

    private LocalDate statDate;

    private long viewCount;

    private long likeCount;

    private long favoriteCount;

    public static DailyStatsPoint of(LocalDate statDate, long viewCount, long likeCount, long favoriteCount) {
        DailyStatsPoint point = new DailyStatsPoint();
        point.setStatDate(statDate);
        point.setViewCount(viewCount);
        point.setLikeCount(likeCount);
        point.setFavoriteCount(favoriteCount);
        return point;
    }
}
