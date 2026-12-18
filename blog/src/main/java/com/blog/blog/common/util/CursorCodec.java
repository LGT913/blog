package com.blog.blog.common.util;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Base64;

/**
 * 文章游标编解码。
 * <p>
 * 游标只承载"上一页最后一条的排序键"（publishTime + id），前端不解析、只原样回传。
 * 使用 ISO 时间字符串而非时间戳，避免 datetime(6) 的微秒精度在时区/单位换算中被截断，
 * 造成翻页时漏文章或重复文章；版本前缀用于排序规则升级后拒绝旧游标。
 */
public final class CursorCodec {

    /** 游标格式版本：排序规则变更时递增，旧游标会被拒绝而不是返回错误页 */
    private static final String VERSION = "v1";
    private static final String FIELD_SEPARATOR = "|";
    /** 防御异常输入，正常游标长度远小于该值 */
    private static final int MAX_CURSOR_LENGTH = 256;

    private CursorCodec() {
    }

    /**
     * 将排序键编码为不透明游标。
     */
    public static String encode(LocalDateTime publishTime, Long id) {
        if (publishTime == null || id == null) {
            throw new IllegalArgumentException("游标排序键不能为空");
        }
        String raw = VERSION + FIELD_SEPARATOR + publishTime + FIELD_SEPARATOR + id;
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 解析游标；格式非法、版本不匹配或内容被篡改时抛出 {@link IllegalArgumentException}（统一返回 400）。
     */
    public static Cursor decode(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            throw new IllegalArgumentException("游标不能为空");
        }
        if (cursor.length() > MAX_CURSOR_LENGTH) {
            throw new IllegalArgumentException("游标长度超出限制");
        }

        String raw;
        try {
            raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("游标格式非法");
        }

        String[] parts = raw.split("\\" + FIELD_SEPARATOR, -1);
        if (parts.length != 3) {
            throw new IllegalArgumentException("游标格式非法");
        }
        if (!VERSION.equals(parts[0])) {
            throw new IllegalArgumentException("游标版本已失效，请重新加载列表");
        }

        LocalDateTime publishTime;
        try {
            publishTime = LocalDateTime.parse(parts[1]);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("游标时间格式非法");
        }

        long id;
        try {
            id = Long.parseLong(parts[2]);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("游标标识非法");
        }
        if (id <= 0) {
            throw new IllegalArgumentException("游标标识非法");
        }
        return new Cursor(publishTime, id);
    }

    /** 游标解析结果：上一页最后一条的排序键 */
    public record Cursor(LocalDateTime publishTime, long id) {
    }
}
