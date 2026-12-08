package com.maozi.lock.lock;

import cn.hutool.extra.spring.SpringUtil;
import com.maozi.common.constant.SymbolConstant;
import com.maozi.common.enums.BaseEnum;
import com.maozi.lock.error.strategy.impl.LockTimeoutStrategyEnum;
import com.maozi.lock.error.strategy.impl.UnLockTimeoutStrategyEnum;
import com.maozi.lock.lock.impl.FairLock;
import com.maozi.lock.lock.impl.ReadLock;
import com.maozi.lock.lock.impl.ReentrantLock;
import com.maozi.lock.lock.impl.WriteLock;
import com.maozi.redis.utils.RedisUtil;
import lombok.Getter;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * 锁类型枚举
 * <p>
 * 定义支持的分布式锁类型，包括可重入锁、公平锁、读锁和写锁。
 * 每种锁类型对应一个具体的锁实现类，通过枚举方法提供统一的加锁和解锁操作。
 * 支持编程式加锁（Supplier 回调）和声明式加锁（AOP 注解）两种使用方式。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public enum LockTypeEnum implements BaseEnum {

    /** 可重入锁：允许同一线程多次获取同一把锁 */
    REENTRANT(0, "可重入锁", ReentrantLock.class),

    /** 公平锁：按请求顺序依次获取锁，避免线程饥饿 */
    FAIR(1, "公平锁", FairLock.class),

    /** 读锁：允许多线程并发读取，阻塞写操作 */
    READ(2, "读锁", ReadLock.class),

    /** 写锁：独占锁，阻塞所有读写操作 */
    WRITE(3, "写锁", WriteLock.class),

    ;

    /** 编程式加锁默认等待与持有时间（秒） */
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
     * 构造方法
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
        return value + SymbolConstant.DOT + desc;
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
        return executeWithLock(key, UnLockTimeoutStrategyEnum.NO_OPERATION, supplier);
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
        return executeWithLock(key, UnLockTimeoutStrategyEnum.NO_OPERATION, supplier);
    }

    /**
     * 编程式加锁并执行回调（自定义加锁和解锁超时策略）
     *
     * @param key 锁键名
     * @param lockTimeoutStrategy 加锁超时策略
     * @param unLockTimeoutStrategy 解锁超时策略
     * @param supplier 业务逻辑回调
     * @param <T> 返回值类型
     * @return 业务逻辑执行结果
     */
    public <T> T lock(String key, LockTimeoutStrategyEnum lockTimeoutStrategy,
            UnLockTimeoutStrategyEnum unLockTimeoutStrategy, Supplier<T> supplier) {
        lock(key, DEFAULT_LOCK_TIME, DEFAULT_LOCK_TIME, lockTimeoutStrategy);
        return executeWithLock(key, unLockTimeoutStrategy, supplier);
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
        return executeWithLock(key, UnLockTimeoutStrategyEnum.NO_OPERATION, supplier);
    }

    /**
     * 在已获取的锁保护下执行回调，各编程式加锁重载共用的执行逻辑
     * <p>
     * 回调执行完毕后在 finally 中释放锁；回调抛出异常时，解锁失败不会覆盖原始异常，
     * 而是作为 suppressed 异常附加到原始异常上一并抛出。
     * </p>
     *
     * @param key 锁键名
     * @param unLockTimeoutStrategy 解锁超时策略
     * @param supplier 业务逻辑回调
     * @param <T> 返回值类型
     * @return 业务逻辑执行结果
     */
    private <T> T executeWithLock(String key, UnLockTimeoutStrategyEnum unLockTimeoutStrategy,
            Supplier<T> supplier) {

        T result = null;

        // 回调抛出的原始异常，非空时表示解锁异常不能覆盖它
        Throwable businessException = null;
        try {
            result = supplier.get();
        } catch (Throwable e) {
            businessException = e;
            throw e;
        } finally {
            // 回调正常返回时按策略处理解锁失败；回调已抛出异常时，解锁异常附加为 suppressed，不覆盖原始异常
            if (Objects.isNull(businessException)) {
                unlock(key, unLockTimeoutStrategy);
            } else {
                try {
                    unlock(key, unLockTimeoutStrategy);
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
     * 通过 Spring 容器获取对应的锁实现类，在键名前添加服务名前缀以保证全局唯一性，
     * 若获取锁失败则交由超时策略处理。
     * </p>
     *
     * @param key 锁键名
     * @param waitTime 等待获取锁的最大时间（秒）
     * @param leaseTime 锁的持有时间（秒）
     * @param strategy 加锁超时策略
     */
    public void lock(String key, Long waitTime, Long leaseTime, LockTimeoutStrategyEnum strategy) {

        // 从 Spring 容器中获取当前锁类型对应的锁实现类实例
        Lock lock = getLock();

        // 在键名前添加服务名前缀，确保不同服务的锁不会冲突
        String lockKey = RedisUtil.REDIS_KEY_PREFIX + LOCK_PREFIX + key;

        // 空值兜底为默认锁时长与默认超时策略，避免自动拆箱或解引用抛 NPE
        long effectiveWaitTime = waitTime == null ? DEFAULT_LOCK_TIME : waitTime;
        long effectiveLeaseTime = leaseTime == null ? DEFAULT_LOCK_TIME : leaseTime;
        LockTimeoutStrategyEnum effectiveStrategy =
                strategy == null ? LockTimeoutStrategyEnum.KEEP_ACQUIRE : strategy;

        // 尝试获取锁，如果获取失败则交由超时策略处理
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
        unlock(key, UnLockTimeoutStrategyEnum.NO_OPERATION);
    }

    /**
     * 释放锁的核心方法
     * <p>
     * 在键名前添加服务名前缀以匹配加锁时的键名，
     * 若释放锁失败则交由解锁超时策略处理。
     * </p>
     *
     * @param key 锁键名
     * @param strategy 解锁超时策略
     */
    public void unlock(String key, UnLockTimeoutStrategyEnum strategy) {

        // 从 Spring 容器中获取当前锁类型对应的锁实现类实例
        Lock lock = getLock();

        // 在键名前添加服务名前缀，与加锁时的键名保持一致
        String lockKey = RedisUtil.REDIS_KEY_PREFIX + LOCK_PREFIX + key;

        // 策略为空时兜底为无操作策略，避免空指针
        UnLockTimeoutStrategyEnum effectiveStrategy =
                strategy == null ? UnLockTimeoutStrategyEnum.NO_OPERATION : strategy;

        // 尝试释放锁，如果释放失败则交由解锁超时策略处理
        if (!lock.unLock(lockKey)) {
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
        // 从 Spring 容器中获取当前锁类型对应的锁实现类实例
        Lock lock = getLock();

        // 在键名前添加服务名前缀，与加锁时的键名保持一致
        String lockKey = RedisUtil.REDIS_KEY_PREFIX + LOCK_PREFIX + key;

        return lock.isLocked(lockKey);

    }

}
