package com.maozi.lock.error.strategy;

import com.maozi.lock.lock.Lock;

/**
 * 加锁超时处理策略接口
 * <p>
 * 定义加锁超时时的处理行为，由具体策略实现。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public interface LockTimeoutHandler {

    /**
     * 处理加锁超时
     * <p>
     * 实现类可选择直接抛出异常快速失败，或按退避策略重试获取锁直至成功或超过上限。
     * </p>
     *
     * @param key 锁键
     * @param waitTime 等待获取锁的最大时间（秒）
     * @param leaseTime 锁的持有时间（秒）
     * @param lock 锁实例
     */
    void handle(String key, long waitTime, long leaseTime, Lock lock);

}
