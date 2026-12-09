package com.maozi.common.context;

import com.alibaba.ttl.TransmittableThreadLocal;
import org.slf4j.MDC;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 请求链路上下文持有器基类
 * <p>
 * 封装线程上下文的读写与清理，默认基于 {@link TransmittableThreadLocal} 支持跨线程传递，
 * 也可通过有参构造注入普通 {@link ThreadLocal} 仅限当前线程使用。
 * 子类单例初始化后需调用 {@link #register()} 注册，以便 {@link #removeAll()} 统一清理。
 * </p>
 *
 * @param <T> 上下文值类型
 * @author maozi
 * @date 2026/11/13
 */
public abstract class AbstractRequestContextHolder<T> {

    /** 已注册的上下文持有器列表 */
    private static final List<AbstractRequestContextHolder<?>> HOLDERS = new CopyOnWriteArrayList<>();

    /** 当前线程的上下文载体 */
    private final ThreadLocal<T> context;

    /**
     * 默认构造方法，使用 {@link TransmittableThreadLocal} 支持异步/线程池上下文传递
     */
    protected AbstractRequestContextHolder() {
        this(new TransmittableThreadLocal<>());
    }

    /**
     * 使用自定义线程上下文载体的构造方法（适用于无需跨线程传递的场景）
     *
     * @param context 线程上下文载体
     */
    protected AbstractRequestContextHolder(ThreadLocal<T> context) {
        this.context = context;
    }

    /**
     * 将当前持有器注册到全局注册表（由子类单例初始化完成后显式调用）
     */
    protected void register() {
        HOLDERS.add(this);
    }

    /**
     * 获取当前线程的上下文值
     *
     * @return 上下文值，未设置时返回 null
     */
    public T get() {
        return context.get();
    }

    /**
     * 设置当前线程的上下文值
     *
     * @param value 上下文值
     */
    public void set(T value) {
        context.set(value);
    }

    /**
     * 清理当前线程的上下文值
     */
    public void remove() {
        context.remove();
    }

    /**
     * 清理所有已注册上下文持有器在当前线程中的值
     */
    public static void removeAll() {
        HOLDERS.forEach(AbstractRequestContextHolder::remove);
    }

    /**
     * 清理当前线程的链路上下文（含所有已注册上下文持有器及 MDC）
     */
    public static void clearContext() {
        AbstractRequestContextHolder.removeAll();
        MDC.clear();
    }

}
