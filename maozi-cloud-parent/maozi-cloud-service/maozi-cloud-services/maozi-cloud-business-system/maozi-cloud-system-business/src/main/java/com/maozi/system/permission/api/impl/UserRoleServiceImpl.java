package com.maozi.system.permission.api.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.maozi.common.CollectionUtil;
import com.maozi.common.ObjectUtil;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.service.api.impl.BaseServiceImpl;
import com.maozi.system.constant.SystemServiceConstant;
import com.maozi.system.permission.api.RoleService;
import com.maozi.system.permission.api.UserRoleService;
import com.maozi.system.permission.domain.UserRoleDO;
import com.maozi.system.permission.mapper.UserRoleMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 用户角色关系服务实现类
 * <p>实现用户与角色绑定关系的管理逻辑，包括绑定关系校验、
 * 批量绑定/解绑、根据用户或角色查询关联关系以及用户解绑等功能。</p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Service
public class UserRoleServiceImpl extends BaseServiceImpl<UserRoleMapper, UserRoleDO> implements UserRoleService {

    /** 资源名称，用于异常提示信息 */
    public static final String RESOURCE_NAME = "用户角色关系";

    /** 删除校验失败提示语：角色已被用户绑定 */
    private static final String BIND_FORBIDDEN_BY_USER_MESSAGE = "【角色】已被用户绑定";

    /** 解绑校验失败提示语：用户未绑定该角色 */
    private static final String UNBIND_FORBIDDEN_NOT_BOUND_MESSAGE = "【用户】未绑定该角色";

    /** 入参校验失败提示语：用户ID不能为空 */
    private static final String USER_ID_REQUIRED_MESSAGE = "【用户ID】不能为空";

    /** 角色服务，用于校验角色是否存在 */
    @Resource(name = SystemServiceConstant.ROLE_SERVICE)
    private RoleService roleService;

    /** 获取资源名称 */
    @Override
    public String getResourceName() {
        return RESOURCE_NAME;
    }

    /**
     * 检查指定角色是否已被用户绑定
     *
     * @param roleId 角色ID
     * @throws com.maozi.common.result.error.exception.BusinessResultException 角色已被用户绑定时抛出
     */
    @Override
    public void checkUserBindRoleByRole(Long roleId) {
        LambdaQueryWrapper<UserRoleDO> wrapper = Wrappers.<UserRoleDO>lambdaQuery().eq(UserRoleDO::getRoleId, roleId);
        ObjectUtil.checkConditionThrowError(super.count(wrapper) < 1,
                SystemErrorCode.BUSINESS_ERROR_DEFAULT_CODE, BIND_FORBIDDEN_BY_USER_MESSAGE);
    }

    /**
     * 更新用户与角色的绑定关系
     * <p>批量绑定：对每个待绑定角色ID，校验角色存在且尚未绑定后进行保存；
     * 批量解绑：对每个待解绑角色ID，直接删除对应的绑定记录。</p>
     *
     * @param userId 用户ID，不能为空
     * @param bindRoleIds 需要绑定的角色ID列表，其中的 null 元素会被跳过
     * @param unbindRoleIds 需要解绑的角色ID列表，其中的 null 元素会被跳过
     * @throws com.maozi.common.result.error.exception.BusinessResultException 用户ID为空时抛出
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateBind(Long userId, List<Long> bindRoleIds, List<Long> unbindRoleIds) {

        // 用户ID为空时，更新与删除条件会缺失用户维度而误删其它数据，必须先校验
        ObjectUtil.checkConditionThrowError(ObjectUtil.isNotNull(userId), SystemErrorCode.PARAM_ERROR,
                USER_ID_REQUIRED_MESSAGE);

        if (CollectionUtil.isNotEmpty(bindRoleIds)) {

            // 过滤 null 元素并去重（入参为 List，可能含重复角色 ID）
            Set<Long> validBindIds = bindRoleIds.stream()
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());

            if (!validBindIds.isEmpty()) {
                // 批量查询该用户已绑定的角色 ID，避免循环逐条 count（N+1 SQL）
                Set<Long> boundIds = super.list(Wrappers.<UserRoleDO>lambdaQuery()
                        .select(UserRoleDO::getRoleId)
                        .eq(UserRoleDO::getUserId, userId)
                        .in(UserRoleDO::getRoleId, validBindIds))
                        .stream()
                        .map(UserRoleDO::getRoleId)
                        .collect(Collectors.toSet());

                List<Long> unboundCandidates = validBindIds.stream()
                        .filter(roleId -> !boundIds.contains(roleId))
                        .toList();

                if (!unboundCandidates.isEmpty()) {
                    // 批量校验待绑定角色真实存在，再一次性批量插入
                    Set<Long> existingRoleIds = roleService.listExistingIds(unboundCandidates);
                    List<UserRoleDO> toSave = unboundCandidates.stream()
                            .filter(existingRoleIds::contains)
                            .<UserRoleDO>map(roleId -> UserRoleDO.builder().userId(userId).roleId(roleId).build())
                            .toList();
                    if (!toSave.isEmpty()) {
                        super.saveBatch(toSave);
                    }
                }
            }

        }

        if (CollectionUtil.isNotEmpty(unbindRoleIds)) {

            // 过滤 null 元素：否则条件缺失角色维度可能误删该用户的全部角色绑定
            Set<Long> validUnbindIds = unbindRoleIds.stream()
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());

            if (!validUnbindIds.isEmpty()) {
                super.remove(Wrappers.<UserRoleDO>lambdaQuery()
                        .eq(UserRoleDO::getUserId, userId)
                        .in(UserRoleDO::getRoleId, validUnbindIds));
            }

        }

    }

    /**
     * 根据用户ID获取关联的角色ID列表
     *
     * @param userId 用户ID
     * @return 角色ID列表
     */
    @Override
    public List<Long> listRoleByUserId(Long userId) {

        LambdaQueryWrapper<UserRoleDO> wrapper = Wrappers.lambdaQuery();
        wrapper.select(UserRoleDO::getRoleId);
        wrapper.eq(UserRoleDO::getUserId, userId);

        // 返回标准 ArrayList 以兼容 Dubbo Hessian2 序列化
        return super.list(wrapper).stream().map(UserRoleDO::getRoleId).collect(Collectors.toList());

    }

    /**
     * 检查指定用户是否绑定了指定角色
     *
     * @param userId 用户ID
     * @param roleId 角色ID
     * @throws com.maozi.common.result.error.exception.BusinessResultException 用户未绑定该角色时抛出
     */
    @Override
    public void checkUserBindRole(Long userId, Long roleId) {

        LambdaQueryWrapper<UserRoleDO> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(UserRoleDO::getUserId, userId);
        wrapper.eq(UserRoleDO::getRoleId, roleId);

        ObjectUtil.checkConditionThrowError(super.count(wrapper) > 0,
                SystemErrorCode.BUSINESS_ERROR_DEFAULT_CODE, UNBIND_FORBIDDEN_NOT_BOUND_MESSAGE);
    }

    /**
     * 根据角色ID获取关联的用户ID列表
     *
     * @param roleId 角色ID
     * @return 用户ID列表
     */
    @Override
    public List<Long> listUserByRoleId(Long roleId) {

        // 显式按角色 ID 构造查询条件，避免与实体条件重复生成 role_id 判断
        LambdaQueryWrapper<UserRoleDO> wrapper = Wrappers.lambdaQuery();

        wrapper.select(UserRoleDO::getUserId);
        wrapper.eq(UserRoleDO::getRoleId, roleId);

        // 返回标准 ArrayList 以兼容 Dubbo Hessian2 序列化
        return super.list(wrapper).stream().map(UserRoleDO::getUserId).collect(Collectors.toList());

    }

    /**
     * 解除用户与所有角色的绑定关系
     * <p>删除指定用户关联的所有用户角色记录。</p>
     *
     * @param userId 用户ID，不能为空
     * @throws com.maozi.common.result.error.exception.BusinessResultException 用户ID为空时抛出
     */
    @Override
    public void userUnbind(Long userId) {
        // 用户ID为空时删除条件为空，会演变为全表删除，必须先校验
        ObjectUtil.checkConditionThrowError(ObjectUtil.isNotNull(userId), SystemErrorCode.PARAM_ERROR,
                USER_ID_REQUIRED_MESSAGE);
        super.remove(Wrappers.<UserRoleDO>lambdaQuery().eq(UserRoleDO::getUserId, userId));
    }

}
