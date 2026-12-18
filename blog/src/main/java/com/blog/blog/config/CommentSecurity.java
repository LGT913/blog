package com.blog.blog.config;

import com.blog.blog.common.security.UserPrincipal;
import com.blog.blog.entity.Article;
import com.blog.blog.entity.Comment;
import com.blog.blog.repository.ArticleRepository;
import com.blog.blog.repository.CommentRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component("commentSecurity")
public class CommentSecurity {

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private ArticleRepository articleRepository;

    /** 当前登录用户是否为该评论所属文章的作者 */
    public boolean isArticleAuthor(Authentication authentication, Long commentId) {
        UserPrincipal principal = principal(authentication);
        if (principal == null) return false;
        Comment comment = commentRepository.findById(commentId).orElse(null);
        if (comment == null) return false;
        Article article = articleRepository.findById(comment.getArticleId()).orElse(null);
        return article != null && article.getUserId().equals(principal.getUserId());
    }

    /** 当前登录用户是否为指定文章的作者 */
    public boolean isArticleOwner(Authentication authentication, Long articleId) {
        UserPrincipal principal = principal(authentication);
        if (principal == null || articleId == null) return false;
        Article article = articleRepository.findById(articleId).orElse(null);
        return article != null && article.getUserId().equals(principal.getUserId());
    }

    /**
     * 删除评论权限：评论者本人、文章作者、管理员
     * 与 Service 层校验保持一致，方法注解用于提前拒绝并给出清晰状态码
     */
    public boolean canDelete(Authentication authentication, Long commentId) {
        UserPrincipal principal = principal(authentication);
        if (principal == null) return false;
        if ("ADMIN".equals(principal.getRole())) return true;

        Comment comment = commentRepository.findById(commentId).orElse(null);
        if (comment == null) return false;
        if (comment.getUserId().equals(principal.getUserId())) return true;

        Article article = articleRepository.findById(comment.getArticleId()).orElse(null);
        return article != null && article.getUserId().equals(principal.getUserId());
    }

    private UserPrincipal principal(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) return null;
        return authentication.getPrincipal() instanceof UserPrincipal p ? p : null;
    }
}
