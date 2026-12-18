package com.blog.blog.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户收藏文章关系
 * 唯一约束保证同一用户对同一文章只有一条收藏记录
 */
@Data
@Entity
@Table(name = "user_favorite", uniqueConstraints = {
        @UniqueConstraint(name = "uk_user_favorite", columnNames = {"user_id", "article_id"})
}, indexes = {
        @Index(name = "idx_favorite_user", columnList = "user_id, create_time")
})
public class UserFavorite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "article_id", nullable = false)
    private Long articleId;

    @Column(name = "create_time", nullable = false)
    private LocalDateTime createTime;
}
