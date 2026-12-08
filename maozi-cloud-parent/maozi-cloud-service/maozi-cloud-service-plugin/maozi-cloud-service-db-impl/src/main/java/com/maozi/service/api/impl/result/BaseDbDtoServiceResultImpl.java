package com.maozi.service.api.impl.result;

import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.cglib.CglibUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.maozi.base.enums.StatusEnum;
import com.maozi.base.param.RequestParam;
import com.maozi.base.param.SaveUpdateBatch;
import com.maozi.base.result.DropDownResult;
import com.maozi.common.CollectionUtil;
import com.maozi.common.ObjectUtil;
import com.maozi.common.ReflectUtil;
import com.maozi.common.ResultUtil;
import com.maozi.common.result.AbstractBaseResult;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import com.maozi.db.domain.AbstractBaseDomain;
import com.maozi.db.domain.AbstractBaseNameDomain;
import com.maozi.service.api.impl.BaseServiceImpl;
import com.maozi.service.api.impl.rest.BaseServiceResultImpl;
import com.maozi.service.api.rpc.BaseDbServiceResult;
import org.apache.commons.lang3.StringUtils;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 业务结果封装基础实现
 * <p>
 * 在 {@link BaseServiceImpl} 通用增删改查能力之上，负责实体到 DTO 的属性拷贝，
 * 并将业务数据包装为统一响应结果（{@link AbstractBaseResult}）。
 * </p>
 *
 * @param <S> 关联的通用业务服务类型
 * @param <D> 结果 DTO 类型
 * @author maozi
 * @date 2026/11/11 21:41
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class BaseDbDtoServiceResultImpl<S extends BaseServiceImpl, D>
        extends BaseServiceResultImpl<S> implements BaseDbServiceResult<D> {

    /** 资源名称后缀：列表 */
    private static final String RESOURCE_SUFFIX_LIST = "列表";

    /** 资源名称后缀：分组 */
    private static final String RESOURCE_SUFFIX_GROUP = "分组";

    /** 资源名称后缀：状态 */
    private static final String RESOURCE_SUFFIX_STATUS = "状态";

    /** 结果 DTO 类型在泛型实参数组中的下标（第一个为服务类型，第二个为结果 DTO 类型） */
    private static final int RESULT_CLASS_ARGUMENT_INDEX = 1;

    /** 数据传输对象（DTO）Class 对象（懒加载缓存，volatile 保证多线程可见性） */
    private volatile Class<D> resultClass;

    /**
     * 获取结果 DTO 的 Class 对象
     * <p>
     * 首次调用时沿继承链向上查找带泛型参数的父类，
     * 反射解析第二个泛型实参作为结果 DTO 类型；
     * 如果 resultClass 为 Void 类型，说明未设置响应类型，抛出系统错误。
     * </p>
     *
     * @return 结果 DTO 的 Class 对象
     * @throws BusinessResultException 当未设置响应类型时抛出异常
     */
    public Class<D> getResultClass() {

        // 懒加载解析泛型实参，避免在构造方法中执行业务逻辑
        if (Objects.isNull(resultClass)) {

            // 沿继承链向上查找带泛型参数的父类，提取第二个泛型实参作为结果 DTO 类型
            for (Class<?> superClass = this.getClass();
                 superClass != null && superClass != Object.class;
                 superClass = superClass.getSuperclass()) {

                Type genericSuperclass = superClass.getGenericSuperclass();

                if (!(genericSuperclass instanceof ParameterizedType type)) {
                    continue;
                }

                Type[] actualTypeArguments = type.getActualTypeArguments();

                // 按数组下标取值前先校验长度与类型：中间父类可能只声明一个泛型参数，或实参仍是类型变量
                if (actualTypeArguments.length <= RESULT_CLASS_ARGUMENT_INDEX
                        || !(actualTypeArguments[RESULT_CLASS_ARGUMENT_INDEX] instanceof Class<?>)) {
                    continue;
                }

                resultClass = (Class<D>) actualTypeArguments[RESULT_CLASS_ARGUMENT_INDEX];
                break;

            }

        }

        // 沿继承链未解析到结果类型（如父类未声明泛型实参）时按未设置响应类型处理
        if (Objects.isNull(resultClass) || Void.class.equals(resultClass)) {
            throw new BusinessResultException(SystemErrorCode.NOT_SET_RESPONSE_ERROR)
                    .setHttpCode(SystemErrorCode.SYSTEM_ERROR_DEFAULT_CODE);
        }

        return resultClass;

    }

    /**
     * 批量获取数据库列名
     *
     * @param <O> 实体类型
     * @param functions Lambda 函数引用数组
     * @return 数据库列名数组
     */
    public <O> String[] getColumns(SFunction<O, ?>... functions) {
        return service.getColumns(functions);
    }

    /**
     * 根据 Lambda 函数引用获取对应的数据库列名
     *
     * @param <O> 实体类型
     * @param sfunction Lambda 函数引用
     * @return 数据库列名
     */
    public <O> String getColumn(SFunction<O, ?> sfunction) {
        return service.getColumn(sfunction);
    }

    /**
     * 根据 Class 对象获取其对应的所有数据库列名（默认为关联查询模式）
     *
     * @param clazz Class 对象
     * @return 数据库列名数组
     */
    public String[] getColumns(Class<?> clazz) {
        return service.getColumns(clazz, true);
    }

    /**
     * 根据 Class 对象获取其对应的所有数据库列名
     *
     * @param clazz Class 对象
     * @param isJoin 是否为关联查询模式（关联查询时列名会添加表别名前缀）
     * @return 数据库列名数组
     */
    public String[] getColumns(Class<?> clazz, Boolean isJoin) {
        return service.getColumns(clazz, isJoin);
    }

    /**
     * 根据 ID 查询实体并封装为 DTO 结果
     *
     * @param id 实体 ID
     * @param columns 查询字段列表
     * @return 包含 DTO 的统一响应结果；记录不存在时数据为 null
     */
    @Override
    public AbstractBaseResult<D> getByIdResult(Long id, String... columns) {
        AbstractBaseDomain domain = service.getById(id, columns);

        // 记录不存在时数据返回 null：拷贝的源对象不能为 null，否则会直接抛异常
        return ResultUtil.success(ObjectUtil.isNull(domain) ? null
                : CglibUtil.copy(domain, getResultClass()));
    }

    /**
     * 根据 ID 集合批量查询并封装为以 ID 为键的 Map 结果
     *
     * @param ids 实体 ID 集合
     * @param columns 查询字段列表
     * @return 包含 Map&lt;Long, D&gt; 的统一响应结果
     */
    @Override
    public AbstractBaseResult<Map<Long, D>> listByIdsResult(Collection<Long> ids, String... columns) {

        List<AbstractBaseDomain> domains = service.listByIds(ids, columns);

        // 缓存结果类型：copyList 对每条记录都会调用一次 Supplier，避免在循环内重复解析泛型
        Class<D> dtoClass = getResultClass();

        List<D> responseItems = CglibUtil.copyList(domains, () -> ReflectUtil.newInstance(dtoClass));

        // 以主键 ID 为键汇总，主键重复时保留先出现的元素
        Map<Long, D> idToItem = responseItems.stream()
                .collect(Collectors.toMap(ReflectUtil::invokeFunGetId, Function.identity(),
                        (oldValue, newValue) -> oldValue));

        return ResultUtil.success(idToItem);

    }

    /**
     * 根据单个关联 ID 查询关联列表并封装为结果
     *
     * @param id 关联 ID
     * @param relationField 关联字段的 Java 属性名（查询时转为下划线列名）
     * @param columns 查询字段列表
     * @return 包含 List&lt;D&gt; 的统一响应结果
     */
    @Override
    public AbstractBaseResult<List<D>> listByRelationIdResult(Long id, String relationField, String... columns) {

        String resourceName = service.getResourceName();

        ObjectUtil.isNullThrowError(id, resourceName);

        ObjectUtil.checkConditionThrowError(StringUtils.isNotEmpty(relationField),
                resourceName + RESOURCE_SUFFIX_GROUP);

        QueryWrapper<AbstractBaseDomain> wrapper = Wrappers.query();
        if (columns.length > 0) {
            wrapper.select(columns);
        }
        wrapper.eq(toUnderlineColumn(relationField), id);

        // 缓存结果类型：copyList 对每条记录都会调用一次 Supplier，避免在循环内重复解析泛型
        Class<D> dtoClass = getResultClass();

        return ResultUtil.success(CglibUtil.copyList(service.list(wrapper),
                () -> ReflectUtil.newInstance(dtoClass)));

    }

    /**
     * 根据关联字段分组查询并封装为 Map 结果
     *
     * @param ids 关联 ID 集合
     * @param relationField 关联字段的 Java 属性名（查询时转为下划线列名）
     * @param columns 查询字段列表
     * @return 包含 Map&lt;Long, List&lt;D&gt;&gt; 的统一响应结果
     */
    @Override
    public AbstractBaseResult<Map<Long, List<D>>> listByRelationIdsResult(
            Collection<Long> ids, String relationField, String... columns) {

        String resourceName = service.getResourceName();

        CollectionUtil.collectionIsEmptyThrowError(ids, resourceName + RESOURCE_SUFFIX_LIST);

        ObjectUtil.checkConditionThrowError(StringUtils.isNotEmpty(relationField),
                resourceName + RESOURCE_SUFFIX_GROUP);

        QueryWrapper<AbstractBaseDomain> wrapper = Wrappers.query();
        if (columns.length > 0) {
            wrapper.select(columns);
        }
        wrapper.in(toUnderlineColumn(relationField), ids);

        List<AbstractBaseDomain> domains = service.list(wrapper);
        if (CollectionUtil.isEmpty(domains)) {
            return ResultUtil.success(Collections.emptyMap());
        }

        // 缓存结果类型：copyList 对每条记录都会调用一次 Supplier，避免在循环内重复解析泛型
        Class<D> dtoClass = getResultClass();

        List<D> responseItems = CglibUtil.copyList(domains, () -> ReflectUtil.newInstance(dtoClass));

        // 按关联字段值分组；提前取出关联字段值复用，避免先判空再分组导致同一元素重复反射取值（跳过 null 键）
        Map<Long, List<D>> relationIdToItems = CollectionUtil.newHashMap(ids.size());
        for (D resultData : responseItems) {
            Long relationId = ReflectUtil.invokeGet(resultData, relationField);
            if (Objects.nonNull(relationId)) {
                relationIdToItems.computeIfAbsent(relationId, key -> CollectionUtil.newArrayList()).add(resultData);
            }
        }

        return ResultUtil.success(relationIdToItems);

    }

    /**
     * 将 Java 属性名转为数据库下划线列名
     * <p>
     * 入参是 Java 属性名（如 userId），用于反射取值；拼接查询条件时需转换为下划线列名（如 user_id），
     * 否则多单词属性会因列名不匹配导致 SQL 报错。单单词属性转换前后相同。
     * </p>
     *
     * @param property Java 属性名
     * @return 下划线列名
     */
    private static String toUnderlineColumn(String property) {
        return StrUtil.toUnderlineCase(property);
    }

    /**
     * 根据参数统计记录数并封装为结果
     *
     * @param dto 查询参数
     * @return 包含记录数的统一响应结果
     */
    @Override
    public AbstractBaseResult<Long> countByParamResult(D dto) {
        return ResultUtil.success(service.countByParam(dto));
    }

    /**
     * 新增或更新实体并封装为结果
     *
     * @param id 实体 ID（为空时执行新增）
     * @param param 参数对象
     * @return 包含实体 ID 的统一响应结果
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public AbstractBaseResult<Long> saveUpdateResult(Long id, Object param) {
        return ResultUtil.success(service.saveUpdate(id, param));
    }

    /**
     * 批量新增或更新并封装为结果
     *
     * @param collection 新增/更新参数列表
     * @return 统一响应结果
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public AbstractBaseResult<Void> saveUpdateBatchResult(List<SaveUpdateBatch> collection) {

        CollectionUtil.collectionIsEmptyThrowError(collection, service.getResourceName() + RESOURCE_SUFFIX_LIST);

        // 缓存实体类型：copyList 对每条记录都会调用一次 Supplier，避免在循环内重复反射解析
        Class<?> domainClass = service.getDomainClass();

        List<?> domains = CglibUtil.copyList(collection, () -> ReflectUtil.newInstance(domainClass));
        service.saveUpdateBatch(domains);

        return ResultUtil.success();

    }

    /**
     * 更新实体状态
     * <p>
     * 目标状态为禁用（DISABLE）时先检查绑定关系；
     * 随后通过 UpdateWrapper 按 ID 仅更新状态字段。
     * </p>
     *
     * @param id 实体 ID，不能为空
     * @param param 携带目标状态的请求参数（为空或 data 为空时抛出参数错误异常）
     * @return 统一响应结果
     * @throws BusinessResultException 参数或目标状态为空时抛出
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public AbstractBaseResult<Void> updateStatusResult(Long id, RequestParam<StatusEnum> param) {

        // 参数与目标 ID 不能为空，否则会执行无更新范围或无状态值的更新
        ObjectUtil.isNullThrowError(param, SystemErrorCode.PARAM_ERROR);
        ObjectUtil.isNullThrowError(id, service.getResourceName());

        StatusEnum status = param.getData();
        ObjectUtil.isNullThrowError(status, SystemErrorCode.PARAM_ERROR, RESOURCE_SUFFIX_STATUS);

        // 目标状态为禁用时，需先检查是否存在绑定关系
        if (status == StatusEnum.DISABLE) {
            service.checkBind(id);
        }

        LambdaUpdateWrapper<? extends AbstractBaseDomain> updateWrapper =
                Wrappers.lambdaUpdate(service.getDomainClass());
        updateWrapper.set(AbstractBaseDomain::getStatus, status);
        updateWrapper.eq(AbstractBaseDomain::getId, id);

        service.update(updateWrapper);

        return ResultUtil.success();

    }

    /**
     * 根据 ID 删除实体并封装为结果
     *
     * @param id 实体 ID
     * @return 统一响应结果
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public AbstractBaseResult<Void> removeByIdResult(Long id) {
        service.removeById(id);
        return ResultUtil.success();
    }

    /**
     * 批量删除实体并封装为结果
     *
     * @param ids 实体 ID 列表
     * @return 统一响应结果
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public AbstractBaseResult<Void> removeByIdBatchResult(List<Long> ids) {

        CollectionUtil.collectionIsEmptyThrowError(ids, service.getResourceName() + RESOURCE_SUFFIX_LIST);

        ids.forEach(service::removeById);

        return ResultUtil.success();

    }

    /**
     * 检查单个实体是否可用并封装为结果
     *
     * @param id 实体 ID
     * @return 统一响应结果
     */
    @Override
    public AbstractBaseResult<Void> checkAvailableResult(Long id) {
        service.checkAvailable(id);
        return ResultUtil.success();
    }

    /**
     * 批量检查实体是否可用并封装为结果
     *
     * @param ids 实体 ID 列表
     * @return 统一响应结果
     */
    @Override
    public AbstractBaseResult<Void> checkAvailableResult(List<Long> ids) {
        service.checkAvailable(ids);
        return ResultUtil.success();
    }

    /**
     * 根据 ID 查询可用实体并封装为结果
     *
     * @param id 实体 ID
     * @param columns 查询字段列表
     * @return 包含 DTO 的统一响应结果
     */
    @Override
    public AbstractBaseResult<D> getAvailableByIdResult(Long id, String... columns) {

        AbstractBaseDomain domain = service.getAvailableById(id, columns);

        return ResultUtil.success(CglibUtil.copy(domain, getResultClass()));

    }

    /**
     * 根据 ID 获取下拉选项并封装为结果
     *
     * @param id 实体 ID
     * @return 包含下拉选项的统一响应结果
     */
    @Override
    public AbstractBaseResult<DropDownResult> dropDownResult(Long id) {
        return ResultUtil.success(service.dropDown(id));
    }

    /**
     * 根据 ID 集合批量获取下拉选项并封装为结果
     *
     * @param ids 实体 ID 集合，为空时返回空列表
     * @return 包含下拉选项列表的统一响应结果
     */
    @Override
    public AbstractBaseResult<List<DropDownResult>> dropDownListResult(Collection<Long> ids) {

        // ID 集合为空时不拼接 IN 条件，否则会生成非法 SQL；按无数据返回空列表
        if (CollectionUtil.isEmpty(ids)) {
            return ResultUtil.success(Collections.emptyList());
        }

        QueryWrapper<AbstractBaseDomain> wrapper = Wrappers.query();

        wrapper.select(getColumns(AbstractBaseNameDomain::getId, AbstractBaseNameDomain::getName));

        wrapper.in(getColumn(AbstractBaseDomain::getId), ids);

        return ResultUtil.success(CglibUtil.copyList(service.list(wrapper), DropDownResult::new));

    }

    /**
     * 获取所有启用状态的下拉选项列表并封装为结果
     *
     * @return 包含下拉选项列表的统一响应结果
     */
    @Override
    public AbstractBaseResult<List<DropDownResult>> dropDownListResult() {
        return ResultUtil.success(service.dropDownList());
    }

}
