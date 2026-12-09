package com.maozi.system.config.api;

import com.maozi.system.config.result.ConfigDropDownResult;

/**
 * 全局配置服务接口
 * <p>
 * 定义全局配置模块的内部业务方法，供本服务内部及 REST/RPC 实现层复用。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public interface ConfigService {

    /**
     * 根据配置名称获取配置信息
     * <p>
     * 配置名称业务上全局唯一，实现类应在名称为空或空白串时抛出业务异常。
     * </p>
     *
     * @param name 配置名称
     * @return 配置信息，包含配置 ID、名称、别名与配置值；配置不存在时返回 null
     * @throws com.maozi.common.result.error.exception.BusinessResultException 配置名称为空或空白串时抛出
     */
    ConfigDropDownResult commonGetConfigByName(String name);

}
