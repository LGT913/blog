package com.blog.blog.dto;

import lombok.Data;

/**
 * 个人资料更新请求
 * 只包含允许用户自行修改的字段，角色、密码、账号状态不在此列
 */
@Data
public class ProfileUpdateRequest {

    private String nickname;

    private String email;

    private String avatarUrl;

    private String bio;
}
