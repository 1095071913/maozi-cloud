package com.maozi.system.user.api;

import com.maozi.oauth.token.param.ClientUserParam;

import java.util.List;

/**
 * 用户服务接口
 * <p>
 * 提供用户信息的公共查询服务，支持单个与批量获取客户端用户信息。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public interface UserService {

    /**
     * 根据用户ID获取客户端用户信息
     *
     * @param id 用户ID
     * @return 客户端用户信息参数对象，包含用户名和客户端ID
     * @throws com.maozi.common.result.error.exception.BusinessResultException 用户不存在时抛出
     */
    ClientUserParam getClientUserById(Long id);

    /**
     * 根据用户ID列表批量获取客户端用户信息
     *
     * @param ids 用户ID列表，不能为空
     * @return 客户端用户信息参数对象列表
     * @throws com.maozi.common.result.error.exception.BusinessResultException 用户ID列表为空时抛出
     */
    List<ClientUserParam> listClientUserByIds(List<Long> ids);

}
