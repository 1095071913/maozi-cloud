package com.maozi.lock.lock.impl;

import com.maozi.lock.lock.Lock;
import jakarta.annotation.Resource;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 可重入锁实现
 * <p>
 * 基于 Redisson 的可重入锁（Reentrant Lock），支持同一线程多次获取同一把锁。
 * 加锁使用 {@code tryLock(waitTime, leaseTime, TimeUnit.SECONDS)}：
 * 在 {@code waitTime} 内阻塞等待获取锁，
 * 超时则返回 false；获取成功后锁会在 {@code leaseTime} 到期自动释放。
 * 解锁按可重入语义释放当前线程的一次持有。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
public class ReentrantLock implements Lock {

    /** Redisson 客户端 */
    @Resource
    private RedissonClient redissonClient;

    /**
     * 尝试获取可重入锁
     *
     * @param key 锁的键名
     * @param waitTime 等待获取锁的最大时间（秒）
     * @param leaseTime 锁的持有时间（秒），超时后自动释放
     * @return 是否成功获取锁
     */
    @Override
    public boolean lock(String key, long waitTime, long leaseTime) {
        try {
            return redissonClient.getLock(key).tryLock(waitTime, leaseTime, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            // 等待锁时被中断：恢复线程中断标记，并视为加锁失败交由超时策略处理
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /**
     * 释放可重入锁
     * <p>
     * 仅当锁由当前线程持有时才执行释放操作，避免误释放其他线程的锁。
     * </p>
     *
     * @param key 锁的键名
     * @return 是否成功释放锁
     */
    @Override
    public boolean unLock(String key) {

        RLock lock = redissonClient.getLock(key);

        // 非当前线程持有的锁不释放
        if (!lock.isHeldByCurrentThread()) {
            return false;
        }

        try {
            // 按可重入语义释放当前线程的一次持有（Redisson 内部原子校验持有者），
            // 不使用强制删除锁键的方式：强制删除会破坏嵌套加锁时外层临界区的保护，
            // 并可能在锁租约到期、锁被其它线程获取后误删对方的锁
            lock.unlock();
            return true;
        } catch (IllegalMonitorStateException ignored) {
            // 持有校验通过后锁租约恰好到期且已被其它线程获取：当前线程已不持有，按释放失败处理
            return false;
        }

    }

    /**
     * 判断可重入锁是否处于锁定状态
     *
     * @param key 锁的键名
     * @return 是否处于锁定状态
     */
    @Override
    public boolean isLocked(String key) {
        return redissonClient.getLock(key).isLocked();
    }

}
