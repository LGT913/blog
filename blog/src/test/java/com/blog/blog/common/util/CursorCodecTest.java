package com.blog.blog.common.util;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 游标编解码回归测试
 * 重点验证：微秒精度不丢失（否则翻页会漏文章或重复文章）、非法输入统一抛 IllegalArgumentException
 */
class CursorCodecTest {

    @Test
    void encodeDecodeKeepsMicrosecondPrecision() {
        LocalDateTime publishTime = LocalDateTime.of(2026, 12, 18, 10, 20, 30, 123_456_000);

        String cursor = CursorCodec.encode(publishTime, 42L);
        CursorCodec.Cursor decoded = CursorCodec.decode(cursor);

        assertEquals(publishTime, decoded.publishTime());
        assertEquals(42L, decoded.id());
    }

    @Test
    void blankCursorIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> CursorCodec.decode(" "));
    }

    @Test
    void malformedCursorIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> CursorCodec.decode("not-a-cursor"));
    }

    @Test
    void unsupportedVersionIsRejected() {
        String raw = "v9|2026-12-18T10:00:00|1";
        String cursor = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        assertThrows(IllegalArgumentException.class, () -> CursorCodec.decode(cursor));
    }

    @Test
    void nonPositiveIdIsRejected() {
        String raw = "v1|2026-12-18T10:00:00|0";
        String cursor = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        assertThrows(IllegalArgumentException.class, () -> CursorCodec.decode(cursor));
    }
}
