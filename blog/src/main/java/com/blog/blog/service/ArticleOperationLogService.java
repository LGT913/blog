package com.blog.blog.service;

import com.blog.blog.common.security.UserPrincipal;
import com.blog.blog.entity.ArticleOperationLog;
import com.blog.blog.entity.ArticleOperationType;
import com.blog.blog.entity.ArticleStatus;
import com.blog.blog.repository.ArticleOperationLogRepository;
import com.blog.blog.vo.PageResult;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;

/**
 * 文章操作审计服务。
 * 写入在业务事务提交后以独立事务执行：业务回滚不产生日志，审计失败也不影响主流程。
 */
@Service
@RequiredArgsConstructor
public class ArticleOperationLogService {

    private static final Logger log = LoggerFactory.getLogger(ArticleOperationLogService.class);
    private static final int MAX_DETAIL_LENGTH = 500;
    private static final int MAX_IP_LENGTH = 64;

    private final ArticleOperationLogRepository repository;
    private final PlatformTransactionManager transactionManager;
    private TransactionTemplate transactionTemplate;

    @PostConstruct
    public void init() {
        transactionTemplate = new TransactionTemplate(transactionManager);
        transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * 记录一次文章操作。
     * @param articleId 文章 ID
     * @param action    操作类型
     * @param from      操作前状态，可空
     * @param to        操作后状态，可空
     * @param detail    补充说明，可空
     */
    public void record(Long articleId, ArticleOperationType action,
                       ArticleStatus from, ArticleStatus to, String detail) {
        if (articleId == null || action == null) {
            return;
        }
        Long operatorId = currentOperatorId();
        String ip = currentIp();
        Runnable task = () -> {
            try {
                transactionTemplate.executeWithoutResult(status -> {
                    ArticleOperationLog entity = new ArticleOperationLog();
                    entity.setArticleId(articleId);
                    entity.setOperatorId(operatorId);
                    entity.setAction(action);
                    entity.setFromStatus(from);
                    entity.setToStatus(to);
                    entity.setDetail(truncate(detail));
                    entity.setIp(ip);
                    entity.setCreateTime(LocalDateTime.now());
                    repository.save(entity);
                });
            } catch (Exception e) {
                log.error("写入文章操作日志失败, articleId={}, action={}", articleId, action, e);
            }
        };

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    task.run();
                }
            });
        } else {
            task.run();
        }
    }

    /** 管理员查询操作日志：articleId 为空查全部 */
    public PageResult<ArticleOperationLog> query(Long articleId, Long operatorId, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), size <= 0 || size > 200 ? 20 : size);
        Page<ArticleOperationLog> result;
        if (articleId != null) {
            result = repository.findByArticleIdOrderByCreateTimeDesc(articleId, pageable);
        } else if (operatorId != null) {
            result = repository.findByOperatorIdOrderByCreateTimeDesc(operatorId, pageable);
        } else {
            result = repository.findAllByOrderByCreateTimeDesc(pageable);
        }
        return PageResult.of(result);
    }

    private Long currentOperatorId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof UserPrincipal principal) {
            return principal.getUserId();
        }
        return null;
    }

    private String currentIp() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return null;
        }
        HttpServletRequest request = attributes.getRequest();
        String forwarded = request.getHeader("X-Forwarded-For");
        String ip = forwarded != null && !forwarded.isBlank()
                ? forwarded.split(",")[0].trim()
                : request.getRemoteAddr();
        return truncate(ip, MAX_IP_LENGTH);
    }

    private String truncate(String value) {
        return truncate(value, MAX_DETAIL_LENGTH);
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
