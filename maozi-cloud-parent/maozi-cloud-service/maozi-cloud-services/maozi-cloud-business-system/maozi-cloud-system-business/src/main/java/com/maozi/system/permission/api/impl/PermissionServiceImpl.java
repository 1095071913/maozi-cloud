package com.maozi.system.permission.api.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.maozi.common.CollectionUtils;
import com.maozi.common.ObjectUtils;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.service.api.impl.BaseServiceImpl;
import com.maozi.system.constant.SystemServiceConstants;
import com.maozi.system.permission.api.PermissionService;
import com.maozi.system.permission.api.RolePermissionService;
import com.maozi.system.permission.domain.PermissionDO;
import com.maozi.system.permission.mapper.PermissionMapper;
import com.maozi.system.permission.result.PermissionListResult;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 权限服务实现类
 * <p>实现权限相关的业务逻辑，包括权限存在性判断、权限标识查询、
 * 删除前的绑定关系校验等功能。</p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Service
public class PermissionServiceImpl extends BaseServiceImpl<PermissionMapper, PermissionDO>
        implements PermissionService {

    /** 资源名称，用于异常提示信息 */
    public static final String RESOURCE_NAME = "权限";

    /** 删除校验失败提示语：存在子权限 */
    private static final String DELETE_FORBIDDEN_BY_CHILDREN_MESSAGE = "存在子权限，不允许删除";

    /** 角色权限关系服务，用于校验权限是否被角色绑定 */
    @Resource(name = SystemServiceConstants.ROLE_PERMISSION_SERVICE)
    private RolePermissionService rolePermissionService;

    /**
     * 获取资源名称
     *
     * @return 资源名称
     */
    @Override
    public String getResourceName() {
        return RESOURCE_NAME;
    }

    /**
     * 删除权限前校验绑定关系与子权限
     *
     * @param id 权限ID
     * @throws com.maozi.common.result.error.exception.BusinessResultException
     * 权限已被角色绑定或存在子权限时抛出
     */
    @Override
    public void checkBind(Long id) {

        // 1.校验权限是否被角色绑定
        rolePermissionService.checkRoleBindPermissionByPermission(id);

        // 2.存在子权限则禁止删除
        LambdaQueryWrapper<PermissionDO> wrapper = Wrappers.<PermissionDO>lambdaQuery()
                .eq(PermissionDO::getParentId, id);
        ObjectUtils.checkConditionThrowError(super.count(wrapper) < 1,
                SystemErrorCode.BUSINESS_ERROR_DEFAULT_CODE,
                getResourceName() + DELETE_FORBIDDEN_BY_CHILDREN_MESSAGE);

    }

    /**
     * 判断指定权限是否存在
     *
     * @param id 权限ID
     * @return 如果权限存在返回true，否则返回false
     */
    @Override
    public boolean has(Long id) {
        return super.count(Wrappers.<PermissionDO>lambdaQuery().eq(PermissionDO::getId, id)) > 0;
    }

    /**
     * 批量查询存在的权限ID集合
     *
     * @param ids 待校验的权限ID集合，为空时返回空集合
     * @return 数据库中实际存在的权限ID集合
     */
    @Override
    public Set<Long> listExistingIds(Collection<Long> ids) {

        if (CollectionUtils.isEmpty(ids)) {
            return Collections.emptySet();
        }

        LambdaQueryWrapper<PermissionDO> wrapper = Wrappers.<PermissionDO>lambdaQuery()
                .select(PermissionDO::getId)
                .in(PermissionDO::getId, ids);

        return super.list(wrapper).stream().map(PermissionDO::getId).collect(Collectors.toSet());

    }

    /**
     * 根据权限ID集合获取权限标识列表
     *
     * @param ids 权限ID集合，为空时返回空列表
     * @return 权限标识（mark）列表
     */
    @Override
    public List<String> listMarkByIds(Collection<Long> ids) {

        /*
         * ID 集合为空时不拼接 IN 条件，避免生成非法 SQL；
         * 返回 Collections.emptyList() / ArrayList，避免 ImmutableCollections 在 JDK 17 下导致 Dubbo Hessian2 序列化失败
         */
        if (CollectionUtils.isEmpty(ids)) {
            return Collections.emptyList();
        }

        LambdaQueryWrapper<PermissionDO> wrapper = Wrappers.lambdaQuery();

        wrapper.select(PermissionDO::getMark);

        wrapper.in(PermissionDO::getId, ids);

        return super.list(wrapper).stream().map(PermissionDO::getMark).collect(Collectors.toList());

    }

    /**
     * 查询所有权限的列表数据，按权限深度、排序序号降序排列
     *
     * @return 权限列表视图数据
     */
    public List<PermissionListResult> adminList() {

        QueryWrapper<PermissionDO> wrapper = Wrappers.query();

        // 仅查询列表视图对象所需的字段列
        wrapper.select(super.getColumns(PermissionListResult.class, false));

        wrapper.orderByDesc(CollectionUtils.newArrayList(
                super.getColumns(PermissionDO::getLevel, PermissionDO::getSort)));

        return super.list(wrapper, PermissionListResult::new);

    }

}
