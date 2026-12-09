package com.maozi.lock.lock;

/**
 * 分布式锁接口
 * <p>
 * 定义分布式锁的加锁和解锁操作，由不同的锁实现类
 * （可重入锁、公平锁、读写锁等）分别实现具体的锁策略。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public interface Lock {

    /**
     * 尝试获取分布式锁
     * <p>
     * 实现类在等待期间被线程中断时，应恢复中断标记并返回 {@code false}。
     * </p>
     *
     * @param key 锁的键名
     * @param waitTime 等待获取锁的最大时间（秒）
     * @param leaseTime 锁的持有时间（秒），超时后自动释放
     * @return 是否成功获取锁
     */
    boolean lock(String key, long waitTime, long leaseTime);

    /**
     * 释放分布式锁
     * <p>
     * 实现类应仅按可重入语义释放当前线程持有的锁，未持有或已过期时返回 {@code false}。
     * </p>
     *
     * @param key 锁的键名
     * @return 是否成功释放锁
     */
    boolean unLock(String key);

    /**
     * 判断锁是否处于锁定状态
     *
     * @param key 锁的键名
     * @return 锁是否正被任意线程持有
     */
    boolean isLocked(String key);

}
