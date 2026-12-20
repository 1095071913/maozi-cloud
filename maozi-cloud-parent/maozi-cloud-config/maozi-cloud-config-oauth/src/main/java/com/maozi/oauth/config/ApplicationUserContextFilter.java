package com.maozi.oauth.config;

import com.maozi.common.ObjectUtils;
import com.maozi.common.context.CurrentUserInfoContext;
import com.maozi.common.dto.CurrentUserInfoDTO;
import com.maozi.oauth.token.constant.Oauth2TokenUserClaimConstants;
import jakarta.annotation.Nonnull;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.DefaultOAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.core.OAuth2TokenIntrospectionClaimNames;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 应用用户上下文拦截器
 * <p>
 * 在 HTTP 请求处理前从 Spring Security 上下文中提取当前认证用户 ID、clientId、
 * 用户名与权限列表，封装为 {@link CurrentUserInfoDTO} 后存入
 * {@link CurrentUserInfoContext} 线程本地变量；上下文的清理由 config-web 模块的
 * {@code ApplicationContextFilter} 统一完成，防止线程复用导致数据泄漏。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
@Component
public class ApplicationUserContextFilter implements HandlerInterceptor {

    /**
     * 请求处理前从 Security 上下文提取认证用户信息并存入线程上下文
     *
     * @param request  HTTP 请求
     * @param response HTTP 响应
     * @param handler  目标处理器
     * @return 始终返回 true，放行请求
     */
    @Override
    public boolean preHandle(@Nonnull HttpServletRequest request, @Nonnull HttpServletResponse response,
            @Nonnull Object handler) {

        // 获取当前认证信息（OAuth2 认证时主体为 DefaultOAuth2AuthenticatedPrincipal）
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (ObjectUtils.isNotNull(authentication) && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof DefaultOAuth2AuthenticatedPrincipal principal) {

            Long userId = principal.getAttribute(Oauth2TokenUserClaimConstants.USER_ID);

            // client_id 在令牌声明中以字符串形式存储，需转换为 Long；非纯数字格式时记录告警并保持 null，避免 500
            Long clientId = null;
            String clientIdStr = principal.getAttribute(OAuth2TokenIntrospectionClaimNames.CLIENT_ID);
            if (StringUtils.isNotBlank(clientIdStr)) {
                try {
                    clientId = Long.parseLong(clientIdStr.trim());
                } catch (NumberFormatException e) {
                    log.warn("Invalid numeric client_id claim: {}", clientIdStr, e);
                }
            }

            // 封装用户信息（含权限列表）存入线程上下文，返回标准 ArrayList 兼容序列化传播
            List<String> authorities = authentication.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .collect(Collectors.toList());
            CurrentUserInfoDTO currentUserInfo =
                    new CurrentUserInfoDTO(userId, clientId, authentication.getName(), authorities);
            CurrentUserInfoContext.CONTEXT.set(currentUserInfo);
        }

        return true;

    }

}
