package com.maozi.lock.error.strategy.impl;

import com.maozi.common.result.error.code.ErrorCode;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import com.maozi.lock.error.strategy.UnLockTimeoutHandler;

/**
 * 解锁超时策略枚举
 * <p>
 * 实现 {@link UnLockTimeoutHandler}，提供忽略不处理与快速失败两种内置策略。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public enum UnLockTimeoutStrategyEnum implements UnLockTimeoutHandler {

    /** 无操作：解锁超时时忽略不处理 */
    NO_OPERATION {

        /**
         * 解锁超时时不执行任何操作
         */
        @Override
        public void handle() {
            // 忽略解锁超时
        }

    },

    /** 快速失败：抛出限流异常 */
    FAIL_FAST {

        /**
         * 抛出限流异常
         *
         * @throws BusinessResultException 始终抛出限流异常
         */
        @Override
        public void handle() {
            ErrorCode errorCode = SystemErrorCode.CURRENT_LIMITING_ERROR;
            throw new BusinessResultException(errorCode).setHttpCode(errorCode.getCode());
        }

    }

}
