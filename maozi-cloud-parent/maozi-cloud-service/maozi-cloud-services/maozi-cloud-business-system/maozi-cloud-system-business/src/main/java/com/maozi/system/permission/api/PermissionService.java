package com.maozi.system.permission.api;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 权限服务接口
 * <p>提供权限相关的业务操作，包括权限存在性判断和权限标识查询等功能。</p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public interface PermissionService {

    /**
     * 判断指定权限是否存在
     *
     * @param id 权限ID
     * @return 如果权限存在返回true，否则返回false
     */
    boolean has(Long id);

    /**
     * 批量查询存在的权限ID集合
     *
     * @param ids 待校验的权限ID集合，为空时返回空集合
     * @return 数据库中实际存在的权限ID集合
     */
    Set<Long> listExistingIds(Collection<Long> ids);

    /**
     * 根据权限ID集合获取权限标识列表
     *
     * @param ids 权限ID集合，为空时返回空列表
     * @return 权限标识（mark）列表
     */
    List<String> listMarkByIds(Collection<Long> ids);

}
