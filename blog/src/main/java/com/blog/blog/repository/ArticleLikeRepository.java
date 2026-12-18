package com.blog.blog.repository;

import com.blog.blog.entity.ArticleLike;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface ArticleLikeRepository extends JpaRepository<ArticleLike, Long> {

    /**
     * 幂等新增点赞关系：命中唯一键时忽略，返回 1 表示本次确实新增。
     * 用 INSERT IGNORE 而不是先查后插，避免并发重复点赞抛唯一键异常。
     */
    @Modifying
    @Query(value = "INSERT IGNORE INTO article_like(article_id, user_id, create_time) " +
                   "VALUES (:articleId, :userId, :createTime)", nativeQuery = true)
    int insertIgnore(@Param("articleId") Long articleId,
                     @Param("userId") Long userId,
                     @Param("createTime") LocalDateTime createTime);

    /** 取消点赞，返回实际删除行数（0 表示本来就没点赞，保持幂等） */
    @Modifying
    int deleteByArticleIdAndUserId(Long articleId, Long userId);

    boolean existsByArticleIdAndUserId(Long articleId, Long userId);

    long countByArticleId(Long articleId);
}
