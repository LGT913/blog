package com.blog.blog.repository;

import com.blog.blog.entity.Article;
import com.blog.blog.entity.ArticleStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ArticleRepository extends JpaRepository<Article, Long> {

    // ==================== 公共访问：只返回已发布且未删除的文章 ====================

    Optional<Article> findByIdAndDeletedFalseAndStatus(Long id, ArticleStatus status);

    Optional<Article> findByIdAndDeletedFalse(Long id);

    @Query("SELECT a FROM Article a WHERE a.deleted = false AND a.status = :status " +
           "ORDER BY a.publishTime DESC, a.id DESC")
    List<Article> findPublicArticles(@Param("status") ArticleStatus status);

    @Query("SELECT a FROM Article a WHERE a.deleted = false AND a.status = :status AND a.id IN :ids")
    List<Article> findPublicByIds(@Param("ids") Collection<Long> ids, @Param("status") ArticleStatus status);

    @Query(value = "SELECT a FROM Article a WHERE a.deleted = false AND a.status = :status " +
                   "ORDER BY a.publishTime DESC, a.id DESC",
           countQuery = "SELECT COUNT(a) FROM Article a WHERE a.deleted = false AND a.status = :status")
    Page<Article> findPublicArticles(@Param("status") ArticleStatus status, Pageable pageable);

    @Query(value = "SELECT a FROM Article a WHERE a.deleted = false AND a.status = :status " +
                   "AND (:cid IS NULL OR a.categoryId = :cid) " +
                   "AND (:kw IS NULL OR a.title LIKE CONCAT('%', :kw, '%') OR a.content LIKE CONCAT('%', :kw, '%')) " +
                   "ORDER BY a.publishTime DESC, a.id DESC",
           countQuery = "SELECT COUNT(a) FROM Article a WHERE a.deleted = false AND a.status = :status " +
                        "AND (:cid IS NULL OR a.categoryId = :cid) " +
                        "AND (:kw IS NULL OR a.title LIKE CONCAT('%', :kw, '%') OR a.content LIKE CONCAT('%', :kw, '%'))")
    Page<Article> findPublicArticles(@Param("status") ArticleStatus status,
                                     @Param("cid") String categoryId,
                                     @Param("kw") String keyword,
                                     Pageable pageable);

    /**
     * 全文检索（MySQL FULLTEXT + ngram）：只返回已发布且未删除的文章。
     * expr 为已清洗并拼接好的布尔表达式（如 +"博客" +"演示"），由服务层按空格拆分构造，
     * 避免自然语言模式按单个 ngram 词元"任一命中"造成大量误召回；
     * categoryId 传空串表示不按分类过滤，避免原生 SQL 中 NULL 参数的类型推断问题；
     * MATCH 列必须与 V2__article_fulltext_search.sql 中的索引列一致。
     */
    @Query(value = "SELECT * FROM article WHERE deleted = 0 AND status = :status " +
                   "AND (:cid = '' OR category_id = :cid) " +
                   "AND MATCH(title, content) AGAINST (:expr IN BOOLEAN MODE) " +
                   "ORDER BY MATCH(title, content) AGAINST (:expr IN BOOLEAN MODE) DESC, " +
                   "publish_time DESC, id DESC " +
                   "LIMIT :limit OFFSET :offset",
           nativeQuery = true)
    List<Article> searchPublicByFulltext(@Param("status") String status,
                                         @Param("cid") String categoryId,
                                         @Param("expr") String expression,
                                         @Param("limit") int limit,
                                         @Param("offset") int offset);

    /** 全文检索命中总数，条件必须与 searchPublicByFulltext 保持一致 */
    @Query(value = "SELECT COUNT(*) FROM article WHERE deleted = 0 AND status = :status " +
                   "AND (:cid = '' OR category_id = :cid) " +
                   "AND MATCH(title, content) AGAINST (:expr IN BOOLEAN MODE)",
           nativeQuery = true)
    long countPublicByFulltext(@Param("status") String status,
                               @Param("cid") String categoryId,
                               @Param("expr") String expression);

    @Query("SELECT a FROM Article a WHERE a.deleted = false AND a.status = :status " +
           "AND a.userId = :userId ORDER BY a.publishTime DESC, a.id DESC")
    List<Article> findPublicArticlesByUserId(@Param("userId") Long userId,
                                             @Param("status") ArticleStatus status);

    /**
     * 游标分页（keyset）：按 (publishTime, id) 严格小于游标取下一页，避免深分页 offset 扫描。
     * 首屏可用哨兵游标（时间取最大值、ID 取 Long.MAX_VALUE）复用同一条语句，保证边界行为一致；
     * publishTime 为空的历史/异常数据不参与游标分页（公开文章发布链路必定写入 publishTime）。
     */
    @Query("SELECT a FROM Article a WHERE a.deleted = false AND a.status = :status " +
           "AND (:cid IS NULL OR a.categoryId = :cid) " +
           "AND (:kw IS NULL OR a.title LIKE CONCAT('%', :kw, '%')) " +
           "AND a.publishTime IS NOT NULL " +
           "AND (a.publishTime < :cursorTime OR (a.publishTime = :cursorTime AND a.id < :cursorId)) " +
           "ORDER BY a.publishTime DESC, a.id DESC")
    List<Article> findPublicArticlesAfterCursor(@Param("status") ArticleStatus status,
                                                @Param("cid") String categoryId,
                                                @Param("kw") String keyword,
                                                @Param("cursorTime") LocalDateTime cursorTime,
                                                @Param("cursorId") Long cursorId,
                                                Pageable pageable);

    @Query("SELECT a FROM Article a WHERE a.deleted = false AND a.status = :status " +
           "ORDER BY a.viewCount DESC")
    List<Article> findTopPublicByViews(@Param("status") ArticleStatus status, Pageable pageable);

    @Query("SELECT a FROM Article a WHERE a.deleted = false AND a.status = :status " +
           "ORDER BY a.publishTime DESC, a.id DESC")
    List<Article> findTopPublicByLatest(@Param("status") ArticleStatus status, Pageable pageable);

    // 查询所有公开文章 ID（给布隆过滤器初始化用）
    @Query("SELECT a.id FROM Article a WHERE a.deleted = false AND a.status = :status")
    List<Long> findAllPublicIds(@Param("status") ArticleStatus status);

    // ==================== 作者管理（本人视角，含草稿/下架） ====================

    List<Article> findByUserIdAndDeletedFalseOrderByUpdateTimeDesc(Long userId);

    List<Article> findByUserIdAndDeletedFalseAndStatusOrderByUpdateTimeDesc(Long userId, ArticleStatus status);

    // ==================== 回收站 ====================

    List<Article> findByUserIdAndDeletedTrueOrderByDeletedTimeDesc(Long userId);

    // ==================== 定时发布 ====================

    /**
     * 查询到期待发布的草稿。
     * 显式限定 scheduledPublishTime IS NOT NULL，不依赖 SQL 三值逻辑；
     * 同时排除已超过重试上限、以及仍在退避等待期的文章。
     */
    @Query("SELECT a FROM Article a WHERE a.status = :status AND a.deleted = false " +
           "AND a.scheduledPublishTime IS NOT NULL AND a.scheduledPublishTime <= :time " +
           "AND (a.scheduleRetryCount IS NULL OR a.scheduleRetryCount < :maxRetry) " +
           "AND (a.scheduleNextRetryTime IS NULL OR a.scheduleNextRetryTime <= :time)")
    List<Article> findDueScheduled(@Param("status") ArticleStatus status,
                                   @Param("time") LocalDateTime time,
                                   @Param("maxRetry") int maxRetry);

    /** 已进入失败状态（超过重试上限或有失败原因）的定时文章，供人工补偿 */
    @Query("SELECT a FROM Article a WHERE a.deleted = false AND a.status = :status " +
           "AND a.scheduledPublishTime IS NOT NULL AND a.scheduleLastError IS NOT NULL " +
           "ORDER BY a.scheduledPublishTime ASC")
    List<Article> findFailedScheduled(@Param("status") ArticleStatus status);

    /**
     * 记录一次定时发布失败：累加重试次数、设置下次可重试时间与失败原因。
     */
    @Modifying
    @Transactional
    @Query("UPDATE Article a SET a.scheduleRetryCount = :count, a.scheduleNextRetryTime = :nextTime, " +
           "a.scheduleLastError = :error " +
           "WHERE a.id = :id AND a.deleted = false AND a.status = :draft " +
           "AND a.scheduledPublishTime IS NOT NULL")
    int markScheduleRetry(@Param("id") Long id,
                          @Param("count") int count,
                          @Param("nextTime") LocalDateTime nextTime,
                          @Param("error") String error,
                          @Param("draft") ArticleStatus draft);

    /** 人工补偿前重置重试计数与退避时间 */
    @Modifying
    @Transactional
    @Query("UPDATE Article a SET a.scheduleRetryCount = 0, a.scheduleNextRetryTime = null " +
           "WHERE a.id = :id AND a.deleted = false AND a.status = :draft " +
           "AND a.scheduledPublishTime IS NOT NULL")
    int resetScheduleRetry(@Param("id") Long id, @Param("draft") ArticleStatus draft);

    /**
     * 定时发布的条件更新：同时校验 id、版本号、状态、软删除、定时时间。
     * 若期间用户取消了预约（scheduledPublishTime 被置空）或改动了文章（version 变化），
     * 这里更新 0 行，从而避免“取消预约后仍被发布”。
     * 注意：正文为 CLOB，不能用 TRIM/LENGTH 做 SQL 层空值判断（Hibernate 7 会拒绝 CLOB 参数），
     * 内容完整性由发布前的内容校验 + 这里的 version 校验共同保证（任何内容变更都会递增 version）。
     * 注意：JPQL 批量更新不会触发 @Version 自动递增，需手动 version = version + 1。
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query("UPDATE Article a SET a.status = :published, a.publishTime = :now, a.scheduledPublishTime = null, " +
           "a.scheduleRetryCount = 0, a.scheduleNextRetryTime = null, a.scheduleLastError = null, " +
           "a.updateTime = :now, a.version = a.version + 1 " +
           "WHERE a.id = :id AND a.version = :version AND a.status = :draft AND a.deleted = false " +
           "AND a.scheduledPublishTime IS NOT NULL AND a.scheduledPublishTime <= :now")
    int publishScheduled(@Param("id") Long id,
                         @Param("version") Integer version,
                         @Param("draft") ArticleStatus draft,
                         @Param("published") ArticleStatus published,
                         @Param("now") LocalDateTime now);

    // ==================== 管理员视角 ====================

    /** 管理员文章列表：状态、是否在回收站、标题关键词均可选 */
    @Query(value = "SELECT a FROM Article a WHERE (:status IS NULL OR a.status = :status) " +
                   "AND (:deleted IS NULL OR a.deleted = :deleted) " +
                   "AND (:kw IS NULL OR a.title LIKE CONCAT('%', :kw, '%')) " +
                   "ORDER BY a.updateTime DESC",
           countQuery = "SELECT COUNT(a) FROM Article a WHERE (:status IS NULL OR a.status = :status) " +
                        "AND (:deleted IS NULL OR a.deleted = :deleted) " +
                        "AND (:kw IS NULL OR a.title LIKE CONCAT('%', :kw, '%'))")
    Page<Article> findForAdmin(@Param("status") ArticleStatus status,
                               @Param("deleted") Boolean deleted,
                               @Param("kw") String keyword,
                               Pageable pageable);

    // ==================== 统计与同步 ====================

    // 阅读量同步：按增量更新（而非覆盖），原子操作
    @Modifying
    @Transactional
    @Query("UPDATE Article a SET a.viewCount = a.viewCount + :delta WHERE a.id = :id")
    int incrementViewCount(@Param("id") Long id, @Param("delta") int delta);

    // 点赞数增减：取消点赞时用 GREATEST 兜底，避免出现负数
    @Modifying
    @Transactional
    @Query("UPDATE Article a SET a.likeCount = a.likeCount + :delta WHERE a.id = :id")
    int incrementLikeCount(@Param("id") Long id, @Param("delta") int delta);

    @Modifying
    @Transactional
    @Query("UPDATE Article a SET a.likeCount = CASE WHEN a.likeCount > 0 THEN a.likeCount - 1 ELSE 0 END " +
           "WHERE a.id = :id")
    int decrementLikeCount(@Param("id") Long id);

    // ==================== 管理看板统计 ====================

    long countByDeletedFalse();

    long countByDeletedFalseAndStatus(ArticleStatus status);

    long countByDeletedTrue();

    @Query("SELECT COALESCE(SUM(a.viewCount), 0) FROM Article a WHERE a.deleted = false")
    long sumViewCount();

    @Query("SELECT COALESCE(SUM(a.likeCount), 0) FROM Article a WHERE a.deleted = false")
    long sumLikeCount();

    /** 分类文章分布（只统计公开文章） */
    @Query("SELECT a.categoryId, COUNT(a) FROM Article a WHERE a.deleted = false AND a.status = :status " +
           "GROUP BY a.categoryId")
    List<Object[]> countGroupByCategory(@Param("status") ArticleStatus status);

    /** 趋势统计：按创建时间取时间点之后的数据，在 Java 侧按日聚合 */
    @Query("SELECT a.createTime FROM Article a WHERE a.deleted = false AND a.createTime >= :since")
    List<LocalDateTime> findCreateTimesAfter(@Param("since") LocalDateTime since);
}
