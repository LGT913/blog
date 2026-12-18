package com.blog.blog.common.result;

import org.slf4j.MDC;

public class Result<T> {
    private Integer code;
    private String message;
    private T data;

    /** 请求链路标识，与日志中的 traceId 一致，便于用户反馈问题时定位 */
    private String traceId;

    // 核心：私有构造，禁止外部直接 new
    private Result(Integer code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
        this.traceId = MDC.get("traceId");
    }

    // 响应成功，携带数据
    public static <T> Result<T> success(T data) {
        return new Result<>(200, "操作成功", data);
    }
    // 响应成功，无返回数据
    public static <T> Result<T> success() {
        return new Result<>(200, "操作成功", null);
    }

    // 失败：默认500，自定义提示
    public static <T> Result<T> error(String message) {
        return new Result<>(500, message, null);
    }
    // 失败：自定义状态码 + 提示（401/403/自定义业务码）
    public static <T> Result<T> error(Integer code, String message) {
        return new Result<>(code, message, null);
    }

    // getter 必须保留，JSON序列化需要
    public Integer getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public T getData() {
        return data;
    }

    public String getTraceId() {
        return traceId;
    }
}