package com.maozi.snailjob.job.config;

import com.maozi.BaseApplication;
import com.maozi.common.constant.SpringPropertyConstants;
import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.spi.ConfigInitializer;

import java.util.Properties;

/**
 * 任务调度与重试运行时配置初始化器
 * <p>
 * 通过 SPI 机制被 {@code BaseApplication} 加载，将 SnailJob 相关
 * Nacos 共享配置文件前插到系统属性 {@code spring.config.import} 导入列表，
 * 并注册 SnailJob 启动 banner 过滤特征。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public class SnailJobConfigInitializer implements ConfigInitializer {

    /**
     * 任务调度与重试相关的 Nacos 共享配置文件导入
     * （optional 前缀保证文件不存在时不阻断启动）
     */
    private static final String NACOS_IMPORTS = "optional:nacos:boot-snailjob.yml";

    /** SnailJob 启动 banner 特征片段，用于识别并丢弃 banner 输出 */
    private static final String BANNER_FLAG = ":: Snail Job ::";

    /**
     * 将 SnailJob 共享配置文件前插到 Nacos 配置导入列表，并注册 banner 过滤特征。
     * <p>
     * 若 {@code spring.config.import} 已有值则以逗号前插合并；
     * 同时向 {@code BaseApplication} 注册 banner 过滤特征，丢弃 SnailJob 启动时直接打印到标准输出的 banner。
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

        BaseApplication.addBannerFilter(BANNER_FLAG);
    }

}
