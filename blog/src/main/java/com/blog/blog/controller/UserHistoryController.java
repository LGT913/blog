package com.blog.blog.controller;

import com.blog.blog.common.result.Result;
import com.blog.blog.common.security.UserPrincipal;
import com.blog.blog.service.BrowseHistoryService;
import com.blog.blog.vo.ArticleBriefVO;
import com.blog.blog.vo.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * 浏览历史：以数据库为权威来源（已按用户+文章去重），支持分页、单条删除与清空
 */
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserHistoryController {

    private final BrowseHistoryService browseHistoryService;

    @GetMapping("/history")
    public Result<PageResult<ArticleBriefVO>> getHistory(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @AuthenticationPrincipal UserPrincipal principal) {
        return Result.success(browseHistoryService.page(principal.getUserId(), page, size));
    }

    @DeleteMapping("/history/{articleId}")
    public Result<String> deleteOne(@PathVariable Long articleId,
                                    @AuthenticationPrincipal UserPrincipal principal) {
        browseHistoryService.deleteOne(principal.getUserId(), articleId);
        return Result.success("已删除");
    }

    @DeleteMapping("/history")
    public Result<String> clear(@AuthenticationPrincipal UserPrincipal principal) {
        browseHistoryService.clear(principal.getUserId());
        return Result.success("已清空浏览历史");
    }
}
