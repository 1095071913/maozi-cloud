package com.maozi.system.config.api.rest;

import com.maozi.common.result.AbstractBaseResult;
import com.maozi.service.annotation.http.Get;
import com.maozi.system.config.result.SystemPropertiesResult;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * 系统配置服务 REST 接口
 *
 * @author maozi
 * @date 2026/11/08
 */
@Tag(name = "系统模块")
public interface RestSystemService {

    /** 基础请求路径前缀 */
    String PATH = "/config";

    /**
     * 获取系统属性配置详情
     *
     * @return 系统属性配置（项目名称、公司名称、图标、环境、描述与版权）
     */
    @Get(value = PATH + "/system/get", description = "详情")
    AbstractBaseResult<SystemPropertiesResult> getResult();

}
