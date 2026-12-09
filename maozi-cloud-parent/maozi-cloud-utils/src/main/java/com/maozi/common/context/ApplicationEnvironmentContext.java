package com.maozi.common.context;

import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.context.annotation.ScopedProxyMode;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * 应用环境上下文
 * <p>
 * 存储应用运行时的全局环境信息及 Spring {@link Environment} 实例。
 * 各静态字段使用 volatile 保证配置初始化/刷新与业务线程间的可见性，
 * 配合 {@link RefreshScope} 支持配置动态刷新。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component(ApplicationEnvironmentContext.CLASS_NAME)
@RefreshScope(proxyMode = ScopedProxyMode.NO)
public class ApplicationEnvironmentContext {

    /** Spring Bean 名称常量，用于 {@code @Component(CLASS_NAME)} 显式命名 */
    public static final String CLASS_NAME = "applicationEnvironmentContext";

    /** 基础包路径前缀 */
    public static final String PACKAGE_PREFIX = "com.maozi";

    /** 项目缩写 */
    public static volatile String applicationProjectAbbreviation;

    /**
     * 注入项目缩写配置项 {@code application-project-abbreviation}
     *
     * @param applicationProjectAbbreviation 项目缩写
     */
    @Value("${application-project-abbreviation}")
    public void setApplicationProjectAbbreviation(String applicationProjectAbbreviation) {
        ApplicationEnvironmentContext.applicationProjectAbbreviation = applicationProjectAbbreviation;
    }

    /** 服务名称 */
    public static volatile String serviceName;

    /**
     * 注入服务名称配置项 {@code spring.application.name}
     *
     * @param serviceName 服务名称
     */
    @Value("${spring.application.name}")
    public void setServiceName(String serviceName) {
        ApplicationEnvironmentContext.serviceName = serviceName;
    }

    /** Nacos 配置中心地址 */
    public static volatile String configAddr;

    /**
     * 注入 Nacos 配置中心地址，未配置时默认 {@code 127.0.0.1:8848}
     *
     * @param configAddr Nacos 配置中心地址
     */
    @Value("${spring.cloud.nacos.config.server-addr:127.0.0.1:8848}")
    public void setConfigAddr(String configAddr) {
        ApplicationEnvironmentContext.configAddr = configAddr;
    }

    /** 当前运行环境 */
    public static volatile String environment;

    /**
     * 注入当前运行环境，未配置时默认 {@code local}
     *
     * @param environment 当前运行环境标识
     */
    @Value("${application.environment:local}")
    public void setEnvironment(String environment) {
        ApplicationEnvironmentContext.environment = environment;
    }

    /** 项目标题 */
    public static volatile String title;

    /**
     * 注入项目标题，未配置时默认空字符串
     *
     * @param title 项目标题
     */
    @Value("${application.title:}")
    public void setTitle(String title) {
        ApplicationEnvironmentContext.title = title;
    }

    /** 项目版本 */
    public static volatile String version;

    /**
     * 注入项目版本，未配置时默认 {@code main}
     *
     * @param version 项目版本
     */
    @Value("${application.version:main}")
    public void setVersion(String version) {
        ApplicationEnvironmentContext.version = version;
    }

    /** 项目描述 */
    public static volatile String details;

    /**
     * 注入项目描述，未配置时默认空字符串
     *
     * @param details 项目描述
     */
    @Value("${application.details:}")
    public void setDetails(String details) {
        ApplicationEnvironmentContext.details = details;
    }

    /** Spring {@link Environment} 实例 */
    public static volatile Environment config;

    /**
     * 注入 Spring {@link Environment} 实例
     *
     * @param environmentConfig Spring Environment 实例
     */
    @Resource
    public void setEnvironmentConfig(Environment environmentConfig) {
        ApplicationEnvironmentContext.config = environmentConfig;
    }

}
