package com.maozi.gateway.config;

import com.alibaba.cloud.sentinel.gateway.ConfigConstants;
import com.alibaba.csp.sentinel.config.SentinelConfig;
import com.maozi.common.constant.SpringPropertyConstant;
import com.maozi.common.constant.SymbolConstant;
import com.maozi.common.spi.ConfigInitializer;

import java.util.Properties;

/**
 * 网关运行时配置初始化器
 * <p>
 * 通过 SPI 机制被 {@link com.maozi.BaseApplication} 加载，开启同名
 * Bean 定义覆盖，设置 Sentinel 应用类型为网关，并将网关所需的
 * Nacos 共享配置文件清单写入系统属性。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public class GatewayConfigInitializer implements ConfigInitializer {

    /** 网关 Nacos 共享配置文件导入清单（optional 前缀保证文件不存在时不阻断启动） */
    private static final String NACOS_IMPORTS = "optional:nacos:cloud-nacos.yml,"
            + "optional:nacos:boot-monitor.yml,optional:nacos:cloud-default.yml";

    /**
     * 初始化网关运行时配置
     * <p>
     * 开启同名 Bean 定义覆盖，设置 Sentinel 应用类型为网关，
     * 并将网关所需的 Nacos 共享配置文件追加到系统属性
     * {@code spring.config.import}（前插合并，保证应用自身配置文件
     * 始终位于列表末尾、优先级最高）。
     * </p>
     *
     * @param properties 系统属性容器
     */
    @Override
    public void initialize(Properties properties) {

        properties.setProperty(SpringPropertyConstant.ALLOW_BEAN_DEFINITION_OVERRIDING, Boolean.TRUE.toString());
        properties.setProperty(SentinelConfig.APP_TYPE_PROP_KEY,
                String.valueOf(ConfigConstants.APP_TYPE_SCG_GATEWAY));

        properties.merge(
                SpringPropertyConstant.SPRING_CONFIG_IMPORT,
                NACOS_IMPORTS,
                (existing, incoming) -> incoming + SymbolConstant.COMMA + existing
        );

    }

}
