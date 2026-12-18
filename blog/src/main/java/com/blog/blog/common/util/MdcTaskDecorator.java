package com.blog.blog.common.util;

import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;

import java.util.Map;

/**
 * 异步任务 MDC 传递
 * 线程池复用线程时不会继承请求线程的 MDC，这里在执行前复制、执行后清理，
 * 保证异步日志仍能按 traceId 串联，也避免上一个任务的 traceId 串到下一个任务。
 */
public class MdcTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable runnable) {
        Map<String, String> context = MDC.getCopyOfContextMap();
        return () -> {
            try {
                if (context != null) {
                    MDC.setContextMap(context);
                }
                runnable.run();
            } finally {
                MDC.clear();
            }
        };
    }
}
