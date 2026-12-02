package com.maozi.common.properties;

import com.maozi.common.CollectionUtil;
import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * API 白名单配置属性
 * <p>
 * 定义不需要认证即可访问的 API 路径列表。包含系统默认白名单
 * （OAuth2 内省端点、Swagger 文档、Actuator 监控端点等）和
 * 通过配置文件自定义的项目级白名单。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Data
@Component
public class ApiWhitelistProperties {

    /** 系统默认白名单路径列表 */
    public static final List<String> DEFAULT_WHITE_LIST;

    /** 项目自定义白名单路径列表，通过 application-project-whitelist 配置 */
    @Value("${application-project-whitelist:}")
    private List<String> configWhitelist;

    static {

        // 使用不可变集合，防止运行期被外部增删导致全局白名单被篡改
        // OAuth2 令牌内省端点，供资源服务器验证令牌有效性；
        // Swagger UI 依赖的静态资源路径；Spring Boot Actuator 监控端点，用于健康检查和运维监控；
        // 应用配置相关端点；OpenAPI 3.0 API 文档端点
        DEFAULT_WHITE_LIST = List.of("/oauth2/introspect",
                "/remote/oauth/token/**/introspect",
                "/webjars/**",
                "/actuator/**",
                "/application/**",
                "/v3/api-docs/**");

    }

    /**
     * 获取完整白名单（系统默认白名单 + 项目自定义白名单）
     * <p>
     * 供安全配置与接口文档配置共用，避免各自重复实现合并逻辑。
     * </p>
     *
     * @return 完整白名单路径列表
     */
    public List<String> getAllWhitelist() {

        // 合并项目自定义白名单（可能未配置）：未配置时按空列表处理
        List<String> configWhitelist = getConfigWhitelist();
        if (CollectionUtil.isEmpty(configWhitelist)) {
            return CollectionUtil.newArrayList(DEFAULT_WHITE_LIST);
        }

        // 按两段总长度预留容量
        List<String> whitelist = CollectionUtil.newArrayList(DEFAULT_WHITE_LIST.size() + configWhitelist.size());
        whitelist.addAll(DEFAULT_WHITE_LIST);
        whitelist.addAll(configWhitelist);

        return whitelist;

    }

}
