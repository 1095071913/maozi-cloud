package com.maozi.job.config;

import com.maozi.common.EnvironmentUtils;
import com.maozi.common.LogUtils;
import com.maozi.common.ObjectUtils;
import com.maozi.common.constant.LogTagConstants;
import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.context.AbstractRequestContextHolder;
import com.maozi.common.context.ApplicationEnvironmentContext;
import com.maozi.common.context.SqlLogContext;
import com.maozi.common.context.VersionContext;
import com.maozi.common.enums.EnvironmentTypeEnum;
import com.maozi.common.enums.LogCommonTypeEnum;
import com.xxl.job.core.context.XxlJobHelper;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 定时任务入口日志切面
 * <p>
 * 拦截标注了 {@code @XxlJob} 注解的定时任务方法，记录任务执行日志，
 * 包括任务参数、SQL 日志和异常信息。自动设置版本号到链路上下文，
 * 执行完成后清理上下文。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
@Aspect
@Component
@Order(JobEntranceLogAop.ASPECT_ORDER)
public class JobEntranceLogAop {

    /** 切面执行顺序：排在最高优先级之后第 1 位，与其余入口日志切面保持一致 */
    static final int ASPECT_ORDER = Ordered.HIGHEST_PRECEDENCE + 1;

    /** 入口日志 Map 的初始容量 */
    private static final int LOG_MAP_INITIAL_CAPACITY = 16;

    /** XxlJob 注解切点表达式 */
    private static final String POINT = "@annotation(com.xxl.job.core.handler.annotation.XxlJob)";

    /**
     * 环绕通知，记录定时任务执行日志
     * <p>
     * 任务抛出的 {@code Throwable}（含 Error）会被捕获并记录日志后原样上抛，
     * 交由 XXL-JOB 框架按任务失败处理。
     * </p>
     *
     * @param proceedingJoinPoint AOP 连接点
     * @return 任务方法的返回值，原样透传
     * @throws Throwable 任务执行异常原样上抛
     */
    @Around(POINT)
    public Object around(ProceedingJoinPoint proceedingJoinPoint) throws Throwable {

        // 日志信息集合
        Map<String, String> logs = new LinkedHashMap<>(LOG_MAP_INITIAL_CAPACITY);

        // 记录日志类型与任务方法
        logs.put(LogTagConstants.TYPE, LogCommonTypeEnum.JOB.getDesc());
        Signature signature = proceedingJoinPoint.getSignature();

        logs.put(LogTagConstants.FUNCTION, signature.getDeclaringTypeName()
                + SymbolConstants.COLON + signature.getName());

        Throwable ex = null;
        try {

            // 将当前应用版本写入版本上下文，保证任务内发起的远程调用按版本灰度路由
            VersionContext.CONTEXT.set(ApplicationEnvironmentContext.version);

            // 执行任务方法并原样透传返回值
            Object result = proceedingJoinPoint.proceed();

            // 非生产环境直接记录任务参数；生产环境为避免参数外泄，仅在异常时补充记录
            if (EnvironmentUtils.notEnvironment(EnvironmentTypeEnum.PROD)) {
                logs.put(LogTagConstants.PARAM, XxlJobHelper.getJobParam());
            }

            return result;

        } catch (Throwable e) {

            // Exception 与 Error 一并记录，避免 Error 被误记为任务执行成功
            ex = e;

            logs.put(LogTagConstants.PARAM, XxlJobHelper.getJobParam());

            // 异常原样上抛，交由 XXL-JOB 框架按任务失败处理
            throw e;

        } finally {

            // 日志输出与上下文清理分离：无论日志输出是否异常，都清理线程上下文
            try {

                // 记录任务执行过程中的 SQL 日志
                StringBuilder sqlLog = SqlLogContext.CONTEXT.get();
                if (ObjectUtils.isNotNull(sqlLog)) {
                    logs.put(LogTagConstants.SQL, sqlLog.toString());
                }

                // 按执行结果以 info/error 级别输出日志
                LogUtils.log(log, ObjectUtils.isNotNull(ex), logs, ex);

            } catch (Exception logEx) {
                // 日志输出异常不得覆盖原始任务异常，仅降级记录
                log.warn("Output xxl-job entrance log failed", logEx);
            } finally {
                // 清理线程上下文，防止线程池复用导致数据泄漏
                AbstractRequestContextHolder.clearContext();
            }

        }

    }

}
