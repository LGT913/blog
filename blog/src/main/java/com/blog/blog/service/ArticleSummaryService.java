package com.blog.blog.service;

import com.blog.blog.entity.Article;
import com.blog.blog.repository.ArticleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 摘要持久化。
 * 独立成 Bean 是为了让 @Transactional 真正经过 Spring 代理；
 * 原先在消费者内部同类调用，事务注解不会生效。
 */
@Service
@RequiredArgsConstructor
public class ArticleSummaryService {

    private final ArticleRepository articleRepository;

    @Transactional(rollbackFor = Exception.class)
    public void updateSummary(Long articleId, String summary) {
        Article article = articleRepository.findById(articleId)
                .orElseThrow(() -> new IllegalArgumentException("文章不存在:" + articleId));
        article.setSummary(summary);
        articleRepository.save(article);
    }
}
