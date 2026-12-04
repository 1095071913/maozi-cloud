package com.maozi.common.context;

/**
 * SQL 日志上下文
 * <p>
 * 存储当前线程的 SQL 日志构建器，用于在同一线程中累积 SQL 日志信息
 * （由 MyBatis 日志实现写入，各入口日志切面在请求结束时读取）。
 * </p>
 * <p>
 * 刻意使用普通 {@link ThreadLocal} 而非 {@code TransmittableThreadLocal}：
 * SQL 日志与执行线程一一对应，不需要跨线程传递；若使用可继承的 TTL，
 * 启动阶段在主线程创建的构建器会被 Dubbo 网关线程及后续每个工作线程继承为
 * 同一引用，导致各请求的 SQL 追加到同一构建器、入口日志串积历史 SQL。
 * </p>
 *
 * @author maozi
 * @date 2026/11/13
 */
public final class SqlLogContext extends AbstractRequestContextHolder<StringBuilder> {

    /** 单例实例 */
    public static final SqlLogContext CONTEXT = new SqlLogContext();

    static {
        // 单例创建完成后显式注册到持有器注册表
        CONTEXT.register();
    }

    /** 私有构造器，防止外部实例化 */
    private SqlLogContext() {
        // 注入普通 ThreadLocal，构建器仅当前线程可见，不被新建线程继承
        super(new ThreadLocal<>());
    }

}
