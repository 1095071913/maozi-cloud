package com.maozi.system.permission.api;

import java.util.Collection;
import java.util.Set;

/**
 * 角色服务接口
 * <p>提供角色相关的业务操作，包括角色存在性判断等功能。</p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public interface RoleService {

    /**
     * 判断指定角色是否存在
     *
     * @param id 角色ID
     * @return 如果角色存在返回true，否则返回false
     */
    boolean has(Long id);

    /**
     * 批量查询存在的角色ID集合
     *
     * @param ids 待校验的角色ID集合，为空时返回空集合
     * @return 数据库中实际存在的角色ID集合
     */
    Set<Long> listExistingIds(Collection<Long> ids);

}
