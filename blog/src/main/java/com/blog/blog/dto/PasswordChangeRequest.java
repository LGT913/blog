package com.blog.blog.dto;

import lombok.Data;

/**
 * 修改密码请求：必须校验原密码
 */
@Data
public class PasswordChangeRequest {

    private String oldPassword;

    private String newPassword;
}
