package com.maozi.monitor.config;

import com.maozi.common.constant.SpringPropertyConstants;
import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.spi.ConfigInitializer;

import java.util.Properties;

/**
 * 监控服务运行时配置初始化器
 * <p>
 * 通过 SPI 机制被 {@link com.maozi.BaseApplication} 加载，将监控服务的
 * Nacos 共享配置文件清单写入系统属性 {@code spring.config.import}，
 * 属性已存在时以逗号前插合并，确保应用自身配置始终优先级最高。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public class MonitorConfigInitializer implements ConfigInitializer {

    /** 监控服务 Nacos 共享配置文件导入清单（optional 前缀保证文件不存在时不阻断启动） */
    private static final String NACOS_IMPORTS = "optional:nacos:cloud-nacos.yml,"
            + "optional:nacos:boot-monitor.yml,optional:nacos:cloud-default.yml";

    /**
     * 将监控服务的 Nacos 共享配置文件清单前插合并到配置导入列表
     *
     * @param properties 系统属性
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
