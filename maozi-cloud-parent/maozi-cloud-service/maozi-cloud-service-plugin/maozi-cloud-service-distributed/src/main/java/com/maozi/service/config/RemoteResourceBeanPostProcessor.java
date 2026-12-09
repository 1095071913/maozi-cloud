package com.maozi.service.config;

import com.maozi.service.api.annotation.RemoteResource;
import jakarta.annotation.Nonnull;
import org.apache.dubbo.config.ReferenceConfig;
import org.apache.dubbo.config.bootstrap.DubboBootstrap;
import org.springframework.aop.framework.autoproxy.AbstractAutoProxyCreator;
import org.springframework.beans.BeansException;
import org.springframework.beans.PropertyValues;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.config.InstantiationAwareBeanPostProcessor;
import org.springframework.stereotype.Component;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.Modifier;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * {@link RemoteResource} 字段注入处理器（微服务模式）
 * <p>
 * 扫描 {@link RemoteResource} 标注的非静态字段，通过 Dubbo 编程式 API（{@link ReferenceConfig} +
 * {@link DubboBootstrap}）创建并缓存远程引用代理，经 Spring 自动代理创建器织入消费端 AOP 切面后反射注入；
 * 同时按字段名注册为 Spring 单例，支持 {@code SpringUtil.getBean} 按名查找（如 {@code @QueryMapping}）。
 * </p>
 *
 * @author pengjinlong
 * @date 2026/6/25
 */
@Component
public class RemoteResourceBeanPostProcessor implements InstantiationAwareBeanPostProcessor, BeanFactoryAware {

    /** 远程引用代理缓存初始容量 */
    private static final int REFERENCE_CACHE_INITIAL_CAPACITY = 16;

    /** 按接口类型缓存的远程引用代理 */
    private final ConcurrentMap<Class<?>, Object> referenceCache =
            new ConcurrentHashMap<>(REFERENCE_CACHE_INITIAL_CAPACITY);

    /** 已注册的单例名称，避免重复注册 */
    private final Set<String> registeredNames = ConcurrentHashMap.newKeySet();

    /** Spring Bean 工厂，用于按字段名注册引用代理单例 */
    private ConfigurableListableBeanFactory beanFactory;

    /**
     * 保存 Bean 工厂供单例注册使用
     *
     * @param beanFactory Spring Bean 工厂
     * @throws IllegalStateException {@code beanFactory} 不是 {@link ConfigurableListableBeanFactory} 时抛出
     */
    @Override
    public void setBeanFactory(@Nonnull BeanFactory beanFactory) {
        if (!(beanFactory instanceof ConfigurableListableBeanFactory configurableBeanFactory)) {
            throw new IllegalStateException(
                    "BeanFactory is not ConfigurableListableBeanFactory: " + beanFactory.getClass().getName());
        }
        this.beanFactory = configurableBeanFactory;
    }

    /**
     * 在属性注入阶段为 {@link RemoteResource} 非静态字段写入 Dubbo 引用代理
     * <p>
     * 代理按接口类型缓存，按字段名注册为 Spring 单例后反射写入目标字段。
     * </p>
     *
     * @param pvs 原始属性值
     * @param bean 当前正在创建的 bean 实例
     * @param beanName bean 名称
     * @return 原始属性值（不修改常规属性注入流程）
     * @throws BeansException 创建引用代理或注入字段失败时抛出
     */
    @Override
    public PropertyValues postProcessProperties(@Nonnull PropertyValues pvs, @Nonnull Object bean,
            @Nonnull String beanName) throws BeansException {
        ReflectionUtils.doWithFields(bean.getClass(), field -> {
            if (field.isAnnotationPresent(RemoteResource.class) && !Modifier.isStatic(field.getModifiers())) {
                Object reference = referenceCache.computeIfAbsent(field.getType(), this::createReference);
                registerSingletonIfAbsent(field.getName(), reference);
                ReflectionUtils.makeAccessible(field);
                ReflectionUtils.setField(field, bean, reference);
            }
        });
        return pvs;
    }

    /**
     * 按名称将引用代理注册为 Spring 单例（若尚未注册），支持 {@code SpringUtil.getBean} 按名查找
     *
     * @param name      单例名称（取自字段名）
     * @param singleton 引用代理实例
     */
    private void registerSingletonIfAbsent(String name, Object singleton) {
        if (beanFactory != null && !beanFactory.containsSingleton(name) && registeredNames.add(name)) {
            beanFactory.registerSingleton(name, singleton);
        }
    }

    /**
     * 为指定接口创建 Dubbo 远程引用代理并补充 Spring AOP 包装
     * <p>
     * 通过 {@link DubboBootstrap#reference(ReferenceConfig)} 托管生命周期，
     * 调用 {@link ReferenceConfig#get(boolean)} 按需启动后再交由 Spring 自动代理补做 AOP 包装。
     * </p>
     *
     * @param interfaceClass 远程服务接口类型
     * @return 经 Spring AOP 包装后的 Dubbo 引用代理
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private Object createReference(Class<?> interfaceClass) {
        ReferenceConfig reference = new ReferenceConfig();
        reference.setInterface(interfaceClass);
        DubboBootstrap.getInstance().reference(reference);
        return applySpringAop(interfaceClass, reference.get(true));
    }

    /**
     * 将 Dubbo 引用代理交给 Spring 自动代理创建器补做初始化后处理
     * <p>
     * 编程式创建的 Dubbo 代理绕过了容器生命周期，通过 {@link AbstractAutoProxyCreator#postProcessAfterInitialization}
     * 织入匹配的消费端切面（如 {@code DubboInvokeErrorAop}）；无切面匹配时原样返回。
     * </p>
     *
     * @param interfaceClass 远程服务接口类型，全限定名用作代理缓存键
     * @param dubboReference Dubbo 原始引用代理
     * @return Spring AOP 包装后的代理；无切面匹配时返回原始代理
     */
    private Object applySpringAop(Class<?> interfaceClass, Object dubboReference) {
        if (beanFactory == null) {
            return dubboReference;
        }
        AbstractAutoProxyCreator autoProxyCreator =
                beanFactory.getBeanProvider(AbstractAutoProxyCreator.class).getIfAvailable();
        if (autoProxyCreator == null) {
            return dubboReference;
        }
        return autoProxyCreator.postProcessAfterInitialization(dubboReference, interfaceClass.getName());
    }

}
