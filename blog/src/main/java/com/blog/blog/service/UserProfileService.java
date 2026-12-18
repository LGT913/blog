package com.blog.blog.service;

import com.blog.blog.dto.PasswordChangeRequest;
import com.blog.blog.dto.ProfileUpdateRequest;
import com.blog.blog.entity.User;
import com.blog.blog.repository.UserRepository;
import com.blog.blog.vo.UserProfileVO;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.regex.Pattern;

/**
 * 个人资料与账号安全
 * 只处理允许用户自行修改的字段，角色与账号状态不在此处变更
 */
@Service
@RequiredArgsConstructor
public class UserProfileService {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final int NICKNAME_MAX_LENGTH = 30;
    private static final int BIO_MAX_LENGTH = 200;
    private static final int AVATAR_URL_MAX_LENGTH = 255;
    private static final int PASSWORD_MIN_LENGTH = 6;

    private final UserRepository userRepository;
    private final BCryptPasswordEncoder passwordEncoder;

    public UserProfileVO getProfile(Long userId) {
        return toVO(requireUser(userId));
    }

    @Transactional
    public UserProfileVO updateProfile(Long userId, ProfileUpdateRequest request) {
        if (request == null) throw new RuntimeException("请求数据不能为空");
        User user = requireUser(userId);

        String nickname = trim(request.getNickname());
        if (nickname.isEmpty()) throw new RuntimeException("昵称不能为空");
        if (nickname.length() > NICKNAME_MAX_LENGTH) {
            throw new RuntimeException("昵称不能超过 " + NICKNAME_MAX_LENGTH + " 个字符");
        }
        if (!nickname.equals(user.getNickname()) && userRepository.existsByNickname(nickname)) {
            throw new RuntimeException("昵称已被占用");
        }
        user.setNickname(nickname);

        String email = trim(request.getEmail());
        if (!email.isEmpty()) {
            if (!EMAIL_PATTERN.matcher(email).matches()) throw new RuntimeException("邮箱格式不正确");
            boolean taken = userRepository.findByEmail(email)
                    .filter(other -> !other.getId().equals(userId))
                    .isPresent();
            if (taken) throw new RuntimeException("邮箱已被占用");
        }
        user.setEmail(email.isEmpty() ? null : email);

        String avatarUrl = trim(request.getAvatarUrl());
        if (!avatarUrl.isEmpty()) {
            if (avatarUrl.length() > AVATAR_URL_MAX_LENGTH) {
                throw new RuntimeException("头像地址过长");
            }
            if (!avatarUrl.startsWith("http://") && !avatarUrl.startsWith("https://")) {
                throw new RuntimeException("头像地址必须是 http(s) 链接");
            }
        }
        user.setAvatarUrl(avatarUrl.isEmpty() ? null : avatarUrl);

        String bio = trim(request.getBio());
        if (bio.length() > BIO_MAX_LENGTH) {
            throw new RuntimeException("个人简介不能超过 " + BIO_MAX_LENGTH + " 个字符");
        }
        user.setBio(bio.isEmpty() ? null : bio);

        userRepository.save(user);
        return toVO(user);
    }

    @Transactional
    public void changePassword(Long userId, PasswordChangeRequest request) {
        if (request == null) throw new RuntimeException("请求数据不能为空");
        String oldPassword = request.getOldPassword();
        String newPassword = request.getNewPassword();
        if (oldPassword == null || oldPassword.isEmpty()) throw new RuntimeException("请输入原密码");
        if (newPassword == null || newPassword.length() < PASSWORD_MIN_LENGTH) {
            throw new RuntimeException("新密码长度不能少于 " + PASSWORD_MIN_LENGTH + " 位");
        }
        if (newPassword.equals(oldPassword)) throw new RuntimeException("新密码不能与原密码相同");

        User user = requireUser(userId);
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new RuntimeException("原密码不正确");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    private User requireUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("用户不存在"));
    }

    /** 转换为不含密码哈希的用户视图，登录/注册响应复用，避免直接序列化实体 */
    public UserProfileVO toVO(User user) {
        UserProfileVO vo = new UserProfileVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setEmail(user.getEmail());
        vo.setAvatarUrl(user.getAvatarUrl());
        vo.setBio(user.getBio());
        vo.setRole(user.getRole() == null ? null : user.getRole().name());
        vo.setEnabled(user.getEnabled());
        vo.setCreateTime(user.getCreateTime());
        return vo;
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
