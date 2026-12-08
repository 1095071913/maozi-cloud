package com.maozi.swagger.config;

import com.maozi.common.constant.RemoteConstant;
import com.maozi.common.constant.SpringPropertyConstant;
import com.maozi.common.enums.EnvironmentTypeEnum;
import com.maozi.common.spi.ConfigInitializer;

import java.util.Properties;

/**
 * Swagger/OpenAPI 配置初始化器
 * <p>
 * 根据运行环境设置 {@code springdoc.api-docs.enabled}：生产环境（prod）关闭
 * API 文档暴露，避免泄露接口元数据；同时通过 {@code springdoc.paths-to-exclude}
 * 过滤 {@code /remote} 前缀的服务间内部调用接口，均通过 SPI 设置稳定生效。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public class SwaggerConfigInitializer implements ConfigInitializer {

    /** 排除的接口路径前缀（Ant 风格），用于屏蔽内部 /remote 接口文档 */
    private static final String EXCLUDE_REMOTE_PATHS = RemoteConstant.REMOTE_PREFIX_PATH + "/**";

    /** API 文档开关属性键 */
    private static final String SPRINGDOC_API_DOCS_ENABLED_KEY = "springdoc.api-docs.enabled";

    /** API 文档排除路径属性键 */
    private static final String SPRINGDOC_PATHS_TO_EXCLUDE_KEY = "springdoc.paths-to-exclude";

    /**
     * 根据运行环境设置 API 文档开关，并排除内部接口路径。
     * <p>
     * 当前环境为生产环境时关闭 {@code springdoc.api-docs.enabled}，
     * 其余环境开启；同时将 {@code /remote} 前缀路径加入
     * {@code springdoc.paths-to-exclude}，屏蔽服务间内部调用接口的文档。
     * </p>
     *
     * @param properties 系统属性容器
     */
    @Override
    public void initialize(Properties properties) {
        String environment = properties.getProperty(SpringPropertyConstant.APPLICATION_ENVIRONMENT);
        boolean apiDocsEnabled = !EnvironmentTypeEnum.PROD.getDesc().equals(environment);
        properties.setProperty(SPRINGDOC_API_DOCS_ENABLED_KEY, Boolean.toString(apiDocsEnabled));
        properties.setProperty(SPRINGDOC_PATHS_TO_EXCLUDE_KEY, EXCLUDE_REMOTE_PATHS);
    }

}
