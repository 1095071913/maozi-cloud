package com.maozi.monitor.config;

import de.codecentric.boot.admin.client.config.InstanceProperties;
import de.codecentric.boot.admin.client.registration.ApplicationFactory;
import de.codecentric.boot.admin.client.registration.ServletApplicationFactory;
import de.codecentric.boot.admin.client.registration.metadata.CompositeMetadataContributor;
import de.codecentric.boot.admin.client.registration.metadata.MetadataContributor;
import jakarta.servlet.ServletContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.autoconfigure.endpoint.web.WebEndpointProperties;
import org.springframework.boot.actuate.autoconfigure.web.server.ManagementServerProperties;
import org.springframework.boot.actuate.endpoint.web.PathMappedEndpoints;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.boot.autoconfigure.web.servlet.DispatcherServletPath;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * Spring Boot Admin 客户端注册地址修正配置
 * <p>
 * 覆盖默认的 {@link ApplicationFactory}，将注册主机改为 {@code spring.cloud.client.ip-address}
 * （避免宿主机上解析为 127.0.0.1），同时保留动态端口获取能力以兼容 {@code server.port=0}。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(
        name = "spring.boot.admin.client.enabled",
        havingValue = "true",
        // 未配置该属性时默认开启
        matchIfMissing = true
)
public class AdminClientConfig {

    /**
     * 创建注册地址使用内网 IP 的应用工厂
     * <p>
     * 替换 Spring Boot Admin 自动装配的 {@link ServletApplicationFactory}，
     * 注册主机改为读取 {@code spring.cloud.client.ip-address}，
     * 未解析到时回退默认实现（保持 server.address 配置的原始语义）。
     * </p>
     *
     * @param instance Admin 实例配置属性
     * @param management 管理端点服务配置属性
     * @param server Web 服务配置属性
     * @param servletContext Servlet 上下文
     * @param pathMappedEndpoints 端点路径映射
     * @param webEndpointProperties Web 端点配置属性
     * @param metadataContributors 注册元数据贡献器
     * @param dispatcherServletPath DispatcherServlet 路径
     * @param environment 运行环境上下文
     * @return 使用 Spring Cloud 解析 IP 的应用工厂实例
     */
    @Bean
    public ApplicationFactory applicationFactory(InstanceProperties instance,
            ManagementServerProperties management, ServerProperties server, ServletContext servletContext,
            PathMappedEndpoints pathMappedEndpoints, WebEndpointProperties webEndpointProperties,
            ObjectProvider<MetadataContributor> metadataContributors,
            DispatcherServletPath dispatcherServletPath, Environment environment) {

        List<MetadataContributor> contributors = metadataContributors.stream().toList();
        MetadataContributor metadataContributor = new CompositeMetadataContributor(contributors);

        return new CloudIpApplicationFactory(instance, management, server, servletContext,
                pathMappedEndpoints, webEndpointProperties, metadataContributor,
                dispatcherServletPath, environment);
    }

    /**
     * 注册主机使用 Spring Cloud 解析 IP 的应用工厂
     * <p>
     * 覆写 getServiceHost 修正注册主机；getManagementHost 在未配置
     * management.server.address 时会委托 getServiceHost，因此无需重复覆写。
     * 端口解析（getLocalServerPort）依赖 WebServerInitializedEvent 事件写入，
     * 继承默认实现即可，兼容随机端口。
     * </p>
     *
     * @author maozi
     * @date 2026/11/15
     */
    static class CloudIpApplicationFactory extends ServletApplicationFactory {

        /** Spring Cloud 解析的本机 IP 配置项 */
        private static final String CLOUD_IP_PROPERTY = "spring.cloud.client.ip-address";

        /** 运行环境上下文，用于读取 Spring Cloud 解析的本机 IP */
        private final Environment environment;

        /**
         * 构造应用工厂
         *
         * @param instance Admin 实例配置属性
         * @param management 管理端点服务配置属性
         * @param server Web 服务配置属性
         * @param servletContext Servlet 上下文
         * @param pathMappedEndpoints 端点路径映射
         * @param webEndpointProperties Web 端点配置属性
         * @param metadataContributor 注册元数据贡献器
         * @param dispatcherServletPath DispatcherServlet 路径
         * @param environment 运行环境上下文
         */
        CloudIpApplicationFactory(InstanceProperties instance, ManagementServerProperties management,
                ServerProperties server, ServletContext servletContext, PathMappedEndpoints pathMappedEndpoints,
                WebEndpointProperties webEndpointProperties, MetadataContributor metadataContributor,
                DispatcherServletPath dispatcherServletPath, Environment environment) {
            super(instance, management, server, servletContext, pathMappedEndpoints,
                    webEndpointProperties, metadataContributor, dispatcherServletPath);
            this.environment = environment;
        }

        /**
         * 获取注册主机
         * <p>
         * 优先返回 Spring Cloud 解析的本机 IP（跳过回环地址的内网 IP），
         * 解析失败时回退默认实现。
         * </p>
         *
         * @return 注册主机 IP
         */
        @Override
        protected String getServiceHost() {
            String ipAddress = environment.getProperty(CLOUD_IP_PROPERTY);
            if (StringUtils.hasText(ipAddress)) {
                return ipAddress;
            }
            return super.getServiceHost();
        }

    }

}
