/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `article` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `content` longtext,
  `create_time` datetime(6) NOT NULL,
  `title` varchar(255) NOT NULL,
  `update_time` datetime(6) NOT NULL,
  `user_id` bigint NOT NULL,
  `category_id` varchar(255) NOT NULL,
  `summary` varchar(1000) DEFAULT NULL,
  `view_count` int DEFAULT '0',
  `like_count` int DEFAULT '0',
  `deleted` tinyint(1) NOT NULL DEFAULT '0',
  `deleted_time` datetime(6) DEFAULT NULL,
  `publish_time` datetime(6) DEFAULT NULL,
  `schedule_last_error` varchar(500) DEFAULT NULL,
  `schedule_next_retry_time` datetime(6) DEFAULT NULL,
  `schedule_retry_count` int DEFAULT '0',
  `scheduled_publish_time` datetime(6) DEFAULT NULL,
  `status` varchar(20) NOT NULL DEFAULT 'PUBLISHED',
  `version` int NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`),
  KEY `idx_article_public_time` (`status`,`deleted`,`publish_time`,`id`),
  KEY `idx_article_category_public_time` (`category_id`,`status`,`deleted`,`publish_time`,`id`),
  KEY `idx_article_author_update` (`user_id`,`deleted`,`update_time`,`id`),
  KEY `idx_article_schedule` (`status`,`deleted`,`scheduled_publish_time`)
) ENGINE=InnoDB AUTO_INCREMENT=37 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `article_like` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `article_id` bigint NOT NULL,
  `create_time` datetime(6) NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_article_like` (`article_id`,`user_id`),
  KEY `idx_article_like_user` (`user_id`,`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=7 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `article_operation_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `action` enum('AUTO_PUBLISH','CANCEL_SCHEDULE','CREATE','DELETE','DRAFT_SAVE','OFFLINE','PERMANENT_DELETE','PUBLISH','RESTORE','RETRY_PUBLISH','SCHEDULE','UPDATE') NOT NULL,
  `article_id` bigint NOT NULL,
  `create_time` datetime(6) NOT NULL,
  `detail` varchar(500) DEFAULT NULL,
  `from_status` enum('DRAFT','OFFLINE','PUBLISHED') DEFAULT NULL,
  `ip` varchar(64) DEFAULT NULL,
  `operator_id` bigint DEFAULT NULL,
  `to_status` enum('DRAFT','OFFLINE','PUBLISHED') DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_oplog_article` (`article_id`),
  KEY `idx_oplog_operator` (`operator_id`),
  KEY `idx_oplog_time` (`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=11 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `article_view_batch` (
  `batch_id` varchar(64) NOT NULL,
  `article_id` bigint NOT NULL,
  `create_time` datetime(6) NOT NULL,
  `delta` bigint NOT NULL,
  PRIMARY KEY (`batch_id`),
  KEY `idx_view_batch_created` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `browse_history` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `article_id` bigint NOT NULL,
  `browse_time` datetime NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_user_time` (`user_id`,`browse_time` DESC)
) ENGINE=InnoDB AUTO_INCREMENT=76 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `category` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `description` varchar(255) NOT NULL,
  `name` varchar(255) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK46ccwnsi9409t36lurvtyljak` (`name`)
) ENGINE=InnoDB AUTO_INCREMENT=39 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `comment` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `article_id` bigint NOT NULL,
  `content` varchar(255) NOT NULL,
  `create_time` datetime(6) NOT NULL,
  `parent_id` bigint DEFAULT NULL,
  `user_id` bigint NOT NULL,
  `delete_reason` varchar(500) DEFAULT NULL,
  `deleted_by` bigint DEFAULT NULL,
  `like_count` int NOT NULL DEFAULT '0',
  `pinned` tinyint(1) NOT NULL DEFAULT '0',
  `review_reason` varchar(500) DEFAULT NULL,
  `review_time` datetime(6) DEFAULT NULL,
  `reviewed_by` bigint DEFAULT NULL,
  `status` varchar(20) NOT NULL DEFAULT 'APPROVED',
  PRIMARY KEY (`id`),
  KEY `idx_comment_article` (`article_id`,`status`,`create_time`),
  KEY `idx_comment_user` (`user_id`,`create_time`),
  KEY `idx_comment_parent` (`parent_id`,`status`,`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=23 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `comment_like` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `comment_id` bigint NOT NULL,
  `create_time` datetime(6) NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_comment_like` (`user_id`,`comment_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `content_report` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `create_time` datetime(6) NOT NULL,
  `evidence` varchar(1000) DEFAULT NULL,
  `handle_action` enum('BAN_USER','DELETE_CONTENT','DISMISS','HIDE_CONTENT','WARN_USER') DEFAULT NULL,
  `handle_reason` varchar(500) DEFAULT NULL,
  `handle_time` datetime(6) DEFAULT NULL,
  `handler_user_id` bigint DEFAULT NULL,
  `reason` varchar(500) NOT NULL,
  `reporter_user_id` bigint NOT NULL,
  `status` varchar(20) NOT NULL DEFAULT 'PENDING',
  `target_id` bigint NOT NULL,
  `target_type` enum('ARTICLE','COMMENT','USER') NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_report_target` (`target_type`,`target_id`,`status`),
  KEY `idx_report_status` (`status`,`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `notice` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `content` tinytext NOT NULL,
  `create_time` datetime(6) NOT NULL,
  `title` varchar(255) NOT NULL,
  `update_time` datetime(6) NOT NULL,
  `created_by` bigint DEFAULT NULL,
  `effective_time` datetime(6) DEFAULT NULL,
  `expire_time` datetime(6) DEFAULT NULL,
  `pinned` tinyint(1) NOT NULL DEFAULT '0',
  `sort_order` int NOT NULL DEFAULT '0',
  `status` varchar(20) NOT NULL DEFAULT 'PUBLISHED',
  PRIMARY KEY (`id`),
  KEY `idx_notice_public` (`status`,`pinned`,`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `notification` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `actor_user_id` bigint DEFAULT NULL,
  `content` varchar(500) DEFAULT NULL,
  `create_time` datetime(6) NOT NULL,
  `read_time` datetime(6) DEFAULT NULL,
  `recipient_user_id` bigint NOT NULL,
  `status` varchar(20) NOT NULL DEFAULT 'UNREAD',
  `target_id` bigint DEFAULT NULL,
  `target_type` varchar(20) DEFAULT NULL,
  `title` varchar(100) NOT NULL,
  `type` enum('COMMENT','LIKE','REPLY','SYSTEM') NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_notification_recipient` (`recipient_user_id`,`status`,`create_time`),
  KEY `idx_notification_type` (`recipient_user_id`,`type`,`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=16 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `site_config` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `config_key` varchar(255) NOT NULL,
  `config_value` tinytext NOT NULL,
  `create_time` datetime(6) NOT NULL,
  `description` varchar(255) DEFAULT NULL,
  `update_time` datetime(6) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `user` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `create_time` datetime(6) NOT NULL,
  `nickname` varchar(255) NOT NULL,
  `password` varchar(255) NOT NULL,
  `username` varchar(255) NOT NULL,
  `role` varchar(20) NOT NULL DEFAULT 'USER',
  `enabled` bit(1) NOT NULL,
  `avatar_url` varchar(255) DEFAULT NULL,
  `bio` varchar(200) DEFAULT NULL,
  `email` varchar(100) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKsb8bbouer5wak8vyiiy4pf2bx` (`username`),
  UNIQUE KEY `UKob8kqyqqgmefl0aco34akdtpe` (`email`)
) ENGINE=InnoDB AUTO_INCREMENT=40 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `user_favorite` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `article_id` bigint NOT NULL,
  `create_time` datetime(6) NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_favorite` (`user_id`,`article_id`),
  KEY `idx_favorite_user` (`user_id`,`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

