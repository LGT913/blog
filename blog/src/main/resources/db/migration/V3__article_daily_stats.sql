-- V1.5.3 文章每日统计汇总表
-- 设计说明：
-- 1) 一行 = 某篇文章某一天的增量（不是累计值），可跨天累加还原趋势；
-- 2) 数据由每日定时任务从 article_view_batch（浏览批次）、article_like、user_favorite 聚合而来，
--    因此必须早于阅读量批次清理（保留 7 天）执行；
-- 3) 主键 (stat_date, article_id) 保证重复汇总幂等，可按日期区间重建。
CREATE TABLE IF NOT EXISTS `article_daily_stats` (
  `stat_date` date NOT NULL,
  `article_id` bigint NOT NULL,
  `view_count` int NOT NULL DEFAULT '0',
  `like_count` int NOT NULL DEFAULT '0',
  `favorite_count` int NOT NULL DEFAULT '0',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`stat_date`,`article_id`),
  KEY `idx_stats_article_date` (`article_id`,`stat_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
