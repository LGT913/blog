package com.blog.blog.controller;

import com.blog.blog.common.constant.BlogCacheConstants;
import com.blog.blog.common.result.Result;
import com.blog.blog.config.RabbitMQConfig;
import com.blog.blog.dto.BrowseHistoryMessage;
import com.blog.blog.entity.Article;
import com.blog.blog.entity.ArticleOperationLog;
import com.blog.blog.entity.ArticleStatus;
import com.blog.blog.service.ArticleOperationLogService;
import com.blog.blog.service.ArticleService;
import com.blog.blog.vo.CursorPageResult;
import com.blog.blog.vo.PageResult;
import org.redisson.api.RLock;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import com.blog.blog.common.util.RedisUtil;
import com.blog.blog.common.security.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/article")
public class ArticleController {
    private static final Logger log = LoggerFactory.getLogger(ArticleController.class);

    /** 文章归属校验：管理员或文章作者本人 */
    private static final String MANAGE_PERMISSION =
            "hasRole('ADMIN') or @articleSecurity.canManage(authentication, #id)";

    private final ArticleService articleService;
    private final ArticleOperationLogService operationLogService;
    private final RedisUtil redisUtil;
    private final RabbitTemplate rabbitTemplate;

    public ArticleController(ArticleService articleService,
                             ArticleOperationLogService operationLogService,
                             RedisUtil redisUtil,
                             RabbitTemplate rabbitTemplate) {
        this.articleService = articleService;
        this.operationLogService = operationLogService;
        this.redisUtil = redisUtil;
        this.rabbitTemplate = rabbitTemplate;
    }

    // ==================== 发布 / 草稿 ====================

    @PostMapping("/create")
    @PreAuthorize("isAuthenticated()")
    public Result<Article> create(@RequestBody Article article,
                                  @AuthenticationPrincipal UserPrincipal principal) {
        Long userId = principal.getUserId();   // 从 JWT 取，不可伪造

        RLock lock = redisUtil.getLock(BlogCacheConstants.ARTICLE_CREATE_LOCK + userId);
        boolean locked = false;
        try {
            locked = lock.tryLock(3, -1, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.error("系统繁忙,请稍后重试");
        }
        if (!locked) {
            return Result.error("操作太频繁，请稍后重试");
        }
        try {
            Article createdArticle = articleService.createArticle(
                    article.getTitle(), article.getContent(),
                    userId, article.getCategoryId());
            return Result.success(createdArticle);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /** 新建草稿（自动保存首次落库也走这里） */
    @PostMapping("/draft")
    @PreAuthorize("isAuthenticated()")
    public Result<Article> saveDraft(@RequestBody Article article,
                                     @AuthenticationPrincipal UserPrincipal principal) {
        Long userId = principal.getUserId();

        RLock lock = redisUtil.getLock(BlogCacheConstants.ARTICLE_CREATE_LOCK + userId);
        boolean locked = false;
        try {
            locked = lock.tryLock(3, -1, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.error("系统繁忙,请稍后重试");
        }
        if (!locked) {
            return Result.error("操作太频繁，请稍后重试");
        }
        try {
            Article draft = articleService.saveDraft(null, article.getTitle(),
                    article.getContent(), userId, article.getCategoryId());
            return Result.success(draft);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /** 更新已有草稿（含自动保存） */
    @PutMapping("/draft/{id}")
    @PreAuthorize(MANAGE_PERMISSION)
    public Result<Article> updateDraft(@PathVariable Long id,
                                       @RequestBody Article article,
                                       @AuthenticationPrincipal UserPrincipal principal) {
        Article draft = articleService.saveDraft(id, article.getTitle(),
                article.getContent(), principal.getUserId(), article.getCategoryId());
        return Result.success(draft);
    }

    /** 编辑页回显（含草稿 / 下架文章），仅作者本人或管理员可访问 */
    @GetMapping("/manage/{id}")
    @PreAuthorize(MANAGE_PERMISSION)
    public Result<Article> getManageableArticle(@PathVariable Long id) {
        return Result.success(articleService.getManageableArticle(id));
    }

    // ==================== 作者内容管理 ====================

    /** 我的文章：status 为空返回全部（不含回收站） */
    @GetMapping("/mine")
    @PreAuthorize("isAuthenticated()")
    public Result<List<Article>> myArticles(
            @RequestParam(required = false) ArticleStatus status,
            @AuthenticationPrincipal UserPrincipal principal) {
        return Result.success(articleService.getMyArticles(principal.getUserId(), status));
    }

    /** 我的回收站 */
    @GetMapping("/recycle")
    @PreAuthorize("isAuthenticated()")
    public Result<List<Article>> recycleBin(@AuthenticationPrincipal UserPrincipal principal) {
        return Result.success(articleService.getRecycleBin(principal.getUserId()));
    }

    @PutMapping("/publish/{id}")
    @PreAuthorize(MANAGE_PERMISSION)
    public Result<Article> publish(@PathVariable Long id) {
        return Result.success(articleService.publishArticle(id));
    }

    @PutMapping("/offline/{id}")
    @PreAuthorize(MANAGE_PERMISSION)
    public Result<Article> offline(@PathVariable Long id) {
        return Result.success(articleService.offlineArticle(id));
    }

    /** 定时发布：publishTime 采用 ISO 格式，如 2026-12-20T09:30:00 */
    @PutMapping("/schedule/{id}")
    @PreAuthorize(MANAGE_PERMISSION)
    public Result<Article> schedule(@PathVariable Long id,
                                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                                    LocalDateTime publishTime) {
        return Result.success(articleService.scheduleArticle(id, publishTime));
    }

    /** 取消定时发布（文章保持草稿） */
    @DeleteMapping("/schedule/{id}")
    @PreAuthorize(MANAGE_PERMISSION)
    public Result<Article> cancelSchedule(@PathVariable Long id) {
        return Result.success(articleService.cancelSchedule(id));
    }

    /** 软删除：移入回收站 */
    @DeleteMapping("/delete/{id}")
    @PreAuthorize(MANAGE_PERMISSION)
    public Result<String> deleteArticle(@PathVariable Long id) {
        articleService.deleteArticle(id);
        return Result.success("已移入回收站");
    }

    /** 从回收站恢复（恢复为草稿） */
    @PutMapping("/restore/{id}")
    @PreAuthorize(MANAGE_PERMISSION)
    public Result<Article> restore(@PathVariable Long id) {
        return Result.success(articleService.restoreArticle(id));
    }

    /** 彻底删除回收站中的文章 */
    @DeleteMapping("/permanent/{id}")
    @PreAuthorize(MANAGE_PERMISSION)
    public Result<String> permanentDelete(@PathVariable Long id) {
        articleService.permanentDeleteArticle(id);
        return Result.success("已彻底删除");
    }

    // ==================== 操作审计 / 定时发布人工补偿 ====================

    /** 操作日志查询：articleId、operatorId 均可选，仅管理员 */
    @GetMapping("/logs")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<PageResult<ArticleOperationLog>> operationLogs(
            @RequestParam(required = false) Long articleId,
            @RequestParam(required = false) Long operatorId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.success(operationLogService.query(articleId, operatorId, page, size));
    }

    /** 管理员文章列表：可按状态、是否回收站、标题关键词过滤 */
    @GetMapping("/admin/page")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<PageResult<Article>> adminPage(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) ArticleStatus status,
            @RequestParam(required = false) Boolean deleted,
            @RequestParam(required = false) String keyword) {
        return Result.success(articleService.getAdminArticlesPage(page, size, status, deleted, keyword));
    }

    /** 定时发布失败清单，仅管理员 */
    @GetMapping("/schedule/failed")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<List<Article>> failedScheduled() {
        return Result.success(articleService.getFailedScheduledArticles());
    }

    /** 人工补偿：重试单篇（作者本人或管理员） */
    @PostMapping("/schedule/retry/{id}")
    @PreAuthorize(MANAGE_PERMISSION)
    public Result<Article> retrySchedule(@PathVariable Long id) {
        return Result.success(articleService.retryScheduledPublish(id));
    }

    /** 人工补偿：批量重试，仅管理员 */
    @PostMapping("/schedule/retry-all")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Integer> retryAllScheduled() {
        return Result.success(articleService.retryAllFailedScheduled());
    }

    // ==================== 公开读接口 ====================

    @GetMapping("/{id}")
    public Result<Article> getArticle(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal) {
        Article article = articleService.getArticle(id);
        articleService.incrementViewCount(id);

        // 登录用户 → 记录浏览历史（Redis/MQ 不可用时降级，不影响文章详情主流程）
        if (principal != null) {
            try {
                Long userId = principal.getUserId();
                String historyKey = BlogCacheConstants.USER_HISTORY_KEY + userId;
                redisUtil.lPush(historyKey, id);
                redisUtil.lTrim(historyKey, 0, BlogCacheConstants.USER_HISTORY_MAX - 1);
                redisUtil.sadd(BlogCacheConstants.USER_HISTORY_DIRTY_KEY, userId);

                BrowseHistoryMessage msg = new BrowseHistoryMessage();
                msg.setUserId(userId);
                msg.setArticleId(id);
                msg.setTimestamp(System.currentTimeMillis());
                rabbitTemplate.convertAndSend(RabbitMQConfig.HISTORY_EXCHANGE,
                        RabbitMQConfig.HISTORY_ROUTING_KEY, msg);
            } catch (Exception e) {
                log.warn("记录浏览历史失败,articleId={},userId={}", id, principal.getUserId(), e);
            }
        }

        return Result.success(article);
    }

    @GetMapping("/list")
    public Result<PageResult<Article>> getAllArticles(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String categoryId,
            @RequestParam(required = false) String keyword) {
        PageResult<Article> articles = articleService.getAllArticlesPage(page, size, categoryId, keyword);
        return Result.success(articles);
    }

    /**
     * 游标分页：cursor 为空表示取首页，返回的 nextCursor 为空表示已到末尾。
     * 与 /list 的页码分页并存，前端可逐步切换到"加载更多"。
     */
    @GetMapping("/cursor")
    public Result<CursorPageResult<Article>> getArticlesByCursor(
            @RequestParam(defaultValue = "10") int limit,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) String categoryId,
            @RequestParam(required = false) String keyword) {
        return Result.success(articleService.getPublicArticlesByCursor(limit, cursor, categoryId, keyword));
    }

    @GetMapping("/user/{userId}")
    public Result<List<Article>> getUser(@PathVariable Long userId) {
        List<Article> articles = articleService.getArticlesByUserId(userId);
        return Result.success(articles);
    }

    /** 作者/管理员编辑文章内容（已发布文章保存修改走这里） */
    @PutMapping("/update/{id}")
    @PreAuthorize(MANAGE_PERMISSION)
    public Result<Article> updateArticle(@PathVariable Long id, @RequestBody Article article) {
        Article updatedArticle = articleService.updateArticle(
                id, article.getTitle(), article.getContent(), article.getCategoryId());
        return Result.success(updatedArticle);
    }

    @GetMapping("/ranking/views")
    public Result<List<Article>> getArticleRankingByViews() {
        return Result.success(articleService.getArticleRankingByViews());
    }

    @GetMapping("/ranking/latest")
    public Result<List<Article>> getArticleRankingByLatest() {
        return Result.success(articleService.getArticleRankingByLatest());
    }

    // 文章搜索（语义化入口，内部复用 getAllArticlesPage，避免逻辑重复）
    @GetMapping("/search")
    public Result<PageResult<Article>> search(
            @RequestParam String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return Result.success(PageResult.empty(page, size));
        }
        String kw = keyword.trim();
        if (kw.length() > 50) {
            kw = kw.substring(0, 50);
        }
        PageResult<Article> result = articleService.getAllArticlesPage(page, size, null, kw);
        return Result.success(result);
    }
}
