package com.blog.blog.controller;

import com.blog.blog.common.result.Result;
import com.blog.blog.common.security.UserPrincipal;
import com.blog.blog.entity.Comment;
import com.blog.blog.entity.CommentStatus;
import com.blog.blog.service.CommentService;
import com.blog.blog.vo.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * 管理端评论审核
 * 管理员可处理全站评论；文章作者只能处理自己文章下的评论
 */
@RestController
@RequestMapping("/api/admin/comment")
@RequiredArgsConstructor
public class AdminCommentController {

    private final CommentService commentService;

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/page")
    public Result<PageResult<Comment>> page(@RequestParam(required = false) CommentStatus status,
                                            @RequestParam(required = false) Long articleId,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        return Result.success(commentService.adminPage(status, articleId, keyword, page, size));
    }

    @PreAuthorize("hasRole('ADMIN') or @commentSecurity.isArticleAuthor(authentication, #id)")
    @PutMapping("/{id}/approve")
    public Result<String> approve(@PathVariable Long id,
                                  @AuthenticationPrincipal UserPrincipal principal) {
        commentService.approve(id, principal.getUserId());
        return Result.success("已通过审核");
    }

    @PreAuthorize("hasRole('ADMIN') or @commentSecurity.isArticleAuthor(authentication, #id)")
    @PutMapping("/{id}/reject")
    public Result<String> reject(@PathVariable Long id,
                                 @RequestParam String reason,
                                 @AuthenticationPrincipal UserPrincipal principal) {
        commentService.reject(id, principal.getUserId(), reason);
        return Result.success("已拒绝该评论");
    }

    @PreAuthorize("hasRole('ADMIN') or @commentSecurity.isArticleAuthor(authentication, #id)")
    @PutMapping("/{id}/pin")
    public Result<String> pin(@PathVariable Long id,
                              @RequestParam boolean pinned) {
        commentService.updatePinned(id, pinned);
        return Result.success(pinned ? "已置顶" : "已取消置顶");
    }

    @PreAuthorize("hasRole('ADMIN') or @commentSecurity.isArticleAuthor(authentication, #id)")
    @DeleteMapping("/{id}")
    public Result<String> delete(@PathVariable Long id,
                                 @RequestParam(required = false) String reason,
                                 @AuthenticationPrincipal UserPrincipal principal) {
        commentService.deleteByModerator(id, principal.getUserId(), reason);
        return Result.success("删除成功");
    }
}
