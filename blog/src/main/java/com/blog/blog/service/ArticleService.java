package com.blog.blog.service;

import com.blog.blog.entity.Article;
import com.blog.blog.entity.ArticleStatus;
import com.blog.blog.vo.CursorPageResult;
import com.blog.blog.vo.PageResult;

import java.time.LocalDateTime;
import java.util.List;

public interface ArticleService {
    Article createArticle(String title, String content, Long userId,String categoryId);

    /** 保存草稿：id 为空时新建草稿，否则更新已有草稿 */
    Article saveDraft(Long id, String title, String content, Long userId, String categoryId);

    Article getArticle(Long id);

    /** 作者/管理员获取文章（包含草稿、下架），用于编辑页回显 */
    Article getManageableArticle(Long id);

    List<Article> getAllArticles();

    List<Article> getArticlesByUserId(Long userId);

    /** 当前用户的文章，status 为空时返回全部（不含回收站） */
    List<Article> getMyArticles(Long userId, ArticleStatus status);

    /** 当前用户的回收站文章 */
    List<Article> getRecycleBin(Long userId);

    Article updateArticle(Long id, String title, String content, String categoryId);

    /** 发布文章（草稿/下架 → 已发布） */
    Article publishArticle(Long id);

    /** 下架文章 */
    Article offlineArticle(Long id);

    /** 设置定时发布（草稿状态） */
    Article scheduleArticle(Long id, LocalDateTime publishTime);

    /** 取消定时发布（清空定时时间，文章保持草稿） */
    Article cancelSchedule(Long id);

    /** 软删除：移入回收站 */
    void deleteArticle(Long id);

    /** 从回收站恢复为草稿 */
    Article restoreArticle(Long id);

    /** 彻底删除回收站中的文章 */
    void permanentDeleteArticle(Long id);

    /** 定时任务：发布到期的定时文章 */
    void publishDueArticles();

    /** 定时发布失败的草稿列表（人工补偿用） */
    List<Article> getFailedScheduledArticles();

    /** 人工补偿：立即重试发布一篇已到期但未成功的定时文章 */
    Article retryScheduledPublish(Long id);

    /** 人工补偿：批量重试所有失败记录，返回成功数量 */
    int retryAllFailedScheduled();

    /** 管理员文章列表：状态、是否回收站、标题关键词均可选 */
    PageResult<Article> getAdminArticlesPage(int page, int size, ArticleStatus status,
                                             Boolean deleted, String keyword);

    // 获取阅读量排行（按阅读数降序）
    List<Article> getArticleRankingByViews();

    // 获取最新发布排行（按创建时间降序）
    List<Article> getArticleRankingByLatest();

    // 分页查询文章列表（返回 PageResult，避免序列化 PageImpl）
    // categoryId 为空时查询全部，不为空时按分类筛选
    // keyword 为空时不搜索，不为空时按标题/内容模糊搜索
    PageResult<Article> getAllArticlesPage(int page, int size, String categoryId, String keyword);

    /**
     * 游标分页查询公开文章（keyset），供"加载更多"场景使用。
     * cursor 为空表示取首页；返回 nextCursor 为空表示没有下一页。
     */
    CursorPageResult<Article> getPublicArticlesByCursor(int limit, String cursor,
                                                        String categoryId, String keyword);

    /**
     * 文章搜索：优先走 MySQL 全文索引（相关度排序），关键词过短无法命中 ngram 分词时回退 LIKE 查询。
     */
    PageResult<Article> searchArticles(int page, int size, String keyword);

    // 文章详情页访问时调用：Redis 阅读量 +1，并标记该文章为脏（待同步到 DB）
    void incrementViewCount(Long articleId);

    // 定时任务：将 Redis 中累计的阅读量增量同步到 MySQL（脏标记 + GETSET 原子归零）
    void syncViewCountToDB();
}
