package com.blog.blog.service;

import com.blog.blog.entity.Comment;
import com.blog.blog.entity.CommentStatus;
import com.blog.blog.vo.PageResult;

import java.util.List;

public interface CommentService {

    /** 发表评论：内部完成频率限制、敏感词检测与审核状态判定 */
    Comment createComment(Long articleId, Long userId, String content, Long parentId);

    /** 公开评论列表（仅审核通过），兼容旧的文章详情页 */
    List<Comment> getCommentsByArticleId(Long articleId);

    /** 公开评论分页：sort = LATEST / HOT */
    PageResult<Comment> getCommentsPage(Long articleId, String sort, int page, int size, Long currentUserId);

    /** 我的评论：包含待审核、已拒绝记录及拒绝原因 */
    PageResult<Comment> getMyComments(Long userId, int page, int size);

    /** 删除评论：评论者本人、文章作者、管理员均可操作 */
    void deleteComment(Long id, Long operatorUserId, String reason);

    /** 删除某篇文章下的全部评论：仅文章作者或管理员 */
    void deleteCommentsByArticleId(Long articleId, Long operatorUserId);

    /** 管理员/举报处理删除评论（不再校验归属） */
    void deleteByModerator(Long id, Long operatorUserId, String reason);

    /** 管理员/举报处理隐藏评论：转入待审核 */
    void hideByModerator(Long id, Long operatorUserId, String reason);

    /** 管理端评论分页 */
    PageResult<Comment> adminPage(CommentStatus status, Long articleId, String keyword, int page, int size);

    /** 文章作者评论分页：仅返回自己文章下的评论 */
    PageResult<Comment> authorPage(Long authorId, CommentStatus status, int page, int size);

    void approve(Long id, Long reviewerId);

    void reject(Long id, Long reviewerId, String reason);

    void updatePinned(Long id, boolean pinned);

    /** 评论点赞/取消点赞，返回最新点赞数与状态 */
    Comment toggleLike(Long commentId, Long userId);
}
