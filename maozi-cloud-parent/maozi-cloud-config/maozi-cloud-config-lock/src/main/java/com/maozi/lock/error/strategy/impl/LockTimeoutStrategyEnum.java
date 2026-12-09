package com.maozi.lock.error.strategy.impl;

import com.maozi.common.result.error.code.ErrorCode;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import com.maozi.lock.error.strategy.LockTimeoutHandler;
import com.maozi.lock.lock.Lock;

import java.util.concurrent.TimeUnit;

/**
 * 加锁超时策略枚举
 * <p>
 * 实现 {@link LockTimeoutHandler}，提供快速失败与指数退避持续重试两种内置策略。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public enum LockTimeoutStrategyEnum implements LockTimeoutHandler {

    /** 快速失败：直接抛出限流异常 */
    FAIL_FAST {

        /**
         * 直接抛出限流异常
         *
         * @param key 锁键
         * @param waitTime 等待时间（秒）
         * @param leaseTime 持有时间（秒）
         * @param lock 锁实例
         * @throws BusinessResultException 始终抛出限流异常
         */
        @Override
        public void handle(String key, long waitTime, long leaseTime, Lock lock) {
            ErrorCode errorCode = SystemErrorCode.CURRENT_LIMITING_ERROR;
            throw new BusinessResultException(errorCode).setHttpCode(errorCode.getCode());
        }

    },

    /** 持续获取：指数退避重试加锁，间隔超过上限后抛出限流异常 */
    KEEP_ACQUIRE {

        /** 初始重试间隔（毫秒） */
        private static final long DEFAULT_INTERVAL = 100L;

        /** 最大重试间隔上限（3 分钟，单位毫秒），超过后停止重试 */
        private static final long DEFAULT_MAX_INTERVAL = 3L * 60L * 1000L;

        /**
         * 以指数退避方式持续重试获取锁，间隔超过上限或等待被中断时抛出限流异常
         *
         * @param key 锁键
         * @param waitTime 等待时间（秒）
         * @param leaseTime 持有时间（秒）
         * @param lock 锁实例
         * @throws BusinessResultException 重试间隔超过上限或等待被中断时抛出
         */
        @Override
        public void handle(String key, long waitTime, long leaseTime, Lock lock) {

            long interval = DEFAULT_INTERVAL;

            // 持续重试获取锁，直到成功或间隔超过上限
            while (!lock.lock(key, waitTime, leaseTime)) {

                // 重试间隔超过上限，停止重试并抛出限流异常
                if (interval > DEFAULT_MAX_INTERVAL) {
                    ErrorCode errorCode = SystemErrorCode.CURRENT_LIMITING_ERROR;
                    throw new BusinessResultException(errorCode).setHttpCode(errorCode.getCode());
                }

                try {
                    TimeUnit.MILLISECONDS.sleep(interval);
                } catch (InterruptedException e) {
                    // 等待被中断时恢复中断标记，终止重试并抛出限流异常
                    Thread.currentThread().interrupt();
                    ErrorCode errorCode = SystemErrorCode.CURRENT_LIMITING_ERROR;
                    throw new BusinessResultException(errorCode, e).setHttpCode(errorCode.getCode());
                }

                // 指数退避：重试间隔翻倍
                interval <<= 1;

            }

        }

    }

}
