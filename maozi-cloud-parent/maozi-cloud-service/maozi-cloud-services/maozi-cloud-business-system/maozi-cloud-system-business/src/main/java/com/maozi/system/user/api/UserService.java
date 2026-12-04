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
     */
    ClientUserParam getClientUserById(Long id);

    /**
     * 根据用户ID列表批量获取客户端用户信息
     *
     * @param ids 用户ID列表
     * @return 客户端用户信息参数对象列表
     */
    List<ClientUserParam> listClientUserByIds(List<Long> ids);

}
