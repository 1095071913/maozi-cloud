package com.maozi.system.user.api.impl;

import cn.hutool.extra.cglib.CglibUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.maozi.base.enums.StatusEnum;
import com.maozi.base.param.RequestParam;
import com.maozi.common.CollectionUtils;
import com.maozi.common.ObjectUtils;
import com.maozi.common.context.CurrentUserInfoContext;
import com.maozi.common.dto.CurrentUserInfoDTO;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import com.maozi.oauth.client.api.rpc.RpcClientService;
import com.maozi.oauth.token.api.rpc.RpcOauthTokenService;
import com.maozi.oauth.token.param.ClientUserParam;
import com.maozi.service.api.annotation.RemoteResource;
import com.maozi.service.api.impl.BaseServiceImpl;
import com.maozi.system.constant.SystemServiceConstants;
import com.maozi.system.permission.api.PermissionService;
import com.maozi.system.permission.api.RolePermissionService;
import com.maozi.system.permission.api.UserRoleService;
import com.maozi.system.redirect.enums.RedirectTypeEnum;
import com.maozi.system.redirect.util.RedirectUtils;
import com.maozi.system.user.api.UserService;
import com.maozi.system.user.domain.UserDO;
import com.maozi.system.user.mapper.UserMapper;
import com.maozi.system.user.param.UserIndividualUpdateParam;
import com.maozi.system.user.param.UserSaveUpdateParam;
import com.maozi.system.user.result.OauthUserInfoResult;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 用户服务实现类
 * <p>
 * 提供用户的增删改查、状态管理、个人信息维护及权限查询等业务逻辑，
 * 同时作为 REST 与 RPC 服务实现的公共基础。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Service
public class UserServiceImpl extends BaseServiceImpl<UserMapper, UserDO> implements UserService {

    /** 资源名称常量，用于异常提示信息 */
    public static final String RESOURCE_NAME = "用户";

    /** 资源名称后缀：列表，用于异常提示信息 */
    private static final String RESOURCE_SUFFIX_LIST = "列表";

    /**
     * 密码修改校验失败提示语：旧密码不正确
     * <p>
     * SuppressWarnings 说明：静态扫描会误判该提示语为硬编码密码。
     * </p>
     */
    @SuppressWarnings("java:S2068")
    private static final String OLD_PASSWORD_MISMATCH_MESSAGE = "旧密码不正确";

    /**
     * 修改密码入参不成对时的提示语
     * <p>
     * SuppressWarnings 说明：静态扫描会误判该提示语为硬编码密码。
     * </p>
     */
    @SuppressWarnings("java:S2068")
    private static final String PASSWORD_NOT_PAIRED_MESSAGE = "旧密码与新密码需同时传入";

    /** 状态参数的资源名称，用于异常提示信息 */
    private static final String RESOURCE_SUFFIX_STATUS = "状态";

    /** 参数校验提示语：用户名不能为空白（不再拼接资源名前缀，避免出现“用户用户名”的重复文案） */
    private static final String USERNAME_NOT_BLANK_MESSAGE = "用户名不能为空白";

    /** 密码编码器（DelegatingPasswordEncoder，默认 {bcrypt} 算法），用于密码加密与比对校验 */
    private static final PasswordEncoder PASSWORD_ENCODER =
            PasswordEncoderFactories.createDelegatingPasswordEncoder();

    /** 用户角色服务，用于管理用户与角色的关联关系 */
    @Resource(name = SystemServiceConstants.USER_ROLE_SERVICE)
    private UserRoleService userRoleService;

    /** 权限服务，用于查询权限标识信息 */
    @Resource(name = SystemServiceConstants.PERMISSION_SERVICE)
    private PermissionService permissionService;

    /** 客户端RPC服务，用于远程调用客户端相关接口 */
    @RemoteResource
    private RpcClientService rpcClientService;

    /** OAuth令牌RPC服务，用于远程调用认证令牌相关接口 */
    @RemoteResource
    private RpcOauthTokenService rpcOauthTokenService;

    /** 角色权限服务，用于查询角色关联的权限信息 */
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
     * 解绑用户的所有角色关联关系
     *
     * @param id 用户ID
     */
    @Override
    public void unbind(Long id) {
        userRoleService.userUnbind(id);
    }

    /**
     * 根据用户ID获取客户端用户信息
     *
     * @param id 用户ID
     * @return 客户端用户信息（用户名与客户端ID）
     * @throws BusinessResultException 用户不存在时抛出
     */
    @Override
    public ClientUserParam getClientUserById(Long id) {
        return super.getByIdThrowError(id, ClientUserParam.class);
    }

    /**
     * 根据用户ID列表批量获取客户端用户信息
     *
     * @param ids 用户ID列表，不能为空
     * @return 客户端用户信息列表
     * @throws BusinessResultException 用户ID列表为空时抛出
     */
    @Override
    public List<ClientUserParam> listClientUserByIds(List<Long> ids) {

        CollectionUtils.collectionIsEmptyThrowError(ids, getResourceName() + RESOURCE_SUFFIX_LIST);

        LambdaQueryWrapper<UserDO> wrapper = Wrappers.lambdaQuery();

        wrapper.select(UserDO::getUsername, UserDO::getClientId);

        wrapper.in(UserDO::getId, ids);

        return super.list(wrapper, ClientUserParam::new);

    }

    /**
     * 用户新增或更新的统一处理方法
     * <p>
     * id 为空时新增（校验客户端可用性及用户名唯一性），
     * 否则更新（不允许修改用户名与客户端ID）；
     * 密码非空时加密入库，并同步维护角色绑定关系，
     * 更新时目标状态为禁用则销毁该用户全部 OAuth2 令牌，强制下线。
     * </p>
     *
     * @param id    用户ID，新增时为空，更新时为已有用户ID
     * @param param 用户新增/更新参数
     * @return 新增或更新后的用户ID
     * @throws BusinessResultException 参数为空、用户名为空白串、客户端不可用、用户名已占用或数据不存在时抛出
     */
    @Transactional(rollbackFor = Exception.class)
    public Long adminSaveUpdate(Long id, UserSaveUpdateParam param) {

        // 公共方法无法约束调用方传参，先判空防御
        ObjectUtils.isNullThrowError(param, getResourceName());

        boolean hasId = ObjectUtils.isNotNull(id);
        if (hasId) {

            // 更新时不允许修改用户名和客户端ID，置空以忽略这两个字段
            param.setUsername(null);

            param.setClientId(null);

        } else {

            Long clientId = param.getClientId();
            String username = param.getUsername();

            // 用户名传入为纯空白串时直接拦截，避免绕过唯一性校验后写入数据库
            ObjectUtils.checkConditionThrowError(ObjectUtils.isNull(username) || StringUtils.isNotBlank(username),
                    SystemErrorCode.PARAM_ERROR, USERNAME_NOT_BLANK_MESSAGE);

            if (ObjectUtils.isNotNull(clientId) && StringUtils.isNotBlank(username)) {

                // 校验客户端存在且可用，不可用则抛出异常
                rpcClientService.checkAvailableResult(clientId).getResultDataThrowError();

                // 校验同一客户端下用户名未被占用，已存在则抛出异常
                super.checkNotHas(Wrappers.<UserDO>lambdaQuery()
                        .eq(UserDO::getClientId, clientId)
                        .eq(UserDO::getUsername, username));

            }

        }

        String password = param.getPassword();
        if (StringUtils.isNotBlank(password)) {
            // 密码非空时先加密再入库
            param.setPassword(PASSWORD_ENCODER.encode(password));
        } else {
            // 密码为空串或空白串时置空：否则会以明文空串覆盖库中密码（新增场景由参数校验保证密码非空）
            param.setPassword(null);
        }

        Long userId = super.saveUpdate(id, param);

        // 保存后同步更新用户与角色的绑定关系
        userRoleService.updateBind(userId, param.getBindRoleIds(), param.getUnbindRoleIds());

        if (hasId && StatusEnum.DISABLE == param.getStatus()) {
            // 更新时目标状态为禁用，销毁该用户的全部OAuth2令牌，强制下线
            UserDO user = super.getByIdThrowError(userId, UserDO::getUsername, UserDO::getClientId);
            rpcOauthTokenService.destroyByPrincipalResult(user.getClientId(), user.getUsername())
                    .getResultDataThrowError();
        }

        return userId;

    }

    /**
     * 删除用户
     * <p>用户不存在时静默返回；删除时解除用户与角色的绑定关系，
     * 删除成功后销毁该用户的全部OAuth2令牌，强制下线。</p>
     *
     * @param id 需要删除的用户ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void adminRemove(Long id) {

        // 先获取用户的用户名和客户端ID，删除后需用于注销认证令牌
        UserDO user = super.getById(id, UserDO::getUsername, UserDO::getClientId);
        if (Objects.isNull(user)) {
            return;
        }

        if (super.removeById(id)) {
            // 删除成功后销毁该用户全部 OAuth2 令牌，强制下线
            rpcOauthTokenService.destroyByPrincipalResult(user.getClientId(), user.getUsername())
                    .getResultDataThrowError();
        }

    }

    /**
     * 更新用户状态（启用/禁用）
     * <p>
     * 如果用户当前状态与目标状态一致，则不做任何操作直接返回；
     * 状态变更为禁用后，会远程销毁该用户的全部 OAuth2 令牌，强制其重新登录。
     * </p>
     *
     * @param id    需要更新状态的用户ID
     * @param param 状态参数，包含目标状态值
     * @throws BusinessResultException 参数或目标状态为空、用户不存在时抛出
     */
    @Transactional(rollbackFor = Exception.class)
    public void adminUpdateStatus(Long id, RequestParam<StatusEnum> param) {

        // 参数与目标状态不能为空，否则会执行无意义的更新
        ObjectUtils.isNullThrowError(param, SystemErrorCode.PARAM_ERROR);
        StatusEnum status = param.getData();
        ObjectUtils.isNullThrowError(status, SystemErrorCode.PARAM_ERROR, RESOURCE_SUFFIX_STATUS);

        UserDO user = super.getByIdThrowError(id, UserDO::getUsername, UserDO::getClientId, UserDO::getStatus);

        // 当前状态与目标状态一致时，无需更新，直接返回
        if (user.getStatus() == status) {
            return;
        }

        // 仅回写主键与目标状态，避免把查询出的用户名和客户端ID一并更新造成并发覆盖
        super.updateById(UserDO.builder().id(id).status(status).build());

        // 禁用用户后销毁其全部OAuth2令牌，强制下线
        if (StatusEnum.DISABLE == status) {
            rpcOauthTokenService.destroyByPrincipalResult(user.getClientId(), user.getUsername())
                    .getResultDataThrowError();
        }

    }

    /**
     * 更新当前登录用户的个人信息
     * <p>
     * 旧密码与新密码需同时传入，校验旧密码通过后将新密码加密一并更新，
     * 两者均未传入时不修改密码；
     * 更新成功后销毁当前用户在当前客户端下的全部 OAuth2 令牌，
     * 并通过 {@code X-Redirect} 响应头指示前端跳转登录页，强制重新登录。
     * </p>
     *
     * @param param 个人信息更新参数（姓名、头像、旧密码、新密码）
     * @throws BusinessResultException 未登录、参数为空、旧密码与新密码未成对传入、
     * 旧密码校验不通过或用户不存在时抛出
     */
    @Transactional(rollbackFor = Exception.class)
    public void adminIndividualUpdate(UserIndividualUpdateParam param) {

        // 公共方法无法约束调用方传参，先判空防御
        ObjectUtils.isNullThrowError(param, getResourceName());

        CurrentUserInfoDTO currentUserInfo = CurrentUserInfoContext.CONTEXT.get();

        // 未登录（上下文中无用户信息）时不允许修改
        ObjectUtils.isNullThrowError(currentUserInfo, SystemErrorCode.USER_AUTH_ERROR);
        Long userId = currentUserInfo.getUserId();
        ObjectUtils.isNullThrowError(userId, SystemErrorCode.USER_AUTH_ERROR);

        String paramPassword = param.getPassword();
        String paramNewPassword = param.getNewPassword();

        boolean hasOldPassword = StringUtils.isNotBlank(paramPassword);
        boolean hasNewPassword = StringUtils.isNotBlank(paramNewPassword);

        // 旧密码与新密码必须成对传入：只传其一会跳过旧密码校验，或导致新密码以明文入库
        ObjectUtils.checkConditionThrowError(hasOldPassword == hasNewPassword, SystemErrorCode.PARAM_ERROR,
                PASSWORD_NOT_PAIRED_MESSAGE);

        // 两者均未传入时不修改密码，置空以便更新时忽略该字段
        String encodedPassword = null;
        if (hasOldPassword) {
            UserDO passwordDomain = super.getByIdThrowError(userId, UserDO::getPassword);

            // 旧密码与库中密文不匹配时抛出业务异常
            if (!PASSWORD_ENCODER.matches(paramPassword, passwordDomain.getPassword())) {
                throw new BusinessResultException(OLD_PASSWORD_MISMATCH_MESSAGE);
            }

            encodedPassword = PASSWORD_ENCODER.encode(paramNewPassword);
        }

        // 若姓名、头像与密码均未传入则无待更新字段，直接返回避免生成缺少 SET 子句的非法 SQL
        if (Objects.isNull(param.getName()) && Objects.isNull(param.getIcon()) && Objects.isNull(encodedPassword)) {
            return;
        }

        // 复制参数并更新用户基本信息与新密码
        UserDO domain = CglibUtil.copy(param, UserDO.class);
        domain.setId(userId);
        domain.setPassword(encodedPassword);
        super.updateById(domain);

        // 更新成功后销毁当前用户在该客户端下的全部OAuth2令牌，
        // 并指示前端跳转登录页，强制重新登录
        rpcOauthTokenService.destroyByPrincipalResult(currentUserInfo.getClientId(), currentUserInfo.getUsername())
                .getResultDataThrowError();
        RedirectUtils.redirect(RedirectTypeEnum.LOGIN);

    }

    /**
     * 根据用户名获取 OAuth 认证用户信息
     * <p>仅查询启用状态用户，返回用户ID、加密密码及全部权限标识。</p>
     *
     * @param username 用户名
     * @return OAuth 认证用户信息（含 ID、密码、权限标识列表）
     * @throws BusinessResultException 用户名为空或空白串、用户不存在或已被禁用时抛出
     */
    public OauthUserInfoResult getOauthUserInfoByUsername(String username) {

        String resourceName = getResourceName();

        // 用户名为 null 或空白串时均抛出数据不存在业务异常
        if (StringUtils.isBlank(username)) {
            throw new BusinessResultException(SystemErrorCode.DATA_NOT_EXIST_ERROR).setResource(resourceName);
        }

        LambdaQueryWrapper<UserDO> wrapper = Wrappers.lambdaQuery();

        // 仅查询启用状态用户的ID和密码字段，防止被禁用用户重新登录获取令牌
        wrapper.select(UserDO::getId, UserDO::getPassword);
        wrapper.eq(UserDO::getUsername, username);
        wrapper.eq(UserDO::getStatus, StatusEnum.ENABLE);

        // 用户名无全局唯一约束兜底：存在多客户端同名时取第一条而非抛出 TooManyResultsException
        UserDO domain = super.getOne(wrapper, false);

        // 用户不存在或已被禁用时抛出业务异常
        ObjectUtils.isNullThrowError(domain, resourceName);

        // 查询权限标识并组装返回结果
        Long userId = domain.getId();
        List<String> permissions = listPermissionByUserId(userId);

        return new OauthUserInfoResult(userId, domain.getPassword(), permissions);

    }

    /**
     * 获取当前登录用户的权限列表
     *
     * @return 当前用户拥有的权限标识列表，无认证信息时返回空列表
     */
    public List<String> listCurrentPermission() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return Collections.emptyList();
        }
        // 使用 Collectors.toList() 返回标准 ArrayList，兼容 Dubbo Hessian2 序列化（JDK 17 下不支持 ImmutableCollections）
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toList());
    }

    /**
     * 根据用户ID获取该用户的权限标识列表
     * <p>先查用户绑定的角色，再查角色关联的权限并转换为权限标识；
     * 未绑定角色或未分配权限时返回空列表。</p>
     *
     * @param userId 用户ID
     * @return 该用户拥有的权限标识列表
     */
    public List<String> listPermissionByUserId(Long userId) {

        // 查询用户绑定的角色 ID 列表
        List<Long> roleIds = userRoleService.listRoleByUserId(userId);

        // 未绑定角色时直接返回空列表（Collections.emptyList 兼容 Dubbo Hessian2 序列化）
        if (roleIds.isEmpty()) {
            return Collections.emptyList();
        }

        // 查询角色关联的权限 ID 集合，未分配任何权限时直接返回空列表，避免冗余集合拷贝
        Collection<Long> permissionIds = rolePermissionService.listPermissionByRoleIds(roleIds);
        if (CollectionUtils.isEmpty(permissionIds)) {
            return Collections.emptyList();
        }

        return permissionService.listMarkByIds(permissionIds);

    }

}
