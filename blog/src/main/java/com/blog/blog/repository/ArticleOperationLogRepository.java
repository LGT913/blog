package com.blog.blog.repository;

import com.blog.blog.entity.ArticleOperationLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArticleOperationLogRepository extends JpaRepository<ArticleOperationLog, Long> {

    Page<ArticleOperationLog> findAllByOrderByCreateTimeDesc(Pageable pageable);

    Page<ArticleOperationLog> findByArticleIdOrderByCreateTimeDesc(Long articleId, Pageable pageable);

    Page<ArticleOperationLog> findByOperatorIdOrderByCreateTimeDesc(Long operatorId, Pageable pageable);
}
