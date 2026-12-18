package com.blog.blog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 阅读量落库批次账本
 * 批次 ID 由 Redis 领取时生成并持久化，数据库以主键保证同一批次只累加一次，
 * 从而支持“落库失败后按原批次重试”而不重复计数。
 */
@Data
@Entity
@Table(name = "article_view_batch")
public class ArticleViewBatch {

    @Id
    @Column(name = "batch_id", length = 64)
    private String batchId;

    @Column(name = "article_id", nullable = false)
    private Long articleId;

    @Column(name = "delta", nullable = false)
    private Long delta;

    @Column(name = "create_time", nullable = false)
    private LocalDateTime createTime;
}
