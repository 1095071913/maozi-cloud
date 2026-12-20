package com.maozi.snailjob.retry.executor;

import cn.hutool.extra.spring.SpringUtil;
import com.aizuda.snailjob.client.core.RetryCondition;
import com.aizuda.snailjob.client.core.annotation.ExecutorMethodRegister;
import com.aizuda.snailjob.client.core.strategy.ExecutorMethod;
import com.maozi.common.EnvironmentUtils;
import com.maozi.common.LogUtils;
import com.maozi.common.ObjectUtils;
import com.maozi.common.constant.LogTagConstants;
import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.context.AbstractRequestContextHolder;
import com.maozi.common.context.ApplicationEnvironmentContext;
import com.maozi.common.context.SqlLogContext;
import com.maozi.common.context.TestFlowContext;
import com.maozi.common.context.TraceIdContext;
import com.maozi.common.context.VersionContext;
import com.maozi.common.enums.EnvironmentTypeEnum;
import com.maozi.common.enums.LogCommonTypeEnum;
import com.maozi.common.result.error.code.ErrorCode;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import com.maozi.snailjob.retry.context.RetryContextHolder;
import com.maozi.snailjob.retry.param.RetryTaskParam;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 自定义统一重试处理器
 * <p>
 * SnailJob 服务端调度重试任务时的统一回调入口。根据 {@link RetryTaskParam} 从 Spring 容器动态获取 Bean
 * 并反射回调目标方法；回调前标记重试流量并恢复链路上下文，结束后统一清理，防止线程复用污染正常流量。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
@ExecutorMethodRegister(scene = RetryExecutorTask.SCENE)
public class RetryExecutorTask implements ExecutorMethod {

    /** 自定义统一重试处理器场景值 */
    public static final String SCENE = "retryExecutorTask";

    /** 入参校验失败提示语：回调入参结构不符 */
    private static final String INVALID_PARAMS_MESSAGE =
            "Retry params must be an Object[] with RetryTaskParam as the first element";

    /** 远程重试失败提示语 */
    private static final String RETRY_FAILED_MESSAGE = "远程重试失败";

    /** 入口日志 Map 的初始容量 */
    private static final int LOG_MAP_INITIAL_CAPACITY = 16;

    /**
     * 构建带版本号前缀的业务场景值（{@code ApplicationEnvironmentContext.version + "_" + 场景值}）
     * <p>
     * 重试注册（{@code ExecutorMethodScanner} 扫描 {@code @RetryTask} 方法）与重试上报
     * （{@code RetryTaskReportAop} 构建上报模板）统一经本方法拼接场景值，
     * 保证注册键与上报键一致，同时按应用版本隔离不同版本服务间的重试流量。
     * </p>
     *
     * @param scene RetryTask 注解配置的业务场景值
     * @return 带版本号前缀的场景值
     */
    public static String buildScene(String scene) {
        return ApplicationEnvironmentContext.version + SymbolConstants.UNDERLINE + scene;
    }

    /**
     * 执行远程重试回调
     * <p>
     * 标记当前为远程重试流量并恢复上报时保存的链路上下文后，
     * 按参数中的方法信息反射回调目标方法；
     * 执行结束（无论成败）统一清理线程上下文。
     * </p>
     *
     * @param params 回调参数数组，第一个元素为 {@link RetryTaskParam}
     * @return 固定返回 true（执行失败时直接抛出异常）
     * @throws IllegalArgumentException 回调参数缺失或类型不是 {@link RetryTaskParam}，或判断器类非法时抛出
     * @throws BusinessResultException  目标方法结果经判断器判定仍需重试时抛出
     * @throws IllegalStateException    目标方法抛出受检异常时包装抛出
     */
    @Override
    public Object doExecute(Object params) {

        // 回调参数，第一个元素为重试任务参数；入参结构不符时给出明确的参数异常，避免强转与越界异常
        if (!(params instanceof Object[] args) || args.length == 0
                || !(args[0] instanceof RetryTaskParam retryParam)) {
            throw new IllegalArgumentException(INVALID_PARAMS_MESSAGE);
        }

        // 日志信息集合（使用定容 LinkedHashMap 保持字段输出有序，与其余入口切面一致）
        Map<String, String> logs = new LinkedHashMap<>(LOG_MAP_INITIAL_CAPACITY);

        Throwable ex = null;
        String param = null;
        if (EnvironmentUtils.notEnvironment(EnvironmentTypeEnum.PROD)) {
            param = Arrays.toString(retryParam.getData());
        }

        try {

            // 标记远程重试流量并恢复链路上下文（置于 try 内确保异常时由 finally 清理）
            RetryContextHolder.setRetry(true);
            TraceIdContext.CONTEXT.set(retryParam.getTraceId());
            VersionContext.CONTEXT.set(retryParam.getVersion());
            TestFlowContext.CONTEXT.set(retryParam.getTestFlow());

            // 记录日志类型与重试目标方法
            logs.put(LogTagConstants.TYPE, LogCommonTypeEnum.RPC_RETRY.getDesc());
            logs.put(LogTagConstants.FUNCTION, retryParam.getBeanName() + SymbolConstants.COLON + retryParam.getMethodName());

            boolean result = executeTask(retryParam);
            if (!result) {
                throw new BusinessResultException(
                        new ErrorCode(SystemErrorCode.SYSTEM_ERROR_DEFAULT_CODE, RETRY_FAILED_MESSAGE)
                );
            }

            // 非生产环境记录请求参数
            if (ObjectUtils.isNotNull(param)) {
                logs.put(LogTagConstants.PARAM, param);
            }

        } catch (Throwable e) {

            // 仅解包反射调用的目标异常，其余异常保留自身（见 unwrapTargetException 说明）
            Throwable cause = unwrapTargetException(e);

            // 异常时无论环境均记录请求参数
            ex = cause;

            if (ObjectUtils.isNull(param)) {
                param = Arrays.toString(retryParam.getData());
            }
            logs.put(LogTagConstants.PARAM, param);

            // Error 与运行时异常原样上抛；受检异常显式包装为运行时异常抛出，避免使用 @SneakyThrows 破坏异常契约
            if (cause instanceof Error error) {
                throw error;
            }
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new IllegalStateException("远程重试方法执行失败: " + cause.getMessage(), cause);

        } finally {
            outputLogAndClearContext(logs, ex);
        }

        return true;

    }

    /**
     * 解包反射调用的目标异常
     * <p>
     * 仅解包 {@link InvocationTargetException} 的目标异常（目标异常为 null 时保留原异常）；
     * 其余异常（如带原因的业务异常）原样返回，避免丢失外层上下文。
     * </p>
     *
     * @param e 拦截到的原始异常
     * @return 解包后的实际异常
     */
    private Throwable unwrapTargetException(Throwable e) {
        if (e instanceof InvocationTargetException invocationTargetException) {
            Throwable targetException = invocationTargetException.getTargetException();
            if (Objects.nonNull(targetException)) {
                return targetException;
            }
        }
        return e;
    }

    /**
     * 输出入口日志并清理线程上下文
     * <p>
     * 日志输出与上下文清理分离：无论日志输出是否异常，都清理重试流量标记与链路上下文，
     * 防止线程复用污染正常流量。
     * </p>
     *
     * @param logs 日志信息集合
     * @param ex   执行异常，null 表示执行成功
     */
    private void outputLogAndClearContext(Map<String, String> logs, Throwable ex) {
        try {

            // 记录本次请求过程中执行的 SQL 日志（从 ThreadLocal 中获取）
            StringBuilder sqlLog = SqlLogContext.CONTEXT.get();
            if (ObjectUtils.isNotNull(sqlLog)) {
                logs.put(LogTagConstants.SQL, sqlLog.toString());
            }

            // 存在异常描述时以 error 级别输出日志，否则以 info 级别输出日志
            LogUtils.log(log, ObjectUtils.isNotNull(ex), logs, ex);

        } catch (Exception logEx) {
            // 日志输出异常不得覆盖原始业务异常，仅降级记录
            log.warn("Output retry executor log failed", logEx);
        } finally {
            // 清理重试流量标记与链路上下文
            RetryContextHolder.clear();
            AbstractRequestContextHolder.clearContext();
        }
    }

    /**
     * 动态调用重试方法
     * <p>
     * 按参数中的 Bean 名称从 Spring 容器获取代理对象反射调用目标方法
     * （经过代理保证 AOP 切面生效），再按重试结果判断器校验结果集：
     * 判定无需重试视为执行成功，判定仍需重试视为执行失败（交由服务端下轮调度）。
     * 方法抛出异常时异常原样上抛，同样由服务端判定本轮重试失败。
     * </p>
     *
     * @param task 重试任务参数
     * @return true 表示重试方法执行成功 false 表示结果集仍需重试
     * @throws ReflectiveOperationException 反射查找或调用目标方法及加载判断器类失败时抛出
     * @throws IllegalArgumentException     判断器类不是 {@link RetryCondition} 实现时抛出
     */
    private boolean executeTask(RetryTaskParam task) throws ReflectiveOperationException {

        Object bean = SpringUtil.getBean(task.getBeanName());

        Method method = bean.getClass().getMethod(task.getMethodName(), task.getParamTypes());

        Object result = method.invoke(bean, task.getData());

        // 为空白时视为未配置判断器（兼容旧版本任务参数）
        String retryIfResultClassName = task.getRetryIfResultClassName();
        if (StringUtils.isNotBlank(retryIfResultClassName)
                && !RetryCondition.NoRetry.class.getName().equals(retryIfResultClassName)) {

            // 不触发静态初始化加载类并校验为 RetryCondition 子类后再从容器获取 Bean，避免任意类初始化与强转风险
            Class<?> conditionClass = Class.forName(retryIfResultClassName, false,
                    Thread.currentThread().getContextClassLoader());
            if (!RetryCondition.class.isAssignableFrom(conditionClass)) {
                throw new IllegalArgumentException("Invalid RetryCondition class: " + retryIfResultClassName);
            }
            RetryCondition retryCondition = SpringUtil.getBean(conditionClass.asSubclass(RetryCondition.class));

            return !retryCondition.shouldRetry(result);

        }

        return true;

    }

}
