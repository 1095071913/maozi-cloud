package com.maozi.lock.lock;

import cn.hutool.extra.spring.SpringUtil;
import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.enums.BaseEnum;
import com.maozi.lock.error.strategy.impl.LockTimeoutStrategyEnum;
import com.maozi.lock.error.strategy.impl.UnlockTimeoutStrategyEnum;
import com.maozi.lock.lock.impl.FairLockImpl;
import com.maozi.lock.lock.impl.ReadLockImpl;
import com.maozi.lock.lock.impl.ReentrantLockImpl;
import com.maozi.lock.lock.impl.WriteLockImpl;
import com.maozi.redis.utils.RedisUtils;
import lombok.Getter;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * 锁类型枚举
 * <p>
 * 定义支持的分布式锁类型（可重入锁、公平锁、读锁、写锁），统一封装锁键前缀拼接、
 * 声明式（AOP）与编程式（{@link Supplier} 回调）加解锁入口。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public enum LockTypeEnum implements BaseEnum {

    /** 可重入锁：允许同一线程多次获取同一把锁 */
    REENTRANT(0, "可重入锁", ReentrantLockImpl.class),

    /** 公平锁：按请求顺序依次获取锁，避免线程饥饿 */
    FAIR(1, "公平锁", FairLockImpl.class),

    /** 读锁：允许多线程并发读取，阻塞写操作 */
    READ(2, "读锁", ReadLockImpl.class),

    /** 写锁：独占锁，阻塞所有读写操作 */
    WRITE(3, "写锁", WriteLockImpl.class),

    ;

    /** 默认加锁等待与持有时间（秒） */
    public static final long DEFAULT_LOCK_TIME = 60L;

    /** 锁键名段标识（拼于 Redis 键前缀之后） */
    public static final String LOCK_PREFIX = "lock:";

    /** 枚举值 */
    @Getter
    private final Integer value;

    /** 枚举描述 */
    @Getter
    private final String desc;

    /** 锁实现类 */
    private final Class<? extends Lock> lockClass;

    /**
     * 以指定的枚举值、描述与锁实现类初始化锁类型
     *
     * @param value 枚举值
     * @param desc 枚举描述
     * @param lockClass 锁实现类
     */
    LockTypeEnum(Integer value, String desc, Class<? extends Lock> lockClass) {

        this.value = value;

        this.desc = desc;

        this.lockClass = lockClass;

    }

    /**
     * 枚举的字符串表示，格式为 "值.描述"
     *
     * @return 格式化后的字符串
     */
    @Override
    public String toString() {
        return value + SymbolConstants.DOT + desc;
    }

    /**
     * 从 Spring 容器中获取锁实现类实例
     *
     * @return 锁实现类实例
     */
    public Lock getLock() {
        return SpringUtil.getBean(lockClass);
    }

    /**
     * 编程式加锁并执行回调（默认等待与持有时间各 60 秒，超时策略：持续获取）
     *
     * @param key 锁键名
     * @param supplier 业务逻辑回调
     * @param <T> 返回值类型
     * @return 业务逻辑执行结果
     */
    public <T> T lock(String key, Supplier<T> supplier) {
        lock(key, DEFAULT_LOCK_TIME, DEFAULT_LOCK_TIME, LockTimeoutStrategyEnum.KEEP_ACQUIRE);
        return executeWithLock(key, UnlockTimeoutStrategyEnum.NO_OPERATION, supplier);
    }

    /**
     * 编程式加锁并执行回调（自定义加锁超时策略）
     *
     * @param key 锁键名
     * @param strategy 加锁超时策略
     * @param supplier 业务逻辑回调
     * @param <T> 返回值类型
     * @return 业务逻辑执行结果
     */
    public <T> T lock(String key, LockTimeoutStrategyEnum strategy, Supplier<T> supplier) {
        lock(key, DEFAULT_LOCK_TIME, DEFAULT_LOCK_TIME, strategy);
        return executeWithLock(key, UnlockTimeoutStrategyEnum.NO_OPERATION, supplier);
    }

    /**
     * 编程式加锁并执行回调（自定义加锁和解锁超时策略）
     *
     * @param key 锁键名
     * @param lockTimeoutStrategy 加锁超时策略
     * @param unlockTimeoutStrategy 解锁超时策略
     * @param supplier 业务逻辑回调
     * @param <T> 返回值类型
     * @return 业务逻辑执行结果
     */
    public <T> T lock(String key, LockTimeoutStrategyEnum lockTimeoutStrategy,
            UnlockTimeoutStrategyEnum unlockTimeoutStrategy, Supplier<T> supplier) {
        lock(key, DEFAULT_LOCK_TIME, DEFAULT_LOCK_TIME, lockTimeoutStrategy);
        return executeWithLock(key, unlockTimeoutStrategy, supplier);
    }

    /**
     * 编程式加锁并执行回调（自定义等待时间和持有时间）
     *
     * @param key 锁键名
     * @param waitTime 等待获取锁的最大时间（秒）
     * @param leaseTime 锁的持有时间（秒）
     * @param supplier 业务逻辑回调
     * @param <T> 返回值类型
     * @return 业务逻辑执行结果
     */
    public <T> T lock(String key, Long waitTime, Long leaseTime, Supplier<T> supplier) {
        lock(key, waitTime, leaseTime, LockTimeoutStrategyEnum.KEEP_ACQUIRE);
        return executeWithLock(key, UnlockTimeoutStrategyEnum.NO_OPERATION, supplier);
    }

    /**
     * 在已获取的锁保护下执行回调，各编程式加锁重载共用的执行逻辑
     * <p>
     * 回调执行完毕后在 finally 中释放锁；回调抛出异常时，解锁失败不会覆盖原始异常，
     * 而是作为 suppressed 异常附加到原始异常上一并抛出。
     * </p>
     *
     * @param key 锁键名
     * @param unlockTimeoutStrategy 解锁超时策略
     * @param supplier 业务逻辑回调
     * @param <T> 返回值类型
     * @return 业务逻辑执行结果
     */
    private <T> T executeWithLock(String key, UnlockTimeoutStrategyEnum unlockTimeoutStrategy,
            Supplier<T> supplier) {

        T result = null;

        // 记录回调抛出的原始异常，非空时避免解锁异常将其覆盖
        Throwable businessException = null;
        try {
            result = supplier.get();
        } catch (Throwable e) {
            businessException = e;
            throw e;
        } finally {
            // 回调正常返回时按策略解锁；已抛异常时将解锁异常作为 suppressed 附加
            if (Objects.isNull(businessException)) {
                unlock(key, unlockTimeoutStrategy);
            } else {
                try {
                    unlock(key, unlockTimeoutStrategy);
                } catch (RuntimeException unlockException) {
                    businessException.addSuppressed(unlockException);
                }
            }
        }

        return result;

    }

    /**
     * 获取锁（默认等待与持有时间各 60 秒，持续获取策略）
     *
     * @param key 锁键名
     */
    public void lock(String key) {
        lock(key, DEFAULT_LOCK_TIME, DEFAULT_LOCK_TIME, LockTimeoutStrategyEnum.KEEP_ACQUIRE);
    }

    /**
     * 获取锁（自定义加锁超时策略）
     *
     * @param key 锁键名
     * @param strategy 加锁超时策略
     */
    public void lock(String key, LockTimeoutStrategyEnum strategy) {
        lock(key, DEFAULT_LOCK_TIME, DEFAULT_LOCK_TIME, strategy);
    }

    /**
     * 获取锁的核心方法
     * <p>
     * 自动拼接全局 Redis 键前缀与 {@link #LOCK_PREFIX} 隔离不同服务的锁键，
     * 加锁失败时交由超时策略处理。
     * </p>
     *
     * @param key 锁键名
     * @param waitTime 等待获取锁的最大时间（秒），为 null 时默认 {@link #DEFAULT_LOCK_TIME}
     * @param leaseTime 锁的持有时间（秒），为 null 时默认 {@link #DEFAULT_LOCK_TIME}
     * @param strategy 加锁超时策略，为 null 时默认 {@link LockTimeoutStrategyEnum#KEEP_ACQUIRE}
     */
    public void lock(String key, Long waitTime, Long leaseTime, LockTimeoutStrategyEnum strategy) {

        Lock lock = getLock();

        // 拼接全局 Redis 键前缀与锁前缀，隔离不同服务的锁键
        String lockKey = RedisUtils.REDIS_KEY_PREFIX + LOCK_PREFIX + key;

        // 空参数兜底为默认值，避免自动拆箱或解引用抛 NPE
        long effectiveWaitTime = waitTime == null ? DEFAULT_LOCK_TIME : waitTime;
        long effectiveLeaseTime = leaseTime == null ? DEFAULT_LOCK_TIME : leaseTime;
        LockTimeoutStrategyEnum effectiveStrategy =
                strategy == null ? LockTimeoutStrategyEnum.KEEP_ACQUIRE : strategy;

        // 加锁失败时交由超时策略处理
        if (!lock.lock(lockKey, effectiveWaitTime, effectiveLeaseTime)) {
            effectiveStrategy.handle(lockKey, effectiveWaitTime, effectiveLeaseTime, lock);
        }

    }

    /**
     * 释放锁（使用无操作解锁超时策略）
     *
     * @param key 锁键名
     */
    public void unlock(String key) {
        unlock(key, UnlockTimeoutStrategyEnum.NO_OPERATION);
    }

    /**
     * 释放锁的核心方法
     * <p>
     * 拼接全局 Redis 键前缀与 {@link #LOCK_PREFIX} 匹配加锁时的键名，
     * 释放失败时交由解锁超时策略处理。
     * </p>
     *
     * @param key 锁键名
     * @param strategy 解锁超时策略，为 null 时默认 {@link UnlockTimeoutStrategyEnum#NO_OPERATION}
     */
    public void unlock(String key, UnlockTimeoutStrategyEnum strategy) {

        Lock lock = getLock();

        // 拼接与加锁一致的完整锁键
        String lockKey = RedisUtils.REDIS_KEY_PREFIX + LOCK_PREFIX + key;

        // 策略为空时兜底为无操作策略
        UnlockTimeoutStrategyEnum effectiveStrategy =
                strategy == null ? UnlockTimeoutStrategyEnum.NO_OPERATION : strategy;

        // 释放失败时交由解锁超时策略处理
        if (!lock.unlock(lockKey)) {
            effectiveStrategy.handle();
        }

    }

    /**
     * 判断当前锁类型对应的锁是否处于锁定状态
     *
     * @param key 锁键名
     * @return 是否处于锁定状态
     */
    public boolean isLocked(String key) {
        Lock lock = getLock();

        String lockKey = RedisUtils.REDIS_KEY_PREFIX + LOCK_PREFIX + key;

        return lock.isLocked(lockKey);

    }

}
