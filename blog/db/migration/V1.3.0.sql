-- ============================================================
-- 博客系统 V1.3.0 数据库变更
-- 内容：点赞关系表、阅读量批次账本、高频查询索引、发布时间回填
-- 说明：本文件不放在 classpath:db/migration 下，避免在未基线化的库上被 Flyway 自动执行。
--       V1.4 引入 Flyway 时，以本文件作为 baseline 之后的第一个版本脚本。
-- 执行要求：先备份 blog_db；在低峰执行；大表加索引会产生短暂元数据锁。
-- ============================================================

-- 1. 点赞关系表（点赞状态与计数的真相源）
CREATE TABLE IF NOT EXISTS article_like (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    article_id  BIGINT      NOT NULL,
    user_id     BIGINT      NOT NULL,
    create_time DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_article_like (article_id, user_id),
    KEY idx_article_like_user (user_id, create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 2. 阅读量批次账本（batch_id 主键保证重试幂等）
-- 只有落库成功才会写入本表，因此本表不存在“未完成批次”；
-- 未落库的批次保存在 Redis 的 blog:article:view:pending，清理任务只删 7 天前已成功记录。
CREATE TABLE IF NOT EXISTS article_view_batch (
    batch_id    VARCHAR(64) NOT NULL,
    article_id  BIGINT      NOT NULL,
    delta       BIGINT      NOT NULL,
    create_time DATETIME(6) NOT NULL,
    PRIMARY KEY (batch_id),
    KEY idx_view_batch_created (create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 3. 文章与评论索引（MySQL 8 不支持 CREATE INDEX IF NOT EXISTS，用信息架构判断后动态执行）
DROP PROCEDURE IF EXISTS add_index_if_absent;
DELIMITER $$
CREATE PROCEDURE add_index_if_absent(IN p_table VARCHAR(64), IN p_index VARCHAR(64), IN p_ddl TEXT)
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS
                   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = p_table AND INDEX_NAME = p_index) THEN
        SET @ddl = p_ddl;
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END$$
DELIMITER ;

CALL add_index_if_absent('article', 'idx_article_public_time',
    'ALTER TABLE article ADD INDEX idx_article_public_time (status, deleted, publish_time, id)');
CALL add_index_if_absent('article', 'idx_article_category_public_time',
    'ALTER TABLE article ADD INDEX idx_article_category_public_time (category_id, status, deleted, publish_time, id)');
CALL add_index_if_absent('article', 'idx_article_author_update',
    'ALTER TABLE article ADD INDEX idx_article_author_update (user_id, deleted, update_time, id)');
CALL add_index_if_absent('article', 'idx_article_schedule',
    'ALTER TABLE article ADD INDEX idx_article_schedule (status, deleted, scheduled_publish_time)');
CALL add_index_if_absent('comment', 'idx_comment_parent',
    'ALTER TABLE comment ADD INDEX idx_comment_parent (parent_id, status, create_time)');

DROP PROCEDURE IF EXISTS add_index_if_absent;

-- 4. 历史发布时间回填（幂等：只处理已发布且发布时间为空的文章）
UPDATE article
SET publish_time = create_time
WHERE publish_time IS NULL
  AND status = 'PUBLISHED'
  AND deleted = 0;

-- 5. 旧点赞数据迁移（人工步骤，按实际 Redis 内容执行）
--    Redis 中的 blog:article:like:user:{articleId} 集合包含真实点赞用户，
--    blog:article:like:count:{articleId} 只有总数、无法还原具体用户。
--    迁移原则：以用户集合为准重建关系，再以关系数覆盖计数；
--    仅有计数、没有用户集合的文章，其历史点赞数不可恢复，按 0 处理并记录。
--    示例（article 26/27 的历史点赞用户为 20）：
--    INSERT IGNORE INTO article_like(article_id, user_id, create_time) VALUES (26, 20, NOW()), (27, 20, NOW());
--    UPDATE article a SET a.like_count = (SELECT COUNT(*) FROM article_like l WHERE l.article_id = a.id);

-- 6. 对账 SQL（执行后应返回 0 行）
-- SELECT a.id, a.like_count, COUNT(l.id)
-- FROM article a LEFT JOIN article_like l ON l.article_id = a.id
-- GROUP BY a.id, a.like_count
-- HAVING a.like_count <> COUNT(l.id);

-- ============================================================
-- 回滚脚本（仅在需要撤回本版本时执行，先确认无新业务写入依赖）
-- ============================================================
-- DROP PROCEDURE IF EXISTS add_index_if_absent;  -- 若需按索引名逐个回滚：
-- ALTER TABLE article DROP INDEX idx_article_public_time;
-- ALTER TABLE article DROP INDEX idx_article_category_public_time;
-- ALTER TABLE article DROP INDEX idx_article_author_update;
-- ALTER TABLE article DROP INDEX idx_article_schedule;
-- ALTER TABLE comment DROP INDEX idx_comment_parent;
-- 回滚发布前请先停止应用写入，避免计数继续变化：
-- UPDATE article SET like_count = 0 WHERE id IN (SELECT DISTINCT article_id FROM article_like);
-- DROP TABLE IF EXISTS article_view_batch;
-- DROP TABLE IF EXISTS article_like;
-- 注意：publish_time 回填不可逆，回滚前确认排序逻辑是否同步回退。
