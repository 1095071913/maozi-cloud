package com.maozi.common.context;

/**
 * SQL 日志上下文
 * <p>
 * 存储当前线程的 SQL 日志构建器，供 MyBatis 日志写入并在入口日志切面读取。
 * 刻意使用普通 {@link ThreadLocal} 而非 {@code TransmittableThreadLocal}，
 * 避免新建子线程继承同一 {@link StringBuilder} 引用导致跨请求 SQL 日志串积。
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
