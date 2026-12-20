package com.maozi.dubbo.aop;

import com.maozi.common.LogUtils;
import com.maozi.common.ResultUtils;
import com.maozi.common.constant.LogTagConstants;
import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.context.ApplicationEnvironmentContext;
import com.maozi.common.enums.LogCommonTypeEnum;
import com.maozi.common.result.error.code.ErrorCode;
import com.maozi.common.result.error.code.SystemErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 远程调用异常处理切面
 * <p>
 * 拦截 RPC 接口层方法（匹配 {@code api.rpc} 包），抛出 {@link Exception} 时记录错误日志
 * 并返回统一的错误结果，避免常规异常向上层传播；JVM {@link Error} 不拦截、原样上抛。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
@Aspect
@Component
public class DubboInvokeErrorAop {

    /** 服务名在包路径中的段下标：com.maozi.{服务名}.{模块名}.{层级}.rpc.{类名} */
    private static final int SERVICE_NAME_SEGMENT_INDEX = 2;

    /** 包名分隔符切分模式（预编译） */
    private static final Pattern DOT_SPLIT_PATTERN = Pattern.compile("\\.");

    /** RPC 接口切点表达式 */
    private static final String RPC_POINT = ApplicationEnvironmentContext.PACKAGE_PREFIX
            + ".common.result.AbstractBaseResult "
            + ApplicationEnvironmentContext.PACKAGE_PREFIX
            + ".*.*.api.rpc..*.*(..)";

    /** 组合切点表达式 */
    private static final String POINT = "execution(" + RPC_POINT + ")";

    /** 结构化错误日志 Map 的初始容量 */
    private static final int LOG_MAP_INITIAL_CAPACITY = 16;

    /** 错误响应的异常提示文案 */
    private static final String EXCEPTION_MESSAGE = "服务调用失败";

    /**
     * 环绕通知，捕获远程调用异常
     *
     * @param proceedingJoinPoint AOP 连接点
     * @return 调用结果，异常时返回错误结果
     * @throws Throwable 包路径不符合约定或发生 JVM Error 时向上抛出原始异常
     */
    @Around(POINT)
    public Object doAround(ProceedingJoinPoint proceedingJoinPoint) throws Throwable {

        // 仅捕获 Exception，避免吞掉 JVM Error
        try {
            return proceedingJoinPoint.proceed();
        } catch (Exception e) {

            Signature signature = proceedingJoinPoint.getSignature();
            String declaringTypeName = signature.getDeclaringTypeName();

            // 按包路径约定提取服务名；段数不足时直接上抛原始异常，避免数组越界
            String[] remoteInvokeClassSplit = DOT_SPLIT_PATTERN
                    .split(declaringTypeName);

            if (remoteInvokeClassSplit.length <= SERVICE_NAME_SEGMENT_INDEX) {
                throw e;
            }

            String serviceName = remoteInvokeClassSplit[SERVICE_NAME_SEGMENT_INDEX];

            // 组装并输出结构化 RPC 错误日志
            Map<String, String> logs = new LinkedHashMap<>(LOG_MAP_INITIAL_CAPACITY);

            logs.put(LogTagConstants.TYPE, LogCommonTypeEnum.RPC.getDesc());
            logs.put(LogTagConstants.SERVICE_NAME, serviceName);
            logs.put(LogTagConstants.FUNCTION, declaringTypeName + SymbolConstants.COLON + signature.getName());
            logs.put(LogTagConstants.PARAM, Arrays.toString(proceedingJoinPoint.getArgs()));

            LogUtils.error(log, logs, e);

            // 封装统一 RPC 调用错误响应并设置系统错误 HTTP 状态码
            ErrorCode errorCode = SystemErrorCode.SYSTEM_ERROR;
            return ResultUtils.error(errorCode)
                    .setExceptionMessage(EXCEPTION_MESSAGE)
                    .setHttpCode(SystemErrorCode.SYSTEM_ERROR_DEFAULT_CODE);

        }

    }

}
