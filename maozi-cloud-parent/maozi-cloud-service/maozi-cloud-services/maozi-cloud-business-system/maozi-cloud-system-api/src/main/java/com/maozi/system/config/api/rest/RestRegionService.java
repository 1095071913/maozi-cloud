package com.maozi.system.config.api.rest;

import com.maozi.base.result.DropDownResult;
import com.maozi.common.result.AbstractBaseResult;
import com.maozi.service.annotation.http.Get;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/**
 * 地区服务 REST 接口
 *
 * @author maozi
 * @date 2026/11/08
 */
@Tag(name = "地区模块")
public interface RestRegionService {

    /** 基础请求路径前缀 */
    String PATH = "/config";

    /**
     * 根据父级地区 ID 获取子地区下拉列表
     *
     * @param parentId 父级地区 ID
     * @return 子地区下拉列表（含 ID 与名称）
     */
    @Get(value = PATH + "/region/{parentId}/list", description = "列表")
    AbstractBaseResult<List<DropDownResult>> listResult(@PathVariable("parentId") Long parentId);

}
