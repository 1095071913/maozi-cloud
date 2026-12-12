package com.maozi.system.permission.api.rest;

import com.maozi.base.result.DropDownResult;
import com.maozi.common.result.AbstractBaseResult;
import com.maozi.service.annotation.Delete;
import com.maozi.service.annotation.Get;
import com.maozi.service.annotation.Patch;
import com.maozi.service.annotation.Post;
import com.maozi.system.permission.param.PermissionSaveUpdateParam;
import com.maozi.system.permission.result.PermissionInfoResult;
import com.maozi.system.permission.result.PermissionListResult;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/**
 * 权限管理服务 REST 接口
 *
 * @author maozi
 * @date 2026/11/08
 */
@Tag(name = "权限模块")
public interface RestPermissionService {

    /** 权限模块请求路径前缀 */
    String PATH = "/permission";

    /**
     * 获取权限列表
     * <p>
     * 返回平铺的权限列表（含上级 ID，供前端组装树形结构），按深度与排序序号降序排列。
     * </p>
     *
     * @return 权限列表
     */
    @Get(value = PATH + "/list", description = "列表")
    @PreAuthorize("hasAuthority('system:permission:list')")
    AbstractBaseResult<List<PermissionListResult>> listResult();

    /**
     * 保存新增权限
     *
     * @param param 权限保存参数
     * @return 新增权限 ID
     */
    @Post(value = PATH + "/save", description = "保存")
    @PreAuthorize("hasAuthority('system:permission:save')")
    AbstractBaseResult<Long> saveResult(@RequestBody @Valid PermissionSaveUpdateParam param);

    /**
     * 获取权限下拉列表
     * <p>
     * 用于新增或更新权限时选择上级权限；运行时元素为 {@code PermissionDropDownResult}，
     * 除 ID、名称外还包含上级 ID、深度、类型与排序字段。
     * </p>
     *
     * @return 权限下拉列表
     */
    @Get(value = PATH + "/dropDownList", description = "下拉列表")
    @PreAuthorize("hasAuthority('system:permission:save') or hasAuthority('system:permission:update')")
    AbstractBaseResult<List<DropDownResult>> dropDownListResult();

    // ================== 单资源 ==================

    /** 单权限资源请求路径前缀 */
    String CURRENT_PATH = PATH + "/{id}";

    /**
     * 获取权限详情
     * <p>
     * 权限不存在时抛出业务异常。
     * </p>
     *
     * @param id 权限 ID
     * @return 权限详情
     */
    @Get(value = CURRENT_PATH + "/get", description = "详情")
    @PreAuthorize("hasAuthority('system:permission:get')")
    AbstractBaseResult<PermissionInfoResult> getResult(@PathVariable Long id);

    /**
     * 删除权限
     * <p>
     * 权限已被角色绑定或存在子权限时抛出业务异常。
     * </p>
     *
     * @param id 权限 ID
     * @return 操作结果
     */
    @Delete(value = CURRENT_PATH + "/remove", description = "删除")
    @PreAuthorize("hasAuthority('system:permission:remove')")
    AbstractBaseResult<Void> removeByIdResult(@PathVariable Long id);

    /**
     * 更新权限信息
     *
     * @param id    权限 ID
     * @param param 权限更新参数
     * @return 操作结果
     */
    @Patch(value = CURRENT_PATH + "/update", description = "更新")
    @PreAuthorize("hasAuthority('system:permission:update')")
    AbstractBaseResult<Void> updateResult(@PathVariable Long id, @RequestBody PermissionSaveUpdateParam param);

}
