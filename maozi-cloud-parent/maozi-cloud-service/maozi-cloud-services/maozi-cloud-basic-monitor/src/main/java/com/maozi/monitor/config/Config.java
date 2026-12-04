package com.maozi.monitor.config;

import de.codecentric.boot.admin.server.config.EnableAdminServer;
import org.springframework.context.annotation.Configuration;

/**
 * Spring Boot Admin Server 配置类
 * <p>
 * 启用 Spring Boot Admin Server 监控中心功能，
 * 自动发现并监控注册到 Nacos 的所有微服务实例。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Configuration
@EnableAdminServer
public class Config {}
