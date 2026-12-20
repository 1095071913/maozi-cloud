package com.maozi.common.properties;

import com.maozi.common.CollectionUtils;
import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * API 白名单配置属性
 * <p>
 * 管理免认证访问的 API 路径，由系统默认白名单与配置项 {@code application-project-whitelist} 组成。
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

        // 默认不可变白名单：OAuth2 内省、Swagger/OpenAPI 文档、Actuator 监控及应用配置端点
        DEFAULT_WHITE_LIST = List.of("/oauth2/introspect",
                "/remote/oauth/token/**/introspect",
                "/webjars/**",
                "/actuator/**",
                "/application/**",
                "/v3/api-docs/**");

    }

    /**
     * 获取完整白名单（系统默认白名单 + 项目自定义白名单）
     *
     * @return 完整白名单路径列表
     */
    public List<String> getAllWhitelist() {

        // 未配置自定义白名单时直接返回默认白名单副本
        List<String> customWhitelist = getConfigWhitelist();
        if (CollectionUtils.isEmpty(customWhitelist)) {
            return CollectionUtils.newArrayList(DEFAULT_WHITE_LIST);
        }

        List<String> whitelist = CollectionUtils.newArrayList(DEFAULT_WHITE_LIST.size() + customWhitelist.size());
        whitelist.addAll(DEFAULT_WHITE_LIST);
        whitelist.addAll(customWhitelist);

        return whitelist;

    }

}
