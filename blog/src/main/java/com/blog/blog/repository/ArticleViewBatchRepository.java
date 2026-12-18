package com.blog.blog.repository;

import com.blog.blog.entity.ArticleViewBatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface ArticleViewBatchRepository extends JpaRepository<ArticleViewBatch, String> {

    /**
     * 幂等登记批次：同一 batchId 重复重试时返回 0，调用方据此跳过本次累加，
     * 保证“数据库提交成功但 Redis 确认失败”的重试不会重复计数。
     */
    @Modifying
    @Query(value = "INSERT IGNORE INTO article_view_batch(batch_id, article_id, delta, create_time) " +
                   "VALUES (:batchId, :articleId, :delta, :createTime)", nativeQuery = true)
    int insertIgnore(@Param("batchId") String batchId,
                     @Param("articleId") Long articleId,
                     @Param("delta") Long delta,
                     @Param("createTime") LocalDateTime createTime);

    /** 清理过期批次账本，避免表无限增长（保留窗口由调用方决定） */
    @Modifying
    @Query("DELETE FROM ArticleViewBatch b WHERE b.createTime < :before")
    int deleteExpired(@Param("before") LocalDateTime before);
}
