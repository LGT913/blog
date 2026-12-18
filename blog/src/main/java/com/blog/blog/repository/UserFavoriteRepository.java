package com.blog.blog.repository;

import com.blog.blog.entity.UserFavorite;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserFavoriteRepository extends JpaRepository<UserFavorite, Long> {

    Optional<UserFavorite> findByUserIdAndArticleId(Long userId, Long articleId);

    Page<UserFavorite> findByUserIdOrderByCreateTimeDesc(Long userId, Pageable pageable);

    void deleteByUserIdAndArticleId(Long userId, Long articleId);
}
