package com.blog.blog.config;

import com.blog.blog.common.security.UserPrincipal;
import com.blog.blog.entity.Article;
import com.blog.blog.repository.ArticleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/**
 * 文章权限校验 Bean：供 @PreAuthorize 使用。
 * 后端强制校验文章归属，不信任前端传入的 userId。
 */
@Component("articleSecurity")
@RequiredArgsConstructor
public class ArticleSecurity {

    private final ArticleRepository articleRepository;

    public boolean canManage(Authentication authentication, Long articleId) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        if (!(authentication.getPrincipal() instanceof UserPrincipal principal)) {
            return false;
        }
        if (articleId == null) {
            return false;
        }
        Article article = articleRepository.findById(articleId).orElse(null);
        return article != null && principal.getUserId().equals(article.getUserId());
    }
}
