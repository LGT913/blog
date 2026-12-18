package com.blog.blog.repository;

import com.blog.blog.entity.BrowseHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface BrowseHistoryRepository extends JpaRepository<BrowseHistory, Long> {
    Page<BrowseHistory> findByUserIdOrderByBrowseTimeDesc(Long userId, Pageable pageable);
    void deleteByUserId(Long userId);

    /** 同一用户同一文章只保留一条记录，写入时执行更新 */
    Optional<BrowseHistory> findByUserIdAndArticleId(Long userId, Long articleId);

    void deleteByUserIdAndArticleId(Long userId, Long articleId);
}
