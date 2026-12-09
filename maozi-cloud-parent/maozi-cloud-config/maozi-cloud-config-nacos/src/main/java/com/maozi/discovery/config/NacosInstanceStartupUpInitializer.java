package com.maozi.discovery.config;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.cloud.client.serviceregistry.Registration;
import org.springframework.cloud.client.serviceregistry.ServiceRegistry;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 启动后强制将本实例在注册中心置为上线状态
 * <p>
 * 滚动更新复用旧容器 IP 与端口时，若旧实例曾被置为 DOWN 且尚未清理，新实例可能继承下线状态；
 * 在 {@link ApplicationReadyEvent}（注册已完成）时显式覆盖为 UP，确保启动后实例处于上线状态。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
public class NacosInstanceStartupUpInitializer {

    /** 注册中心实例状态：上线 */
    private static final String STATUS_UP = "UP";

    /** 注册中心操作入口（Nacos 实现为 NacosServiceRegistry） */
    private final ServiceRegistry<Registration> serviceRegistry;

    /** 本实例的注册信息（IP / 端口 / 服务名） */
    private final Registration registration;

    /**
     * 构造注入注册中心操作入口与本实例注册信息
     *
     * @param serviceRegistry 注册中心操作入口
     * @param registration 本实例注册信息
     */
    public NacosInstanceStartupUpInitializer(ServiceRegistry<Registration> serviceRegistry, Registration registration) {
        this.serviceRegistry = serviceRegistry;
        this.registration = registration;
    }

    /**
     * 应用就绪后将本实例在注册中心的状态强制置为 UP
     */
    @EventListener(ApplicationReadyEvent.class)
    public void forceUp() {
        serviceRegistry.setStatus(registration, STATUS_UP);
    }
}
