package com.blog.blog.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户点赞文章关系
 * 唯一约束保证同一用户对同一文章只有一条点赞记录；
 * 该表是点赞状态的真相源，article.like_count 仅在关系真实变化时同步增减
 */
@Data
@Entity
@Table(name = "article_like", uniqueConstraints = {
        @UniqueConstraint(name = "uk_article_like", columnNames = {"article_id", "user_id"})
}, indexes = {
        @Index(name = "idx_article_like_user", columnList = "user_id, create_time")
})
public class ArticleLike {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "article_id", nullable = false)
    private Long articleId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "create_time", nullable = false)
    private LocalDateTime createTime;
}
