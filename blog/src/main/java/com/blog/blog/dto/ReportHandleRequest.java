package com.blog.blog.dto;

import com.blog.blog.entity.ReportHandleAction;
import lombok.Data;

/**
 * 举报处理请求：动作 + 处理说明，处理人与处理时间由服务端填充
 */
@Data
public class ReportHandleRequest {

    private ReportHandleAction action;

    private String reason;
}
