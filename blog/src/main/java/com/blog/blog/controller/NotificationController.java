package com.blog.blog.controller;

import com.blog.blog.common.result.Result;
import com.blog.blog.common.security.UserPrincipal;
import com.blog.blog.entity.Notification;
import com.blog.blog.entity.NotificationStatus;
import com.blog.blog.entity.NotificationType;
import com.blog.blog.service.NotificationService;
import com.blog.blog.vo.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/notification")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping("/list")
    public Result<PageResult<Notification>> list(@AuthenticationPrincipal UserPrincipal principal,
                                                 @RequestParam(required = false) NotificationType type,
                                                 @RequestParam(required = false) NotificationStatus status,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        return Result.success(notificationService.page(principal.getUserId(), type, status, page, size));
    }

    @GetMapping("/unread-count")
    public Result<Map<String, Long>> unreadCount(@AuthenticationPrincipal UserPrincipal principal) {
        return Result.success(Map.of("count", notificationService.unreadCount(principal.getUserId())));
    }

    @PutMapping("/{id}/read")
    public Result<String> read(@PathVariable Long id,
                               @AuthenticationPrincipal UserPrincipal principal) {
        notificationService.markRead(principal.getUserId(), id);
        return Result.success("已读");
    }

    @PutMapping("/read-all")
    public Result<Map<String, Integer>> readAll(@AuthenticationPrincipal UserPrincipal principal) {
        int updated = notificationService.markAllRead(principal.getUserId());
        return Result.success(Map.of("updated", updated));
    }

    @DeleteMapping("/{id}")
    public Result<String> delete(@PathVariable Long id,
                                 @AuthenticationPrincipal UserPrincipal principal) {
        notificationService.delete(principal.getUserId(), id);
        return Result.success("删除成功");
    }
}
