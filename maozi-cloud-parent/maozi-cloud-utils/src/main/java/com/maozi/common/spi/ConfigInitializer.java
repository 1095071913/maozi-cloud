package com.maozi.common.spi;

import java.util.Properties;

/**
 * 运行时配置初始化器
 * <p>
 * 基于 SPI 机制，由各模块实现并通过 {@code META-INF/run/config/} 目录下的
 * {@code .properties} 文件登记实现类全路径。启动时统一扫描、反射实例化并调用，
 * 将模块所需配置写入系统属性。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public interface ConfigInitializer {

    /**
     * 初始化运行时配置
     * <p>
     * 实现类须提供无参构造方法；写入 {@code spring.config.import} 等多值属性时
     * 应通过 {@code properties.merge} 合并，避免覆盖其他模块的配置。
     * </p>
     *
     * @param properties 系统属性容器，实现类将需注入的配置项写入此 Properties
     */
    void initialize(Properties properties);

}
