package com.blog.blog.controller;

import com.blog.blog.common.result.Result;
import com.blog.blog.common.security.UserPrincipal;
import com.blog.blog.dto.ReportCreateRequest;
import com.blog.blog.dto.ReportHandleRequest;
import com.blog.blog.entity.ContentReport;
import com.blog.blog.entity.ReportStatus;
import com.blog.blog.service.ReportService;
import com.blog.blog.vo.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/report")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    /** 提交举报：文章 / 评论 / 用户 */
    @PreAuthorize("isAuthenticated()")
    @PostMapping
    public Result<String> create(@AuthenticationPrincipal UserPrincipal principal,
                                 @RequestBody ReportCreateRequest request) {
        reportService.create(principal.getUserId(), request);
        return Result.success("举报已提交，等待管理员处理");
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/page")
    public Result<PageResult<ContentReport>> page(@RequestParam(required = false) ReportStatus status,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return Result.success(reportService.page(status, page, size));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/admin/{id}/handle")
    public Result<String> handle(@PathVariable Long id,
                                 @AuthenticationPrincipal UserPrincipal principal,
                                 @RequestBody ReportHandleRequest request) {
        reportService.handle(principal.getUserId(), id, request);
        return Result.success("处理完成");
    }
}
