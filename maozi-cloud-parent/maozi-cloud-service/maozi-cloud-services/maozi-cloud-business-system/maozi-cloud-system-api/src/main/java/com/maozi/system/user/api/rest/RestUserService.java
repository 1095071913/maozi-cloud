package com.maozi.system.user.api.rest;

import com.maozi.base.enums.StatusEnum;
import com.maozi.base.param.PageParam;
import com.maozi.base.param.RequestParam;
import com.maozi.base.result.PageResult;
import com.maozi.common.result.AbstractBaseResult;
import com.maozi.service.annotation.Delete;
import com.maozi.service.annotation.Get;
import com.maozi.service.annotation.Patch;
import com.maozi.service.annotation.Post;
import com.maozi.system.user.param.UserIndividualUpdateParam;
import com.maozi.system.user.param.UserListParam;
import com.maozi.system.user.param.UserSaveUpdateParam;
import com.maozi.system.user.result.UserIndividualInfoResult;
import com.maozi.system.user.result.UserInfoResult;
import com.maozi.system.user.result.UserListResult;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 用户管理服务 REST 接口
 * <p>
 * 除用户增删改查外，还提供基于当前登录认证信息的个人详情查询与个人信息更新接口。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Tag(name = "用户模块")
public interface RestUserService {

    /** 用户模块请求路径前缀 */
    String PATH = "/user";

    /**
     * 获取用户分页列表
     *
     * @param pageParam 分页查询参数（支持按用户名称前缀模糊查询）
     * @return 用户分页列表
     */
    @Post(value = PATH + "/list", description = "列表")
    @PreAuthorize("hasAuthority('system:user:list')")
    AbstractBaseResult<PageResult<UserListResult>> listResult(@RequestBody PageParam<UserListParam> pageParam);

    /**
     * 保存新增用户
     * <p>
     * 校验客户端可用性与同客户端下用户名唯一性，加密密码并同步建立角色绑定关系。
     * </p>
     *
     * @param param 用户保存参数
     * @return 新增用户 ID
     */
    @Post(value = PATH + "/save", description = "保存")
    @PreAuthorize("hasAuthority('system:user:save')")
    AbstractBaseResult<Long> saveResult(@RequestBody @Valid UserSaveUpdateParam param);

    // ================== 指定资源 ===================

    /** 单用户资源请求路径前缀 */
    String CURRENT_PATH = PATH + "/{id}";

    /**
     * 获取用户详情
     * <p>
     * 用户不存在时抛出业务异常。
     * </p>
     *
     * @param id 用户 ID
     * @return 用户详情（含所属客户端与关联角色 ID 列表）
     */
    @Get(value = CURRENT_PATH + "/get", description = "详情")
    @PreAuthorize("hasAuthority('system:user:get')")
    AbstractBaseResult<UserInfoResult> getResult(@PathVariable Long id);

    /**
     * 删除用户
     * <p>
     * 解除角色绑定并销毁该用户全部 OAuth2 令牌（强制下线）；用户不存在时静默返回。
     * </p>
     *
     * @param id 用户 ID
     * @return 操作结果
     */
    @Delete(value = CURRENT_PATH + "/remove", description = "删除")
    @PreAuthorize("hasAuthority('system:user:remove')")
    AbstractBaseResult<Void> removeByIdResult(@PathVariable Long id);

    /**
     * 更新用户状态（启用/禁用）
     * <p>
     * 状态未变化时直接返回；变更为禁用时销毁该用户全部 OAuth2 令牌（强制下线）。
     * </p>
     *
     * @param id    用户 ID
     * @param param 目标状态参数（启用/禁用）
     * @return 操作结果
     */
    @Patch(value = CURRENT_PATH + "/updateStatus", description = "更新状态")
    @PreAuthorize("hasAuthority('system:user:update')")
    AbstractBaseResult<Void> updateStatusResult(@PathVariable Long id, @RequestBody RequestParam<StatusEnum> param);

    /**
     * 更新用户信息
     * <p>
     * 更新时忽略账号与客户端 ID，同步维护角色绑定；目标状态为禁用时销毁该用户全部 OAuth2 令牌。
     * </p>
     *
     * @param id    用户 ID
     * @param param 用户更新参数
     * @return 操作结果
     */
    @Patch(value = CURRENT_PATH + "/update", description = "更新")
    @PreAuthorize("hasAuthority('system:user:update')")
    AbstractBaseResult<Void> updateResult(@PathVariable Long id, @RequestBody UserSaveUpdateParam param);

    // ====================== 个人 =========================

    /** 当前登录用户个人信息请求路径前缀 */
    String INDIVIDUAL_PATH = PATH + "/individual";

    /**
     * 获取当前登录用户的个人详情
     * <p>
     * 基于当前登录认证上下文自动定位用户，未登录或用户不存在时抛出业务异常。
     * </p>
     *
     * @return 当前登录用户个人信息（含姓名、头像与权限标识列表）
     */
    @Get(value = INDIVIDUAL_PATH + "/get", description = "个人详情")
    AbstractBaseResult<UserIndividualInfoResult> individualGetResult();

    /**
     * 更新当前登录用户的个人信息
     * <p>
     * 基于当前登录认证上下文更新姓名、头像或密码（修改密码需同时传入旧密码与新密码）；
     * 更新成功后销毁当前客户端下的全部 OAuth2 令牌并指示前端跳转登录页。
     * </p>
     *
     * @param param 个人信息更新参数
     * @return 操作结果
     */
    @Patch(value = INDIVIDUAL_PATH + "/update", description = "个人信息更新")
    AbstractBaseResult<Void> individualUpdateResult(@RequestBody UserIndividualUpdateParam param);

}
