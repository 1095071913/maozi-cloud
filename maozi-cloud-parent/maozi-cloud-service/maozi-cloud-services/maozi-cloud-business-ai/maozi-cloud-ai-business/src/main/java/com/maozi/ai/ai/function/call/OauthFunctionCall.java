package com.maozi.ai.ai.function.call;

import cn.hutool.core.util.RandomUtil;
import com.maozi.common.CollectionUtil;
import com.maozi.common.ObjectUtil;
import com.maozi.common.result.AbstractBaseResult;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import com.maozi.oauth.client.api.rpc.RpcClientService;
import com.maozi.oauth.client.dto.ClientDTO;
import com.maozi.oauth.client.enums.AuthTypeEnum;
import com.maozi.oauth.client.param.ClientSaveUpdateParam;
import com.maozi.service.api.annotation.RemoteResource;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

/**
 * OAuth 客户端 AI 工具调用
 * <p>
 * 供 AI 对话通过 Spring AI 工具调用（Function Call）方式操作 OAuth 客户端，
 * 工具方法标注 {@code @PreAuthorize}，执行前会进行权限校验。
 * </p>
 *
 * @author maozi
 * @date 2026/11/14
 */
@Component
public class OauthFunctionCall {

    /** 随机生成的客户端密钥长度 */
    private static final int CLIENT_SECRET_LENGTH = 32;

    /** OAuth 客户端 RPC 服务，用于保存客户端 */
    @RemoteResource
    private RpcClientService rpcClientService;

    /**
     * 新增客户端
     * <p>
     * 随机生成 32 位客户端密钥，默认授予密码、刷新令牌、客户端凭证三种授权类型。
     * </p>
     *
     * @param name 客户端名称
     * @param accessTokenValiditySeconds 授权令牌有效期（秒），默认 2 小时
     * @param refreshTokenValiditySeconds 刷新令牌有效期（秒），默认 7 天
     * @return 保存结果，成功时返回的客户端数据中回填明文客户端密钥
     * @throws BusinessResultException 客户端名称为空、令牌有效期非正数，
     * 或 RPC 调用无返回时抛出
     */
    @PreAuthorize("hasAuthority('system:client:save')")
    @Tool(description = "新增客户端")
    public AbstractBaseResult<ClientDTO> saveClient(
            @ToolParam(description = "客户端名称") String name,
            @ToolParam(description = "授权令牌有效期 秒 默认2小时") Long accessTokenValiditySeconds,
            @ToolParam(description = "刷新令牌有效期 秒 默认7天") Long refreshTokenValiditySeconds
    ) {

        // 工具入参由大模型提取，不可信任，先做有效性校验
        if (StringUtils.isBlank(name)) {
            throw new BusinessResultException("客户端名称不能为空");
        }
        if (ObjectUtil.isNotNull(accessTokenValiditySeconds) && accessTokenValiditySeconds <= 0) {
            throw new BusinessResultException("授权令牌有效期必须大于 0");
        }
        if (ObjectUtil.isNotNull(refreshTokenValiditySeconds) && refreshTokenValiditySeconds <= 0) {
            throw new BusinessResultException("刷新令牌有效期必须大于 0");
        }

        ClientSaveUpdateParam param = new ClientSaveUpdateParam();
        param.setName(name);
        param.setClientSecret(RandomUtil.randomString(CLIENT_SECRET_LENGTH));
        param.setAuthorizationGrantTypes(CollectionUtil.newHashSet(AuthTypeEnum.PASSWORD,
                AuthTypeEnum.REFRESH_TOKEN, AuthTypeEnum.CLIENT_CREDENTIALS));
        param.setAccessTokenValiditySeconds(accessTokenValiditySeconds);
        param.setRefreshTokenValiditySeconds(refreshTokenValiditySeconds);

        // 远程调用返回对象可能为 null，判空防御
        AbstractBaseResult<ClientDTO> result = rpcClientService.aiSaveResult(param);
        if (ObjectUtil.isNull(result)) {
            throw new BusinessResultException(SystemErrorCode.SERVICE_RPC_ERROR);
        }

        // 缓存返回的客户端数据，避免同一方法内重复调用
        ClientDTO clientData = result.getData();
        if (result.isSuccess() && ObjectUtil.isNotNull(clientData)) {
            // 保存成功后将明文客户端密钥回填到返回数据（RPC 结果数据判空防御）
            clientData.setClientSecret(param.getClientSecret());
        }
        return result;
    }

}
