package com.maozi.service.config;

import com.maozi.service.api.annotation.RemoteResource;
import jakarta.annotation.Nonnull;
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

/**
 * 单体服务 {@code @RemoteResource} 字段本地注入处理器
 * <p>
 * 单体服务未引入 Dubbo，本处理器在属性填充阶段扫描 {@link RemoteResource} 非静态字段，
 * 通过 {@code beanFactory.getBean(Class)} 获取本地 Bean（单候选时忽略 {@code autowireCandidate = false}）并反射注入，
 * 同时按字段名注册为 Spring 单例以支持 {@code SpringUtil.getBean} 按名查找（如 {@code @QueryMapping}）。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
public class LocalRemoteResourceBeanPostProcessor implements InstantiationAwareBeanPostProcessor, BeanFactoryAware {

    /** Spring Bean 工厂，用于按类型查找本地 Bean 及注册单例 */
    private ConfigurableListableBeanFactory beanFactory;

    /** 已注册的单例名称，避免重复注册 */
    private final Set<String> registeredNames = ConcurrentHashMap.newKeySet();

    /**
     * 保存 Bean 工厂供本地查找及单例注册使用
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
     * 扫描 {@link RemoteResource} 非静态字段并按接口类型从本地容器注入
     * <p>
     * 遍历目标 Bean 及其父类字段，按字段类型获取本地 Bean，按字段名注册单例后反射写入。
     * </p>
     *
     * @param pvs      属性值
     * @param bean     正在创建的 Bean 实例
     * @param beanName Bean 名称
     * @return 原始属性值（仅通过反射写字段，不修改原属性）
     * @throws BeansException 获取或注入 Bean 时发生异常
     */
    @Override
    public PropertyValues postProcessProperties(@Nonnull PropertyValues pvs, @Nonnull Object bean,
            @Nonnull String beanName) throws BeansException {

        if (beanFactory == null) {
            return pvs;
        }

        ReflectionUtils.doWithFields(bean.getClass(), field -> {
            if (field.isAnnotationPresent(RemoteResource.class) && !Modifier.isStatic(field.getModifiers())) {
                Object dependency = beanFactory.getBean(field.getType());
                registerSingletonIfAbsent(field.getName(), dependency);
                ReflectionUtils.makeAccessible(field);
                ReflectionUtils.setField(field, bean, dependency);
            }
        });

        return pvs;

    }

    /**
     * 按名称将依赖实例注册为 Spring 单例（若尚未注册），支持 {@code SpringUtil.getBean} 按名查找
     *
     * @param name      单例名称（取自字段名）
     * @param singleton 依赖实例
     */
    private void registerSingletonIfAbsent(String name, Object singleton) {
        if (beanFactory != null && !beanFactory.containsSingleton(name) && registeredNames.add(name)) {
            beanFactory.registerSingleton(name, singleton);
        }
    }

}
