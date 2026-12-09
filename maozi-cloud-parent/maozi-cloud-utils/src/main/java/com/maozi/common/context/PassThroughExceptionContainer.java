package com.maozi.common.context;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 透传异常类容器
 * <p>
 * 存放请求入口日志切面需原样上抛（不封装为统一错误结果）的异常类型。
 * 各组件模块启动时通过 {@link #add(Class)} 注册，实现日志切面与具体框架异常的解耦。
 * </p>
 *
 * @author maozi
 * @date 2026/11/22
 */
public final class PassThroughExceptionContainer {

    /** 已注册的透传异常类型集合（并发安全，供启动注册与请求线程读取） */
    private static final Set<Class<? extends Throwable>> EXCEPTION_CLASSES = ConcurrentHashMap.newKeySet();

    /** 私有构造器，防止外部实例化 */
    private PassThroughExceptionContainer() {
    }

    /**
     * 注册需要原样上抛的异常类型
     *
     * @param exceptionClass 异常类型
     */
    public static void add(Class<? extends Throwable> exceptionClass) {
        EXCEPTION_CLASSES.add(exceptionClass);
    }

    /**
     * 判断异常是否为透传异常（支持按继承关系匹配已注册类型的子类）
     *
     * @param e 待判断的异常
     * @return 异常类型或其父类型已注册时返回 true，否则返回 false
     */
    public static boolean contains(Throwable e) {
        for (Class<? extends Throwable> exceptionClass : EXCEPTION_CLASSES) {
            if (exceptionClass.isInstance(e)) {
                return true;
            }
        }
        return false;
    }

}
