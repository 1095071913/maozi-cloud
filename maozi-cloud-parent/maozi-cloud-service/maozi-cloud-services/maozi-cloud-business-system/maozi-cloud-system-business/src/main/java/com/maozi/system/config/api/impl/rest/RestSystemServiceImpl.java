package com.maozi.system.config.api.impl.rest;

import cn.hutool.extra.cglib.CglibUtil;
import com.maozi.common.ResultUtils;
import com.maozi.common.result.AbstractBaseResult;
import com.maozi.service.api.annotation.RestService;
import com.maozi.system.config.api.rest.RestSystemService;
import com.maozi.system.config.properties.SystemProperties;
import com.maozi.system.config.result.SystemPropertiesResult;
import jakarta.annotation.Resource;

/**
 * 系统 REST 服务实现类
 * <p>
 * 基于 {@link SystemProperties} 提供系统配置属性的 RESTful 查询接口。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@RestService
public class RestSystemServiceImpl implements RestSystemService {

    /** 系统配置属性，包含项目名称、公司名称、图标等系统级配置信息 */
    @Resource
    private SystemProperties systemProperties;

    /**
     * 获取系统配置属性信息
     *
     * @return 包含系统配置属性信息的统一响应结果
     */
    @Override
    public AbstractBaseResult<SystemPropertiesResult> getResult() {
        return ResultUtils.success(CglibUtil.copy(systemProperties, SystemPropertiesResult.class));
    }

}
