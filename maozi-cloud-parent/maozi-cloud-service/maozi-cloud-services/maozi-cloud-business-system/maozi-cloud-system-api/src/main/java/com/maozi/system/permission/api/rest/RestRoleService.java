package com.maozi.system.permission.api.rest;

import com.maozi.base.enums.StatusEnum;
import com.maozi.base.param.RequestParam;
import com.maozi.base.result.DropDownResult;
import com.maozi.common.result.AbstractBaseResult;
import com.maozi.service.annotation.Delete;
import com.maozi.service.annotation.Get;
import com.maozi.service.annotation.Patch;
import com.maozi.service.annotation.Post;
import com.maozi.system.role.param.RoleSaveUpdateParam;
import com.maozi.system.role.result.RoleInfoResult;
import com.maozi.system.role.result.RoleListResult;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/**
 * 角色管理服务 REST 接口
 *
 * @author maozi
 * @date 2026/11/08
 */
@Tag(name = "角色模块")
public interface RestRoleService {

    /** 角色模块请求路径前缀 */
    String PATH = "/role";

    /**
     * 获取角色列表
     *
     * @return 角色列表
     */
    @Get(value = PATH + "/list", description = "列表")
    @PreAuthorize("hasAuthority('system:role:list')")
    AbstractBaseResult<List<RoleListResult>> listResult();

    /**
     * 保存新增角色
     * <p>
     * 保存角色并按参数同步建立角色与权限的绑定关系。
     * </p>
     *
     * @param param 角色保存参数
     * @return 新增角色 ID
     */
    @Post(value = PATH + "/save", description = "保存")
    @PreAuthorize("hasAuthority('system:role:save')")
    AbstractBaseResult<Long> saveResult(@RequestBody @Valid RoleSaveUpdateParam param);

    /**
     * 获取角色下拉列表
     * <p>
     * 用于新增或更新用户时选择角色。
     * </p>
     *
     * @return 角色下拉列表（含 ID 与名称）
     */
    @Get(value = PATH + "/dropDownList", description = "下拉列表")
    @PreAuthorize("hasAuthority('system:role:save') or hasAuthority('system:role:update')")
    AbstractBaseResult<List<DropDownResult>> dropDownListResult();

    // ===================== 单资源 =======================

    /** 单角色资源请求路径前缀 */
    String CURRENT_PATH = PATH + "/{id}";

    /**
     * 获取角色详情
     * <p>
     * 角色不存在时抛出业务异常。
     * </p>
     *
     * @param id 角色 ID
     * @return 角色详情（含关联权限 ID 列表）
     */
    @Get(value = CURRENT_PATH + "/get", description = "详情")
    @PreAuthorize("hasAuthority('system:role:get')")
    AbstractBaseResult<RoleInfoResult> getResult(@PathVariable Long id);

    /**
     * 删除角色
     * <p>
     * 角色已被用户绑定时抛出业务异常；删除时级联解除关联权限。
     * </p>
     *
     * @param id 角色 ID
     * @return 操作结果
     */
    @Delete(value = CURRENT_PATH + "/remove", description = "删除")
    @PreAuthorize("hasAuthority('system:role:remove')")
    AbstractBaseResult<Void> removeByIdResult(@PathVariable Long id);

    /**
     * 更新角色信息
     * <p>
     * 更新角色并按参数同步维护角色与权限的绑定关系。
     * </p>
     *
     * @param id    角色 ID
     * @param param 角色更新参数
     * @return 操作结果
     */
    @Patch(value = CURRENT_PATH + "/update", description = "更新")
    @PreAuthorize("hasAuthority('system:role:update')")
    AbstractBaseResult<Void> updateResult(@PathVariable Long id, @RequestBody RoleSaveUpdateParam param);

    /**
     * 更新角色状态
     * <p>
     * 禁用已被用户绑定的角色时抛出业务异常。
     * </p>
     *
     * @param id    角色 ID
     * @param param 目标状态参数（启用/禁用）
     * @return 操作结果
     */
    @Patch(value = CURRENT_PATH + "/updateStatus", description = "更新状态")
    @PreAuthorize("hasAuthority('system:role:update')")
    AbstractBaseResult<Void> updateStatusResult(@PathVariable Long id, @RequestBody RequestParam<StatusEnum> param);

}
