package com.maozi.oauth.token.config.authorization.password;

import com.maozi.oauth.token.config.authorization.base.BaseGrantAuthenticationConverter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 密码模式认证转换器
 * <p>
 * 将HTTP请求中的密码模式（password grant type）参数转换为PasswordAuthenticationToken。
 * 负责校验请求中的用户名和密码参数是否为空。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public class PasswordAuthenticationConverter extends BaseGrantAuthenticationConverter<PasswordAuthenticationToken> {

    /** 授权类型标识：密码模式 */
    private static final String GRANT_TYPE = OAuth2ParameterNames.PASSWORD;

    /** 参数缺失或重复时的 OAuth2 错误码 */
    private static final String ERROR_CODE_BAD_REQUEST = "400";

    /**
     * 返回当前转换器支持的授权类型
     *
     * @return 授权类型标识（password）
     */
    @Override
    public String getGrantType() {
        return GRANT_TYPE;
    }

    /**
     * 校验请求参数
     * <p>
     * 检查请求中的username和password参数是否存在且有效。
     * 如果参数为空或存在多个值，则抛出OAuth2认证异常。
     * </p>
     *
     * @param request HTTP请求对象
     * @throws OAuth2AuthenticationException 当用户名或密码为空或存在多个值时抛出
     */
    @Override
    public void checkParams(HttpServletRequest request) {

        MultiValueMap<String, String> parameters = getParameters(request);

        // 单次读取值列表完成非空与唯一性校验，避免重复查询同一键
        List<String> usernameValues = parameters.get(OAuth2ParameterNames.USERNAME);
        String username = usernameValues == null || usernameValues.isEmpty() ? null : usernameValues.get(0);
        if (!StringUtils.hasText(username) || usernameValues.size() != 1) {
            throw new OAuth2AuthenticationException(
                    new OAuth2Error(ERROR_CODE_BAD_REQUEST, "账号不能为空", ACCESS_TOKEN_REQUEST_ERROR_URI));
        }

        List<String> passwordValues = parameters.get(OAuth2ParameterNames.PASSWORD);
        String password = passwordValues == null || passwordValues.isEmpty() ? null : passwordValues.get(0);
        if (!StringUtils.hasText(password) || passwordValues.size() != 1) {
            throw new OAuth2AuthenticationException(
                    new OAuth2Error(ERROR_CODE_BAD_REQUEST, "密码不能为空", ACCESS_TOKEN_REQUEST_ERROR_URI));
        }

    }

}
