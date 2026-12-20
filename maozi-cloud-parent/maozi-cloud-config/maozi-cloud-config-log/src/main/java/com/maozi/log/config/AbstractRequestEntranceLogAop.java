package com.maozi.log.config;

import com.maozi.common.EnvironmentUtils;
import com.maozi.common.LogUtils;
import com.maozi.common.ObjectUtils;
import com.maozi.common.ResultUtils;
import com.maozi.common.constant.LogTagConstants;
import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.context.CurrentUserInfoContext;
import com.maozi.common.context.PassThroughExceptionContainer;
import com.maozi.common.context.SqlLogContext;
import com.maozi.common.dto.CurrentUserInfoDTO;
import com.maozi.common.enums.EnvironmentTypeEnum;
import com.maozi.common.enums.LogCommonTypeEnum;
import com.maozi.common.result.AbstractBaseResult;
import com.maozi.common.result.error.ErrorResult;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 请求入口日志切面抽象基类
 * <p>
 * 统一拦截接口入口请求，记录请求/响应与分级异常日志（非生产环境记录入参）；
 * 命中 {@link PassThroughExceptionContainer} 的异常原样上抛。
 * 子类需提供切点绑定、{@link #getType()} 日志类型及 {@link #getLocalHost()} 来源地址。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
@Order(AbstractRequestEntranceLogAop.ASPECT_ORDER)
public abstract class AbstractRequestEntranceLogAop {

    /** 切面执行顺序：排在最高优先级之后第 1 位，确保包覆业务切面（如分布式锁切面） */
    protected static final int ASPECT_ORDER = Ordered.HIGHEST_PRECEDENCE + 1;

    /** 入口日志 Map 的初始容量 */
    private static final int LOG_MAP_INITIAL_CAPACITY = 16;

    /**
     * 环绕通知：记录请求日志、执行业务逻辑并记录响应日志
     * <p>
     * 业务异常与系统异常捕获后转换为统一错误结果返回；容器中注册的透传异常与
     * Error 记录日志后原样上抛；finally 块中采集并清理 SQL 日志后按结果分类输出。
     * </p>
     *
     * @param proceedingJoinPoint AOP 连接点
     * @return 业务方法执行结果或统一错误结果
     * @throws Throwable 仅透传异常与 Error 原样上抛，交由对应框架处理
     */
    protected Object doAround(ProceedingJoinPoint proceedingJoinPoint) throws Throwable {

        Map<String, String> logs = requestLog(proceedingJoinPoint);

        Object resultData = null;
        Throwable ex = null;

        // 透传异常与 Error 是否已在 catch 分支输出日志，为 true 时 finally 不再输出，避免误记为成功
        boolean loggedInCatch = false;

        String param = null;
        if (EnvironmentUtils.notEnvironment(EnvironmentTypeEnum.PROD)) {
            param = Arrays.toString(proceedingJoinPoint.getArgs());
        }
        
        try {
            
            resultData = proceedingJoinPoint.proceed();

            // 非生产环境记录入参，便于排查问题
            if (ObjectUtils.isNotNull(param)) {
                logs.put(LogTagConstants.PARAM, param);
            }

        } catch (BusinessResultException businessResultException) {
            // 业务异常：转换为业务错误结果，由 finally 按 warn 级别记录
            resultData = businessResultException.getErrorResult();

        } catch (Throwable e) {

            // 虚拟机级 Error：记录请求参数与异常后原样上抛，不转换为错误结果
            if (e instanceof Error) {
                if(ObjectUtils.isNull(param)) {
                    param = Arrays.toString(proceedingJoinPoint.getArgs());
                }
                logs.put(LogTagConstants.PARAM, param);
                LogUtils.error(log, logs, e);
                loggedInCatch = true;
                throw e;
            }

            // 透传异常（如权限拒绝异常）：记录 warn 日志后原样上抛，交由对应框架处理
            if (PassThroughExceptionContainer.contains(e)) {
                log.warn(LogUtils.convertLog(logs), e);
                loggedInCatch = true;
                throw e;
            }

            // 暂存系统异常，交由 finally 统一输出 error 日志
            ex = e;

            // 构建系统级错误响应并补充入参及当前用户 ID
            resultData = ResultUtils.error(SystemErrorCode.SYSTEM_ERROR)
                    .setHttpCode(SystemErrorCode.SYSTEM_ERROR_DEFAULT_CODE);

            // 系统异常无论环境均记录入参；非生产环境复用前置计算结果，避免重复调用
            if (ObjectUtils.isNull(param)) {
                param = Arrays.toString(proceedingJoinPoint.getArgs());
            }
            logs.put(LogTagConstants.PARAM, param);

            Long userId = CurrentUserInfoContext.CONTEXT.get(CurrentUserInfoDTO::getUserId);
            if (ObjectUtils.isNotNull(userId)) {
                logs.put(LogTagConstants.ERROR_USER, userId.toString());
            }

        } finally {

            // 采集并清理本次请求的 SQL 日志，避免线程复用时污染后续请求
            StringBuilder sqlLog = SqlLogContext.CONTEXT.get();
            if (ObjectUtils.isNotNull(sqlLog)) {
                logs.put(LogTagConstants.SQL, sqlLog.toString());
                SqlLogContext.CONTEXT.remove();
            }

            // 透传异常与 Error 已在 catch 分支记录日志，此处不再重复输出
            if (!loggedInCatch) {
                outputResultLog(resultData, logs, ex);
            }

        }

        return resultData;

    }

    /**
     * 按请求结果分类输出日志
     * <p>
     * 结果为框架统一响应且失败时，业务错误使用 warn 级别、系统错误使用 error 级别（附异常堆栈）；
     * 其余情况视为请求成功，记录 info 级别日志。
     * </p>
     *
     * @param resultData 请求结果（可能为 null）
     * @param logs 日志信息集合
     * @param ex 捕获到的异常引用，无异常时为 null
     */
    private void outputResultLog(Object resultData, Map<String, String> logs, Throwable ex) {

        // 判断结果是否为框架统一响应类型且请求失败（业务或系统错误）
        if (resultData instanceof AbstractBaseResult<?> result && !result.isSuccess()) {

            // 判空防御：非 ErrorResult 子类可能返回 null
            ErrorResult<?> errorResult = result.getErrorResult();
            // 业务错误使用 warn 级别，系统错误（含缺少错误详情的场景）使用 error 级别
            if (ObjectUtils.isNotNull(errorResult) && errorResult.autoIdentifyHttpCode().isBusinessError()) {
                LogUtils.warn(log, logs);
            } else {
                LogUtils.error(log, logs, ex);
            }

        } else {
            // 请求成功，记录 info 级别日志
            LogUtils.info(log, logs);
        }

    }

    /**
     * 构建初始入口日志字段
     *
     * @param proceedingJoinPoint AOP 连接点
     * @return 日志字段集合
     */
    private Map<String, String> requestLog(ProceedingJoinPoint proceedingJoinPoint) {

        Map<String, String> logs = new LinkedHashMap<>(LOG_MAP_INITIAL_CAPACITY);

        // 记录请求类型标识（WEB 或 RPC）
        logs.put(LogTagConstants.TYPE, getType().getDesc());

        // 记录来源地址：HTTP 请求取客户端真实 IP，RPC 调用取当前服务地址
        logs.put(LogTagConstants.IP, getLocalHost());

        // 子类追加的专属日志字段（如 HTTP 请求的完整 URL）
        requestLog(logs);

        Signature signature = proceedingJoinPoint.getSignature();

        // 记录被调用的方法全路径，格式为 "类全限定名:方法名"
        logs.put(LogTagConstants.FUNCTION, signature.getDeclaringTypeName()
                + SymbolConstants.COLON + signature.getName());

        return logs;

    }

    /**
     * 返回请求来源地址，用于日志记录。
     * <p>
     * REST 子类返回 HTTP 请求的来源地址，RPC 子类返回对应的服务地址。
     * </p>
     *
     * @return 来源地址
     */
    protected abstract String getLocalHost();

    /**
     * 返回当前切面对应的请求入口日志类型。
     *
     * @return 日志类型标识（如 WEB、RPC）
     */
    protected abstract LogCommonTypeEnum getType();

    /**
     * 钩子方法：子类可重写以追加自定义的日志字段
     * <p>
     * 在标准入口日志拼装完成后被调用，默认实现为空。
     * 子类通过向 {@code logs} 中 put 自定义键值对来扩展日志内容
     * （如 Rest 子类记录的完整请求 URL）。
     * </p>
     *
     * @param logs 当前已收集的日志字段 Map（可变，允许子类追加条目）
     */
    protected void requestLog(Map<String, String> logs) {
        // 默认空实现，由子类按需覆写以追加自定义入口日志字段
    }

}
