package com.blog.blog.service;

import com.blog.blog.common.constant.BlogCacheConstants;
import com.blog.blog.common.util.RedisUtil;
import com.blog.blog.dto.ReportCreateRequest;
import com.blog.blog.dto.ReportHandleRequest;
import com.blog.blog.entity.Article;
import com.blog.blog.entity.Comment;
import com.blog.blog.entity.CommentStatus;
import com.blog.blog.entity.ContentReport;
import com.blog.blog.entity.ReportHandleAction;
import com.blog.blog.entity.ReportStatus;
import com.blog.blog.entity.ReportTargetType;
import com.blog.blog.entity.User;
import com.blog.blog.repository.ArticleRepository;
import com.blog.blog.repository.CommentRepository;
import com.blog.blog.repository.ContentReportRepository;
import com.blog.blog.repository.UserRepository;
import com.blog.blog.vo.PageResult;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 举报与内容治理
 * 举报本身不直接删除内容，必须由管理员确认后执行动作，并记录处理人与处理原因
 */
@Service
@RequiredArgsConstructor
public class ReportService {

    private static final Logger log = LoggerFactory.getLogger(ReportService.class);

    private final ContentReportRepository reportRepository;
    private final ArticleRepository articleRepository;
    private final CommentRepository commentRepository;
    private final UserRepository userRepository;
    private final CommentService commentService;
    private final ArticleService articleService;
    private final NotificationService notificationService;
    private final RedisUtil redisUtil;

    @Transactional
    public Long create(Long reporterUserId, ReportCreateRequest request) {
        if (request == null || request.getTargetType() == null || request.getTargetId() == null) {
            throw new RuntimeException("举报对象不能为空");
        }
        String reason = trim(request.getReason());
        if (reason.isEmpty()) throw new RuntimeException("请填写举报理由");
        if (reason.length() > 500) throw new RuntimeException("举报理由不能超过 500 个字符");

        validateTarget(request.getTargetType(), request.getTargetId());

        long duplicated = reportRepository.countByReporterUserIdAndTargetTypeAndTargetIdAndStatus(
                reporterUserId, request.getTargetType(), request.getTargetId(), ReportStatus.PENDING);
        if (duplicated > 0) throw new RuntimeException("你已提交过该举报，请等待处理");

        ContentReport report = new ContentReport();
        report.setReporterUserId(reporterUserId);
        report.setTargetType(request.getTargetType());
        report.setTargetId(request.getTargetId());
        report.setReason(reason);
        report.setEvidence(trim(request.getEvidence()));
        report.setStatus(ReportStatus.PENDING);
        report.setCreateTime(LocalDateTime.now());
        return reportRepository.save(report).getId();
    }

    public PageResult<ContentReport> page(ReportStatus status, int page, int size) {
        Page<ContentReport> result = reportRepository.search(status,
                PageRequest.of(Math.max(page, 0), size <= 0 ? 20 : Math.min(size, 50)));
        return PageResult.of(result);
    }

    @Transactional
    public void handle(Long handlerUserId, Long reportId, ReportHandleRequest request) {
        if (request == null || request.getAction() == null) {
            throw new RuntimeException("请选择处理动作");
        }
        ContentReport report = reportRepository.findById(reportId)
                .orElseThrow(() -> new RuntimeException("举报记录不存在"));
        if (report.getStatus() != ReportStatus.PENDING) {
            throw new RuntimeException("该举报已处理");
        }
        String reason = trim(request.getReason());
        if (reason.isEmpty()) throw new RuntimeException("请填写处理说明");

        ReportHandleAction action = request.getAction();
        Long ownerId = ownerOf(report);
        switch (action) {
            case DISMISS -> report.setStatus(ReportStatus.REJECTED);
            case DELETE_CONTENT -> {
                deleteTarget(report, handlerUserId, reason);
                report.setStatus(ReportStatus.RESOLVED);
            }
            case HIDE_CONTENT -> {
                hideTarget(report, handlerUserId, reason);
                report.setStatus(ReportStatus.RESOLVED);
            }
            case WARN_USER -> {
                notificationService.notifySystem(ownerId, "收到违规警告", reason, null, null);
                report.setStatus(ReportStatus.RESOLVED);
            }
            case BAN_USER -> {
                banUser(ownerId);
                notificationService.notifySystem(ownerId, "账号已被封禁", reason, null, null);
                report.setStatus(ReportStatus.RESOLVED);
            }
        }

        report.setHandlerUserId(handlerUserId);
        report.setHandleAction(action);
        report.setHandleReason(reason);
        report.setHandleTime(LocalDateTime.now());
        reportRepository.save(report);
    }

    // ==================== 内部方法 ====================

    private void validateTarget(ReportTargetType type, Long targetId) {
        boolean exists = switch (type) {
            case ARTICLE -> articleRepository.findById(targetId)
                    .filter(a -> !Boolean.TRUE.equals(a.getDeleted()))
                    .isPresent();
            case COMMENT -> commentRepository.findById(targetId)
                    .filter(c -> c.getStatus() != CommentStatus.DELETED)
                    .isPresent();
            case USER -> userRepository.findById(targetId).isPresent();
        };
        if (!exists) throw new RuntimeException("举报对象不存在");
    }

    private Long ownerOf(ContentReport report) {
        return switch (report.getTargetType()) {
            case ARTICLE -> articleRepository.findById(report.getTargetId())
                    .map(Article::getUserId).orElse(null);
            case COMMENT -> commentRepository.findById(report.getTargetId())
                    .map(Comment::getUserId).orElse(null);
            case USER -> report.getTargetId();
        };
    }

    private void deleteTarget(ContentReport report, Long handlerUserId, String reason) {
        switch (report.getTargetType()) {
            case COMMENT -> commentService.deleteByModerator(report.getTargetId(), handlerUserId, reason);
            case ARTICLE -> articleService.deleteArticle(report.getTargetId());
            default -> throw new RuntimeException("该举报对象不支持删除操作");
        }
    }

    private void hideTarget(ContentReport report, Long handlerUserId, String reason) {
        switch (report.getTargetType()) {
            case COMMENT -> commentService.hideByModerator(report.getTargetId(), handlerUserId, reason);
            case ARTICLE -> articleService.offlineArticle(report.getTargetId());
            default -> throw new RuntimeException("该举报对象不支持隐藏操作");
        }
    }

    private void banUser(Long userId) {
        if (userId == null) throw new RuntimeException("被举报用户不存在");
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("被举报用户不存在"));
        user.setEnabled(false);
        userRepository.save(user);
        try {
            redisUtil.set(BlogCacheConstants.USER_DISABLED_KEY + userId, "1");
        } catch (Exception e) {
            // Redis 不可用时账号仍已在数据库禁用，启动后由 DisabledUserLoader 恢复缓存
            log.error("写入用户禁用缓存失败, userId={}", userId, e);
        }
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
