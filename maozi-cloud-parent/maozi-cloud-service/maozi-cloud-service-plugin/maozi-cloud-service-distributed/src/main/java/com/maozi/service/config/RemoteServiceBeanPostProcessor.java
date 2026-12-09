package com.maozi.service.config;

import com.maozi.common.context.ApplicationEnvironmentContext;
import com.maozi.service.api.annotation.RemoteService;
import jakarta.annotation.Nonnull;
import org.apache.dubbo.config.ServiceConfig;
import org.apache.dubbo.config.bootstrap.DubboBootstrap;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.support.AbstractBeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionReaderUtils;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@link RemoteService} 服务暴露处理器（微服务模式）
 * <p>
 * 分两阶段工作：阶段一（{@link BeanDefinitionRegistryPostProcessor}）扫描 {@link RemoteService} 类并注册为
 * {@code autowireCandidate = false} 的 Spring Bean，避免干扰业务 {@code @Service} 按类型装配；
 * 阶段二（{@link SmartInitializingSingleton}）在全部单例（含 AOP 代理）初始化完成后统一暴露为 Dubbo 服务。
 * </p>
 *
 * @author pengjinlong
 * @date 2026/6/25
 */
@Component
public class RemoteServiceBeanPostProcessor
        implements BeanDefinitionRegistryPostProcessor, SmartInitializingSingleton, ApplicationContextAware {

    /** JDK 包名前缀，用于过滤 {@code java.*} 包下的标记接口（如 {@code Serializable}） */
    private static final String JDK_PACKAGE_PREFIX = "java.";

    /** 已暴露过的实现类型，避免重复导出 */
    private final Set<Class<?>> exportedClasses = ConcurrentHashMap.newKeySet();

    /** Spring 应用上下文，用于在单例初始化完成后按注解查找 bean */
    private ApplicationContext applicationContext;

    // ==================== 阶段一：注册 @RemoteService 类为 Spring Bean ====================

    /**
     * 阶段一：扫描 {@link RemoteService} 标注的类并注册为 Spring Bean
     * <p>
     * 注册时标记 {@code autowireCandidate = false}，使其不参与按类型自动装配。
     * </p>
     *
     * @param registry Bean 定义注册表
     * @throws BeansException 注册 Bean 定义失败时抛出
     */
    @Override
    public void postProcessBeanDefinitionRegistry(@Nonnull BeanDefinitionRegistry registry) throws BeansException {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RemoteService.class));
        for (BeanDefinition candidate : scanner.findCandidateComponents(ApplicationEnvironmentContext.PACKAGE_PREFIX)) {
            // 不参与按类型自动装配，避免与业务层 @Service（如 ClientServiceImpl）形成多余装配候选
            candidate.setAutowireCandidate(false);
            if (candidate instanceof AbstractBeanDefinition abstractBeanDefinition) {
                BeanDefinitionReaderUtils.registerWithGeneratedName(abstractBeanDefinition, registry);
            }
        }
    }

    /**
     * 本处理器无需在此阶段处理 BeanFactory
     *
     * @param beanFactory Bean 工厂（未使用）
     * @throws BeansException 处理 BeanFactory 失败时抛出（本实现不会抛出）
     */
    @Override
    public void postProcessBeanFactory(@Nonnull ConfigurableListableBeanFactory beanFactory) throws BeansException {
        // 仅需在 BeanDefinition 注册阶段扫描并注册，BeanFactory 阶段无需处理
    }

    // ==================== 阶段二：暴露 @RemoteService Bean 为 Dubbo 服务 ====================

    /**
     * 阶段二：所有单例创建完毕后，将 {@link RemoteService} 标注的 bean 暴露为 Dubbo 服务
     * <p>
     * 此阶段拿到的 bean 已完成 AOP 代理，保证 Dubbo 调用时切面生效。
     * </p>
     */
    @Override
    public void afterSingletonsInstantiated() {
        Map<String, Object> serviceBeans = applicationContext.getBeansWithAnnotation(RemoteService.class);
        for (Object bean : serviceBeans.values()) {
            Class<?> beanClass = ClassUtils.getUserClass(bean);
            if (exportedClasses.add(beanClass)) {
                exportService(bean, beanClass);
            }
        }
    }

    /**
     * 保存 Spring 应用上下文供阶段二使用
     *
     * @param applicationContext Spring 应用上下文
     * @throws BeansException 设置上下文失败时抛出（本实现不会抛出）
     */
    @Override
    public void setApplicationContext(@Nonnull ApplicationContext applicationContext) throws BeansException {
        this.applicationContext = applicationContext;
    }

    /**
     * 将实现类暴露为 Dubbo 远程服务。
     * <p>
     * 此时的 {@code bean} 已经是 AOP 代理后的最终实例，Dubbo 调用方法时会经过所有切面。
     * </p>
     *
     * @param bean      Spring 容器中的 bean 实例（已含 AOP 代理），作为服务实现引用
     * @param beanClass 去除 CGLIB 增强后的真实实现类
     */
    private void exportService(Object bean, Class<?> beanClass) {
        Class<?> interfaceClass = resolveServiceInterface(beanClass);
        ServiceConfig<Object> service = new ServiceConfig<>();
        service.setInterface(interfaceClass);
        service.setRef(bean);
        DubboBootstrap.getInstance().service(service);
        service.export();
    }

    /**
     * 从实现类的直接声明接口中解析要暴露的 RPC 接口。
     * <p>
     * 取 {@link Class#getInterfaces()} 返回的直接声明接口（不含父类继承的接口），
     * 过滤掉 {@code java.*} 包下的标记接口（如 {@code Serializable}、{@code Cloneable}），
     * 取第一个剩余接口作为 Dubbo 服务接口。
     * </p>
     *
     * @param beanClass 真实实现类
     * @return 要暴露的 RPC 接口
     * @throws IllegalStateException 实现类没有声明任何非 {@code java.*} 接口时抛出
     */
    private Class<?> resolveServiceInterface(Class<?> beanClass) {
        for (Class<?> iface : beanClass.getInterfaces()) {
            if (!iface.getName().startsWith(JDK_PACKAGE_PREFIX)) {
                return iface;
            }
        }
        throw new IllegalStateException("被 @RemoteService 标注的类 " + beanClass.getName()
                + " 未直接实现任何业务接口，无法暴露为 Dubbo 服务");
    }

}
