package com.blog.blog.controller;

import com.blog.blog.common.result.Result;
import com.blog.blog.common.security.UserPrincipal;
import com.blog.blog.service.FavoriteService;
import com.blog.blog.vo.ArticleBriefVO;
import com.blog.blog.vo.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/favorite")
@RequiredArgsConstructor
public class FavoriteController {

    private final FavoriteService favoriteService;

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/{articleId}")
    public Result<String> add(@PathVariable Long articleId,
                              @AuthenticationPrincipal UserPrincipal principal) {
        favoriteService.add(principal.getUserId(), articleId);
        return Result.success("收藏成功");
    }

    @PreAuthorize("isAuthenticated()")
    @DeleteMapping("/{articleId}")
    public Result<String> remove(@PathVariable Long articleId,
                                 @AuthenticationPrincipal UserPrincipal principal) {
        favoriteService.remove(principal.getUserId(), articleId);
        return Result.success("已取消收藏");
    }

    @GetMapping("/{articleId}/status")
    public Result<Map<String, Boolean>> status(@PathVariable Long articleId,
                                               @AuthenticationPrincipal UserPrincipal principal) {
        boolean favorited = principal != null
                && favoriteService.isFavorited(principal.getUserId(), articleId);
        return Result.success(Map.of("favorited", favorited));
    }

    @GetMapping("/my")
    public Result<PageResult<ArticleBriefVO>> my(@AuthenticationPrincipal UserPrincipal principal,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "10") int size) {
        return Result.success(favoriteService.page(principal.getUserId(), page, size));
    }
}
