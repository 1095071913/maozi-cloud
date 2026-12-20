package com.maozi.dubbo.config;

import com.maozi.BaseApplication;
import com.maozi.common.constant.SpringPropertyConstants;
import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.spi.ConfigInitializer;

import java.util.Properties;

/**
 * Dubbo 运行时配置初始化器
 * <p>
 * 通过 SPI 机制被 {@link BaseApplication} 加载，将 Dubbo 共享配置 {@code cloud-dubbo.yml}
 * 前插到 {@code spring.config.import}，并关闭 Dubbo banner 日志器迫使其走标准输出回退，
 * 再由 {@link BaseApplication} 的统一过滤列表丢弃。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public class DubboConfigInitializer implements ConfigInitializer {

    /** Dubbo 相关的 Nacos 共享配置文件导入（optional 前缀保证文件不存在时不阻断启动） */
    private static final String IMPORTS = "optional:nacos:cloud-dubbo.yml";

    /** Dubbo banner 输出类的全路径，该类仅有 banner 一处日志输出，整类关闭无副作用 */
    private static final String WELCOME_LOGO_LOGGER = "org.apache.dubbo.spring.boot.context.event."
            + "WelcomeLogoApplicationListener";

    /** Dubbo 启动 banner 特征片段，用于识别并丢弃 banner 输出 */
    private static final String BANNER_FLAG = ":: Dubbo (v";

    /** Spring 日志级别属性键前缀 */
    private static final String LOGGING_LEVEL_PREFIX = "logging.level.";

    /** 日志级别：关闭输出 */
    private static final String LOG_LEVEL_OFF = "OFF";

    /**
     * 导入 Dubbo 共享配置文件，并屏蔽 Dubbo 启动 banner 输出
     *
     * @param properties 系统属性容器
     */
    @Override
    public void initialize(Properties properties) {

        // 将可选的 Dubbo Nacos 共享配置前插到 spring.config.import
        properties.merge(
                SpringPropertyConstants.SPRING_CONFIG_IMPORT,
                IMPORTS,
                (existing, incoming) -> incoming + SymbolConstants.COMMA + existing
        );

        // 关闭 banner 日志记录器，迫使其走标准输出回退路径
        properties.setProperty(LOGGING_LEVEL_PREFIX + WELCOME_LOGO_LOGGER, LOG_LEVEL_OFF);

        // 注册 banner 特征片段，丢弃标准输出回退内容
        BaseApplication.addBannerFilter(BANNER_FLAG);

    }

}
