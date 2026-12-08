package com.maozi.mvc.config.code;

import cn.hutool.extra.spring.SpringUtil;
import com.maozi.common.LogUtil;
import com.maozi.common.result.error.code.BaseErrorCode;
import com.maozi.common.result.error.code.ErrorCode;
import com.maozi.common.result.error.code.SystemErrorCode;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.support.AopUtils;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 错误码配置
 * <p>
 * 启动时扫描 Spring 容器中所有 {@link BaseErrorCode} 的实现类，
 * 通过反射提取其中的 {@link ErrorCode} 字段，汇总到全局错误码映射表中。
 * 提供根据错误码值查找错误信息的统一入口。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
@Component
public class CodeConfig {

    /** 全局错误码映射表初始容量 */
    private static final int ERROR_CODE_MAP_INITIAL_CAPACITY = 256;

    /**
     * 全局错误码映射表，键为错误码值，值为错误码对象
     * （仅类内部可写，外部通过 {@link #getErrorCodes()} 只读视图
     * 或 {@link #getErrorCode(Integer)} 访问；启动线程写入后供任意请求线程并发读，
     * 使用 ConcurrentHashMap 保证跨线程安全发布）
     */
    private static final Map<Integer, ErrorCode> ERROR_CODES =
            new ConcurrentHashMap<>(ERROR_CODE_MAP_INITIAL_CAPACITY);

    /**
     * 初始化错误码
     * <p>
     * 从 Spring 容器中获取所有 {@link BaseErrorCode} 类型的 Bean，
     * 通过反射遍历其字段，提取 {@link ErrorCode} 类型的字段值并注册到全局映射表。
     * </p>
     */
    @PostConstruct
    private void initErrorCode() {

        // 从 Spring 容器中获取所有 BaseErrorCode 类型的 Bean
        Map<String, BaseErrorCode> codeBeans = SpringUtil.getBeansOfType(BaseErrorCode.class);

        for (BaseErrorCode errorCodeBean : codeBeans.values()) {
            registerErrorCode(errorCodeBean);
        }

    }

    /**
     * 注册单个错误码 Bean 中的 ErrorCode 字段
     * <p>
     * 通过反射遍历指定 Bean 目标类的所有声明字段，提取 {@link ErrorCode} 类型的字段值，
     * 以错误码值为键注册到全局映射表；单个 Bean 反射失败仅记录日志，
     * 不影响其余 Bean 注册。
     * </p>
     *
     * @param errorCodeBean 错误码 Bean
     */
    private void registerErrorCode(BaseErrorCode errorCodeBean) {

        try {

            // Bean 可能被 AOP 代理（如 CGLIB 子类），代理类自身不声明错误码字段，
            // 统一换算到目标类再反射，避免代理场景下错误码字段遗漏
            Class<?> targetClass = AopUtils.getTargetClass(errorCodeBean);

            // 通过反射遍历目标类的所有声明字段
            for (Field field : targetClass.getDeclaredFields()) {

                // 仅处理 ErrorCode 类型的字段，避免对其余字段执行 setAccessible
                if (!ErrorCode.class.isAssignableFrom(field.getType())) {
                    continue;
                }

                // 设置可访问私有字段
                field.setAccessible(true);

                // 静态字段无需依赖实例即可读取，实例字段通过 Bean 读取
                Object target = Modifier.isStatic(field.getModifiers()) ? null : errorCodeBean;

                // 仅提取 ErrorCode 类型且错误码值非空的字段（ConcurrentHashMap 不允许 null 键）
                if (field.get(target) instanceof ErrorCode errorCode) {
                    // 缓存错误码值，避免判空与写入映射表时重复调用 getter
                    Integer code = errorCode.getCode();
                    if (Objects.nonNull(code)) {
                        // 以错误码值为键注册到全局映射表
                        ERROR_CODES.put(code, errorCode);
                    }
                }

            }

        } catch (Exception e) {
            // 仅捕获 Exception，OutOfMemoryError 等 Error 交由 JVM 处理，避免掩盖启动期致命问题
            LogUtil.error(log, "注册错误码失败", e);
        }

    }

    /**
     * 根据错误码值获取错误码对象
     *
     * @param code 错误码值
     * @return 对应的错误码对象，不存在时返回 {@link SystemErrorCode#NOT_EXIST_CODE_ERROR}
     */
    public static ErrorCode getErrorCode(Integer code) {

        // 错误码值为空时直接返回默认错误码（ConcurrentHashMap 不允许 null 键）
        if (Objects.isNull(code)) {
            return SystemErrorCode.NOT_EXIST_CODE_ERROR;
        }

        ErrorCode errorCode = ERROR_CODES.get(code);

        return Objects.isNull(errorCode) ? SystemErrorCode.NOT_EXIST_CODE_ERROR : errorCode;

    }

    /**
     * 获取全局错误码映射表的只读视图
     *
     * @return 不可变的错误码映射表视图
     */
    public static Map<Integer, ErrorCode> getErrorCodes() {
        return Collections.unmodifiableMap(ERROR_CODES);
    }

}
