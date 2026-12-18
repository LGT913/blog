package com.blog.blog.service.impl;

import com.blog.blog.common.constant.BlogCacheConstants;
import com.blog.blog.common.util.BloomFilterUtil;
import com.blog.blog.common.util.CacheCleaner;
import com.blog.blog.common.util.CursorCodec;
import com.blog.blog.common.util.RedisUtil;
import com.blog.blog.config.RabbitMQConfig;
import com.blog.blog.dto.SummaryGenerateMessage;
import com.blog.blog.entity.Article;
import com.blog.blog.entity.ArticleOperationType;
import com.blog.blog.entity.ArticleStatus;
import com.blog.blog.entity.User;
import com.blog.blog.repository.ArticleRepository;
import com.blog.blog.repository.ArticleViewBatchRepository;
import com.blog.blog.repository.CommentRepository;
import com.blog.blog.repository.UserRepository;
import com.blog.blog.service.ArticleOperationLogService;
import com.blog.blog.service.ArticleService;
import com.blog.blog.service.DeepSeekService;
import com.blog.blog.vo.CursorPageResult;
import com.blog.blog.vo.PageResult;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import org.redisson.api.RLock;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.data.domain.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
@RequiredArgsConstructor
public class ArticleServiceImpl implements ArticleService {

    private static final Logger log = LoggerFactory.getLogger(ArticleServiceImpl.class);

    private static final String SUMMARY_PLACEHOLDER = "AI 摘要生成中...";

    /** 排行榜固定条数，显式限制查询行数，避免全表排序后才在内存截断 */
    private static final int RANKING_SIZE = 10;

    /** 游标分页默认条数与上限，避免一次拉取过多数据 */
    private static final int CURSOR_DEFAULT_LIMIT = 10;
    private static final int CURSOR_MAX_LIMIT = 50;
    /** 与 /api/article/search 保持一致的关键词长度上限 */
    private static final int CURSOR_MAX_KEYWORD_LENGTH = 50;
    /** 首屏哨兵游标：大于任何真实发布时间，保证首屏与后续页走同一条 SQL */
    private static final LocalDateTime CURSOR_TAIL_TIME =
            LocalDateTime.of(9999, 12, 31, 23, 59, 59, 999_999_000);

    /** 搜索关键词长度上限与单页条数上限 */
    private static final int SEARCH_MAX_KEYWORD_LENGTH = 50;
    private static final int SEARCH_MAX_SIZE = 50;
    /** ngram 默认分词长度为 2，短于该长度的关键词无法命中全文索引，需回退 LIKE */
    private static final int SEARCH_MIN_FULLTEXT_LENGTH = 2;
    /** 布尔模式全文检索的保留字符，清洗后再拼进短语查询 */
    private static final Pattern SEARCH_UNSAFE_CHARS = Pattern.compile("[+\\-*\"()~<>@\\\\]");

    /** 当前实例正在进行缓存重建的文章 ID，用于同一实例内的重建去重 */
    private final Set<Long> rebuildingArticleIds = ConcurrentHashMap.newKeySet();

    /**
     * 阅读量批次领取脚本
     * KEYS[1]=文章待落库计数 KEYS[2]=待确认批次 Hash KEYS[3]=脏集合
     * ARGV[1]=batchId ARGV[2]=articleId
     */
    private static final DefaultRedisScript<Long> VIEW_CLAIM_SCRIPT = new DefaultRedisScript<>(
            "local v = redis.call('get', KEYS[1])\n" +
            "if (not v) then redis.call('srem', KEYS[3], ARGV[2]); return 0 end\n" +
            "local n = tonumber(v)\n" +
            "if (n == nil or n <= 0) then redis.call('srem', KEYS[3], ARGV[2]); return 0 end\n" +
            "redis.call('set', KEYS[1], 0)\n" +
            "redis.call('hset', KEYS[2], ARGV[1], ARGV[2] .. ':' .. n)\n" +
            "redis.call('srem', KEYS[3], ARGV[2])\n" +
            "return n",
            Long.class);

    private final ArticleRepository articleRepository;
    private final CommentRepository commentRepository;
    private final UserRepository userRepository;
    private final ArticleViewBatchRepository articleViewBatchRepository;
    private final RedisUtil redisUtil;
    private final DeepSeekService deepSeekService;
    private final BloomFilterUtil bloomFilterUtil;
    private final RabbitTemplate rabbitTemplate;
    private final CacheCleaner cacheCleaner;
    private final ArticleOperationLogService operationLogService;
    private final Executor cacheRebuildExecutor;
    private final PlatformTransactionManager transactionManager;
    private TransactionTemplate transactionTemplate;

    @PostConstruct
    public void init() {
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // ==================== 事务提交后执行缓存/MQ 操作 ====================

    private void runAfterCommit(Runnable task) {
        Runnable safeTask = () -> {
            try {
                task.run();
            } catch (Exception e) {
                log.error("事务提交后执行任务失败", e);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    safeTask.run();
                }
            });
        } else {
            safeTask.run();
        }
    }

    /** 公开内容发生变化：清理列表/详情/排行缓存 */
    private void clearPublicCachesAfterCommit(Long articleId) {
        runAfterCommit(() -> cacheCleaner.clearArticleRelatedCaches(articleId));
    }

    /** 文章正式发布：加入布隆过滤器/排行榜，触发摘要生成，最后清理缓存（各步骤互相隔离） */
    private void onPublished(long id, String content, int viewCount) {
        runAfterCommit(() -> bloomFilterUtil.add(id));
        runAfterCommit(() -> redisUtil.zAdd(BlogCacheConstants.ARTICLE_RANKING_ZSET_VIEWS, id, viewCount));
        runAfterCommit(() -> triggerSummaryGeneration(id, content));
        runAfterCommit(() -> cacheCleaner.clearArticleRelatedCaches(id));
    }

    /** 文章离开公开可见状态（下架/软删除/彻底删除）：清缓存并从排行榜移除（两步互相隔离） */
    private void onUnpublished(Long articleId) {
        runAfterCommit(() -> cacheCleaner.clearArticleRelatedCaches(articleId));
        runAfterCommit(() -> redisUtil.zRem(BlogCacheConstants.ARTICLE_RANKING_ZSET_VIEWS, articleId));
    }

    // ==================== 创建 / 草稿 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Article createArticle(String title, String content, Long userId, String categoryId) {
        if (title == null || title.trim().isEmpty()) {
            throw new RuntimeException("文章标题不能为空");
        }
        if (content == null || content.trim().isEmpty()) {
            throw new RuntimeException("文章内容不能为空");
        }

        LocalDateTime now = LocalDateTime.now();
        Article article = new Article();
        article.setTitle(title.trim());
        article.setContent(content);
        article.setUserId(userId);
        article.setCategoryId(categoryId == null || categoryId.isBlank() ? "" : categoryId);
        article.setCreateTime(now);
        article.setUpdateTime(now);
        article.setPublishTime(now);
        article.setScheduledPublishTime(null);
        article.setSummary(SUMMARY_PLACEHOLDER);
        article.setStatus(ArticleStatus.PUBLISHED);
        article.setDeleted(false);
        article.setViewCount(0);
        article.setLikeCount(0);

        article = articleRepository.save(article);
        ensureAuthorName(article);

        onPublished(article.getId(), article.getContent(), 0);
        operationLogService.record(article.getId(), ArticleOperationType.CREATE, null,
                ArticleStatus.PUBLISHED, "创建并发布文章");
        return article;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Article saveDraft(Long id, String title, String content, Long userId, String categoryId) {
        LocalDateTime now = LocalDateTime.now();
        Article article;
        ArticleStatus beforeStatus = null;
        if (id == null) {
            article = new Article();
            article.setUserId(userId);
            article.setCreateTime(now);
            article.setStatus(ArticleStatus.DRAFT);
            article.setDeleted(false);
            article.setViewCount(0);
            article.setLikeCount(0);
            article.setSummary("");
        } else {
            article = articleRepository.findById(id).orElseThrow(() -> new RuntimeException("文章不存在"));
            if (Boolean.TRUE.equals(article.getDeleted())) {
                throw new RuntimeException("文章已在回收站，请先恢复后再编辑");
            }
            beforeStatus = article.getStatus();
        }

        article.setTitle(title == null || title.trim().isEmpty() ? "无标题草稿" : title.trim());
        article.setContent(content == null ? "" : content);
        // 草稿不占用真实分类，空串表示未分类，避免用哨兵值污染分类聚合
        article.setCategoryId(categoryId == null || categoryId.isBlank() ? "" : categoryId);
        article.setUpdateTime(now);
        // 注意：自动保存不清空 scheduledPublishTime，否则每次自动保存都会取消已预约的定时发布
        article = articleRepository.save(article);
        ensureAuthorName(article);

        // 已发布/已下架文章被自动保存时内容也变了，需要失效公开缓存
        clearPublicCachesAfterCommit(article.getId());
        operationLogService.record(article.getId(), ArticleOperationType.DRAFT_SAVE, beforeStatus,
                article.getStatus(), beforeStatus == null ? "新建草稿" : "保存草稿内容");
        return article;
    }

    // ==================== 查询 ====================

    @Override
    public Article getArticle(Long id) {
        if (!bloomFilterUtil.mightContain(id)) {
            throw new RuntimeException("文章不存在");
        }

        String key = BlogCacheConstants.ARTICLE_DETAIL_KEY + id;

        // 1. 逻辑过期缓存读取
        Object cacheObj = redisUtil.getWithLogicalExpire(key);

        if (cacheObj != null && !"LOGICAL_EXPIRED".equals(cacheObj)) {
            if ("NULL".equals(cacheObj)) throw new RuntimeException("文章不存在");
            Article cached = (Article) cacheObj;
            if (!isPubliclyVisible(cached)) throw new RuntimeException("文章不存在");
            ensureAuthorName(cached);
            return cached;
        }

        // 逻辑过期 → 异步重建 + 返回旧值
        if ("LOGICAL_EXPIRED".equals(cacheObj)) {
            // 同一实例内按文章 ID 去重，避免高并发下向线程池提交大量重复重建任务
            if (rebuildingArticleIds.add(id)) {
                try {
                    cacheRebuildExecutor.execute(() -> {
                        try {
                            rebuildArticleDetailCache(id);
                        } catch (Exception e) {
                            log.error("异步重建文章缓存失败, articleId={}", id, e);
                        } finally {
                            rebuildingArticleIds.remove(id);
                        }
                    });
                } catch (RuntimeException e) {
                    rebuildingArticleIds.remove(id);
                    log.warn("提交缓存重建任务失败, articleId={}", id, e);
                }
            }
            Article cached = extractArticleFromLogicalCache(id);
            if (cached != null) {
                if (!isPubliclyVisible(cached)) throw new RuntimeException("文章不存在");
                ensureAuthorName(cached);
                return cached;
            }
        }

        // 2. 未命中 → 分布式锁防击穿
        String lockKey = BlogCacheConstants.ARTICLE_LOCK_KEY + id;
        RLock rLock = redisUtil.getLock(lockKey);
        boolean locked = false;
        try {
            locked = rLock.tryLock(5, -1, TimeUnit.SECONDS);
            if (locked) {
                cacheObj = redisUtil.getWithLogicalExpire(key);
                if (cacheObj != null && !"LOGICAL_EXPIRED".equals(cacheObj)) {
                    if ("NULL".equals(cacheObj)) throw new RuntimeException("文章不存在");
                    Article cached = (Article) cacheObj;
                    if (!isPubliclyVisible(cached)) throw new RuntimeException("文章不存在");
                    ensureAuthorName(cached);
                    return cached;
                }

                Optional<Article> articleOpt = articleRepository
                        .findByIdAndDeletedFalseAndStatus(id, ArticleStatus.PUBLISHED);
                if (articleOpt.isEmpty()) {
                    redisUtil.set(key, "NULL", BlogCacheConstants.NULL_CACHE_EXPIRE);
                    throw new RuntimeException("文章不存在");
                }

                Article article = articleOpt.get();
                ensureAuthorName(article);
                long expire = BlogCacheConstants.ARTICLE_DETAIL_EXPIRE + ThreadLocalRandom.current().nextInt(300);
                redisUtil.setWithLogicalExpire(key, article, expire);
                return article;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            if (locked && rLock.isHeldByCurrentThread()) {
                rLock.unlock();
            }
        }

        Article fallback = articleRepository.findByIdAndDeletedFalseAndStatus(id, ArticleStatus.PUBLISHED)
                .orElseThrow(() -> new RuntimeException("文章不存在"));
        ensureAuthorName(fallback);
        return fallback;
    }

    @Override
    public Article getManageableArticle(Long id) {
        Article article = articleRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("文章不存在"));
        ensureAuthorName(article);
        return article;
    }

    private boolean isPubliclyVisible(Article article) {
        return article != null
                && !Boolean.TRUE.equals(article.getDeleted())
                && article.getStatus() == ArticleStatus.PUBLISHED;
    }

    private void rebuildArticleDetailCache(Long id) {
        String rebuildLockKey = BlogCacheConstants.REBUILD_LOCK_PREFIX + id;
        RLock rebuildLock = redisUtil.getLock(rebuildLockKey);
        boolean locked = false;
        try {
            locked = rebuildLock.tryLock(3, TimeUnit.SECONDS);
            if (!locked) return;

            Object cached = redisUtil.getWithLogicalExpire(BlogCacheConstants.ARTICLE_DETAIL_KEY + id);
            if (cached != null && !"LOGICAL_EXPIRED".equals(cached)) return;

            Article article = articleRepository
                    .findByIdAndDeletedFalseAndStatus(id, ArticleStatus.PUBLISHED).orElse(null);
            if (article != null) {
                ensureAuthorName(article);
                long expire = BlogCacheConstants.ARTICLE_DETAIL_EXPIRE + ThreadLocalRandom.current().nextInt(300);
                redisUtil.setWithLogicalExpire(BlogCacheConstants.ARTICLE_DETAIL_KEY + id, article, expire);
            } else {
                redisUtil.set(BlogCacheConstants.ARTICLE_DETAIL_KEY + id, "NULL", BlogCacheConstants.NULL_CACHE_EXPIRE);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            if (locked && rebuildLock.isHeldByCurrentThread()) {
                rebuildLock.unlock();
            }
        }
    }

    @Override
    public PageResult<Article> getAllArticlesPage(int page, int size, String categoryId, String keyword) {
        if (page < 0) page = 0;
        if (size <= 0) size = 10;

        boolean hasCategory = categoryId != null && !categoryId.isEmpty();
        boolean hasKeyword = keyword != null && !keyword.trim().isEmpty();
        String kw = hasKeyword ? keyword.trim() : null;

        String listKey = BlogCacheConstants.ARTICLE_LIST_PAGE_KEY + page + ":size:" + size
                + (hasCategory ? ":cat:" + categoryId : "")
                + (hasKeyword ? ":kw:" + kw : "");
        String totalKey = BlogCacheConstants.ARTICLE_TOTAL_COUNT_KEY
                + (hasCategory ? ":cat:" + categoryId : "")
                + (hasKeyword ? ":kw:" + kw : "");

        Object cacheObj = redisUtil.get(listKey);
        Object totalObj = redisUtil.get(totalKey);

        PageResult<Article> result;

        if (cacheObj instanceof List && totalObj instanceof Number) {
            @SuppressWarnings("unchecked")
            List<Article> cachedList = (List<Article>) cacheObj;
            long total = ((Number) totalObj).longValue();
            // 旧缓存可能缺 authorName（实体新增字段前写入），补齐后回写缓存
            if (!cachedList.isEmpty() && cachedList.get(0).getAuthorName() == null) {
                fillAuthorNames(cachedList);
                redisUtil.set(listKey, cachedList, BlogCacheConstants.ARTICLE_LIST_EXPIRE);
            }
            result = PageResult.of(cachedList, total, page, size);
        } else {
            Pageable pageable = PageRequest.of(page, size);
            Page<Article> pageResult = articleRepository.findPublicArticles(
                    ArticleStatus.PUBLISHED,
                    hasCategory ? categoryId : null,
                    hasKeyword ? kw : null,
                    pageable);

            long expire = BlogCacheConstants.ARTICLE_LIST_EXPIRE + ThreadLocalRandom.current().nextInt(120);

            if (pageResult.hasContent()) {
                fillAuthorNames(pageResult.getContent());
                redisUtil.set(listKey, pageResult.getContent(), expire);
                redisUtil.set(totalKey, pageResult.getTotalElements(),
                        BlogCacheConstants.ARTICLE_TOTAL_EXPIRE + ThreadLocalRandom.current().nextInt(120));
            } else {
                redisUtil.set(listKey, Collections.emptyList(), BlogCacheConstants.NULL_CACHE_EXPIRE);
                redisUtil.set(totalKey, 0L, BlogCacheConstants.NULL_CACHE_EXPIRE);
            }

            result = PageResult.of(pageResult);
        }

        return result;
    }

    @Override
    public CursorPageResult<Article> getPublicArticlesByCursor(int limit, String cursor,
                                                               String categoryId, String keyword) {
        int size = limit <= 0 ? CURSOR_DEFAULT_LIMIT : Math.min(limit, CURSOR_MAX_LIMIT);
        boolean hasCategory = categoryId != null && !categoryId.isEmpty();

        String kw = null;
        if (keyword != null && !keyword.trim().isEmpty()) {
            kw = keyword.trim();
            if (kw.length() > CURSOR_MAX_KEYWORD_LENGTH) {
                kw = kw.substring(0, CURSOR_MAX_KEYWORD_LENGTH);
            }
        }

        LocalDateTime cursorTime = CURSOR_TAIL_TIME;
        long cursorId = Long.MAX_VALUE;
        if (cursor != null && !cursor.isBlank()) {
            CursorCodec.Cursor decoded = CursorCodec.decode(cursor);
            cursorTime = decoded.publishTime();
            cursorId = decoded.id();
        }

        // 多取一条用于判断是否还有下一页，避免额外的 count 查询
        List<Article> rows = articleRepository.findPublicArticlesAfterCursor(
                ArticleStatus.PUBLISHED,
                hasCategory ? categoryId : null,
                kw,
                cursorTime,
                cursorId,
                PageRequest.of(0, size + 1));

        if (rows.isEmpty()) {
            return CursorPageResult.empty();
        }

        boolean hasMore = rows.size() > size;
        List<Article> items = hasMore ? new ArrayList<>(rows.subList(0, size)) : rows;
        fillAuthorNames(items);

        // 游标只在确实还有下一页时返回，避免前端多发一次空请求
        String nextCursor = null;
        if (hasMore) {
            Article last = items.get(items.size() - 1);
            nextCursor = CursorCodec.encode(last.getPublishTime(), last.getId());
        }
        return CursorPageResult.of(items, nextCursor, hasMore);
    }

    @Override
    public PageResult<Article> searchArticles(int page, int size, String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return PageResult.empty(Math.max(page, 0), size);
        }

        String kw = keyword.trim();
        if (kw.length() > SEARCH_MAX_KEYWORD_LENGTH) {
            kw = kw.substring(0, SEARCH_MAX_KEYWORD_LENGTH);
        }
        int safePage = Math.max(page, 0);
        int safeSize = size <= 0 ? 10 : Math.min(size, SEARCH_MAX_SIZE);

        String searchKey = BlogCacheConstants.ARTICLE_SEARCH_KEY + safePage + ":size:" + safeSize
                + ":kw:" + kw;
        Object cached = redisUtil.get(searchKey);
        if (cached instanceof PageResult<?>) {
            @SuppressWarnings("unchecked")
            PageResult<Article> hit = (PageResult<Article>) cached;
            return hit;
        }

        // 布尔模式短语检索中 + - * " ( ) ~ < > @ 等是操作符，必须剔除，否则会被当成查询语法
        kw = SEARCH_UNSAFE_CHARS.matcher(kw).replaceAll(" ").trim();

        // 单字关键词命中不了 ngram 分词，直接走 LIKE，避免返回空结果
        if (kw.length() < SEARCH_MIN_FULLTEXT_LENGTH) {
            PageResult<Article> fallback = getAllArticlesPage(safePage, safeSize, null, keyword.trim());
            cacheSearchResult(searchKey, fallback);
            return fallback;
        }

        // 空格分隔的多个词按"全部命中"构造布尔短语，单次输入也保持短语精确匹配
        String expression = Arrays.stream(kw.split("\\s+"))
                .filter(token -> !token.isEmpty())
                .map(token -> "+\"" + token + "\"")
                .collect(Collectors.joining(" "));
        if (expression.isEmpty()) {
            PageResult<Article> fallback = getAllArticlesPage(safePage, safeSize, null, keyword.trim());
            cacheSearchResult(searchKey, fallback);
            return fallback;
        }

        List<Article> items = articleRepository.searchPublicByFulltext(
                ArticleStatus.PUBLISHED.name(),
                "",
                expression,
                safeSize,
                safePage * safeSize);

        // 无命中时不再额外 count，减少一次全表匹配
        long total = items.isEmpty() ? 0L : articleRepository.countPublicByFulltext(
                ArticleStatus.PUBLISHED.name(), "", expression);
        if (!items.isEmpty()) {
            fillAuthorNames(items);
        }
        PageResult<Article> result = PageResult.of(items, total, safePage, safeSize);
        cacheSearchResult(searchKey, result);
        return result;
    }

    /**
     * 搜索结果短缓存：检索词分散、命中率低，只做 60 秒削峰，避免热点词把压力直接打到全文索引。
     * 空结果单独用更短 TTL 缓存，防止用无意义关键词反复穿透到数据库。
     */
    private void cacheSearchResult(String key, PageResult<Article> result) {
        try {
            long expire = result.getTotalElements() == 0
                    ? BlogCacheConstants.ARTICLE_SEARCH_EMPTY_EXPIRE
                    : BlogCacheConstants.ARTICLE_SEARCH_EXPIRE + ThreadLocalRandom.current().nextInt(30);
            redisUtil.set(key, result, expire);
        } catch (Exception e) {
            log.warn("写入搜索缓存失败，忽略", e);
        }
    }

    @Override
    public List<Article> getAllArticles() {
        Object cacheObj = redisUtil.get(BlogCacheConstants.ARTICLE_LIST_KEY);
        if (cacheObj instanceof List) {
            @SuppressWarnings("unchecked")
            List<Article> cached = (List<Article>) cacheObj;
            if (!cached.isEmpty() && cached.get(0).getAuthorName() == null) {
                fillAuthorNames(cached);
            }
            return cached;
        }

        List<Article> articles = articleRepository.findPublicArticles(ArticleStatus.PUBLISHED);

        if (articles.isEmpty()) {
            redisUtil.set(BlogCacheConstants.ARTICLE_LIST_KEY, Collections.emptyList(), BlogCacheConstants.NULL_CACHE_EXPIRE);
        } else {
            fillAuthorNames(articles);
            redisUtil.set(BlogCacheConstants.ARTICLE_LIST_KEY, articles,
                    BlogCacheConstants.ARTICLE_LIST_EXPIRE + ThreadLocalRandom.current().nextInt(120));
        }
        return articles;
    }

    @Override
    public List<Article> getArticlesByUserId(Long userId) {
        List<Article> articles = articleRepository.findPublicArticlesByUserId(userId, ArticleStatus.PUBLISHED);
        fillAuthorNames(articles);
        return articles;
    }

    @Override
    public List<Article> getMyArticles(Long userId, ArticleStatus status) {
        List<Article> articles = status == null
                ? articleRepository.findByUserIdAndDeletedFalseOrderByUpdateTimeDesc(userId)
                : articleRepository.findByUserIdAndDeletedFalseAndStatusOrderByUpdateTimeDesc(userId, status);
        fillAuthorNames(articles);
        return articles;
    }

    @Override
    public List<Article> getRecycleBin(Long userId) {
        List<Article> articles = articleRepository.findByUserIdAndDeletedTrueOrderByDeletedTimeDesc(userId);
        fillAuthorNames(articles);
        return articles;
    }

    // ==================== 编辑 / 状态流转 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Article updateArticle(Long id, String title, String content, String categoryId) {
        Article article = articleRepository.findById(id).orElseThrow(() -> new RuntimeException("文章不存在"));
        if (Boolean.TRUE.equals(article.getDeleted())) {
            throw new RuntimeException("文章已在回收站，请先恢复后再编辑");
        }
        article.setTitle(title == null || title.trim().isEmpty() ? article.getTitle() : title.trim());
        article.setContent(content == null ? article.getContent() : content);
        if (categoryId != null && !categoryId.isBlank()) {
            article.setCategoryId(categoryId);
        }
        article.setUpdateTime(LocalDateTime.now());
        article = articleRepository.save(article);
        ensureAuthorName(article);

        clearPublicCachesAfterCommit(article.getId());
        operationLogService.record(article.getId(), ArticleOperationType.UPDATE,
                article.getStatus(), article.getStatus(), "更新文章内容");
        return article;
    }

    /** 发布前的最低内容校验：标题和正文都不能为空（草稿本身允许不完整） */
    private void ensurePublishable(Article article) {
        if (article.getTitle() == null || article.getTitle().trim().isEmpty()) {
            throw new RuntimeException("标题为空，请补全后再发布");
        }
        if (article.getContent() == null || article.getContent().trim().isEmpty()) {
            throw new RuntimeException("正文为空，请补全后再发布");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Article publishArticle(Long id) {
        Article article = articleRepository.findById(id).orElseThrow(() -> new RuntimeException("文章不存在"));
        if (Boolean.TRUE.equals(article.getDeleted())) {
            throw new RuntimeException("回收站中的文章不能直接发布");
        }
        if (article.getStatus() == ArticleStatus.PUBLISHED) {
            return article;
        }
        ensurePublishable(article);

        ArticleStatus beforeStatus = article.getStatus();
        LocalDateTime now = LocalDateTime.now();
        article.setStatus(ArticleStatus.PUBLISHED);
        article.setPublishTime(now);
        // 发布成功后必须清空定时，避免定时任务重复发布
        article.setScheduledPublishTime(null);
        article.setScheduleRetryCount(0);
        article.setScheduleNextRetryTime(null);
        article.setScheduleLastError(null);
        article.setUpdateTime(now);
        if (article.getSummary() == null || article.getSummary().isBlank()
                || SUMMARY_PLACEHOLDER.equals(article.getSummary())) {
            article.setSummary(SUMMARY_PLACEHOLDER);
        }
        article = articleRepository.save(article);
        ensureAuthorName(article);

        onPublished(article.getId(), article.getContent(),
                article.getViewCount() == null ? 0 : article.getViewCount());
        operationLogService.record(article.getId(), ArticleOperationType.PUBLISH, beforeStatus,
                ArticleStatus.PUBLISHED, "手动发布");
        return article;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Article offlineArticle(Long id) {
        Article article = articleRepository.findById(id).orElseThrow(() -> new RuntimeException("文章不存在"));
        if (Boolean.TRUE.equals(article.getDeleted())) {
            throw new RuntimeException("文章不存在");
        }
        if (article.getStatus() != ArticleStatus.PUBLISHED) {
            throw new RuntimeException("只有已发布文章可以下架");
        }
        article.setStatus(ArticleStatus.OFFLINE);
        article.setScheduledPublishTime(null);
        article.setScheduleRetryCount(0);
        article.setScheduleNextRetryTime(null);
        article.setScheduleLastError(null);
        article.setUpdateTime(LocalDateTime.now());
        article = articleRepository.save(article);
        ensureAuthorName(article);

        onUnpublished(article.getId());
        operationLogService.record(article.getId(), ArticleOperationType.OFFLINE,
                ArticleStatus.PUBLISHED, ArticleStatus.OFFLINE, "手动下架");
        return article;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Article scheduleArticle(Long id, LocalDateTime publishTime) {
        if (publishTime == null) {
            throw new RuntimeException("请选择定时发布时间");
        }
        if (!publishTime.isAfter(LocalDateTime.now())) {
            throw new RuntimeException("定时发布时间必须晚于当前时间");
        }
        Article article = articleRepository.findById(id).orElseThrow(() -> new RuntimeException("文章不存在"));
        if (Boolean.TRUE.equals(article.getDeleted())) {
            throw new RuntimeException("回收站中的文章不能设置定时发布");
        }
        if (article.getStatus() != ArticleStatus.DRAFT) {
            throw new RuntimeException("只有草稿可以设置定时发布");
        }
        // 避免空正文草稿进入预约流程
        ensurePublishable(article);
        article.setScheduledPublishTime(publishTime);
        // 新设置的预约重新开始计数
        article.setScheduleRetryCount(0);
        article.setScheduleNextRetryTime(null);
        article.setScheduleLastError(null);
        article.setUpdateTime(LocalDateTime.now());
        article = articleRepository.save(article);
        ensureAuthorName(article);

        clearPublicCachesAfterCommit(article.getId());
        operationLogService.record(article.getId(), ArticleOperationType.SCHEDULE,
                ArticleStatus.DRAFT, ArticleStatus.DRAFT, "设置定时发布：" + publishTime);
        return article;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Article cancelSchedule(Long id) {
        Article article = articleRepository.findById(id).orElseThrow(() -> new RuntimeException("文章不存在"));
        if (Boolean.TRUE.equals(article.getDeleted())) {
            throw new RuntimeException("文章不存在");
        }
        if (article.getStatus() != ArticleStatus.DRAFT) {
            throw new RuntimeException("只有草稿可以取消定时发布");
        }
        article.setScheduledPublishTime(null);
        article.setScheduleRetryCount(0);
        article.setScheduleNextRetryTime(null);
        article.setScheduleLastError(null);
        article.setUpdateTime(LocalDateTime.now());
        article = articleRepository.save(article);
        ensureAuthorName(article);

        clearPublicCachesAfterCommit(article.getId());
        operationLogService.record(article.getId(), ArticleOperationType.CANCEL_SCHEDULE,
                ArticleStatus.DRAFT, ArticleStatus.DRAFT, "取消定时发布");
        return article;
    }

    // ==================== 软删除 / 回收站 ====================
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteArticle(Long id) {
        Article article = articleRepository.findById(id).orElseThrow(() -> new RuntimeException("文章不存在"));
        if (Boolean.TRUE.equals(article.getDeleted())) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        ArticleStatus beforeStatus = article.getStatus();
        article.setDeleted(true);
        article.setDeletedTime(now);
        // 软删除必须清空定时：回收站里的文章绝不能被定时任务自动发布
        article.setScheduledPublishTime(null);
        article.setScheduleRetryCount(0);
        article.setScheduleNextRetryTime(null);
        article.setScheduleLastError(null);
        article.setUpdateTime(now);
        articleRepository.save(article);

        onUnpublished(id);
        operationLogService.record(id, ArticleOperationType.DELETE, beforeStatus, beforeStatus,
                "移入回收站");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Article restoreArticle(Long id) {
        Article article = articleRepository.findById(id).orElseThrow(() -> new RuntimeException("文章不存在"));
        if (!Boolean.TRUE.equals(article.getDeleted())) {
            throw new RuntimeException("文章不在回收站中");
        }
        // 恢复语义：恢复为草稿，不直接公开
        ArticleStatus beforeStatus = article.getStatus();
        article.setDeleted(false);
        article.setDeletedTime(null);
        article.setStatus(ArticleStatus.DRAFT);
        // 必须清空定时，否则已过期的定时时间会让轮询任务立刻把它发布出去
        article.setScheduledPublishTime(null);
        article.setScheduleRetryCount(0);
        article.setScheduleNextRetryTime(null);
        article.setScheduleLastError(null);
        article.setUpdateTime(LocalDateTime.now());
        article = articleRepository.save(article);
        ensureAuthorName(article);

        clearPublicCachesAfterCommit(article.getId());
        operationLogService.record(article.getId(), ArticleOperationType.RESTORE, beforeStatus,
                ArticleStatus.DRAFT, "从回收站恢复为草稿");
        return article;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void permanentDeleteArticle(Long id) {
        Article article = articleRepository.findById(id).orElseThrow(() -> new RuntimeException("文章不存在"));
        if (!Boolean.TRUE.equals(article.getDeleted())) {
            throw new RuntimeException("只能彻底删除回收站中的文章");
        }
        commentRepository.deleteByArticleId(id);
        operationLogService.record(id, ArticleOperationType.PERMANENT_DELETE, article.getStatus(),
                null, "彻底删除文章（标题：" + article.getTitle() + "）");
        articleRepository.delete(article);

        onUnpublished(id);
    }

    // ==================== 定时发布（以数据库轮询为准） ====================

    /** 自动重试上限：超过后停止自动重试，转为人工补偿 */
    private static final int MAX_SCHEDULE_RETRY = 5;
    /** 退避起始间隔（秒），按 2 的幂递增，最长 30 分钟 */
    private static final long RETRY_BACKOFF_BASE_SECONDS = 60;
    private static final long RETRY_BACKOFF_MAX_SECONDS = 1800;

    @Override
    @Scheduled(initialDelay = 30_000, fixedDelay = 30_000)
    public void publishDueArticles() {
        RLock lock = redisUtil.getLock(BlogCacheConstants.SCHEDULE_PUBLISH_LOCK);
        boolean locked = false;
        try {
            locked = lock.tryLock(3, -1, TimeUnit.SECONDS);
            if (!locked) {
                log.info("定时发布任务正在其他实例执行，跳过本次");
                return;
            }

            LocalDateTime now = LocalDateTime.now();
            List<Article> dueList = articleRepository.findDueScheduled(ArticleStatus.DRAFT, now, MAX_SCHEDULE_RETRY);
            if (dueList.isEmpty()) return;

            log.info("检测到 {} 篇到期定时文章", dueList.size());
            for (Article due : dueList) {
                try {
                    // 预约后仍允许自动保存，正文被清空时保持草稿，计入失败并进入退避重试
                    if (due.getTitle() == null || due.getTitle().isBlank()
                            || due.getContent() == null || due.getContent().isBlank()) {
                        markScheduleFailure(due, "定时发布失败：标题或正文为空");
                        continue;
                    }
                    // 每篇独立事务：条件更新同时校验版本/状态/删除标记/定时时间
                    Boolean updated = transactionTemplate.execute(status ->
                            articleRepository.publishScheduled(
                                    due.getId(),
                                    due.getVersion() == null ? 0 : due.getVersion(),
                                    ArticleStatus.DRAFT,
                                    ArticleStatus.PUBLISHED,
                                    now) > 0);

                    if (!Boolean.TRUE.equals(updated)) {
                        handleConditionMiss(due, now);
                        continue;
                    }

                    onSchedulePublished(due.getId(), ArticleOperationType.AUTO_PUBLISH);
                } catch (Exception e) {
                    log.error("定时发布失败, articleId={}", due.getId(), e);
                    markScheduleFailure(due, "定时发布异常：" + e.getMessage());
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            if (locked && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /**
     * 条件更新命中 0 行时区分原因：
     * 已取消预约/已改为非草稿/已删除 → 属于用户意图，不重试；
     * 仍是待发布草稿（如被并发修改导致版本冲突）→ 计入重试。
     */
    private void handleConditionMiss(Article due, LocalDateTime now) {
        Article latest = articleRepository.findById(due.getId()).orElse(null);
        boolean stillCandidate = latest != null
                && !Boolean.TRUE.equals(latest.getDeleted())
                && latest.getStatus() == ArticleStatus.DRAFT
                && latest.getScheduledPublishTime() != null;
        if (!stillCandidate) {
            log.info("定时发布条件不满足（已取消预约或状态已变化），跳过 articleId={}", due.getId());
            return;
        }
        markScheduleFailure(latest, "定时发布失败：文章在发布前被修改或版本冲突");
    }

    /** 记录一次失败：累加次数、按指数退避设置下次重试时间、保存失败原因 */
    private void markScheduleFailure(Article article, String error) {
        int current = article.getScheduleRetryCount() == null ? 0 : article.getScheduleRetryCount();
        int next = current + 1;
        boolean giveUp = next >= MAX_SCHEDULE_RETRY;
        LocalDateTime nextRetryTime = giveUp ? null : LocalDateTime.now().plusSeconds(backoffSeconds(next));
        try {
            transactionTemplate.executeWithoutResult(status ->
                    articleRepository.markScheduleRetry(article.getId(), next, nextRetryTime,
                            truncate(error, 500), ArticleStatus.DRAFT));
            article.setScheduleRetryCount(next);
            article.setScheduleNextRetryTime(nextRetryTime);
            article.setScheduleLastError(truncate(error, 500));
            if (giveUp) {
                log.error("定时发布已重试 {} 次仍失败，转为人工补偿, articleId={}, reason={}",
                        next, article.getId(), error);
            } else {
                log.warn("定时发布失败，第 {} 次重试将在 {} 之后, articleId={}, reason={}",
                        next, nextRetryTime, article.getId(), error);
            }
        } catch (Exception e) {
            log.error("记录定时发布失败状态出错, articleId={}", article.getId(), e);
        }
    }

    private long backoffSeconds(int retryCount) {
        long seconds = RETRY_BACKOFF_BASE_SECONDS * (1L << Math.min(retryCount - 1, 10));
        return Math.min(seconds, RETRY_BACKOFF_MAX_SECONDS);
    }

    /** 定时/人工重试发布成功后的副作用：布隆、排行、摘要、缓存、审计 */
    private void onSchedulePublished(Long articleId, ArticleOperationType action) {
        Article fresh = articleRepository.findById(articleId).orElse(null);
        int viewCount = fresh != null && fresh.getViewCount() != null ? fresh.getViewCount() : 0;
        String content = fresh != null ? fresh.getContent() : null;

        bloomFilterUtil.add(articleId);
        redisUtil.zAdd(BlogCacheConstants.ARTICLE_RANKING_ZSET_VIEWS, articleId, viewCount);
        triggerSummaryGeneration(articleId, content);
        cacheCleaner.clearArticleRelatedCaches(articleId);

        operationLogService.record(articleId, action, ArticleStatus.DRAFT, ArticleStatus.PUBLISHED,
                action == ArticleOperationType.AUTO_PUBLISH ? "定时任务自动发布" : "人工重试发布");
        log.info("定时发布成功, articleId={}, action={}", articleId, action);
    }

    @Override
    public List<Article> getFailedScheduledArticles() {
        List<Article> articles = articleRepository.findFailedScheduled(ArticleStatus.DRAFT);
        fillAuthorNames(articles);
        return articles;
    }

    @Override
    public PageResult<Article> getAdminArticlesPage(int page, int size, ArticleStatus status,
                                                    Boolean deleted, String keyword) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), size <= 0 || size > 100 ? 20 : size);
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        Page<Article> result = articleRepository.findForAdmin(status, deleted, kw, pageable);
        fillAuthorNames(result.getContent());
        return PageResult.of(result);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Article retryScheduledPublish(Long id) {
        Article article = articleRepository.findById(id).orElseThrow(() -> new RuntimeException("文章不存在"));
        if (Boolean.TRUE.equals(article.getDeleted())) {
            throw new RuntimeException("回收站中的文章不能发布");
        }
        if (article.getStatus() != ArticleStatus.DRAFT) {
            throw new RuntimeException("只有草稿可以重试定时发布");
        }
        if (article.getScheduledPublishTime() == null) {
            throw new RuntimeException("该文章未设置定时发布");
        }
        if (article.getScheduledPublishTime().isAfter(LocalDateTime.now())) {
            throw new RuntimeException("定时发布时间还未到");
        }
        ensurePublishable(article);

        // 重置重试计数与退避，允许立即再次尝试
        articleRepository.resetScheduleRetry(id, ArticleStatus.DRAFT);
        int rows = articleRepository.publishScheduled(id,
                article.getVersion() == null ? 0 : article.getVersion(),
                ArticleStatus.DRAFT, ArticleStatus.PUBLISHED, LocalDateTime.now());
        if (rows == 0) {
            throw new RuntimeException("重试发布失败，文章状态可能已变化，请刷新后重试");
        }
        onSchedulePublished(id, ArticleOperationType.RETRY_PUBLISH);
        return articleRepository.findById(id).orElse(article);
    }

    @Override
    public int retryAllFailedScheduled() {
        List<Article> failed = articleRepository.findFailedScheduled(ArticleStatus.DRAFT);
        if (failed.isEmpty()) return 0;
        int success = 0;
        for (Article item : failed) {
            try {
                retryScheduledPublish(item.getId());
                success++;
            } catch (Exception e) {
                log.warn("批量补偿重试失败, articleId={}, reason={}", item.getId(), e.getMessage());
            }
        }
        log.info("批量补偿完成：待处理 {} 篇，成功 {} 篇", failed.size(), success);
        return success;
    }

    private static String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }

    // ==================== AI 摘要 ====================

    private void triggerSummaryGeneration(Long articleId, String content) {
        try {
            SummaryGenerateMessage msg = new SummaryGenerateMessage();
            msg.setArticleId(articleId);
            msg.setTimestamp(System.currentTimeMillis());
            rabbitTemplate.convertAndSend(
                    RabbitMQConfig.SUMMARY_EXCHANGE,
                    RabbitMQConfig.SUMMARY_ROUTING_KEY,
                    msg
            );
        } catch (Exception e) {
            log.warn("发送摘要生成消息失败,articleId={},降级为同步生成", articleId, e);
            if (content == null || content.isBlank()) return;
            try {
                String summary = deepSeekService.generateSummary(content);
                transactionTemplate.executeWithoutResult(status ->
                        articleRepository.findById(articleId).ifPresent(a -> {
                            a.setSummary(summary);
                            articleRepository.save(a);
                        }));
                cacheCleaner.clearArticleRelatedCaches(articleId);
            } catch (Exception ex) {
                log.error("同步摘要生成也失败,articleId={}", articleId, ex);
            }
        }
    }

    // ==================== 排行榜 ====================

    @Override
    public List<Article> getArticleRankingByViews() {
        Set<ZSetOperations.TypedTuple<Object>> topSet =
                redisUtil.zReverseRangeWithScores(BlogCacheConstants.ARTICLE_RANKING_ZSET_VIEWS, 0, 9);

        if (topSet != null && !topSet.isEmpty()) {
            List<Long> articleIds = topSet.stream()
                    .map(t -> {
                        Object val = t.getValue();
                        if (val instanceof Number) {
                            return ((Number) val).longValue();
                        } else if (val != null) {
                            try { return Long.parseLong(val.toString()); } catch (Exception ignored) {}
                        }
                        return null;
                    })
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());

            List<Long> missIds = new ArrayList<>();
            Map<Long, Article> cacheMap = new HashMap<>();
            for (Long aid : articleIds) {
                Object cacheObj = redisUtil.getWithLogicalExpire(BlogCacheConstants.ARTICLE_DETAIL_KEY + aid);

                if (cacheObj == null || "NULL".equals(cacheObj)) {
                    missIds.add(aid);
                    continue;
                }
                if ("LOGICAL_EXPIRED".equals(cacheObj)) {
                    Article a = extractArticleFromLogicalCache(aid);
                    if (a != null) {
                        cacheMap.put(aid, a);
                    } else {
                        missIds.add(aid);
                    }
                    continue;
                }
                if (cacheObj instanceof Article) {
                    cacheMap.put(aid, (Article) cacheObj);
                } else {
                    missIds.add(aid);
                }
            }

            if (!missIds.isEmpty()) {
                List<Article> dbList = articleRepository.findPublicByIds(missIds, ArticleStatus.PUBLISHED);
                for (Article a : dbList) {
                    ensureAuthorName(a);
                    long expire = BlogCacheConstants.ARTICLE_DETAIL_EXPIRE + ThreadLocalRandom.current().nextInt(300);
                    redisUtil.setWithLogicalExpire(BlogCacheConstants.ARTICLE_DETAIL_KEY + a.getId(), a, expire);
                    cacheMap.put(a.getId(), a);
                }
            }

            List<Article> ranked = articleIds.stream()
                    .map(cacheMap::get)
                    .filter(Objects::nonNull)
                    // 缓存里可能残留已下架/已删除文章，排行只展示公开可见文章
                    .filter(this::isPubliclyVisible)
                    .collect(Collectors.toList());
            fillAuthorNames(ranked);
            return ranked;
        }

        List<Article> articles = articleRepository.findTopPublicByViews(
                ArticleStatus.PUBLISHED, PageRequest.of(0, RANKING_SIZE));
        if (!articles.isEmpty()) {
            fillAuthorNames(articles);
            for (Article a : articles) {
                Object incObj = redisUtil.get(BlogCacheConstants.ARTICLE_VIEW_KEY + a.getId());
                long inc = 0L;
                if (incObj instanceof Number) {
                    inc = ((Number) incObj).longValue();
                } else if (incObj != null) {
                    try { inc = Long.parseLong(incObj.toString()); } catch (Exception ignored) {}
                }
                double score = a.getViewCount() + inc;
                redisUtil.zAdd(BlogCacheConstants.ARTICLE_RANKING_ZSET_VIEWS, a.getId(), score);
            }
            for (Article a : articles) {
                long expire = BlogCacheConstants.ARTICLE_DETAIL_EXPIRE + ThreadLocalRandom.current().nextInt(300);
                redisUtil.setWithLogicalExpire(BlogCacheConstants.ARTICLE_DETAIL_KEY + a.getId(), a, expire);
            }
        }
        return articles;
    }

    @Override
    public List<Article> getArticleRankingByLatest() {
        Object cacheObj = redisUtil.get(BlogCacheConstants.ARTICLE_RANKING_LATEST_KEY);
        if (cacheObj instanceof List) {
            @SuppressWarnings("unchecked")
            List<Article> cached = (List<Article>) cacheObj;
            if (!cached.isEmpty() && cached.get(0).getAuthorName() == null) {
                fillAuthorNames(cached);
            }
            return cached;
        }

        List<Article> articles = articleRepository.findTopPublicByLatest(
                ArticleStatus.PUBLISHED, PageRequest.of(0, RANKING_SIZE));

        if (articles.isEmpty()) {
            redisUtil.set(BlogCacheConstants.ARTICLE_RANKING_LATEST_KEY, Collections.emptyList(), BlogCacheConstants.NULL_CACHE_EXPIRE);
        } else {
            fillAuthorNames(articles);
            redisUtil.set(BlogCacheConstants.ARTICLE_RANKING_LATEST_KEY, articles,
                    BlogCacheConstants.ARTICLE_RANKING_EXPIRE + ThreadLocalRandom.current().nextInt(60));
        }
        return articles;
    }

    private Article extractArticleFromLogicalCache(Long articleId) {
        Object rawCache = redisUtil.get(BlogCacheConstants.ARTICLE_DETAIL_KEY + articleId);
        if (rawCache instanceof Map) {
            Map<?, ?> wrapper = (Map<?, ?>) rawCache;
            Object data = wrapper.get("data");
            if (data instanceof Article) {
                return (Article) data;
            }
        }
        return null;
    }

    // ==================== 阅读量 / 点赞同步 ====================

    @Override
    public void incrementViewCount(Long articleId) {
        redisUtil.increment(BlogCacheConstants.ARTICLE_VIEW_KEY + articleId);
        redisUtil.sadd(BlogCacheConstants.ARTICLE_VIEW_DIRTY_KEY, articleId);
        redisUtil.zIncrBy(BlogCacheConstants.ARTICLE_RANKING_ZSET_VIEWS, articleId, 1);
    }

    @Override
    @Scheduled(initialDelay = 60_000, fixedRate = 600_000)
    public void syncViewCountToDB() {
        String lockKey = BlogCacheConstants.VIEW_SYNC_LOCK;
        RLock lock = redisUtil.getLock(lockKey);
        boolean locked = false;
        try {
            locked = lock.tryLock(5, -1, TimeUnit.SECONDS);
            if (!locked) {
                log.info("上次阅读量同步尚未完成，跳过本次");
                return;
            }
            claimDirtyViews();
            flushViewBatches();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            if (locked && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /**
     * 原子领取脏文章的待落库增量
     * 计数归零与批次登记在同一个 Lua 脚本内完成，避免“读出归零后进程崩溃”丢失增量；
     * 领取成功后从脏集合移除，期间新产生的浏览会重新标记，留到下一轮处理。
     */
    private void claimDirtyViews() {
        Set<Object> dirtyIds = redisUtil.smembers(BlogCacheConstants.ARTICLE_VIEW_DIRTY_KEY);
        if (dirtyIds == null || dirtyIds.isEmpty()) return;

        int claimed = 0;
        for (Object idObj : dirtyIds) {
            try {
                String articleId = idObj.toString();
                Long delta = redisUtil.executeLua(VIEW_CLAIM_SCRIPT,
                        List.of(BlogCacheConstants.ARTICLE_VIEW_KEY + articleId,
                                BlogCacheConstants.ARTICLE_VIEW_PENDING_KEY,
                                BlogCacheConstants.ARTICLE_VIEW_DIRTY_KEY),
                        UUID.randomUUID().toString(), articleId);
                if (delta != null && delta > 0) claimed++;
            } catch (Exception e) {
                log.error("领取阅读量批次失败，文章ID：{}", idObj, e);
            }
        }
        if (claimed > 0) {
            log.info("领取阅读量批次完成，批次数：{}", claimed);
        }
    }

    /**
     * 将待确认批次写入数据库
     * batchId 作为主键登记，重复重试时不会重复累加；只有落库成功才删除 Redis 中的批次。
     */
    private void flushViewBatches() {
        String pendingKey = BlogCacheConstants.ARTICLE_VIEW_PENDING_KEY;
        Map<Object, Object> pending = redisUtil.hGetAll(pendingKey);
        if (pending == null || pending.isEmpty()) return;

        long start = System.currentTimeMillis();
        int success = 0;
        int fail = 0;

        for (Map.Entry<Object, Object> entry : pending.entrySet()) {
            String batchId = entry.getKey().toString();
            String value = entry.getValue() == null ? "" : entry.getValue().toString();
            int split = value.indexOf(':');
            if (split <= 0) {
                // 格式非法无法解析，清理后记录错误，避免阻塞后续批次
                redisUtil.hDel(pendingKey, batchId);
                fail++;
                log.error("阅读量批次格式非法，已丢弃，batchId={}, value={}", batchId, value);
                continue;
            }

            try {
                Long articleId = Long.valueOf(value.substring(0, split));
                long delta = Long.parseLong(value.substring(split + 1));

                Boolean applied = transactionTemplate.execute(status -> {
                    int inserted = articleViewBatchRepository.insertIgnore(
                            batchId, articleId, delta, LocalDateTime.now());
                    log.info("阅读量批次落库，batchId={}, articleId={}, delta={}, inserted={}",
                            batchId, articleId, delta, inserted);
                    if (inserted == 0) {
                        // 该批次此前已成功提交，只需清理 Redis 残留
                        return false;
                    }
                    articleRepository.incrementViewCount(articleId, (int) delta);
                    return true;
                });

                if (Boolean.TRUE.equals(applied)) {
                    Article updated = articleRepository.findById(articleId).orElse(null);
                    if (isPubliclyVisible(updated)) {
                        redisUtil.zAdd(BlogCacheConstants.ARTICLE_RANKING_ZSET_VIEWS,
                                articleId, updated.getViewCount());
                    } else {
                        // 非公开文章（草稿/下架/已删除）不允许因阅读量同步而重新进入排行榜
                        redisUtil.zRem(BlogCacheConstants.ARTICLE_RANKING_ZSET_VIEWS, articleId);
                    }
                    success++;
                }
                redisUtil.hDel(pendingKey, batchId);
            } catch (Exception e) {
                // 保留批次等待下一轮重试，避免增量丢失
                fail++;
                log.error("阅读量批次落库失败，保留待重试，batchId={}", batchId, e);
            }
        }

        log.info("阅读量批次落库完成，成功：{}，失败：{}，耗时：{}ms",
                success, fail, System.currentTimeMillis() - start);

        // 清理 7 天前的批次账本，控制表体积；任务失败只记录不影响主流程
        try {
            transactionTemplate.execute(status ->
                    articleViewBatchRepository.deleteExpired(LocalDateTime.now().minusDays(7)));
        } catch (Exception e) {
            log.warn("清理过期阅读量批次失败", e);
        }
    }

    // ==================== 辅助方法 ====================

    private void fillAuthorNames(List<Article> articles) {
        if (articles == null || articles.isEmpty()) return;
        Set<Long> userIds = articles.stream()
                .map(Article::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (userIds.isEmpty()) return;
        Map<Long, String> nicknameMap = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getNickname, (a, b) -> a));
        articles.forEach(a -> a.setAuthorName(nicknameMap.getOrDefault(a.getUserId(), "用户")));
    }

    private void ensureAuthorName(Article article) {
        if (article == null || article.getAuthorName() != null) return;
        fillAuthorNames(Collections.singletonList(article));
    }
}
