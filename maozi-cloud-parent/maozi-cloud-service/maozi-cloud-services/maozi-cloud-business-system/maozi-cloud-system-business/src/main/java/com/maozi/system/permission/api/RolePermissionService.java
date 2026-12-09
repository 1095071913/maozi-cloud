package com.maozi.system.permission.api;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 角色权限关系服务接口
 * <p>提供角色与权限绑定关系的管理功能，包括绑定关系校验、
 * 绑定/解绑操作以及根据角色查询权限等功能。</p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public interface RolePermissionService {

    /**
     * 检查指定权限是否已被角色绑定
     * <p>如果权限已被角色绑定，则抛出业务异常。</p>
     *
     * @param permissionId 权限ID
     * @throws com.maozi.common.result.error.exception.BusinessResultException 权限已被角色绑定时抛出
     */
    void checkRoleBindPermissionByPermission(Long permissionId);

    /**
     * 更新角色与权限的绑定关系
     * <p>批量绑定（跳过已绑定与不存在的权限）和批量解绑角色与权限的关联关系。</p>
     *
     * @param roleId 角色ID，不能为空
     * @param bindPermissionIds 需要绑定的权限ID集合，其中的 null 元素会被跳过
     * @param unbindPermissionIds 需要解绑的权限ID集合，其中的 null 元素会被跳过
     * @throws com.maozi.common.result.error.exception.BusinessResultException 角色ID为空时抛出
     */
    void updateBind(Long roleId, Set<Long> bindPermissionIds, Set<Long> unbindPermissionIds);

    /**
     * 根据多个角色ID获取关联的权限ID集合
     *
     * @param roleIds 角色ID列表，为空时返回空集合
     * @return 权限ID集合（去重）
     */
    Collection<Long> listPermissionByRoleIds(List<Long> roleIds);

    /**
     * 根据单个角色ID获取关联的权限ID列表
     *
     * @param roleId 角色ID
     * @return 权限ID列表
     */
    List<Long> listPermissionByRoleId(Long roleId);

    /**
     * 解除角色与所有权限的绑定关系
     *
     * @param roleId 角色ID，不能为空
     * @throws com.maozi.common.result.error.exception.BusinessResultException 角色ID为空时抛出
     */
    void roleUnbind(Long roleId);

}
