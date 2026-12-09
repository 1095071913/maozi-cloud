package com.maozi.snailjob.job.config.context;

import com.alibaba.ttl.TransmittableThreadLocal;

/**
 * SnailJob 任务参数上下文
 * <p>
 * 保存当前任务的业务参数，由 {@code SnailJobEntranceLogAop} 在任务派发入口写入，
 * 借助 {@code TransmittableThreadLocal} 传递至任务执行线程，供任务方法通过 {@link #getJobParams()} 读取。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public final class SnailJobParamContext {

    /** 当前任务业务参数（SnailJob 服务端配置的任务参数） */
    private static final TransmittableThreadLocal<String> JOB_PARAMS = new TransmittableThreadLocal<>();

    /** 私有构造器，防止上下文工具类被实例化 */
    private SnailJobParamContext() {}

    /**
     * 获取当前任务业务参数
     *
     * @return 当前任务业务参数；未处于任务执行上下文或任务未配置参数时返回 null
     */
    public static String getJobParams() {
        return JOB_PARAMS.get();
    }

    /**
     * 设置当前任务业务参数
     *
     * @param param 任务业务参数
     */
    public static void setJobParams(String param) {
        JOB_PARAMS.set(param);
    }

    /**
     * 清除当前线程的任务业务参数
     */
    public static void clearJobParams() {
        JOB_PARAMS.remove();
    }

}
