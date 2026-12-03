package com.maozi.system.user.api.rpc;

import com.maozi.common.result.AbstractBaseResult;
import com.maozi.system.user.dto.SystemUserDTO;

/**
 * 系统用户 RPC 服务接口
 * <p>
 * 定义系统用户信息相关的 RPC 远程调用方法。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public interface RpcUserInfoService {

    /**
     * 根据用户 ID 查询系统用户信息及关联数据
     *
     * @param id      用户 ID
     * @param columns 查询列（保留参数，当前实现返回完整用户信息）
     * @return 系统用户信息结果
     * @throws com.maozi.common.result.error.exception.BusinessResultException 用户不存在时抛出
     */
    AbstractBaseResult<SystemUserDTO> getResult(Long id, String ... columns);

}
