package com.maozi.system.config.api.rpc;

import com.maozi.common.result.AbstractBaseResult;

/**
 * 全局配置 RPC 服务接口
 * <p>
 * 供其他微服务通过 RPC 获取系统全局配置。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public interface RpcConfigService {

    /**
     * 根据配置键名获取配置值
     * <p>
     * 配置键名对应全局唯一的配置名称（name），为空时抛出业务异常；配置不存在时 data 为 null。
     * </p>
     *
     * @param key 配置键名（非空）
     * @return 配置值，不存在时 data 为 null
     */
    AbstractBaseResult<String> getResult(String key);

}
