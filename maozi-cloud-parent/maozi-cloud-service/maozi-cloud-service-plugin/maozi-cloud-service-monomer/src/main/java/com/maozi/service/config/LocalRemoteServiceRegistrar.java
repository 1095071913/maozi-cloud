package com.maozi.service.config;

import com.maozi.common.context.ApplicationEnvironmentContext;
import com.maozi.service.api.annotation.RemoteService;
import jakarta.annotation.Nonnull;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.context.annotation.AnnotationBeanNameGenerator;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Component;

/**
 * 单体服务 {@code @RemoteService} 本地 Bean 注册器
 * <p>
 * 单体服务未引入 Dubbo 模块，本注册器在 Bean 定义阶段扫描 {@link RemoteService} 实现类并注册为本地 Bean，
 * 同时设为 {@code autowireCandidate = false}（与分布式模式一致），仅由 {@code @RemoteResource} 按类型获取，
 * 避免与同容器的业务 {@code @Service} Bean 产生多余自动装配候选。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
public class LocalRemoteServiceRegistrar implements BeanDefinitionRegistryPostProcessor {

    /** 扫描根包，覆盖所有业务模块 */
    private static final String BASE_PACKAGE = ApplicationEnvironmentContext.PACKAGE_PREFIX;

    /**
     * 扫描 {@link RemoteService} 实现类并注册为本地 Bean 定义
     * <p>
     * 关闭默认 {@code @Component} 过滤器以精确匹配 {@link RemoteService}，
     * 注册时设 {@code autowireCandidate = false}，不参与按类型自动装配。
     * </p>
     *
     * @param registry Bean 定义注册表
     */
    @Override
    public void postProcessBeanDefinitionRegistry(@Nonnull BeanDefinitionRegistry registry) {

        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RemoteService.class));

        AnnotationBeanNameGenerator nameGenerator = new AnnotationBeanNameGenerator();

        for (BeanDefinition candidate : scanner.findCandidateComponents(BASE_PACKAGE)) {
            String beanName = nameGenerator.generateBeanName(candidate, registry);
            candidate.setAutowireCandidate(false);
            registry.registerBeanDefinition(beanName, candidate);
        }

    }

    /**
     * Bean 工厂后处理，本注册器无需额外处理。
     *
     * @param beanFactory 可配置的 Bean 工厂
     */
    @Override
    public void postProcessBeanFactory(@Nonnull ConfigurableListableBeanFactory beanFactory) {
        // 仅需在 BeanDefinition 注册阶段扫描并注册，BeanFactory 阶段无需处理
    }

}
