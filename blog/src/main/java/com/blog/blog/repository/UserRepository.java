package com.blog.blog.repository;

import com.blog.blog.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    //根据用户名查找用户
    Optional<User> findByUsername(String username);

    // 查询所有被禁用的用户 ID（启动时预加载 Redis 用）
    @Query("SELECT u.id FROM User u WHERE u.enabled = false")
    List<Long> findDisabledUserIds();

    /** 昵称/邮箱唯一性校验 */
    boolean existsByNickname(String nickname);

    boolean existsByEmail(String email);

    Optional<User> findByEmail(String email);

    /** 系统公告群发：只发给启用账号 */
    @Query("SELECT u.id FROM User u WHERE u.enabled = true")
    List<Long> findEnabledUserIds();

    long countByCreateTimeAfter(LocalDateTime time);
}
