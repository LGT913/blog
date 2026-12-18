package com.blog.blog.repository;

import com.blog.blog.entity.CommentLike;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CommentLikeRepository extends JpaRepository<CommentLike, Long> {

    Optional<CommentLike> findByUserIdAndCommentId(Long userId, Long commentId);

    /** 批量查询当前用户在一组评论中的点赞记录，避免 N+1 */
    java.util.List<CommentLike> findByUserIdAndCommentIdIn(Long userId, java.util.Collection<Long> commentIds);

    void deleteByUserIdAndCommentId(Long userId, Long commentId);
}
