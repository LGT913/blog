package com.blog.blog.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 当前用户资料视图
 * 不包含密码字段，避免实体直接序列化泄露密码哈希
 */
@Data
public class UserProfileVO {

    private Long id;

    private String username;

    private String nickname;

    private String email;

    private String avatarUrl;

    private String bio;

    private String role;

    private Boolean enabled;

    private LocalDateTime createTime;
}
