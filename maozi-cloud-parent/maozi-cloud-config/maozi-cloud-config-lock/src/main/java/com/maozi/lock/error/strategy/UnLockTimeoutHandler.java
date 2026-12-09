package com.maozi.lock.error.strategy;

/**
 * 解锁超时处理策略接口
 * <p>
 * 定义解锁超时时的处理行为，由具体策略实现。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public interface UnLockTimeoutHandler {

    /**
     * 处理解锁失败或超时
     * <p>
     * 当释放锁返回 {@code false}（如锁已到期失效或不再由当前线程持有）时触发，
     * 实现类可选择忽略或抛出异常。
     * </p>
     */
    void handle();

}
