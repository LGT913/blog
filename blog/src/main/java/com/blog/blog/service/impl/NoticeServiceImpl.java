package com.blog.blog.service.impl;

import com.blog.blog.common.util.RedisUtil;
import com.blog.blog.entity.AnnouncementStatus;
import com.blog.blog.entity.Notice;
import com.blog.blog.repository.NoticeRepository;
import com.blog.blog.service.NoticeService;
import com.blog.blog.service.NotificationService;
import com.blog.blog.vo.PageResult;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class NoticeServiceImpl implements NoticeService {

    private static final Logger log = LoggerFactory.getLogger(NoticeServiceImpl.class);

    private static final String NOTICE_PUBLIC_KEY = "blog:notice:public";
    private static final long NOTICE_PUBLIC_EXPIRE = 600L;
    private static final int TITLE_MAX_LENGTH = 100;

    private final NoticeRepository noticeRepository;
    private final NotificationService notificationService;
    private final RedisUtil redisUtil;

    // ==================== 公开读取 ====================

    @Override
    @SuppressWarnings("unchecked")
    public List<Notice> getPublicNotices() {
        LocalDateTime now = LocalDateTime.now();
        Object cacheObj = redisUtil.get(NOTICE_PUBLIC_KEY);
        if (cacheObj instanceof List) {
            List<Notice> cached = (List<Notice>) cacheObj;
            // 缓存期间会跨越生效/失效时间点，命中后必须按当前时间再过滤，避免展示已过期公告
            List<Notice> visible = cached.stream()
                    .filter(notice -> isPublic(notice, now))
                    .collect(Collectors.toList());
            if (visible.size() == cached.size()) {
                return visible;
            }
            // 时间边界已变化，回源并重建缓存
            List<Notice> fresh = noticeRepository.findPublicNotices(AnnouncementStatus.PUBLISHED, now);
            redisUtil.set(NOTICE_PUBLIC_KEY, fresh, NOTICE_PUBLIC_EXPIRE);
            return fresh;
        }
        List<Notice> notices = noticeRepository.findPublicNotices(AnnouncementStatus.PUBLISHED, now);
        redisUtil.set(NOTICE_PUBLIC_KEY, notices, NOTICE_PUBLIC_EXPIRE);
        return notices;
    }

    @Override
    public Notice getPublicNotice(Long id) {
        Notice notice = noticeRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("公告不存在"));
        if (!isPublic(notice, LocalDateTime.now())) {
            throw new RuntimeException("公告不存在");
        }
        return notice;
    }

    // ==================== 管理端 ====================

    @Override
    public List<Notice> getAllNotices() {
        return noticeRepository.findAllByOrderByCreateTimeDesc();
    }

    @Override
    public PageResult<Notice> getAdminPage(int page, int size) {
        Page<Notice> result = noticeRepository.findAllByOrderByPinnedDescSortOrderDescCreateTimeDesc(
                PageRequest.of(Math.max(page, 0), size <= 0 ? 20 : Math.min(size, 50)));
        return PageResult.of(result);
    }

    @Override
    @Transactional
    public Notice createNotice(Notice request, Long operatorId) {
        validate(request, true);

        LocalDateTime now = LocalDateTime.now();
        Notice notice = new Notice();
        notice.setTitle(request.getTitle().trim());
        notice.setContent(request.getContent());
        notice.setStatus(request.getStatus() == null ? AnnouncementStatus.DRAFT : request.getStatus());
        notice.setEffectiveTime(request.getEffectiveTime());
        notice.setExpireTime(request.getExpireTime());
        notice.setPinned(Boolean.TRUE.equals(request.getPinned()));
        notice.setSortOrder(request.getSortOrder() == null ? 0 : request.getSortOrder());
        notice.setCreatedBy(operatorId);
        notice.setCreateTime(now);
        notice.setUpdateTime(now);
        notice = noticeRepository.save(notice);
        clearPublicCache();
        return notice;
    }

    @Override
    @Transactional
    public Notice updateNotice(Long id, Notice request) {
        validate(request, true);
        Notice notice = noticeRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("公告不存在"));

        notice.setTitle(request.getTitle().trim());
        notice.setContent(request.getContent());
        notice.setEffectiveTime(request.getEffectiveTime());
        notice.setExpireTime(request.getExpireTime());
        notice.setPinned(Boolean.TRUE.equals(request.getPinned()));
        notice.setSortOrder(request.getSortOrder() == null ? 0 : request.getSortOrder());
        notice.setUpdateTime(LocalDateTime.now());
        notice = noticeRepository.save(notice);
        clearPublicCache();
        return notice;
    }

    @Override
    @Transactional
    public Notice publish(Long id, Long operatorId) {
        Notice notice = noticeRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("公告不存在"));
        validate(notice, false);

        boolean wasPublished = notice.getStatus() == AnnouncementStatus.PUBLISHED;
        LocalDateTime now = LocalDateTime.now();
        notice.setStatus(AnnouncementStatus.PUBLISHED);
        if (notice.getEffectiveTime() == null) {
            notice.setEffectiveTime(now);
        }
        if (notice.getCreatedBy() == null) {
            notice.setCreatedBy(operatorId);
        }
        notice.setUpdateTime(now);
        Notice published = noticeRepository.save(notice);
        clearPublicCache();

        if (!wasPublished) {
            // 公告提醒走个人通知，公告表本身不保存用户已读状态；
            // 事务提交后再群发，避免通知写入失败回滚已发布的公告
            runAfterCommit(() -> notificationService.notifyAllUsers(
                    "新公告：" + published.getTitle(), published.getContent(), published.getId()));
        }
        return published;
    }

    @Override
    @Transactional
    public Notice offline(Long id) {
        Notice notice = noticeRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("公告不存在"));
        notice.setStatus(AnnouncementStatus.OFFLINE);
        notice.setUpdateTime(LocalDateTime.now());
        notice = noticeRepository.save(notice);
        clearPublicCache();
        return notice;
    }

    @Override
    @Transactional
    public void deleteNotice(Long id) {
        Notice notice = noticeRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("公告不存在"));
        noticeRepository.delete(notice);
        clearPublicCache();
    }

    // ==================== 内部方法 ====================

    private boolean isPublic(Notice notice, LocalDateTime now) {
        if (notice.getStatus() != AnnouncementStatus.PUBLISHED) return false;
        if (notice.getEffectiveTime() != null && notice.getEffectiveTime().isAfter(now)) return false;
        return notice.getExpireTime() == null || notice.getExpireTime().isAfter(now);
    }

    private void validate(Notice request, boolean requireContent) {
        if (request == null) throw new RuntimeException("公告内容不能为空");
        String title = request.getTitle() == null ? "" : request.getTitle().trim();
        if (title.isEmpty()) throw new RuntimeException("公告标题不能为空");
        if (title.length() > TITLE_MAX_LENGTH) {
            throw new RuntimeException("公告标题不能超过 " + TITLE_MAX_LENGTH + " 个字符");
        }
        if (requireContent && (request.getContent() == null || request.getContent().trim().isEmpty())) {
            throw new RuntimeException("公告正文不能为空");
        }
        if (request.getEffectiveTime() != null && request.getExpireTime() != null
                && !request.getExpireTime().isAfter(request.getEffectiveTime())) {
            throw new RuntimeException("失效时间必须晚于生效时间");
        }
    }

    private void clearPublicCache() {
        try {
            redisUtil.delete(NOTICE_PUBLIC_KEY);
        } catch (Exception e) {
            log.warn("清理公告缓存失败", e);
        }
    }

    /** 业务事务提交后执行，异常隔离不影响已提交的公告 */
    private void runAfterCommit(Runnable task) {
        Runnable safeTask = () -> {
            try {
                task.run();
            } catch (Exception e) {
                log.error("公告发布后置任务执行失败", e);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    safeTask.run();
                }
            });
        } else {
            safeTask.run();
        }
    }
}
