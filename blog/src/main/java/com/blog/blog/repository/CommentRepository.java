package com.blog.blog.repository;

import com.blog.blog.entity.Comment;
import com.blog.blog.entity.CommentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CommentRepository extends JpaRepository<Comment, Long> {
    //查询某篇文章所有评论
    List<Comment> findByArticleIdOrderByCreateTimeDesc(Long articleId);
    //查某条评论的回复
    List<Comment> findByParentId(Long parentId);
    //删除某篇文章的所有评论
    void deleteByArticleId(Long articleId);

    // ==================== 公开列表（只返回审核通过的评论） ====================

    List<Comment> findByArticleIdAndStatusOrderByPinnedDescCreateTimeDesc(Long articleId, CommentStatus status);

    Page<Comment> findByArticleIdAndStatus(Long articleId, CommentStatus status, Pageable pageable);

    /** 统计某篇文章下各父评论的回复数量，用于“最热”排序展示 */
    @Query("SELECT c.parentId, COUNT(c) FROM Comment c WHERE c.articleId = :articleId " +
           "AND c.status = :status AND c.parentId IS NOT NULL GROUP BY c.parentId")
    List<Object[]> countRepliesGrouped(@Param("articleId") Long articleId,
                                       @Param("status") CommentStatus status);

    // ==================== 我的评论 ====================

    Page<Comment> findByUserIdOrderByCreateTimeDesc(Long userId, Pageable pageable);

    // ==================== 管理端 ====================

    @Query(value = "SELECT c FROM Comment c WHERE (:status IS NULL OR c.status = :status) " +
                   "AND (:articleId IS NULL OR c.articleId = :articleId) " +
                   "AND (:kw IS NULL OR c.content LIKE CONCAT('%', :kw, '%')) " +
                   "ORDER BY c.createTime DESC",
           countQuery = "SELECT COUNT(c) FROM Comment c WHERE (:status IS NULL OR c.status = :status) " +
                        "AND (:articleId IS NULL OR c.articleId = :articleId) " +
                        "AND (:kw IS NULL OR c.content LIKE CONCAT('%', :kw, '%'))")
    Page<Comment> searchForAdmin(@Param("status") CommentStatus status,
                                 @Param("articleId") Long articleId,
                                 @Param("kw") String keyword,
                                 Pageable pageable);

    long countByStatus(CommentStatus status);

    /** 文章作者视角：只看自己文章下的评论（待审列表用） */
    @Query(value = "SELECT c FROM Comment c WHERE c.articleId IN " +
                   "(SELECT a.id FROM Article a WHERE a.userId = :authorId AND a.deleted = false) " +
                   "AND (:status IS NULL OR c.status = :status) " +
                   "ORDER BY c.createTime DESC",
           countQuery = "SELECT COUNT(c) FROM Comment c WHERE c.articleId IN " +
                        "(SELECT a.id FROM Article a WHERE a.userId = :authorId AND a.deleted = false) " +
                        "AND (:status IS NULL OR c.status = :status)")
    Page<Comment> searchForArticleAuthor(@Param("authorId") Long authorId,
                                         @Param("status") CommentStatus status,
                                         Pageable pageable);

    /** 按创建时间统计某时间点之后的评论数（趋势图用） */
    @Query("SELECT c.createTime FROM Comment c WHERE c.createTime >= :since")
    List<java.time.LocalDateTime> findCreateTimesAfter(@Param("since") java.time.LocalDateTime since);

    /** 评论点赞计数：批量更新不参与实体脏检查，需手动维护计数 */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.transaction.annotation.Transactional
    @Query("UPDATE Comment c SET c.likeCount = c.likeCount + :delta WHERE c.id = :id")
    int incrementLikeCount(@Param("id") Long id, @Param("delta") int delta);
}
