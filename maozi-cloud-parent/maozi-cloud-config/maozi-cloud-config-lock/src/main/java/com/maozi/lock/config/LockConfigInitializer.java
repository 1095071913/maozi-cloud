package com.maozi.lock.config;

import com.maozi.common.constant.SpringPropertyConstants;
import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.spi.ConfigInitializer;

import java.util.Properties;

/**
 * 分布式锁运行时配置初始化器
 * <p>
 * 通过 SPI 机制被 {@code BaseApplication} 加载，将分布式锁 Nacos 共享配置文件
 * 注册到系统属性 {@code spring.config.import} 导入列表。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public class LockConfigInitializer implements ConfigInitializer {

    /** 分布式锁 Nacos 共享配置导入项（optional 前缀保证缺失时不阻断启动） */
    private static final String NACOS_IMPORTS = "optional:nacos:boot-lock.yml";

    /**
     * 将分布式锁共享配置文件注册到 Nacos 配置导入列表
     * <p>
     * 若 {@code spring.config.import} 已有值，则以逗号分隔前插合并，
     * 保留其他模块已注册的共享配置文件，并保证后置的应用自身配置文件优先级最高。
     * </p>
     *
     * @param properties 系统属性容器
     */
    @Override
    public void initialize(Properties properties) {
        properties.merge(
                SpringPropertyConstants.SPRING_CONFIG_IMPORT,
                NACOS_IMPORTS,
                (existing, incoming) -> incoming + SymbolConstants.COMMA + existing
        );
    }

}
