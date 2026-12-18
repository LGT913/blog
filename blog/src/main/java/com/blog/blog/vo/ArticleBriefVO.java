package com.blog.blog.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 收藏 / 浏览历史中的文章简要信息
 * available=false 表示文章已下架或进入回收站，前端展示为不可访问
 */
@Data
public class ArticleBriefVO {

    private Long articleId;

    private String title;

    private String summary;

    private Integer viewCount;

    private Integer likeCount;

    private String status;

    private boolean available;

    /** 收藏时间或浏览时间 */
    private LocalDateTime time;
}
