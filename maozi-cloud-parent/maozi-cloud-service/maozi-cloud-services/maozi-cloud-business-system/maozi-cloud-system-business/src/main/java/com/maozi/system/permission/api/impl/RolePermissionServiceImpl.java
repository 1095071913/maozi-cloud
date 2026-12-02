/*
 * Copyright 2012-2018 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package com.maozi.system.permission.api.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.maozi.common.CollectionUtil;
import com.maozi.common.ObjectUtil;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.service.api.impl.BaseServiceImpl;
import com.maozi.system.constant.SystemServiceConstant;
import com.maozi.system.permission.api.PermissionService;
import com.maozi.system.permission.api.RolePermissionService;
import com.maozi.system.permission.domain.RolePermissionDO;
import com.maozi.system.permission.mapper.RolePermissionMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * 角色权限关系服务实现类
 * <p>实现角色与权限绑定关系的管理逻辑，包括绑定关系校验、
 * 批量绑定/解绑、根据角色查询权限以及角色解绑等功能。</p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Service
public class RolePermissionServiceImpl extends BaseServiceImpl<RolePermissionMapper, RolePermissionDO>
        implements RolePermissionService {

    /** 资源名称，用于异常提示信息 */
    public static final String RESOURCE_NAME = "角色权限关系";

    /** 删除校验失败提示语：权限已被角色绑定 */
    private static final String BIND_FORBIDDEN_BY_ROLE_MESSAGE = "【权限】已被角色绑定";

    /** 入参校验失败提示语：角色ID不能为空 */
    private static final String ROLE_ID_REQUIRED_MESSAGE = "【角色ID】不能为空";

    /** 权限服务，用于校验权限是否存在 */
    @Resource(name = SystemServiceConstant.PERMISSION_SERVICE)
    private PermissionService permissionService;

    /** 获取资源名称 */
    @Override
    public String getResourceName() {
        return RESOURCE_NAME;
    }

    /**
     * 检查指定权限是否已被角色绑定
     *
     * @param permissionId 权限ID
     * @throws com.maozi.common.result.error.exception.BusinessResultException 权限已被角色绑定时抛出
     */
    @Override
    public void checkRoleBindPermissionByPermission(Long permissionId) {
        // 显式按权限 ID 限定查询条件：基于实体构造条件时，入参为 null 会退化为无条件的全表统计
        LambdaQueryWrapper<RolePermissionDO> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RolePermissionDO::getPermissionId, permissionId);
        ObjectUtil.checkConditionThrowError(super.count(wrapper) < 1,
                SystemErrorCode.BUSINESS_ERROR_DEFAULT_CODE, BIND_FORBIDDEN_BY_ROLE_MESSAGE);
    }

    /**
     * 更新角色与权限的绑定关系
     * <p>批量绑定：对每个待绑定权限ID，校验权限存在且尚未绑定后进行保存；
     * 批量解绑：对每个待解绑权限ID，直接删除对应的绑定记录。</p>
     *
     * @param roleId 角色ID，不能为空
     * @param bindPermissionIds 需要绑定的权限ID集合，其中的 null 元素会被跳过
     * @param unbindPermissionIds 需要解绑的权限ID集合，其中的 null 元素会被跳过
     * @throws com.maozi.common.result.error.exception.BusinessResultException 角色ID为空时抛出
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateBind(Long roleId, Set<Long> bindPermissionIds, Set<Long> unbindPermissionIds) {

        // 角色ID为空时，更新与删除条件会缺失角色维度而误删其它数据，必须先校验
        ObjectUtil.checkConditionThrowError(ObjectUtil.isNotNull(roleId), SystemErrorCode.PARAM_ERROR,
                ROLE_ID_REQUIRED_MESSAGE);

        if (CollectionUtil.isNotEmpty(bindPermissionIds)) {

            Consumer<Long> consumer = (permissionId) -> {

                // 入参中的 null 元素不参与绑定
                if (ObjectUtil.isNull(permissionId)) {
                    return;
                }

                RolePermissionDO domainSave =
                        RolePermissionDO.builder().roleId(roleId).permissionId(permissionId).build();

                // 绑定关系不存在且权限存在时才保存，避免重复绑定
                if (super.count(Wrappers.lambdaQuery(domainSave)) < 1 && permissionService.has(permissionId)) {
                    super.save(domainSave);
                }

            };

            bindPermissionIds.forEach(consumer);

        }

        if (CollectionUtil.isNotEmpty(unbindPermissionIds)) {

            Consumer<Long> consumer = (permissionId) -> {

                // 入参中的 null 元素不参与解绑：否则条件只剩角色ID，会删除该角色的全部权限绑定
                if (ObjectUtil.isNull(permissionId)) {
                    return;
                }

                super.remove(Wrappers.lambdaQuery(
                        RolePermissionDO.builder().roleId(roleId).permissionId(permissionId).build()));
            };

            unbindPermissionIds.forEach(consumer);

        }

    }

    /**
     * 根据多个角色ID获取关联的权限ID集合（去重）
     *
     * @param roleIds 角色ID列表，为空时返回空集合
     * @return 权限ID集合
     */
    @Override
    public Collection<Long> listPermissionByRoleIds(List<Long> roleIds) {

        // 角色ID列表为空时不拼接 IN 条件，否则会生成非法 SQL
        if (CollectionUtil.isEmpty(roleIds)) {
            return Set.of();
        }

        LambdaQueryWrapper<RolePermissionDO> wrapper = Wrappers.lambdaQuery();

        wrapper.select(RolePermissionDO::getPermissionId);

        wrapper.in(RolePermissionDO::getRoleId, roleIds);

        return super.list(wrapper).stream().map(RolePermissionDO::getPermissionId).collect(Collectors.toSet());

    }

    /**
     * 根据单个角色ID获取关联的权限ID列表
     *
     * @param roleId 角色ID
     * @return 权限ID列表
     */
    @Override
    public List<Long> listPermissionByRoleId(Long roleId) {

        LambdaQueryWrapper<RolePermissionDO> wrapper = Wrappers.lambdaQuery();

        wrapper.select(RolePermissionDO::getPermissionId);

        wrapper.eq(RolePermissionDO::getRoleId, roleId);

        return super.list(wrapper).stream().map(RolePermissionDO::getPermissionId).collect(Collectors.toList());

    }

    /**
     * 解除角色与所有权限的绑定关系
     * <p>删除指定角色关联的所有角色权限记录。</p>
     *
     * @param roleId 角色ID，不能为空
     * @throws com.maozi.common.result.error.exception.BusinessResultException 角色ID为空时抛出
     */
    @Override
    public void roleUnbind(Long roleId) {
        // 角色ID为空时删除条件为空，会演变为全表删除，必须先校验
        ObjectUtil.checkConditionThrowError(ObjectUtil.isNotNull(roleId), SystemErrorCode.PARAM_ERROR,
                ROLE_ID_REQUIRED_MESSAGE);
        super.remove(Wrappers.lambdaQuery(RolePermissionDO.builder().roleId(roleId).build()));
    }

}
