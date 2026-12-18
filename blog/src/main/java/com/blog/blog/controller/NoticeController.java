package com.blog.blog.controller;

import com.blog.blog.common.result.Result;
import com.blog.blog.common.security.UserPrincipal;
import com.blog.blog.entity.Notice;
import com.blog.blog.service.NoticeService;
import com.blog.blog.vo.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 公告：公开读取 + 管理员运营
 * 公告面向全站，个人已读状态由通知中心承载
 */
@RestController
@RequestMapping("/api/notice")
@RequiredArgsConstructor
public class NoticeController {

    private final NoticeService noticeService;

    /** 兼容旧接口：公开公告列表（仅已发布且在生效期内） */
    @GetMapping("/list")
    public Result<List<Notice>> getAllNotices() {
        return Result.success(noticeService.getPublicNotices());
    }

    @GetMapping("/public")
    public Result<List<Notice>> publicNotices() {
        return Result.success(noticeService.getPublicNotices());
    }

    @GetMapping("/detail/{id}")
    public Result<Notice> detail(@PathVariable Long id) {
        return Result.success(noticeService.getPublicNotice(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/list")
    public Result<List<Notice>> adminList() {
        return Result.success(noticeService.getAllNotices());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/page")
    public Result<PageResult<Notice>> adminPage(@RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return Result.success(noticeService.getAdminPage(page, size));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/create")
    public Result<Notice> create(@RequestBody Notice notice,
                                 @AuthenticationPrincipal UserPrincipal principal) {
        return Result.success(noticeService.createNotice(notice, principal.getUserId()));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/update/{id}")
    public Result<Notice> update(@PathVariable Long id, @RequestBody Notice notice) {
        return Result.success(noticeService.updateNotice(id, notice));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/publish/{id}")
    public Result<Notice> publish(@PathVariable Long id,
                                  @AuthenticationPrincipal UserPrincipal principal) {
        return Result.success(noticeService.publish(id, principal.getUserId()));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/offline/{id}")
    public Result<Notice> offline(@PathVariable Long id) {
        return Result.success(noticeService.offline(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/delete/{id}")
    public Result<String> delete(@PathVariable Long id) {
        noticeService.deleteNotice(id);
        return Result.success("删除成功");
    }
}
