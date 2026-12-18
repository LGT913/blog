package com.blog.blog.vo;

import lombok.Data;

import java.util.List;

/**
 * 游标分页结果。
 * <p>
 * 与 {@link PageResult} 并存：PageResult 继续服务页码分页（兼容现有前端），
 * 本对象只用于新的游标分页接口，额外返回下一页游标与是否还有更多数据。
 */
@Data
public class CursorPageResult<T> {

    /** 当前页数据 */
    private List<T> items;

    /** 下一页游标；为空表示已到末尾 */
    private String nextCursor;

    /** 是否还有下一页 */
    private boolean hasMore;

    public static <T> CursorPageResult<T> of(List<T> items, String nextCursor, boolean hasMore) {
        CursorPageResult<T> result = new CursorPageResult<>();
        result.setItems(items);
        result.setNextCursor(nextCursor);
        result.setHasMore(hasMore);
        return result;
    }

    public static <T> CursorPageResult<T> empty() {
        return of(List.of(), null, false);
    }
}
