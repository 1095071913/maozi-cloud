package com.maozi.sentinel.config;

import com.maozi.BaseApplication;
import com.maozi.common.constant.SpringPropertyConstants;
import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.spi.ConfigInitializer;

import java.util.Properties;

/**
 * Sentinel 运行时配置初始化器
 * <p>
 * 通过 SPI 机制被 {@code BaseApplication} 加载，将 Sentinel 共享配置文件
 * {@code cloud-sentinel.yml} 前插到 {@code spring.config.import} 导入列表，
 * 设置心跳上报接口路径，并屏蔽无官方关闭开关的 Sentinel 初始化日志
 * （特征注册到 {@code BaseApplication} 统一过滤列表，丢弃对应标准输出）。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public class SentinelConfigInitializer implements ConfigInitializer {

    /** Sentinel 相关的 Nacos 共享配置文件导入（optional 前缀保证文件不存在时不阻断启动） */
    private static final String IMPORTS = "optional:nacos:cloud-sentinel.yml";

    /** Sentinel 初始化日志特征片段，用于识别并丢弃对应的标准输出 */
    private static final String BANNER_FLAG = "INFO: Sentinel log";

    /** Sentinel 心跳上报接口路径属性键 */
    private static final String HEARTBEAT_API_PATH_KEY = "csp.sentinel.heartbeat.api.path";

    /** Sentinel 心跳上报接口路径 */
    private static final String HEARTBEAT_API_PATH_VALUE = "/sentinel/registry/machine";

    /**
     * 设置心跳上报路径，导入 Sentinel 共享配置文件，并屏蔽 Sentinel 初始化日志输出。
     * <p>
     * 依次写入心跳上报接口路径，将 {@code cloud-sentinel.yml} 以 optional
     * 前插方式合并到 {@code spring.config.import} 导入列表，并将 Sentinel
     * 初始化日志特征注册到 {@code BaseApplication} 的统一过滤列表。
     * </p>
     *
     * @param properties 系统属性容器
     */
    @Override
    public void initialize(Properties properties) {
        // 设置 Sentinel 客户端向控制台上报心跳的接口路径
        properties.setProperty(HEARTBEAT_API_PATH_KEY, HEARTBEAT_API_PATH_VALUE);
        properties.merge(
                SpringPropertyConstants.SPRING_CONFIG_IMPORT,
                IMPORTS,
                (existing, incoming) -> incoming + SymbolConstants.COMMA + existing
        );
        BaseApplication.addBannerFilter(BANNER_FLAG);
    }

}
