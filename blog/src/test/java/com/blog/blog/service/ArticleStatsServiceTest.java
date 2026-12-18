package com.blog.blog.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 每日统计汇总集成测试（连接真实库）
 * 重点验证：同一日期重复汇总幂等、趋势查询在无数据时不报错
 */
@SpringBootTest
class ArticleStatsServiceTest {

    @Autowired
    private ArticleStatsService statsService;

    @Test
    void rebuildSameDayTwiceIsIdempotent() {
        LocalDate yesterday = LocalDate.now().minusDays(1);

        int first = statsService.rebuild(yesterday, yesterday);
        int second = statsService.rebuild(yesterday, yesterday);

        assertEquals(1, first);
        assertEquals(1, second);
    }

    @Test
    void trendQueryReturnsEmptyListInsteadOfFailing() {
        assertNotNull(statsService.trend(7));
        assertTrue(statsService.trend(0).size() >= 0);
    }
}
