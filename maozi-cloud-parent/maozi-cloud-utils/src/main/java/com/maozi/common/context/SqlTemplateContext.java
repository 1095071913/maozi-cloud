package com.maozi.common.context;

/**
 * SQL 模板上下文
 * <p>
 * 存储当前线程最近一条 SQL 准备语句模板（含 ? 占位符），供 MyBatis 日志在
 * 批处理复用语句（BATCH/REUSE 执行器对同一 Statement 仅输出参数行、不再输出准备语句）
 * 到达重复参数行时重建完整 SQL。刻意使用普通 {@link ThreadLocal} 而非
 * {@code TransmittableThreadLocal}，与 {@link SqlLogContext} 一致，避免跨线程继承；
 * MyBatis 日志实现实例为各线程共享，模板必须按线程隔离。
 * </p>
 *
 * @author maozi
 * @date 2026/12/19
 */
public final class SqlTemplateContext extends AbstractRequestContextHolder<String> {

    /** 单例实例 */
    public static final SqlTemplateContext CONTEXT = new SqlTemplateContext();

    static {
        // 单例创建完成后显式注册到持有器注册表，随 removeAll() 统一清理
        CONTEXT.register();
    }

    /** 私有构造器，防止外部实例化 */
    private SqlTemplateContext() {
        // 注入普通 ThreadLocal，模板仅当前线程可见，不被新建线程继承
        super(new ThreadLocal<>());
    }

}
