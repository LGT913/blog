package com.blog.blog.controller;

import com.blog.blog.common.result.Result;
import com.blog.blog.common.security.UserPrincipal;
import com.blog.blog.service.ArticleLikeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/like")
@RequiredArgsConstructor
public class LikeController {

    private final ArticleLikeService articleLikeService;

    /**
     * 点赞/取消点赞
     * action 通过 query 传递，缺省按点赞处理；不读取请求体，避免空 Content-Type 触发消息转换异常
     */
    @PostMapping("/article/{articleId}")
    public Result<Map<String, Object>> likeArticle(
            @PathVariable Long articleId,
            @RequestParam(required = false) String action,
            @AuthenticationPrincipal UserPrincipal principal) {
        String finalAction = (action == null || action.isEmpty()) ? "like" : action;
        return Result.success(articleLikeService.toggle(articleId, principal.getUserId(), finalAction));
    }

    // 查询当前用户对某篇文章的点赞状态
    @GetMapping("/status/{articleId}")
    public Result<Map<String, Object>> getLikeStatus(
            @PathVariable Long articleId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return Result.success(articleLikeService.status(articleId, principal.getUserId()));
    }
}
