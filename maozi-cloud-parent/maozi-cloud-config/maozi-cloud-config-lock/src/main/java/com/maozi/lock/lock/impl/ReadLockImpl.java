package com.maozi.lock.lock.impl;

import com.maozi.lock.lock.Lock;
import jakarta.annotation.Resource;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 读锁实现
 * <p>
 * 基于 Redisson 的读写锁中的读锁（Read Lock），允许多个线程同时持有读锁，
 * 但在有读锁持有时，写锁将被阻塞。适用于读多写少的并发场景。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
public class ReadLockImpl implements Lock {

    /** Redisson 客户端 */
    @Resource
    private RedissonClient redissonClient;

    /**
     * 尝试获取读锁
     *
     * @param key 锁的键名
     * @param waitTime 等待获取锁的最大时间（秒）
     * @param leaseTime 锁的持有时间（秒），超时后自动释放
     * @return 是否成功获取锁
     */
    @Override
    public boolean lock(String key, long waitTime, long leaseTime) {
        try {
            return redissonClient.getReadWriteLock(key).readLock().tryLock(waitTime, leaseTime, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            // 等待被中断时恢复中断标记，并视为加锁失败
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /**
     * 释放读锁
     * <p>
     * 仅当读锁由当前线程持有时才执行释放操作。
     * </p>
     *
     * @param key 锁的键名
     * @return 是否成功释放锁
     */
    @Override
    public boolean unlock(String key) {

        RLock lock = redissonClient.getReadWriteLock(key).readLock();

        // 非当前线程持有的锁不释放
        if (!lock.isHeldByCurrentThread()) {
            return false;
        }

        try {
            // 按可重入语义释放当前线程持有（不强制删键，避免破坏嵌套保护或误删其他线程的锁）
            lock.unlock();
            return true;
        } catch (IllegalMonitorStateException ignored) {
            // 校验后锁租约恰好到期或易主，按释放失败处理
            return false;
        }

    }

    /**
     * 判断读锁是否处于锁定状态
     *
     * @param key 锁的键名
     * @return 是否处于锁定状态
     */
    @Override
    public boolean isLocked(String key) {
        return redissonClient.getReadWriteLock(key).readLock().isLocked();
    }

}
