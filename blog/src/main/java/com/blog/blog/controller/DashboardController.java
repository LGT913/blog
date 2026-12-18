package com.blog.blog.controller;

import com.blog.blog.common.result.Result;
import com.blog.blog.service.ArticleStatsService;
import com.blog.blog.service.DashboardService;
import com.blog.blog.vo.DailyStatsPoint;
import com.blog.blog.vo.DashboardStatsVO;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/admin/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private static final int MAX_REBUILD_DAYS = 90;

    private final DashboardService dashboardService;
    private final ArticleStatsService articleStatsService;

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/stats")
    public Result<DashboardStatsVO> stats() {
        return Result.success(dashboardService.stats());
    }

    /** 按天查看全站浏览/点赞/收藏趋势 */
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/trend")
    public Result<List<DailyStatsPoint>> trend(@RequestParam(defaultValue = "30") int days) {
        return Result.success(articleStatsService.trend(days));
    }

    /** 重建最近 N 天的统计（幂等，用于补数或修正） */
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/trend/rebuild")
    public Result<Integer> rebuild(@RequestParam(defaultValue = "7") int days) {
        int safeDays = days <= 0 ? 7 : Math.min(days, MAX_REBUILD_DAYS);
        LocalDate end = LocalDate.now().minusDays(1);
        LocalDate start = end.minusDays(safeDays - 1L);
        return Result.success(articleStatsService.rebuild(start, end));
    }
}
