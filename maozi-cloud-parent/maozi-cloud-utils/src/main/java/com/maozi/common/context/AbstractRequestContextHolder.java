package com.maozi.common.context;

import com.alibaba.ttl.TransmittableThreadLocal;
import org.slf4j.MDC;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 请求链路上下文持有器父类
 * <p>
 * 内部持有线程上下文载体，封装上下文值的获取、设置与清理。
 * 默认使用 {@link TransmittableThreadLocal}，支持线程池和异步场景下的上下文传递；
 * 不需要跨线程传递的上下文（如 SQL 日志）可通过
 * {@link #AbstractRequestContextHolder(ThreadLocal)} 注入普通 {@link ThreadLocal}，
 * 避免子线程在创建时继承父线程的同一对象引用造成数据串积。
 * 子类在单例初始化后通过 {@link #register()} 注册到持有器注册表，
 * 供 {@link #removeAll()} 循环清理所有继承了本类的上下文。
 * </p>
 *
 * @param <T> 上下文值类型
 * @author maozi
 * @date 2026/11/13
 */
public abstract class AbstractRequestContextHolder<T> {

    /** 所有继承了本类的上下文持有器（由子类单例初始化后注册） */
    private static final List<AbstractRequestContextHolder<?>> HOLDERS = new CopyOnWriteArrayList<>();

    /** 当前线程的上下文值 */
    private final ThreadLocal<T> context;

    /**
     * 构造方法，不包含任何业务逻辑
     * <p>
     * 默认使用 {@link TransmittableThreadLocal}，支持线程池和异步场景下的上下文传递。
     * </p>
     */
    protected AbstractRequestContextHolder() {
        this(new TransmittableThreadLocal<>());
    }

    /**
     * 构造方法，注入自定义的线程上下文载体
     * <p>
     * 供不需要跨线程传递的上下文（如 SQL 日志构建器）使用普通 {@link ThreadLocal}，
     * 保证值仅当前线程可见，不被新建线程继承。
     * </p>
     *
     * @param context 线程上下文载体
     */
    protected AbstractRequestContextHolder(ThreadLocal<T> context) {
        this.context = context;
    }

    /**
     * 将当前持有器注册到持有器注册表
     * <p>
     * 由子类单例初始化完成后显式调用，避免在构造方法中加入业务逻辑。
     * </p>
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
     * 循环清理所有继承了本类的上下文持有器中当前线程的上下文值
     */
    public static void removeAll() {
        HOLDERS.forEach(AbstractRequestContextHolder::remove);
    }

    /**
     * 清理当前线程的链路上下文（含所有上下文持有器及 MDC）
     */
    public static void clearContext() {
        AbstractRequestContextHolder.removeAll();
        MDC.clear();
    }

}
