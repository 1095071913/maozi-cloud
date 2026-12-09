/*
 * Copyright 1999-2018 Alibaba Group Holding Ltd.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.alibaba.csp.sentinel.dashboard.util;

import com.alibaba.csp.sentinel.concurrent.NamedThreadFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

/**
 * 处理 {@link CompletableFuture} 的工具类。
 *
 * @author Eric Zhao
 * @date 2026/11/22
 * @since 1.4.1
 */
public final class AsyncUtils {

    /** 等待异步结果失败时使用的日志记录器。 */
    private static final Logger LOG = LoggerFactory.getLogger(AsyncUtils.class);

    /** 等待单个异步结果的超时时间（秒）。 */
    private static final long GET_VALUE_TIMEOUT_SECONDS = 10L;

    /** 等待异步结果失败时的统一错误日志文案。 */
    private static final String GET_VALUE_FAILED_MSG = "getValue for async result failed";

    /** 异步超时调度器（单守护线程，不阻止 JVM 退出；取消任务即时移除，防止队列堆积）。 */
    private static final ScheduledThreadPoolExecutor TIMEOUT_SCHEDULER = createTimeoutScheduler();

    /** 私有构造方法，防止实例化。 */
    private AsyncUtils() {}

    /**
     * 创建并配置异步超时调度器。
     *
     * @return 配置完成的异步超时调度器
     */
    private static ScheduledThreadPoolExecutor createTimeoutScheduler() {
        ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(
                1, new NamedThreadFactory("sentinel-async-timeout", true));
        scheduler.setRemoveOnCancelPolicy(true);
        return scheduler;
    }

    /**
     * 返回一个以给定异常完成的失败 Future。
     *
     * @param ex  失败异常
     * @param <R> 结果类型
     * @return 已异常完成的 CompletableFuture
     */
    public static <R> CompletableFuture<R> newFailedFuture(Throwable ex) {
        CompletableFuture<R> future = new CompletableFuture<>();
        future.completeExceptionally(ex);
        return future;
    }

    /**
     * 将给定 Future 列表合并为一个 Future：全部成功完成时以非空结果列表完成，
     * 任一 Future 失败时以异常完成。
     *
     * @param futures 待合并的异步任务列表
     * @param <R>     结果类型
     * @return 合并后的异步任务
     */
    public static <R> CompletableFuture<List<R>> sequenceFuture(List<CompletableFuture<R>> futures) {
        return CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
                .thenApply(v -> futures.stream()
                        .map(AsyncUtils::getValue)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toList())
                );
    }

    /**
     * 合并给定 Future 列表并忽略失败：为每个 Future 附加 10 秒非阻塞超时与异常兜底，
     * 等待全部完成后返回成功 Future 的非空结果列表。
     *
     * @param futures 待合并的异步任务列表
     * @param <R>     结果类型
     * @return 仅包含成功非空结果的异步任务
     */
    public static <R> CompletableFuture<List<R>> sequenceSuccessFuture(List<CompletableFuture<R>> futures) {
        List<CompletableFuture<R>> safeFutures = new ArrayList<>(futures.size());
        for (CompletableFuture<R> future : futures) {
            safeFutures.add(withTimeoutFallback(future));
        }
        return CompletableFuture.allOf(safeFutures.toArray(new CompletableFuture[0]))
                .thenApply(v -> safeFutures.stream()
                        .map(CompletableFuture::join)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toList())
                );
    }

    /**
     * 为单个 Future 附加非阻塞超时与异常兜底（兼容 JDK 8，不占用公共线程池阻塞等待）。
     *
     * @param future 原始异步任务
     * @param <R>    结果类型
     * @return 带超时保护且失败时返回 null 的异步任务
     */
    private static <R> CompletableFuture<R> withTimeoutFallback(CompletableFuture<R> future) {
        CompletableFuture<R> resultFuture = new CompletableFuture<>();
        ScheduledFuture<?> timeoutTask = TIMEOUT_SCHEDULER.schedule(
                () -> resultFuture.completeExceptionally(
                        new TimeoutException("Async operation timed out after " + GET_VALUE_TIMEOUT_SECONDS + "s")),
                GET_VALUE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        future.whenComplete((value, ex) -> {
            timeoutTask.cancel(false);
            if (ex != null) {
                resultFuture.completeExceptionally(ex);
            } else {
                resultFuture.complete(value);
            }
        });
        return resultFuture.exceptionally(ex -> {
            LOG.error(GET_VALUE_FAILED_MSG, ex);
            return null;
        });
    }

    /**
     * 最多等待 10 秒获取给定 Future 的结果，等待或 Future 失败时
     * 返回 null 并记录错误日志。
     *
     * @param future 异步任务
     * @param <T>    结果类型
     * @return 任务结果，失败或超时返回 null
     */
    public static <T> T getValue(CompletableFuture<T> future) {
        try {
            return future.get(GET_VALUE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            LOG.error(GET_VALUE_FAILED_MSG, ex);
        } catch (ExecutionException | TimeoutException ex) {
            LOG.error(GET_VALUE_FAILED_MSG, ex);
        }
        return null;
    }

    /**
     * 判断 Future 是否已完成且正常完成（非异常完成、非取消）。
     *
     * @param future 异步任务
     * @return 已正常完成返回 true
     */
    public static boolean isSuccessFuture(CompletableFuture<?> future) {
        return future.isDone() && !future.isCompletedExceptionally() && !future.isCancelled();
    }
}
