package com.maozi.config.spi;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import com.maozi.common.constant.SpringPropertyConstants;
import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.spi.ConfigInitializer;
import org.slf4j.LoggerFactory;

import java.util.Properties;

/**
 * Nacos 运行时配置初始化器
 * <p>
 * 通过 SPI 机制被 {@code BaseApplication} 加载，配置 Nacos 配置中心与注册中心的
 * 连接地址、命名空间及应用自身配置文件导入声明，并在启动前压低 Nacos 客户端日志级别。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public class NacosConfigInitializer implements ConfigInitializer {

    /** Nacos 客户端日志根路径，用于在 Spring 日志配置生效前压低其日志级别 */
    private static final String NACOS_CLIENT_LOGGER = "com.alibaba.nacos";

    /** 项目自定义的 Nacos 服务地址属性键 */
    private static final String PROJECT_NACOS_SERVER_KEY = "nacos.server";

    /** Nacos 服务地址默认占位符（优先取环境变量 APPLICATION_NACOS_SERVER） */
    private static final String PROJECT_NACOS_SERVER_VALUE = "${APPLICATION_NACOS_SERVER:maozi-cloud-basic-nacos:8848}";

    /** Nacos 命名空间占位符（跟随 application.environment 运行环境） */
    private static final String PROJECT_NACOS_NAMESPACE_VALUE = "${application.environment}";

    /** Nacos 配置中心服务地址属性键 */
    private static final String NACOS_CONFIG_SERVER_KEY = "spring.cloud.nacos.config.server-addr";

    /** Nacos 注册中心（服务发现）服务地址属性键 */
    private static final String NACOS_DISCOVERY_SERVER_KEY = "spring.cloud.nacos.discovery.server-addr";

    /** Nacos 配置中心命名空间属性键 */
    private static final String NACOS_CONFIG_NAMESPACE_KEY = "spring.cloud.nacos.config.namespace";

    /** Nacos 注册中心（服务发现）命名空间属性键 */
    private static final String NACOS_DISCOVERY_NAMESPACE_KEY = "spring.cloud.nacos.discovery.namespace";

    /** Nacos 配置导入前缀（optional 前缀保证文件不存在时不阻断启动） */
    private static final String NACOS_IMPORT_PREFIX = "optional:nacos:";

    /** 应用自身配置文件后缀 */
    private static final String CONFIG_FILE_SUFFIX = ".yml";

    /** Spring 属性占位符前缀 */
    private static final String PLACEHOLDER_PREFIX = "${";

    /** Spring 属性占位符后缀 */
    private static final String PLACEHOLDER_SUFFIX = "}";

    /**
     * 初始化 Nacos 配置中心与注册中心连接属性，并导入应用自身配置文件
     * <p>
     * 将 {@code {spring.application.name}.yml} 后插至 {@code spring.config.import} 末尾；
     * 若已定义 {@code nacos.server} 则以占位符引用该值，否则写入默认地址占位符，
     * 命名空间统一跟随 {@code application.environment}，并压低启动期 Nacos 客户端日志级别。
     * </p>
     *
     * @param properties 系统属性容器
     */
    @Override
    public void initialize(Properties properties) {

        // 后插应用自身配置文件至导入列表末尾，确保优先级高于共享配置（optional 避免缺失时阻断启动）
        properties.merge(
                SpringPropertyConstants.SPRING_CONFIG_IMPORT,
                NACOS_IMPORT_PREFIX + properties.getProperty(SpringPropertyConstants.SPRING_APPLICATION_NAME)
                        + CONFIG_FILE_SUFFIX,
                (existing, incoming) -> existing + SymbolConstants.COMMA + incoming
        );

        // 已定义项目级 nacos.server 时以占位符引用，否则回退默认地址占位符
        if (properties.containsKey(PROJECT_NACOS_SERVER_KEY)) {
            String projectNacosServerPlaceholder =
                    PLACEHOLDER_PREFIX + PROJECT_NACOS_SERVER_KEY + PLACEHOLDER_SUFFIX;
            properties.setProperty(NACOS_CONFIG_SERVER_KEY, projectNacosServerPlaceholder);
            properties.setProperty(NACOS_DISCOVERY_SERVER_KEY, projectNacosServerPlaceholder);
        } else {
            properties.setProperty(NACOS_CONFIG_SERVER_KEY, PROJECT_NACOS_SERVER_VALUE);
            properties.setProperty(NACOS_DISCOVERY_SERVER_KEY, PROJECT_NACOS_SERVER_VALUE);
        }

        // 配置中心与注册中心命名空间均跟随当前运行环境
        properties.setProperty(NACOS_CONFIG_NAMESPACE_KEY, PROJECT_NACOS_NAMESPACE_VALUE);
        properties.setProperty(NACOS_DISCOVERY_NAMESPACE_KEY, PROJECT_NACOS_NAMESPACE_VALUE);

        // 启动前将 Nacos 客户端日志压至 WARN，屏蔽 logback 初始化前的 INFO 刷屏（不影响运行期配置）
        if (LoggerFactory.getILoggerFactory() instanceof LoggerContext loggerContext) {
            loggerContext.getLogger(NACOS_CLIENT_LOGGER).setLevel(Level.WARN);
        }

    }

}
