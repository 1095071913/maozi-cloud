package com.maozi.service.plugin.config;

import com.maozi.common.constant.SpringPropertyConstants;
import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.spi.ConfigInitializer;

import java.util.Properties;

/**
 * 数据库运行时配置初始化器
 * <p>
 * 通过 SPI 机制被 {@link com.maozi.BaseApplication} 加载，将数据库相关
 * Nacos 共享配置文件前插合并到系统属性 {@code spring.config.import} 导入列表。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public class DbConfigInitializer implements ConfigInitializer {

    /** 数据库相关 Nacos 共享配置文件导入清单（optional 前缀保证文件不存在时不阻断启动） */
    private static final String NACOS_IMPORTS = "optional:nacos:boot-db.yml";

    /**
     * 初始化数据库运行时配置
     * <p>
     * 采用前插方式将数据库共享配置合并到 {@code spring.config.import}，
     * 保证后插的应用自身配置始终位于列表末尾、优先级最高。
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
