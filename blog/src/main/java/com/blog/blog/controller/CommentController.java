package com.blog.blog.controller;

import com.blog.blog.common.result.Result;
import com.blog.blog.common.security.UserPrincipal;
import com.blog.blog.dto.ReportCreateRequest;
import com.blog.blog.entity.Comment;
import com.blog.blog.entity.CommentStatus;
import com.blog.blog.entity.ReportTargetType;
import com.blog.blog.service.ArticleService;
import com.blog.blog.service.CommentService;
import com.blog.blog.service.ReportService;
import com.blog.blog.vo.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/comment")
@RequiredArgsConstructor
public class CommentController {

    private final CommentService commentService;
    private final ArticleService articleService;
    private final ReportService reportService;

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/create")
    public Result<Comment> createComment(@RequestParam Long articleId,
                                         @AuthenticationPrincipal UserPrincipal principal,
                                         @RequestParam String content,
                                         @RequestParam(required = false) Long parentId) {
        return Result.success(commentService.createComment(articleId, principal.getUserId(), content, parentId));
    }

    /** 文章详情页使用：仅返回审核通过的评论 */
    @GetMapping("/article/{articleId}")
    public Result<List<Comment>> getComment(@PathVariable Long articleId) {
        // 草稿/下架/回收站文章不对外暴露评论：复用公开详情的可见性校验
        articleService.getArticle(articleId);
        return Result.success(commentService.getCommentsByArticleId(articleId));
    }

    /** 评论分页：sort = LATEST（默认）/ HOT */
    @GetMapping("/article/{articleId}/page")
    public Result<PageResult<Comment>> page(@PathVariable Long articleId,
                                            @RequestParam(defaultValue = "LATEST") String sort,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size,
                                            @AuthenticationPrincipal UserPrincipal principal) {
        articleService.getArticle(articleId);
        Long currentUserId = principal == null ? null : principal.getUserId();
        return Result.success(commentService.getCommentsPage(articleId, sort, page, size, currentUserId));
    }

    /** 我的评论：包含待审核 / 已拒绝记录与拒绝原因 */
    @GetMapping("/my")
    public Result<PageResult<Comment>> myComments(@AuthenticationPrincipal UserPrincipal principal,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return Result.success(commentService.getMyComments(principal.getUserId(), page, size));
    }

    /** 文章作者：自己文章下的评论，默认待审核，供作者在个人中心处理 */
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/authored/page")
    public Result<PageResult<Comment>> authoredPage(@AuthenticationPrincipal UserPrincipal principal,
                                                    @RequestParam(required = false) CommentStatus status,
                                                    @RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "20") int size) {
        return Result.success(commentService.authorPage(principal.getUserId(), status, page, size));
    }

    /** 评论点赞切换，返回最新点赞数与当前用户点赞状态 */
    @PreAuthorize("isAuthenticated()")
    @PostMapping("/{id}/like")
    public Result<Comment> toggleLike(@PathVariable Long id,
                                      @AuthenticationPrincipal UserPrincipal principal) {
        return Result.success(commentService.toggleLike(id, principal.getUserId()));
    }

    /** 举报评论：对象类型由服务端固定为 COMMENT，避免前端伪造 */
    @PreAuthorize("isAuthenticated()")
    @PostMapping("/{id}/report")
    public Result<String> report(@PathVariable Long id,
                                 @AuthenticationPrincipal UserPrincipal principal,
                                 @RequestBody ReportCreateRequest request) {
        request.setTargetType(ReportTargetType.COMMENT);
        request.setTargetId(id);
        reportService.create(principal.getUserId(), request);
        return Result.success("举报已提交，等待管理员处理");
    }

    /** 删除评论：评论者本人、文章作者、管理员 */
    @PreAuthorize("hasRole('ADMIN') or @commentSecurity.canDelete(authentication, #id)")
    @DeleteMapping("/delete/{id}")
    public Result<String> deleteComment(@PathVariable Long id,
                                        @RequestParam(required = false) String reason,
                                        @AuthenticationPrincipal UserPrincipal principal) {
        commentService.deleteComment(id, principal.getUserId(), reason);
        return Result.success("删除成功");
    }

    /** 删除文章下的全部评论：仅文章作者或管理员 */
    @PreAuthorize("hasRole('ADMIN') or @commentSecurity.isArticleOwner(authentication, #articleId)")
    @DeleteMapping("/article/{articleId}")
    public Result<String> deleteCommentsByArticleId(@PathVariable Long articleId,
                                                    @AuthenticationPrincipal UserPrincipal principal) {
        commentService.deleteCommentsByArticleId(articleId, principal.getUserId());
        return Result.success("删除成功");
    }
}
