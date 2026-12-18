package com.blog.blog.repository;

import com.blog.blog.entity.Notification;
import com.blog.blog.entity.NotificationStatus;
import com.blog.blog.entity.NotificationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    long countByRecipientUserIdAndStatus(Long recipientUserId, NotificationStatus status);

    /** 点赞通知去重：同一触发者针对同一目标的未读通知只保留一条 */
    long countByRecipientUserIdAndTypeAndTargetIdAndActorUserIdAndStatus(Long recipientUserId,
                                                                        NotificationType type,
                                                                        Long targetId,
                                                                        Long actorUserId,
                                                                        NotificationStatus status);

    /**
     * 通知分页：默认排除已删除记录，类型与状态均可选
     */
    @Query(value = "SELECT n FROM Notification n WHERE n.recipientUserId = :userId " +
                   "AND n.status <> :deletedStatus " +
                   "AND (:type IS NULL OR n.type = :type) " +
                   "AND (:status IS NULL OR n.status = :status) " +
                   "ORDER BY n.createTime DESC",
           countQuery = "SELECT COUNT(n) FROM Notification n WHERE n.recipientUserId = :userId " +
                        "AND n.status <> :deletedStatus " +
                        "AND (:type IS NULL OR n.type = :type) " +
                        "AND (:status IS NULL OR n.status = :status)")
    Page<Notification> search(@Param("userId") Long userId,
                              @Param("type") NotificationType type,
                              @Param("status") NotificationStatus status,
                              @Param("deletedStatus") NotificationStatus deletedStatus,
                              Pageable pageable);

    /** 全部已读：只更新属于当前用户的未读通知 */
    @Modifying
    @Transactional
    @Query("UPDATE Notification n SET n.status = :readStatus, n.readTime = :time " +
           "WHERE n.recipientUserId = :userId AND n.status = :unreadStatus")
    int markAllRead(@Param("userId") Long userId,
                    @Param("readStatus") NotificationStatus readStatus,
                    @Param("unreadStatus") NotificationStatus unreadStatus,
                    @Param("time") LocalDateTime time);
}
