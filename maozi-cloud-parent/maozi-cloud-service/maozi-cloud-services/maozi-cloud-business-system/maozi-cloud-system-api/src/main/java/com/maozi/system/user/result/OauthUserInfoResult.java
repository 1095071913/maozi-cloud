package com.maozi.system.user.result;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * OAuth 认证用户信息结果
 * <p>
 * 供授权服务器进行认证校验与权限填充。
 * </p>
 *
 * @author pengjinlong
 * @date 2026/8/13
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OauthUserInfoResult implements Serializable {
    /** 序列化标识 */
    @Serial
    private static final long serialVersionUID = 1L;

    /** 用户 ID */
    @Schema(description = "用户ID")
    private Long userId;

    /** 用户加密后的登录密码 */
    @Schema(description = "用户密码")
    @ToString.Exclude
    private String password;

    /** 用户拥有的权限标识列表 */
    @Schema(description = "权限列表")
    private List<String> authorities;

}
