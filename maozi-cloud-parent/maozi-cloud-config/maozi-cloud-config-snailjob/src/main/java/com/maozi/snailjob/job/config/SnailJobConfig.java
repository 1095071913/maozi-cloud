package com.maozi.snailjob.job.config;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import com.aizuda.snailjob.client.common.appender.SnailLogbackAppender;
import com.aizuda.snailjob.client.starter.EnableSnailJob;
import jakarta.annotation.PostConstruct;
import org.apache.fory.logging.LogLevel;
import org.slf4j.ILoggerFactory;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;

/**
 * SnailJob 分布式任务调度与重试配置
 * <p>
 * 启用 SnailJob 客户端自动装配，类加载时屏蔽底层 Fory 序列化框架的冗余日志，
 * 并在容器初始化后将 SnailJob 日志上报 appender 挂载到 Logback 根日志记录器。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Configuration
@EnableSnailJob
public class SnailJobConfig {

    /** SnailJob 日志上报 appender 名称，用于挂载前判重，避免重复挂载 */
    private static final String SNAIL_LOG_APPENDER_NAME = "snailLogbackAppender";

    /** Fory 序列化框架（SnailJob 底层依赖）的日志命名空间 */
    private static final String FORY_LOGGER_NAME = "org.apache.fory";

    /** SnailJob 客户端远程重试执行器（RemoteRetryExecutor）的日志命名空间 */
    private static final String REMOTE_RETRY_EXECUTOR_LOGGER_NAME =
            "com.aizuda.snailjob.client.core.executor.RemoteRetryExecutor";

    static {
        // 将 Fory 日志切换至 SLF4J 并压至 ERROR，避免绕过 Logback 输出框架内部噪音
        org.apache.fory.logging.LoggerFactory.useSlf4jLogging(true);
        org.apache.fory.logging.LoggerFactory.setLogLevel(LogLevel.ERROR_LEVEL);
        // SLF4J 通道下同步由 Logback 级别兜底
        if (LoggerFactory.getILoggerFactory() instanceof LoggerContext loggerContext) {
            loggerContext.getLogger(FORY_LOGGER_NAME).setLevel(Level.ERROR);
        }
    }

    /**
     * 挂载 SnailJob 日志上报 appender 到 Logback 根日志记录器，并关闭 {@code RemoteRetryExecutor} 刷屏日志。
     * <p>
     * 在容器初始化阶段执行以确保晚于 logback-spring.xml 解析而不被重置；非 Logback 实现时跳过。
     * </p>
     */
    @PostConstruct
    public void attachSnailLogAppender() {

        ILoggerFactory loggerFactory = LoggerFactory.getILoggerFactory();
        if (!(loggerFactory instanceof LoggerContext loggerContext)) {
            return;
        }

        // 关闭远程重试结果刷屏日志，须在 appender 判重返回前执行以保证始终生效
        loggerContext.getLogger(REMOTE_RETRY_EXECUTOR_LOGGER_NAME).setLevel(Level.OFF);

        Logger rootLogger = loggerContext.getLogger(Logger.ROOT_LOGGER_NAME);
        if (rootLogger.getAppender(SNAIL_LOG_APPENDER_NAME) != null) {
            return;
        }

        SnailLogbackAppender<ILoggingEvent> appender = new SnailLogbackAppender<>();
        appender.setContext(loggerContext);
        appender.setName(SNAIL_LOG_APPENDER_NAME);
        appender.start();
        rootLogger.addAppender(appender);
    }

}
