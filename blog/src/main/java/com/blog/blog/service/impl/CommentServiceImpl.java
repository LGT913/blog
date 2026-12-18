package com.blog.blog.service.impl;

import com.blog.blog.common.constant.BlogCacheConstants;
import com.blog.blog.common.util.RedisUtil;
import com.blog.blog.config.RabbitMQConfig;
import com.blog.blog.dto.CommentNotifyMessage;
import com.blog.blog.entity.Article;
import com.blog.blog.entity.ArticleStatus;
import com.blog.blog.entity.Comment;
import com.blog.blog.entity.CommentLike;
import com.blog.blog.entity.CommentStatus;
import com.blog.blog.entity.User;
import com.blog.blog.repository.ArticleRepository;
import com.blog.blog.repository.CommentLikeRepository;
import com.blog.blog.repository.CommentRepository;
import com.blog.blog.repository.UserRepository;
import com.blog.blog.service.CommentService;
import com.blog.blog.service.NotificationService;
import com.blog.blog.vo.PageResult;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CommentServiceImpl implements CommentService {

    private static final Logger log = LoggerFactory.getLogger(CommentServiceImpl.class);

    private static final int MAX_CONTENT_LENGTH = 1000;
    private static final int RATE_LIMIT_PER_MINUTE = 5;
    private static final int MAX_LINKS = 2;
    private static final Pattern REPEATED_CHAR = Pattern.compile("(.)\\1{9,}");
    private static final Pattern LINK_PATTERN = Pattern.compile("https?://", Pattern.CASE_INSENSITIVE);

    /** 基础敏感词表：命中后进入待审核，由文章作者或管理员复核 */
    private static final List<String> SENSITIVE_WORDS = List.of(
            "赌博", "博彩", "代开发票", "办证", "裸聊", "色情", "私彩");

    private final CommentRepository commentRepository;
    private final ArticleRepository articleRepository;
    private final UserRepository userRepository;
    private final CommentLikeRepository commentLikeRepository;
    private final RedisUtil redisUtil;
    private final RabbitTemplate rabbitTemplate;
    private final NotificationService notificationService;

    // ==================== 发表评论 ====================

    @Override
    @Transactional
    public Comment createComment(Long articleId, Long userId, String content, Long parentId) {
        String text = content == null ? "" : content.trim();
        if (text.isEmpty()) throw new RuntimeException("评论内容不能为空");
        if (text.length() > MAX_CONTENT_LENGTH) {
            throw new RuntimeException("评论内容不能超过 " + MAX_CONTENT_LENGTH + " 个字符");
        }

        Article article = articleRepository.findById(articleId)
                .filter(a -> !Boolean.TRUE.equals(a.getDeleted()) && a.getStatus() == ArticleStatus.PUBLISHED)
                .orElseThrow(() -> new RuntimeException("文章不存在或不可评论"));

        checkRateLimit(userId);

        Comment parent = null;
        if (parentId != null) {
            parent = commentRepository.findById(parentId)
                    .filter(c -> c.getStatus() == CommentStatus.APPROVED
                            || c.getStatus() == CommentStatus.PENDING)
                    .orElseThrow(() -> new RuntimeException("回复的评论不存在"));
            if (!parent.getArticleId().equals(articleId)) {
                throw new RuntimeException("回复的评论不属于当前文章");
            }
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("用户不存在"));
        // 文章作者与管理员免审；普通用户命中敏感词/垃圾特征时进入待审核
        boolean privileged = user.getRole() == User.Role.ADMIN || article.getUserId().equals(userId);
        String violation = privileged ? null : detectViolation(text);

        Comment comment = new Comment();
        comment.setArticleId(articleId);
        comment.setUserId(userId);
        comment.setContent(text);
        comment.setParentId(parentId);
        comment.setCreateTime(LocalDateTime.now());
        comment.setStatus(violation == null ? CommentStatus.APPROVED : CommentStatus.PENDING);
        comment.setPinned(false);
        comment.setLikeCount(0);
        if (violation != null) comment.setReviewReason(violation);
        comment = commentRepository.save(comment);
        comment.setUsername(user.getNickname());

        clearArticleCommentCache(articleId);

        // 通知持久化：与评论同事务，避免“评论成功但通知丢失”
        if (parent != null) {
            notificationService.notifyReply(articleId, parent.getUserId(), userId, text);
        }
        if (comment.getStatus() == CommentStatus.APPROVED) {
            notificationService.notifyComment(articleId, article.getUserId(), userId, text);
            sendRealtimeComment(articleId, article.getUserId(), userId, text);
        } else {
            notificationService.notifyPendingComment(articleId, article.getUserId(), userId, text);
        }
        return comment;
    }

    // ==================== 查询 ====================

    @Override
    @SuppressWarnings("unchecked")
    public List<Comment> getCommentsByArticleId(Long articleId) {
        String key = BlogCacheConstants.COMMENT_ARTICLE_KEY + articleId;
        Object cacheObj = redisUtil.get(key);

        if (cacheObj instanceof List) {
            List<Comment> cached = (List<Comment>) cacheObj;
            if (cached.isEmpty() || cached.get(0).getUsername() != null) {
                return cached;
            }
            fillUsernames(cached);
            redisUtil.set(key, cached, BlogCacheConstants.COMMENT_CACHE_EXPIRE);
            return cached;
        }

        List<Comment> comments = commentRepository
                .findByArticleIdAndStatusOrderByPinnedDescCreateTimeDesc(articleId, CommentStatus.APPROVED);
        fillUsernames(comments);
        fillReplyCounts(articleId, comments);
        redisUtil.set(key, comments, BlogCacheConstants.COMMENT_CACHE_EXPIRE);
        return comments;
    }

    @Override
    public PageResult<Comment> getCommentsPage(Long articleId, String sort, int page, int size, Long currentUserId) {
        Sort pageSort = "HOT".equalsIgnoreCase(sort)
                ? Sort.by(Sort.Order.desc("pinned"), Sort.Order.desc("likeCount"), Sort.Order.desc("createTime"))
                : Sort.by(Sort.Order.desc("pinned"), Sort.Order.desc("createTime"));
        Page<Comment> result = commentRepository.findByArticleIdAndStatus(
                articleId, CommentStatus.APPROVED, PageRequest.of(Math.max(page, 0), clampSize(size), pageSort));

        List<Comment> items = result.getContent();
        fillUsernames(items);
        fillReplyCounts(articleId, items);
        fillLiked(items, currentUserId);
        return PageResult.of(result);
    }

    @Override
    public PageResult<Comment> getMyComments(Long userId, int page, int size) {
        Page<Comment> result = commentRepository.findByUserIdOrderByCreateTimeDesc(
                userId, PageRequest.of(Math.max(page, 0), clampSize(size)));

        fillArticleTitles(result.getContent());
        return PageResult.of(result);
    }

    @Override
    public PageResult<Comment> adminPage(CommentStatus status, Long articleId, String keyword,
                                         int page, int size) {
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        Page<Comment> result = commentRepository.searchForAdmin(status, articleId, kw,
                PageRequest.of(Math.max(page, 0), clampSize(size)));

        List<Comment> items = result.getContent();
        fillUsernames(items);
        fillArticleTitles(items);
        return PageResult.of(result);
    }

    @Override
    public PageResult<Comment> authorPage(Long authorId, CommentStatus status, int page, int size) {
        Page<Comment> result = commentRepository.searchForArticleAuthor(authorId, status,
                PageRequest.of(Math.max(page, 0), clampSize(size)));

        List<Comment> items = result.getContent();
        fillUsernames(items);
        fillArticleTitles(items);
        return PageResult.of(result);
    }

    private void fillArticleTitles(List<Comment> items) {
        Set<Long> articleIds = items.stream().map(Comment::getArticleId).collect(Collectors.toSet());
        Map<Long, String> titles = articleRepository.findAllById(articleIds).stream()
                .collect(Collectors.toMap(Article::getId, Article::getTitle, (a, b) -> a));
        items.forEach(c -> c.setArticleTitle(titles.getOrDefault(c.getArticleId(), "文章已删除")));
    }

    // ==================== 删除与审核 ====================

    @Override
    @Transactional
    public void deleteComment(Long id, Long operatorUserId, String reason) {
        Comment comment = commentRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("评论不存在"));
        Article article = articleRepository.findById(comment.getArticleId()).orElse(null);
        User operator = userRepository.findById(operatorUserId)
                .orElseThrow(() -> new RuntimeException("用户不存在"));

        boolean admin = operator.getRole() == User.Role.ADMIN;
        boolean owner = comment.getUserId().equals(operatorUserId);
        boolean articleAuthor = article != null && article.getUserId().equals(operatorUserId);
        if (!admin && !owner && !articleAuthor) {
            throw new RuntimeException("无权删除该评论");
        }
        softDelete(comment, operatorUserId, reason);
    }

    @Override
    @Transactional
    public void deleteCommentsByArticleId(Long articleId, Long operatorUserId) {
        Article article = articleRepository.findById(articleId)
                .orElseThrow(() -> new RuntimeException("文章不存在"));
        User operator = userRepository.findById(operatorUserId)
                .orElseThrow(() -> new RuntimeException("用户不存在"));
        if (operator.getRole() != User.Role.ADMIN && !article.getUserId().equals(operatorUserId)) {
            throw new RuntimeException("无权删除该文章下的评论");
        }
        for (Comment comment : commentRepository.findByArticleIdOrderByCreateTimeDesc(articleId)) {
            if (comment.getStatus() != CommentStatus.DELETED) {
                softDelete(comment, operatorUserId, "文章作者批量删除评论");
            }
        }
        clearArticleCommentCache(articleId);
    }

    @Override
    @Transactional
    public void deleteByModerator(Long id, Long operatorUserId, String reason) {
        Comment comment = commentRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("评论不存在"));
        softDelete(comment, operatorUserId, reason);
    }

    @Override
    @Transactional
    public void hideByModerator(Long id, Long operatorUserId, String reason) {
        Comment comment = commentRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("评论不存在"));
        comment.setStatus(CommentStatus.PENDING);
        comment.setReviewReason(reason);
        comment.setReviewedBy(operatorUserId);
        comment.setReviewTime(LocalDateTime.now());
        commentRepository.save(comment);
        clearArticleCommentCache(comment.getArticleId());
    }

    @Override
    @Transactional
    public void approve(Long id, Long reviewerId) {
        Comment comment = commentRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("评论不存在"));
        if (comment.getStatus() == CommentStatus.DELETED) {
            throw new RuntimeException("已删除的评论不能审核");
        }
        comment.setStatus(CommentStatus.APPROVED);
        comment.setReviewReason(null);
        comment.setReviewedBy(reviewerId);
        comment.setReviewTime(LocalDateTime.now());
        commentRepository.save(comment);
        clearArticleCommentCache(comment.getArticleId());
    }

    @Override
    @Transactional
    public void reject(Long id, Long reviewerId, String reason) {
        String text = reason == null ? "" : reason.trim();
        if (text.isEmpty()) throw new RuntimeException("请填写拒绝原因");
        Comment comment = commentRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("评论不存在"));
        if (comment.getStatus() == CommentStatus.DELETED) {
            throw new RuntimeException("已删除的评论不能审核");
        }
        comment.setStatus(CommentStatus.REJECTED);
        comment.setReviewReason(text);
        comment.setReviewedBy(reviewerId);
        comment.setReviewTime(LocalDateTime.now());
        commentRepository.save(comment);
        clearArticleCommentCache(comment.getArticleId());
        // 审核结果通知评论者，便于其在“我的评论”中了解原因
        notificationService.notifySystem(comment.getUserId(), "你的评论未通过审核", text, null, null);
    }

    @Override
    @Transactional
    public void updatePinned(Long id, boolean pinned) {
        Comment comment = commentRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("评论不存在"));
        if (comment.getStatus() != CommentStatus.APPROVED) {
            throw new RuntimeException("只有审核通过的评论可以置顶");
        }
        comment.setPinned(pinned);
        commentRepository.save(comment);
        clearArticleCommentCache(comment.getArticleId());
    }

    @Override
    @Transactional
    public Comment toggleLike(Long commentId, Long userId) {
        Comment comment = commentRepository.findById(commentId)
                .filter(c -> c.getStatus() == CommentStatus.APPROVED)
                .orElseThrow(() -> new RuntimeException("评论不存在"));

        CommentLike existing = commentLikeRepository.findByUserIdAndCommentId(userId, commentId).orElse(null);
        int current = comment.getLikeCount() == null ? 0 : comment.getLikeCount();
        boolean liked;
        if (existing != null) {
            commentLikeRepository.delete(existing);
            commentRepository.incrementLikeCount(commentId, -1);
            liked = false;
            comment.setLikeCount(Math.max(0, current - 1));
        } else {
            CommentLike like = new CommentLike();
            like.setUserId(userId);
            like.setCommentId(commentId);
            like.setCreateTime(LocalDateTime.now());
            commentLikeRepository.save(like);
            commentRepository.incrementLikeCount(commentId, 1);
            liked = true;
            comment.setLikeCount(current + 1);
        }
        comment.setLiked(liked);
        clearArticleCommentCache(comment.getArticleId());
        return comment;
    }

    // ==================== 内部方法 ====================

    private void softDelete(Comment comment, Long operatorUserId, String reason) {
        if (comment.getStatus() == CommentStatus.DELETED) return;
        comment.setStatus(CommentStatus.DELETED);
        comment.setDeleteReason(truncate(reason));
        comment.setDeletedBy(operatorUserId);
        commentRepository.save(comment);

        // 级联删除回复，避免出现“父评论已删除但回复仍展示”
        for (Comment reply : commentRepository.findByParentId(comment.getId())) {
            if (reply.getStatus() != CommentStatus.DELETED) {
                reply.setStatus(CommentStatus.DELETED);
                reply.setDeleteReason("父评论已删除");
                reply.setDeletedBy(operatorUserId);
                commentRepository.save(reply);
            }
        }
        clearArticleCommentCache(comment.getArticleId());
    }

    private void checkRateLimit(Long userId) {
        String key = BlogCacheConstants.COMMENT_RATE_KEY + userId;
        Long count;
        try {
            count = redisUtil.increment(key);
            if (count != null && count == 1L) {
                redisUtil.expire(key, 60, TimeUnit.SECONDS);
            }
        } catch (Exception e) {
            // Redis 故障时降级放行，评论主流程优先
            log.warn("评论频率限制不可用, userId={}", userId, e);
            return;
        }
        if (count != null && count > RATE_LIMIT_PER_MINUTE) {
            throw new RuntimeException("评论太频繁，请稍后再试");
        }
    }

    private String detectViolation(String content) {
        String lower = content.toLowerCase();
        for (String word : SENSITIVE_WORDS) {
            if (lower.contains(word)) return "包含敏感词，等待审核";
        }
        int links = 0;
        var matcher = LINK_PATTERN.matcher(content);
        while (matcher.find()) links++;
        if (links > MAX_LINKS) return "疑似垃圾评论：包含多个链接";
        if (REPEATED_CHAR.matcher(content).find()) return "疑似垃圾评论：重复内容";
        if (content.length() < 2) return "内容过短，等待审核";
        return null;
    }

    private void sendRealtimeComment(Long articleId, Long authorId, Long commentUserId, String content) {
        try {
            CommentNotifyMessage msg = new CommentNotifyMessage();
            msg.setArticleId(articleId);
            msg.setAuthorId(authorId);
            msg.setCommentUserId(commentUserId);
            msg.setCommentContent(content);
            msg.setTimestamp(System.currentTimeMillis());
            rabbitTemplate.convertAndSend(
                    RabbitMQConfig.COMMENT_EXCHANGE,
                    RabbitMQConfig.COMMENT_ROUTING_KEY,
                    msg
            );
        } catch (Exception e) {
            // MQ 不可用时仅丢失实时推送，评论与通知已落库
            log.warn("发送评论实时通知失败, articleId={}, userId={}", articleId, commentUserId, e);
        }
    }

    private void clearArticleCommentCache(Long articleId) {
        try {
            redisUtil.delete(BlogCacheConstants.COMMENT_ARTICLE_KEY + articleId);
        } catch (Exception e) {
            log.warn("清理评论缓存失败, articleId={}", articleId, e);
        }
    }

    private void fillUsernames(List<Comment> comments) {
        if (comments == null || comments.isEmpty()) return;
        Set<Long> userIds = comments.stream().map(Comment::getUserId).collect(Collectors.toSet());
        Map<Long, String> nicknameMap = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getNickname, (a, b) -> a));
        comments.forEach(c -> c.setUsername(nicknameMap.getOrDefault(c.getUserId(), "用户")));
    }

    private void fillReplyCounts(Long articleId, List<Comment> comments) {
        if (comments == null || comments.isEmpty()) return;
        Map<Long, Integer> counts = new HashMap<>();
        for (Object[] row : commentRepository.countRepliesGrouped(articleId, CommentStatus.APPROVED)) {
            if (row[0] == null) continue;
            counts.put(((Number) row[0]).longValue(), ((Number) row[1]).intValue());
        }
        comments.forEach(c -> c.setReplyCount(counts.getOrDefault(c.getId(), 0)));
    }

    private void fillLiked(List<Comment> comments, Long currentUserId) {
        if (currentUserId == null || comments == null || comments.isEmpty()) return;
        Set<Long> ids = comments.stream().map(Comment::getId).collect(Collectors.toCollection(HashSet::new));
        Set<Long> likedIds = commentLikeRepository.findByUserIdAndCommentIdIn(currentUserId, ids).stream()
                .map(CommentLike::getCommentId)
                .collect(Collectors.toSet());
        comments.forEach(c -> c.setLiked(likedIds.contains(c.getId())));
    }

    private String truncate(String reason) {
        if (reason == null) return null;
        String text = reason.trim();
        if (text.isEmpty()) return null;
        return text.length() <= 500 ? text : text.substring(0, 500);
    }

    private int clampSize(int size) {
        if (size <= 0) return 20;
        return Math.min(size, 50);
    }
}
