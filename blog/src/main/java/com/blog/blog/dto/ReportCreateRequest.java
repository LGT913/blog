package com.blog.blog.dto;

import com.blog.blog.entity.ReportTargetType;
import lombok.Data;

/**
 * 举报提交请求
 */
@Data
public class ReportCreateRequest {

    private ReportTargetType targetType;

    private Long targetId;

    private String reason;

    private String evidence;
}
