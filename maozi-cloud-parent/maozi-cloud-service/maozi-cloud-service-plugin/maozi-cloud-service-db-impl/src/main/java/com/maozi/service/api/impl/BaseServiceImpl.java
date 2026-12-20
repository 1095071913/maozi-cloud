package com.maozi.service.api.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.cglib.CglibUtil;
import cn.hutool.extra.spring.SpringUtil;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableFieldInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.github.yulichang.base.MPJBaseService;
import com.github.yulichang.toolkit.MPJWrappers;
import com.github.yulichang.wrapper.MPJLambdaWrapper;
import com.maozi.service.constant.ResultMethodConstants;
import com.maozi.base.enums.StatusEnum;
import com.maozi.base.enums.StoreClassTypeEnum;
import com.maozi.base.param.PageParam;
import com.maozi.base.param.plugin.OrderParam;
import com.maozi.base.param.plugin.TimeParam;
import com.maozi.base.plugin.StoreClass;
import com.maozi.base.plugin.context.QueryEnvironmentContext;
import com.maozi.base.plugin.join.JoinBaseTypeEnum;
import com.maozi.base.plugin.join.JoinPlugin;
import com.maozi.base.plugin.join.JoinPlugins;
import com.maozi.base.plugin.mapping.QueryMapping;
import com.maozi.base.plugin.query.QueryBaseTypeEnum;
import com.maozi.base.plugin.query.QueryPlugin;
import com.maozi.service.plugin.type.JoinTypeEnum;
import com.maozi.service.plugin.type.QueryTypeEnum;
import com.maozi.base.result.DropDownResult;
import com.maozi.base.result.PageResult;
import com.maozi.common.CollectionUtils;
import com.maozi.common.ObjectUtils;
import com.maozi.common.ReflectUtils;
import com.maozi.common.SerializeUtils;
import com.maozi.common.ValidatorUtils;
import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.result.AbstractBaseResult;
import com.maozi.common.result.error.code.ErrorCode;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import com.maozi.db.domain.AbstractBaseDomain;
import com.maozi.db.domain.AbstractBaseNameDomain;
import com.maozi.service.api.BaseMapper;
import org.apache.commons.lang3.StringUtils;
import org.springframework.transaction.annotation.Transactional;

import java.lang.invoke.SerializedLambda;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * 基础服务实现类
 * <p>
 * 提供通用的数据库 CRUD 封装与结果转换，支持基于 QueryPlugin 注解的动态条件构建
 * 和基于 QueryMapping 注解的关联数据自动填充。
 * </p>
 *
 * @param <M> Mapper 类型
 * @param <T> 领域模型类型
 * @author maozi
 * @date 2026/11/08
 */
@SuppressWarnings("unchecked")
public abstract class BaseServiceImpl<M extends BaseMapper<T>, T extends AbstractBaseDomain>
    extends ServiceImpl<M, T>
    implements MPJBaseService<T> {

    /** getter 方法名前缀 "get" 的长度 */
    private static final int GETTER_PREFIX_LENGTH = 3;
    /** 列名集合的初始容量（实体类字段数量通常不超过该值，避免扩容） */
    private static final int COLUMN_LIST_INIT_CAPACITY = 32;
    /** 空列名数组：未指定查询列时传此值，表示查询全部列 */
    private static final String[] ALL_COLUMNS = new String[0];
    /** 资源名称后缀：参数 */
    private static final String RESOURCE_SUFFIX_PARAM = "参数";
    /** 资源名称后缀：列表 */
    private static final String RESOURCE_SUFFIX_LIST = "列表";
    /** 资源名称后缀：连接类型 */
    private static final String RESOURCE_SUFFIX_JOIN_TYPE = "连接类型";
    /** 资源名称后缀：查询类型 */
    private static final String RESOURCE_SUFFIX_QUERY_TYPE = "查询类型";
    /** 资源名称后缀：映射关系名称 */
    private static final String RESOURCE_SUFFIX_MAPPING_NAME = "映射关系名称";
    /** 资源名称后缀：服务不存在 */
    private static final String RESOURCE_SUFFIX_SERVICE_NOT_EXIST = "服务不存在";
    /** 领域模型映射关系不存在的提示语 */
    private static final String DOMAIN_MAPPING_NOT_EXIST = "领域模型映射关系不存在";
    /** 资源名称后缀：映射关系不存在 */
    private static final String RESOURCE_SUFFIX_MAPPING_NOT_EXIST = "映射关系不存在";
    /** 资源名称后缀：映射关系类型错误 */
    private static final String RESOURCE_SUFFIX_MAPPING_TYPE_ERROR = "映射关系类型异常";
    /** 资源名称后缀：关系字段未设置 */
    private static final String RESOURCE_SUFFIX_RELATION_FIELD_NOT_SET = "关系字段未配置";
    /** 分页默认页码 */
    private static final long DEFAULT_PAGE_CURRENT = 1L;
    /** 分页默认每页条数 */
    private static final long DEFAULT_PAGE_SIZE = 10L;
    /** 领域模型在父类泛型实参数组中的下标（第二个类型参数，如 ServiceImpl&lt;M, T&gt; 中的 T） */
    private static final int DOMAIN_TYPE_ARGUMENT_INDEX = 1;
    /** 领域模型（数据库实体）Class 对象，构造时由字段初始化调用 {@link #getDomainClass()} 解析泛型实参后写入 */
    private final Class<T> domainClass = getDomainClass();

    /**
     * 获取领域模型 Class 对象
     * <p>
     * 构造时由字段初始化调用：此时 {@code domainClass} 尚未赋值，
     * 沿继承链解析第二个泛型实参后写入 final 字段缓存；此后调用直接返回缓存值。
     * </p>
     *
     * @return 领域模型 Class 对象
     */
    public Class<T> getDomainClass() {

        // 字段初始化调用本方法时 domainClass 尚未赋值，需沿继承链解析泛型实参；构造完成后字段已缓存，直接返回
        if (Objects.isNull(domainClass)) {

            // 沿继承链向上查找带泛型参数的父类，提取第二个泛型实参作为领域模型类型
            for (Class<?> superClass = this.getClass();
                 superClass != null && superClass != Object.class;
                 superClass = superClass.getSuperclass()) {

                Type genericSuperclass = superClass.getGenericSuperclass();
                if (!(genericSuperclass instanceof ParameterizedType type)) {
                    continue;
                }

                Type[] actualTypeArguments = type.getActualTypeArguments();

                // 按数组下标取值前先校验长度与类型：中间父类可能只声明一个泛型参数，或实参仍是类型变量
                if (actualTypeArguments.length <= DOMAIN_TYPE_ARGUMENT_INDEX
                    || !(actualTypeArguments[DOMAIN_TYPE_ARGUMENT_INDEX] instanceof Class<?>)) {
                    continue;
                }

                return (Class<T>) actualTypeArguments[DOMAIN_TYPE_ARGUMENT_INDEX];

            }

        }

        return domainClass;

    }

    /**
     * 获取资源名称（供子类实现）
     * <p>
     * 用于在异常信息中标识当前操作的资源名称，便于问题定位。
     * </p>
     *
     * @return 资源名称
     */
    public abstract String getResourceName();

    /**
     * 获取当前领域模型的 Class 对象
     *
     * @return 领域模型 Class 对象
     */
    @Override
    public Class<T> currentModelClass() {
        return super.currentModelClass();
    }

    /**
     * 将分页参数转换为 MyBatis-Plus 分页对象
     *
     * @param <R> 分页数据类型
     * @param pageParam 分页查询参数，为 null 时使用默认分页（第 1 页、每页 10 条）
     * @return MyBatis-Plus 分页对象
     */
    public <R> Page<R> convertPage(PageParam<?> pageParam) {
        // 分页参数整体未传时直接使用默认分页
        if (ObjectUtils.isNull(pageParam)) {
            return new Page<>(DEFAULT_PAGE_CURRENT, DEFAULT_PAGE_SIZE);
        }

        // 页码或每页条数未传时兜底为默认值
        Long currentParam = pageParam.getCurrent();
        long current = currentParam == null ? DEFAULT_PAGE_CURRENT : currentParam;

        Long sizeParam = pageParam.getSize();
        long size = sizeParam == null ? DEFAULT_PAGE_SIZE : sizeParam;

        return new Page<>(current, size);
    }

    /**
     * 将 MyBatis-Plus 分页结果转换为自定义分页结果，并通过 Cglib 拷贝数据
     *
     * @param <R> 响应数据类型
     * @param page MyBatis-Plus 分页对象
     * @param target 目标类型的 Supplier
     * @return 自定义分页结果
     */
    public <R> PageResult<R> convertPageResult(Page<T> page, Supplier<R> target) {
        return new PageResult<>(page.getCurrent(), page.getSize(), page.getTotal(),
            CglibUtil.copyList(page.getRecords(), target));
    }

    /**
     * 将 MyBatis-Plus 分页结果转换为自定义分页结果（直接使用已有数据列表）
     *
     * @param <R> 响应数据类型
     * @param page MyBatis-Plus 分页对象
     * @param responseData 响应数据列表
     * @return 自定义分页结果
     */
    public <R> PageResult<R> convertPageResult(Page<T> page, List<R> responseData) {
        return new PageResult<>(page.getCurrent(), page.getSize(), page.getTotal(), responseData);
    }

    /**
     * 将 MyBatis-Plus 分页结果转换为自定义分页结果（类型一致时直接使用）
     *
     * @param <R> 响应数据类型
     * @param page MyBatis-Plus 分页对象
     * @return 自定义分页结果
     */
    public <R> PageResult<R> convertPageResult(Page<R> page) {
        return new PageResult<>(page.getCurrent(), page.getSize(), page.getTotal(), page.getRecords());
    }

    /**
     * 将集合转换为以 ID 为键的 Map
     *
     * @param <R> 集合元素类型
     * @param collection 数据集合，为 null 或空时返回空 Map
     * @param function 提取 ID 的函数
     * @return 以 ID 为键、元素为值的 Map
     */
    public <R> Map<Long, R> toMapByIds(List<R> collection, Function<R, Long> function) {
        // 集合为 null 时无法构建流，返回 Collections.emptyMap()（兼容 Dubbo Hessian2 序列化）
        if (ObjectUtils.isNull(collection)) {
            return Collections.emptyMap();
        }

        // toMap 不允许值为 null，过滤掉集合中的 null 元素
        return collection.stream()
            .filter(Objects::nonNull)
            .collect(Collectors.toMap(function, Function.identity(), (oldValue, newValue) -> oldValue));
    }

    /**
     * 根据 Lambda 函数引用获取对应的数据库列名
     * <p>
     * 将 Lambda 属性引用解析为属性名（小驼峰），按属性名匹配 TableInfo 中的主键/字段映射
     * （可命中 {@code @TableField} 显式指定的列名），未命中时回退为属性名转下划线。
     * </p>
     *
     * @param <O> 实体类型
     * @param sfunction Lambda 函数引用
     * @return 数据库列名
     * @throws BusinessResultException 实体表映射不存在或反射解析 Lambda 失败时抛出
     */
    public <O> String getColumn(SFunction<O, ?> sfunction) {

        try {

            Method method = sfunction.getClass().getDeclaredMethod(SerializeUtils.WRITE_REPLACE_FIELD_NAME);
            method.setAccessible(true);
            SerializedLambda serializedLambda = (SerializedLambda) method.invoke(sfunction);

            String fieldWithGet = serializedLambda.getImplMethodName();

            // 去掉方法名的 get 前缀并将首字母转为小写，得到小驼峰属性名（如 getName -> name）：
            // TableInfo 中的属性名为小驼峰，需按相同形式匹配，才能命中 @TableField 显式指定的列名
            String propertyName = StrUtil.lowerFirst(fieldWithGet.substring(GETTER_PREFIX_LENGTH));

            TableInfo tableInfo = TableInfoHelper.getTableInfo(entityClass);
            ObjectUtils.checkConditionThrowError(ObjectUtils.isNotNull(tableInfo), DOMAIN_MAPPING_NOT_EXIST);

            // 命中主键属性：返回主键列名
            if (propertyName.equals(tableInfo.getKeyProperty())) {
                return tableInfo.getKeyColumn();
            }

            // 遍历普通字段映射：属性名匹配时返回映射列名
            for (TableFieldInfo fieldInfo : tableInfo.getFieldList()) {
                if (fieldInfo.getProperty().equals(propertyName)) {
                    return fieldInfo.getColumn();
                }
            }

            // 未命中映射时回退为下划线列名
            return StrUtil.toUnderlineCase(propertyName);

        } catch (NoSuchMethodException | IllegalAccessException | InvocationTargetException e) {
            throw new BusinessResultException(SystemErrorCode.SYSTEM_ERROR, e).setResource(getResourceName());
        }

    }

    /**
     * 批量获取数据库列名
     *
     * @param <O> 实体类型
     * @param functions Lambda 函数引用数组
     * @return 数据库列名数组
     */
    @SafeVarargs
    public final <O> String[] getColumns(SFunction<O, ?>... functions) {

        String[] columns = new String[functions.length];

        int i = 0;
        for (SFunction<?, ?> sfunction : functions) {

            columns[i] = getColumn(sfunction);

            ++i;

        }

        return columns;

    }

    /**
     * 根据 Class 对象获取其对应的所有数据库列名（默认为关联查询模式）
     *
     * @param clazz Class 对象
     * @return 数据库列名数组
     */
    public String[] getColumns(Class<?> clazz) {
        return getColumns(clazz, true);
    }

    /**
     * 根据 Class 对象获取其对应的所有数据库列名
     * <p>
     * 遍历类及其父类字段：无注解的取字段名下划线形式；QueryMapping 注解标记
     * ignore 且指定 field/tableName 的按注解配置生成；其余注解字段跳过。
     * </p>
     *
     * @param clazz Class 对象
     * @param isJoin 是否为关联查询模式（关联查询时列名会添加表别名前缀）
     * @return 数据库列名数组
     */
    public String[] getColumns(Class<?> clazz, Boolean isJoin) {

        List<String> columns = CollectionUtils.newArrayList(COLUMN_LIST_INIT_CAPACITY);
        boolean joinQuery = Boolean.TRUE.equals(isJoin);

        for (Class<?> current = clazz; Objects.nonNull(current) && current != Object.class;
             current = current.getSuperclass()) {

            Field[] fields = current.getDeclaredFields();
            for (Field field : fields) {

                // 跳过 static 静态字段（包含 serialVersionUID 及业务常量），避免被误拼为数据库查询列
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }

                String fieldName = field.getName();

                QueryMapping annotation = field.getAnnotation(QueryMapping.class);
                if (Objects.isNull(annotation)) {

                    // 无注解：字段名转下划线，关联模式下追加默认表别名前缀
                    String columnName = StrUtil.toUnderlineCase(fieldName);
                    columns.add(joinQuery
                        ? String.join(SymbolConstants.DOT, QueryEnvironmentContext.defaultOrderKey, columnName)
                        : columnName);

                } else {

                    String annotationField = annotation.field();
                    String annotationTableName = annotation.tableName();

                    boolean hasAnnotationField = StringUtils.isNotEmpty(annotationField);
                    boolean hasAnnotationTableName = StringUtils.isNotEmpty(annotationTableName);

                    boolean hasExplicitSource = hasAnnotationField || hasAnnotationTableName;

                    if (annotation.ignore() && hasExplicitSource) {

                        // ignore 且显式指定来源字段或表名：按注解配置生成列名，
                        // 未指定的部分回退字段名/默认别名
                        String tableName = hasAnnotationTableName
                            ? annotationTableName
                            : QueryEnvironmentContext.defaultOrderKey;

                        String columnName = hasAnnotationField ? annotationField : StrUtil.toUnderlineCase(fieldName);

                        if (joinQuery) {
                            columnName = String.join(SymbolConstants.DOT, tableName, columnName);
                        }

                        columns.add(columnName);

                    }

                }

            }

        }

        return columns.toArray(new String[0]);

    }

    /**
     * 根据 ID 查询实体（指定字符串列名）
     *
     * @param id 实体 ID
     * @param columns 查询字段列表
     * @return 实体对象，不存在返回 null
     */
    public T getById(Long id, String... columns) {

        ObjectUtils.isNullThrowError(id, getResourceName());

        QueryWrapper<T> wrapper = Wrappers.query();
        if (columns.length > 0) {
            wrapper.select(columns);
        }

        wrapper.eq(getColumn(AbstractBaseDomain::getId), id);

        return super.getOne(wrapper);

    }

    /**
     * 根据 ID 查询实体（指定 Lambda 列名）
     *
     * @param id 实体 ID
     * @param columns Lambda 函数引用指定的查询字段
     * @return 实体对象，不存在返回 null
     */
    @SafeVarargs
    public final T getById(Long id, SFunction<T, ?>... columns) {

        ObjectUtils.isNullThrowError(id, getResourceName());

        LambdaQueryWrapper<T> wrapper = Wrappers.lambdaQuery();
        if (columns.length > 0) {
            wrapper.select(columns);
        }

        wrapper.eq(AbstractBaseDomain::getId, id);

        return super.getOne(wrapper);

    }

    /**
     * 检查单个实体是否可用（非禁用状态）
     *
     * @param id 实体 ID
     * @throws BusinessResultException 当实体不存在或状态为禁用时抛出异常
     */
    public void checkAvailable(Long id) {

        String resourceName = getResourceName();

        ObjectUtils.isNullThrowError(id, resourceName);

        QueryWrapper<T> wrapper = Wrappers.query();

        wrapper.select(getColumn(AbstractBaseDomain::getStatus));

        wrapper.eq(getColumn(AbstractBaseDomain::getId), id);

        T domain = super.getOne(wrapper);

        ObjectUtils.isNullThrowError(domain, resourceName);

        checkNotDisabled(domain, resourceName);

    }

    /**
     * 批量检查实体是否可用（非禁用状态）
     * <p>
     * 仅校验数据库中实际存在的实体状态，不校验 ID 是否存在
     * （对照：单个 ID 重载 {@link #checkAvailable(Long)} 会校验存在性）；
     * ID 集合为空时直接抛出数据不存在异常。
     * </p>
     *
     * @param ids 实体 ID 列表
     * @throws BusinessResultException 当 ID 集合为空或任一已存在实体状态为禁用时抛出异常
     */
    public void checkAvailable(List<Long> ids) {

        String resourceName = getResourceName();

        CollectionUtils.collectionIsEmptyThrowError(ids, resourceName + RESOURCE_SUFFIX_LIST);

        QueryWrapper<T> wrapper = Wrappers.query();

        wrapper.select(getColumn(AbstractBaseDomain::getStatus));

        wrapper.in(getColumn(AbstractBaseDomain::getId), ids);

        List<T> domains = super.list(wrapper);
        domains.forEach(domain -> checkNotDisabled(domain, resourceName));

    }

    /**
     * 根据 ID 查询可用实体（Lambda 列名方式），不可用则抛出异常
     *
     * @param id 实体 ID
     * @param columns Lambda 函数引用指定的查询字段
     * @return 可用的实体对象
     * @throws BusinessResultException 当实体不存在或状态为禁用时抛出异常
     */
    @SafeVarargs
    public final T getAvailableById(Long id, SFunction<T, ?>... columns) {
        return getAvailableById(id, getColumns(columns));
    }

    /**
     * 根据 ID 查询可用实体（字符串列名方式）
     * <p>
     * 指定查询列时自动去重并追加 status 字段，验证实体存在且未禁用。
     * </p>
     *
     * @param id 实体 ID
     * @param columns 查询字段列表
     * @return 可用的实体对象
     * @throws BusinessResultException 当实体不存在或状态为禁用时抛出异常
     */
    public T getAvailableById(Long id, String... columns) {

        String resourceName = getResourceName();

        ObjectUtils.isNullThrowError(id, resourceName);

        QueryWrapper<T> wrapper = Wrappers.query();

        // 指定了查询列时追加 status（去重）；未指定时查全列，避免仅查出 status 导致其余字段为 null
        if (columns.length > 0) {

            // status 列名存入变量复用；调用方可能已传入，追加前需过滤去重
            String statusColumn = getColumn(AbstractBaseDomain::getStatus);

            List<String> columnList = Arrays.stream(columns)
                .filter(column -> !statusColumn.equals(column)).collect(Collectors.toList());

            columnList.add(statusColumn);

            wrapper.select(columnList.toArray(String[]::new));

        }

        wrapper.eq(getColumn(AbstractBaseDomain::getId), id);

        T domain = super.getOne(wrapper);

        ObjectUtils.isNullThrowError(domain, resourceName);

        checkNotDisabled(domain, resourceName);

        return domain;

    }

    /**
     * 根据查询条件查询可用实体
     * <p>
     * 使用 MPJLambdaWrapper 构建查询，验证实体存在且未禁用。
     * </p>
     *
     * @param wrapper MPJ Lambda 查询条件
     * @return 可用的实体对象
     * @throws BusinessResultException 当实体不存在或状态为禁用时抛出异常
     */
    public T getAvailableByParam(MPJLambdaWrapper<T> wrapper) {

        String resourceName = getResourceName();

        // 实体 Class 复用一次调用结果
        Class<T> domainClazz = getDomainClass();
        wrapper.selectAsClass(domainClazz, domainClazz);
        wrapper.select(getColumn(AbstractBaseDomain::getStatus));

        T domain = super.getOne(wrapper);

        ObjectUtils.isNullThrowError(domain, resourceName);

        checkNotDisabled(domain, resourceName);

        return domain;

    }

    /**
     * 检查数据是否存在
     *
     * @param wrapper 查询条件
     * @throws BusinessResultException 当数据不存在时抛出异常
     */
    public void checkHas(Wrapper<T> wrapper) {
        ErrorCode errorCode = SystemErrorCode.DATA_NOT_EXIST_ERROR;
        ObjectUtils.checkConditionThrowError(super.count(wrapper) > 0, errorCode,
            getResourceName() + errorCode.getMessage());
    }

    /**
     * 检查数据是否不存在
     *
     * @param wrapper 查询条件
     * @throws BusinessResultException 当数据已存在时抛出异常
     */
    public void checkNotHas(Wrapper<T> wrapper) {
        ErrorCode errorCode = SystemErrorCode.DATA_EXIST_ERROR;
        ObjectUtils.checkConditionThrowError(super.count(wrapper) < 1, errorCode,
            getResourceName() + errorCode.getMessage());
    }

    /**
     * 根据 ID 获取下拉选项
     *
     * @param id 实体 ID
     * @return 下拉选项结果
     * @throws BusinessResultException 当实体不存在时抛出异常
     */
    public DropDownResult dropDown(Long id) {

        String resourceName = getResourceName();

        ObjectUtils.isNullThrowError(id, resourceName);

        QueryWrapper<T> wrapper = Wrappers.query();

        wrapper.select(getColumns(AbstractBaseNameDomain::getId, AbstractBaseNameDomain::getName));

        wrapper.eq(getColumn(AbstractBaseDomain::getId), id);

        T domain = super.getOne(wrapper);

        ObjectUtils.isNullThrowError(domain, resourceName);

        return CglibUtil.copy(domain, DropDownResult.class);

    }

    /**
     * 获取所有启用状态的下拉选项列表
     *
     * @return 下拉选项列表
     */
    public List<DropDownResult> dropDownList() {

        QueryWrapper<T> wrapper = Wrappers.query();

        wrapper.select(getColumns(AbstractBaseNameDomain::getId, AbstractBaseNameDomain::getName));

        wrapper.eq(getColumn(AbstractBaseDomain::getStatus), StatusEnum.ENABLE);

        return CglibUtil.copyList(super.list(wrapper), DropDownResult::new);

    }

    /**
     * 根据 ID 查询实体，不存在则抛出异常（字符串列名方式）
     *
     * @param id 实体 ID
     * @param columns 查询字段列表
     * @return 实体对象
     * @throws BusinessResultException 当实体不存在时抛出异常
     */
    public T getByIdThrowError(Long id, String... columns) {

        String resourceName = getResourceName();

        ObjectUtils.isNullThrowError(id, resourceName);

        QueryWrapper<T> wrapper = Wrappers.query();

        if (columns.length > 0) {
            wrapper.select(columns);
        }

        wrapper.eq(getColumn(AbstractBaseDomain::getId), id);

        T domain = super.getOne(wrapper);

        ObjectUtils.isNullThrowError(domain, resourceName);

        return domain;

    }

    /**
     * 根据 ID 查询实体（使用 MPJLambdaWrapper），不存在则抛出异常
     *
     * @param id 实体 ID
     * @param wrapper MPJ Lambda 查询条件
     * @return 实体对象
     * @throws BusinessResultException 当实体不存在时抛出异常
     */
    public T getByIdThrowError(Long id, MPJLambdaWrapper<T> wrapper) {

        String resourceName = getResourceName();

        ObjectUtils.isNullThrowError(id, resourceName);

        wrapper.eq(getColumn(AbstractBaseDomain::getId), id);

        T domain = super.getOne(wrapper);
        ObjectUtils.isNullThrowError(domain, resourceName);

        return domain;

    }

    /**
     * 根据查询条件查询单个实体并转换为指定类型，不存在则抛出异常
     *
     * @param <R> 目标类型
     * @param wrapper 查询条件
     * @param clazz 目标类型 Class 对象
     * @return 转换后的对象
     * @throws BusinessResultException 当实体不存在时抛出异常
     */
    public <R> R getByParamThrowError(Wrapper<T> wrapper, Class<R> clazz) {

        T domain = super.getOne(wrapper);
        ObjectUtils.isNullThrowError(domain, getResourceName());

        return CglibUtil.copy(domain, clazz);

    }

    /**
     * 根据查询条件查询单个实体并转换为指定类型，同时填充关联数据，
     * 不存在则抛出异常
     *
     * @param <R> 目标类型
     * @param wrapper 查询条件
     * @param clazz 目标类型 Class 对象
     * @return 转换后且填充了关联数据的对象
     * @throws BusinessResultException 当实体不存在时抛出异常
     */
    public <R> R getByParamThrowErrorRelation(Wrapper<T> wrapper, Class<R> clazz) {

        T domain = super.getOne(wrapper);

        ObjectUtils.isNullThrowError(domain, getResourceName());

        R response = CglibUtil.copy(domain, clazz);

        setRelationData(response, clazz);

        return response;

    }

    /**
     * 根据 ID 查询实体（Lambda 列名方式），不存在则抛出异常
     *
     * @param <R> Lambda 函数引用的实体类型
     * @param id 实体 ID
     * @param columns Lambda 函数引用指定的查询字段
     * @return 实体对象
     * @throws BusinessResultException 当实体不存在时抛出异常
     */
    @SafeVarargs
    public final <R> T getByIdThrowError(Long id, SFunction<R, ?>... columns) {
        return getByIdThrowError(id, getColumns(columns));
    }

    /**
     * 根据 ID 查询实体并转换为指定类型，不存在则抛出异常
     *
     * @param <V> 目标类型
     * @param id 实体 ID
     * @param clazz 目标类型 Class 对象
     * @return 转换后的对象
     * @throws BusinessResultException 当实体不存在时抛出异常
     */
    public <V> V getByIdThrowError(Long id, Class<V> clazz) {
        return CglibUtil.copy(getByIdThrowError(id, getColumns(clazz, false)), clazz);
    }

    /**
     * 根据 ID 查询实体并转换为指定类型，不存在则抛出异常
     *
     * @param <V> 目标类型
     * @param <R> Lambda 函数引用的实体类型
     * @param id 实体 ID
     * @param clazz 目标类型 Class 对象
     * @param columns Lambda 函数引用指定的查询字段
     * @return 转换后的对象
     * @throws BusinessResultException 当实体不存在时抛出异常
     */
    @SafeVarargs
    public final <V, R> V getByIdThrowError(Long id, Class<V> clazz, SFunction<R, ?>... columns) {
        return CglibUtil.copy(getByIdThrowError(id, columns), clazz);
    }

    /**
     * 根据 ID 查询实体并转换为指定类型，同时填充关联数据，不存在则抛出异常
     *
     * @param <V> 目标类型
     * @param id 实体 ID
     * @param clazz 目标类型 Class 对象
     * @return 转换后且填充了关联数据的对象
     * @throws BusinessResultException 当实体不存在时抛出异常
     */
    public <V> V getByIdThrowErrorRelation(Long id, Class<V> clazz) {

        V response = CglibUtil.copy(getByIdThrowError(id, getColumns(clazz, false)), clazz);

        setRelationData(response, clazz);

        return response;

    }

    /**
     * 根据 DTO 参数查询实体并转换为指定类型，同时填充关联数据，不存在则抛出异常
     *
     * @param <V> 目标类型
     * @param <R> DTO 参数类型
     * @param dto 查询参数
     * @param clazz 目标类型 Class 对象
     * @return 转换后且填充了关联数据的对象
     * @throws BusinessResultException 当查询参数为空或实体不存在时抛出异常
     */
    public <V, R> V getByParamThrowErrorRelation(R dto, Class<V> clazz) {

        String resourceName = getResourceName();

        ObjectUtils.isNullThrowError(dto, resourceName);

        MPJLambdaWrapper<T> wrapper = buildQueryWrapper(dto, clazz);

        wrapper.select(getColumns(clazz));

        // 先校验查询结果非空再拷贝，避免源对象为 null 时 CglibUtil.copy 直接抛异常
        T domain = super.getOne(wrapper);

        ObjectUtils.isNullThrowError(domain, resourceName);

        V response = CglibUtil.copy(domain, clazz);

        setRelationData(response, clazz);

        return response;

    }

    /**
     * 根据 ID 集合批量查询实体列表
     *
     * @param ids 实体 ID 集合
     * @param columns 查询字段列表
     * @return 实体列表
     * @throws BusinessResultException 当 ID 集合为空时抛出异常
     */
    public List<T> listByIds(Collection<?> ids, String... columns) {

        CollectionUtils.collectionIsEmptyThrowError(ids, getResourceName() + RESOURCE_SUFFIX_LIST);

        QueryWrapper<T> wrapper = Wrappers.query();
        if (columns.length > 0) {
            wrapper.select(columns);
        }

        wrapper.in(getColumn(AbstractBaseDomain::getId), ids);

        return super.list(wrapper);

    }

    /**
     * 查询指定类型的列表数据（使用 MPJ 关联查询）
     *
     * @param <R> Lambda 函数引用的实体类型
     * @param <V> 返回的 VO 类型
     * @param voClass VO 类型 Class 对象
     * @param columns 额外查询的 Lambda 函数引用字段
     * @return VO 列表
     */
    @SafeVarargs
    public final <R, V> List<V> list(Class<V> voClass, SFunction<R, ?>... columns) {

        MPJLambdaWrapper<T> wrapper = MPJWrappers.lambdaJoin();
        wrapper.selectAsClass(getDomainClass(), voClass);

        if (columns.length > 0) {
            wrapper.select(columns);
        }

        return selectJoinList(voClass, wrapper);

    }

    /**
     * 根据查询条件查询列表并转换为指定类型
     *
     * @param <R> 目标类型
     * @param wrapper 查询条件
     * @param target 目标类型的 Supplier
     * @return 转换后的列表
     */
    public <R> List<R> list(Wrapper<T> wrapper, Supplier<R> target) {

        List<T> list = super.list(wrapper);

        return CglibUtil.copyList(list, target);

    }

    /**
     * 根据 DTO 参数查询列表并转换为指定类型
     *
     * @param <V> 目标类型
     * @param dto 查询参数
     * @param target 目标类型的 Supplier，列表中每个元素都会调用一次以创建独立的实例
     * @return 转换后的列表
     */
    public <V> List<V> list(Object dto, Supplier<V> target) {

        ObjectUtils.isNullThrowError(dto, getResourceName());

        // 取一次 VO 实例仅为获取其类型，供构建查询条件
        V vo = target.get();

        List<T> list = super.list(buildQueryWrapper(dto, vo.getClass()));

        // 传入 target 本身确保每条记录创建独立实例，避免复用同一对象导致数据相互覆盖
        return CglibUtil.copyList(list, target);

    }

    /**
     * 根据 DTO 参数查询列表、填充关联数据并转换为指定类型
     * <p>
     * 先把查询结果拷贝为目标类型列表，再为列表中的每个元素填充关联数据。
     * </p>
     *
     * @param <V> 目标类型
     * @param dto 查询参数
     * @param target 目标类型的 Supplier，列表中每个元素都会调用一次以创建独立的实例
     * @return 已填充关联数据的列表
     */
    public <V> List<V> listRelation(Object dto, Supplier<V> target) {

        ObjectUtils.isNullThrowError(dto, getResourceName());

        // 取一次 VO 实例仅为获取其类型，供构建查询条件与填充关联数据
        V vo = target.get();

        Class<?> voClass = vo.getClass();

        List<T> list = super.list(buildQueryWrapper(dto, voClass));

        List<V> responses = CglibUtil.copyList(list, target);

        // 关联数据填充到返回的列表元素上，而不是查询参数对象
        setRelationData(responses, voClass);

        return responses;

    }

    /**
     * 分页查询并转换为指定类型
     *
     * @param <V> 目标类型
     * @param pageParam 分页查询参数
     * @param wrapper 查询条件
     * @param target 目标类型的 Supplier
     * @return 分页结果
     */
    public <V> PageResult<V> list(PageParam<?> pageParam, Wrapper<T> wrapper, Supplier<V> target) {

        Page<T> page = super.page(convertPage(pageParam), wrapper);

        return convertPageResult(page, target);

    }

    /**
     * 根据分页参数和 VO 类型进行关联分页查询
     *
     * @param <V> VO 类型
     * @param pageParam 分页查询参数
     * @param clazz VO 类型 Class 对象
     * @return 分页结果
     */
    public <V> PageResult<V> list(PageParam<?> pageParam, Class<V> clazz) {

        Page<V> page = selectJoinListPage(convertPage(pageParam), clazz, buildQueryWrapper(pageParam, clazz));

        return convertPageResult(page);

    }

    /**
     * 根据分页参数和查询条件进行分页查询（返回原始 MyBatis-Plus 分页对象）
     *
     * @param pageParam 分页查询参数
     * @param wrapper 查询条件
     * @return MyBatis-Plus 分页对象
     */
    public Page<T> list(PageParam<?> pageParam, Wrapper<T> wrapper) {
        return super.page(convertPage(pageParam), wrapper);
    }

    /**
     * 根据分页参数进行关联分页查询并填充关联数据
     *
     * @param <V> VO 类型
     * @param pageParam 分页查询参数
     * @param clazz VO 类型 Class 对象
     * @return 填充了关联数据的分页结果
     */
    public <V> PageResult<V> listRelation(PageParam<?> pageParam, Class<V> clazz) {

        PageResult<V> page = list(pageParam, clazz);

        setRelationData(page, clazz);

        return page;

    }

    /**
     * 根据参数统计符合条件的记录数
     *
     * @param <P> 参数类型
     * @param param 查询参数
     * @return 符合条件的记录数
     */
    public <P> Long countByParam(P param) {

        ObjectUtils.isNullThrowError(param, getResourceName());

        return super.count(buildQueryWrapper(param));

    }

    /**
     * 新增或更新实体
     * <p>
     * 如果实体 ID 不为空，则先检查数据是否存在后再更新；
     * 如果实体 ID 为空，则执行新增操作。
     * </p>
     *
     * @param domain 实体对象
     * @return 操作是否成功
     */
    public boolean saveUpdate(T domain) {

        String resourceName = getResourceName();

        ObjectUtils.isNullThrowError(domain, resourceName);

        // 携带 ID 视为更新：先校验数据存在
        Long id = domain.getId();

        if (ObjectUtils.isNotNull(id)) {
            checkIdExists(id, resourceName);
        }

        return super.saveOrUpdate(domain);

    }

    /**
     * 新增或更新实体（通过参数对象）
     * <p>
     * 将参数对象拷贝为领域模型后执行新增或更新操作。
     * 更新时校验数据存在性，新增时校验参数有效性。
     * </p>
     *
     * @param id 实体 ID（为空时执行新增）
     * @param param 参数对象
     * @return 新增或更新后的实体 ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long saveUpdate(Long id, Object param) {

        String resourceName = getResourceName();

        ObjectUtils.isNullThrowError(param, resourceName);

        T domain = CglibUtil.copy(param, getDomainClass());
        // 携带 ID 视为更新：回填 ID 并校验数据存在
        if (ObjectUtils.isNotNull(id)) {

            domain.setId(id);

            checkIdExists(id, resourceName);

        } else {
            // 未携带 ID 视为新增：校验参数合法性
            ValidatorUtils.validate(param);
        }

        super.saveOrUpdate(domain);

        return domain.getId();

    }

    /**
     * 批量新增或更新实体
     * <p>
     * 串行遍历批量数据，每条数据独立校验存在性（携带 ID 时）后逐条执行新增或更新。
     * </p>
     *
     * @param domains 实体列表
     */
    @Transactional(rollbackFor = Exception.class)
    public void saveUpdateBatch(List<T> domains) {

        String resourceName = getResourceName();

        CollectionUtils.collectionIsEmptyThrowError(domains, resourceName + RESOURCE_SUFFIX_LIST);

        Consumer<T> consumer = domain -> {

            // 携带 ID 视为更新：先校验数据存在
            Long domainId = domain.getId();

            if (ObjectUtils.isNotNull(domainId)) {
                checkIdExists(domainId, resourceName);
            }

            super.saveOrUpdate(domain);

        };

        domains.forEach(consumer);

    }

    /**
     * 检查实体是否存在绑定关系（供子类覆盖）
     *
     * @param id 实体 ID
     */
    public void checkBind(Long id) {
        // 默认空实现，由存在绑定关系的子类按需重写
    }

    /**
     * 解除实体的绑定关系（供子类覆盖）
     *
     * @param id 实体 ID
     */
    public void unbind(Long id) {
        // 默认空实现，由存在绑定关系的子类按需重写
    }

    /**
     * 根据 ID 删除实体
     * <p>
     * 删除前先检查绑定关系并解除绑定。
     * </p>
     *
     * @param id 实体 ID
     * @return 删除是否成功
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean removeById(Long id) {

        ObjectUtils.isNullThrowError(id, getResourceName());

        checkBind(id);

        unbind(id);

        return super.removeById(id);

    }

    // ====================== 工具方法 ======================

    /**
     * 根据参数对象的注解信息构建查询条件
     * <p>
     * 先应用类级 JoinPlugins 注解拼接关联查询，再遍历字段：值为空的跳过，
     * 其余交由 {@link #applyFieldQueryCondition} 按注解与字段类型拼接。
     * </p>
     *
     * @param tableName 表别名
     * @param param 查询参数对象
     * @param wrapper MPJ Lambda 查询条件构造器
     * @param resourceName 资源名称
     */
    private void paramFieldSetWrapper(String tableName, Object param, MPJLambdaWrapper<T> wrapper,
                                      String resourceName) {

        Class<?> paramClass = param.getClass();

        applyJoinPlugins(paramClass, wrapper, resourceName);

        Field[] fields = ReflectUtils.getFields(paramClass);
        for (Field field : fields) {

            // 静态常量（包含 serialVersionUID、SORT_KEY 等）不属于查询条件且无 getter 方法，直接跳过
            if (Modifier.isStatic(field.getModifiers())) {
                continue;
            }

            String fieldName = field.getName();

            // 字段值为空时不参与查询条件构建，直接跳过
            Object data = ReflectUtils.invokeGet(param, fieldName);
            if (Objects.isNull(data)) {
                continue;
            }

            applyFieldQueryCondition(tableName, field, fieldName, data, wrapper, resourceName);

        }

    }

    /**
     * 解析类级 JoinPlugins 注解并拼接关联查询
     * <p>
     * 逐个校验连接类型后应用关联插件拼接 JOIN。
     * </p>
     *
     * @param paramClass 查询参数类型
     * @param wrapper MPJ Lambda 查询条件构造器
     * @param resourceName 资源名称
     */
    private void applyJoinPlugins(Class<?> paramClass, MPJLambdaWrapper<T> wrapper, String resourceName) {

        if (!paramClass.isAnnotationPresent(JoinPlugins.class)) {
            return;
        }

        JoinPlugin[] joinPlugins = paramClass.getAnnotation(JoinPlugins.class).value();
        if (ObjectUtils.isNull(joinPlugins) || joinPlugins.length < 1) {
            return;
        }

        Arrays.stream(joinPlugins).forEach(annotation ->
            resolveJoinTypeEnum(annotation.value(), resourceName)
                .getJoinPlugin().apply(resourceName, wrapper, annotation));

    }

    /**
     * 解析并校验连接类型枚举
     *
     * @param baseType 注解配置的连接类型
     * @param resourceName 资源名称
     * @return 连接类型枚举
     */
    private JoinTypeEnum resolveJoinTypeEnum(JoinBaseTypeEnum baseType, String resourceName) {

        String joinTypeResource = resourceName + RESOURCE_SUFFIX_JOIN_TYPE;

        ObjectUtils.isNullThrowError(baseType, joinTypeResource);

        String type = baseType.getType();
        ObjectUtils.isNullThrowError(type, joinTypeResource);

        JoinTypeEnum joinType = JoinTypeEnum.get(type);
        ObjectUtils.isNullThrowError(joinType, joinTypeResource);

        return joinType;

    }

    /**
     * 解析并校验查询类型枚举
     *
     * @param baseType 注解配置的查询类型
     * @param resourceName 资源名称
     * @return 查询类型枚举
     */
    private QueryTypeEnum resolveQueryTypeEnum(QueryBaseTypeEnum baseType, String resourceName) {

        String queryTypeResource = resourceName + RESOURCE_SUFFIX_QUERY_TYPE;

        ObjectUtils.isNullThrowError(baseType, queryTypeResource);

        String type = baseType.getType();
        ObjectUtils.isNullThrowError(type, queryTypeResource);

        QueryTypeEnum queryType = QueryTypeEnum.get(type);
        ObjectUtils.isNullThrowError(queryType, queryTypeResource);

        return queryType;

    }

    /**
     * 处理单个参数字段的查询条件
     * <p>
     * QueryPlugin 注解按查询类型拼接（nest 嵌套参数递归解析，
     * 递归时以嵌套字段值作为参数对象）；
     * TimeParam 字段生成时间范围条件（不依赖 QueryPlugin 注解）。
     * </p>
     *
     * @param tableName 表别名
     * @param field 参数字段
     * @param fieldName 字段名
     * @param data 字段值
     * @param wrapper MPJ Lambda 查询条件构造器
     * @param resourceName 资源名称
     */
    private void applyFieldQueryCondition(String tableName, Field field, String fieldName, Object data,
                                          MPJLambdaWrapper<T> wrapper, String resourceName) {

        String columnName = fieldName;
        String resolvedTableName = tableName;
        QueryPlugin annotation = field.getAnnotation(QueryPlugin.class);
        if (ObjectUtils.isNotNull(annotation)) {

            // 注解显式指定字段名时优先使用
            String annotationField = annotation.field();
            if (StringUtils.isNotEmpty(annotationField)) {
                columnName = annotationField;
            }

            // 嵌套参数：以注解指定的表名递归解析其内部字段的查询条件
            if (annotation.nest()) {
                paramFieldSetWrapper(annotation.tableName(), data, wrapper, resourceName);
                return;
            }

            // 字段注解显式指定表名时，覆盖外层传入的表名
            String annotationTableName = annotation.tableName();
            if (StringUtils.isNotEmpty(annotationTableName)) {
                resolvedTableName = annotationTableName;
            }

            if (StringUtils.isNotEmpty(resolvedTableName)) {
                columnName = String.join(SymbolConstants.DOT, resolvedTableName, columnName);
            }

            resolveQueryTypeEnum(annotation.value(), resourceName).getQueryPlugin().apply(wrapper, columnName, data);

        }

        // TimeParam 时间范围条件：起始时间大于等于、结束时间小于等于（不依赖 QueryPlugin 注解）
        if (data instanceof TimeParam timeParam) {
            applyTimeParamCondition(columnName, timeParam, wrapper);
        }

    }

    /**
     * 拼接时间范围条件
     * <p>
     * 起始时间拼 {@code >=} 条件、结束时间拼 {@code <=} 条件。
     * </p>
     *
     * @param fieldName 字段名（可含表别名前缀）
     * @param timeParam 时间范围参数
     * @param wrapper MPJ Lambda 查询条件构造器
     */
    private void applyTimeParamCondition(String fieldName, TimeParam timeParam, MPJLambdaWrapper<T> wrapper) {

        Long startTime = timeParam.getStartTime();
        if (ObjectUtils.isNotNull(startTime)) {
            QueryTypeEnum.GE.getQueryPlugin().apply(wrapper, fieldName, startTime);
        }

        Long endTime = timeParam.getEndTime();
        if (ObjectUtils.isNotNull(endTime)) {
            QueryTypeEnum.LE.getQueryPlugin().apply(wrapper, fieldName, endTime);
        }

    }

    /**
     * 设置查询映射关联（MPJ 关联查询的 selectCollection/selectAssociation）
     * <p>
     * 遍历 VO 类中带 QueryMapping 注解且未标记 ignore、isService 的字段，
     * 逐个构建映射关联。
     * </p>
     *
     * @param clazz VO 类型 Class 对象
     * @param wrapper MPJ Lambda 查询条件构造器
     */
    public void setQueryMappingWrapper(Class<?> clazz, MPJLambdaWrapper<T> wrapper) {

        // 资源名称在继承链与字段的双层循环中复用
        String resourceName = getResourceName();

        for (Class<?> current = clazz; Objects.nonNull(current) && current != Object.class;
             current = current.getSuperclass()) {

            Field[] fields = current.getDeclaredFields();
            for (Field field : fields) {
                applyQueryMappingField(field, wrapper, resourceName);
            }

        }

    }

    /**
     * 解析单个 QueryMapping 字段并构建 MPJ 映射关联
     * <p>
     * 按注解表名从 StoreClass 解析关联实体后构建映射：
     * List 类型走 selectCollection，其余走 selectAssociation。
     * </p>
     *
     * @param field VO 字段
     * @param wrapper MPJ Lambda 查询条件构造器
     * @param resourceName 资源名称
     */
    private void applyQueryMappingField(Field field, MPJLambdaWrapper<T> wrapper, String resourceName) {

        QueryMapping annotation = field.getAnnotation(QueryMapping.class);
        if (ObjectUtils.isNull(annotation) || annotation.ignore() || annotation.isService()) {
            return;
        }

        String tableName = annotation.tableName();
        ObjectUtils.checkConditionThrowError(StringUtils.isNotEmpty(tableName),
            resourceName + RESOURCE_SUFFIX_MAPPING_NAME);

        Class<?> relationClazz = resolveRelationClass(tableName, resourceName);

        Class<?> type = field.getType();
        ObjectUtils.checkConditionThrowError(!type.isPrimitive(),
            resourceName + RESOURCE_SUFFIX_MAPPING_TYPE_ERROR);

        String fieldName = field.getName();

        if (List.class.equals(type)) {
            wrapper.selectCollection(relationClazz,
                response -> ReflectUtils.invokeGet(response, fieldName));
        } else {
            wrapper.selectAssociation(relationClazz,
                response -> ReflectUtils.invokeGet(response, fieldName));
        }

    }

    /**
     * 按表名从 StoreClass 解析关联实体 Class
     *
     * @param tableName 表名
     * @param resourceName 资源名称
     * @return 关联实体 Class 对象
     */
    private Class<?> resolveRelationClass(String tableName, String resourceName) {

        Map<String, Class<?>> dbClassMap = StoreClass.STORE_CLASS_MAP.get(StoreClassTypeEnum.DB);
        Class<?> relationClazz = dbClassMap == null ? null : dbClassMap.get(tableName);

        ObjectUtils.checkConditionThrowError(ObjectUtils.isNotNull(relationClazz),
            resourceName + RESOURCE_SUFFIX_MAPPING_NOT_EXIST);

        return relationClazz;

    }

    /**
     * 构建关联查询条件（指定 VO 类型）
     * <p>
     * 自动处理 select 字段映射、QueryPlugin 动态查询条件和 OrderParam 排序条件。
     * </p>
     *
     * @param param 查询参数对象（支持 PageParam 自动解包）
     * @param fieldsClass VO 类型 Class 对象
     * @return MPJ Lambda 查询条件构造器
     */
    public MPJLambdaWrapper<T> buildQueryWrapper(Object param, Class<?> fieldsClass) {

        Object queryParam = param instanceof PageParam<?> pageParam ? pageParam.getData() : param;

        // 资源名称供校验与下游动态条件构建共用
        String resourceName = getResourceName();

        ObjectUtils.isNullThrowError(queryParam, resourceName + RESOURCE_SUFFIX_PARAM);

        MPJLambdaWrapper<T> wrapper = MPJWrappers.lambdaJoin();
        wrapper.selectAsClass(getDomainClass(), fieldsClass);

        if (ObjectUtils.isNotNull(fieldsClass)) {
            wrapper.select(getColumns(fieldsClass));
        }

        paramFieldSetWrapper(null, queryParam, wrapper, resourceName);

        applyOrderParam(queryParam, wrapper);

        return wrapper;

    }

    /**
     * 构建关联查询条件（不指定 VO 类型）
     *
     * @param param 查询参数对象
     * @return MPJ Lambda 查询条件构造器
     */
    public MPJLambdaWrapper<T> buildQueryWrapper(Object param) {
        return buildQueryWrapper(param, null);
    }

    /**
     * 拼接排序条件
     * <p>
     * 初始化默认排序后，按默认表别名取升序/降序字段拼接 ORDER BY。
     * </p>
     *
     * @param param 查询参数对象
     * @param wrapper MPJ Lambda 查询条件构造器
     */
    private void applyOrderParam(Object param, MPJLambdaWrapper<T> wrapper) {

        if (!(param instanceof OrderParam orderParam)) {
            return;
        }

        orderParam.initOrderParam();

        List<String> asc = orderParam.getOrderAscFieldsMap().get(QueryEnvironmentContext.defaultOrderKey);

        List<String> desc = orderParam.getOrderDescFieldsMap().get(QueryEnvironmentContext.defaultOrderKey);

        wrapper.orderByAscStr(CollectionUtils.isNotEmpty(asc), asc);

        wrapper.orderByDescStr(CollectionUtils.isNotEmpty(desc), desc);

    }

    /**
     * 设置关联数据
     * <p>
     * 根据 VO 类中 QueryMapping 注解的配置，通过服务调用自动填充关联数据；
     * List 走批量填充，其余走单个填充。
     * </p>
     *
     * @param data 响应数据对象（支持 PageResult、List 和单个对象）
     * @param clazz VO 类型 Class 对象
     */
    public void setRelationData(Object data, Class<?> clazz) {

        Object targetData = data instanceof PageResult<?> pageResult ? pageResult.getData() : data;

        // 数据为 null 时直接返回，避免后续反射取值抛 NPE
        if (ObjectUtils.isNull(targetData)) {
            return;
        }

        if (targetData instanceof List<?> responses) {
            setBatchRelationData(responses, clazz);
        } else {
            setSingleRelationData(targetData, clazz);
        }

    }

    /**
     * 解析并校验服务 Bean
     *
     * @param annotation QueryMapping 注解
     * @param resourceName 资源名称
     * @return 服务 Bean 对象
     */
    private Object resolveServiceBean(QueryMapping annotation, String resourceName) {
        Object service = SpringUtil.getBean(annotation.serviceName());
        ObjectUtils.checkConditionThrowError(ObjectUtils.isNotNull(service),
            resourceName + RESOURCE_SUFFIX_SERVICE_NOT_EXIST);
        return service;
    }

    /**
     * 获取字段的服务填充注解配置
     * <p>
     * 无 QueryMapping 注解或标记 ignore 时返回 null；
     * 有关联的注解先校验关联字段与自定义方法名至少配置其一；
     * 未标记 isService 的同样返回 null（不参与服务填充）。
     * </p>
     *
     * @param field VO 字段
     * @param resourceName 资源名称
     * @return 服务填充注解配置，无需处理时返回 null
     */
    private QueryMapping getRelationAnnotation(Field field, String resourceName) {

        QueryMapping annotation = field.getAnnotation(QueryMapping.class);
        if (Objects.isNull(annotation) || annotation.ignore()) {
            return null;
        }

        ObjectUtils.checkConditionThrowError(
            StringUtils.isNotEmpty(annotation.relationField()) || StringUtils.isNotEmpty(annotation.functionName()),
            resourceName + RESOURCE_SUFFIX_RELATION_FIELD_NOT_SET
        );

        return annotation.isService() ? annotation : null;

    }

    /**
     * 批量设置关联数据
     * <p>
     * 遍历 VO 类中所有需服务填充的 QueryMapping 字段，
     * 批量收集 ID 后统一调用服务获取关联数据。
     * </p>
     *
     * @param responses 响应数据列表
     * @param clazz VO 类型 Class 对象
     */
    private void setBatchRelationData(List<?> responses, Class<?> clazz) {

        if (CollectionUtils.isEmpty(responses)) {
            return;
        }

        // 资源名称供字段遍历循环内使用
        String resourceName = getResourceName();

        Field[] fields = ReflectUtils.getFields(clazz);
        for (Field field : fields) {

            QueryMapping annotation = getRelationAnnotation(field, resourceName);
            if (Objects.isNull(annotation)) {
                continue;
            }

            setBatchRelationField(responses, field, resolveServiceBean(annotation, resourceName),
                annotation.functionName(), annotation.relationField(), resourceName);

        }

    }

    /**
     * 单个对象设置关联数据
     * <p>
     * 遍历 VO 类中所有需服务填充的 QueryMapping 字段，逐个调用服务获取关联数据。
     * </p>
     *
     * @param data 响应数据对象
     * @param clazz VO 类型 Class 对象
     */
    private void setSingleRelationData(Object data, Class<?> clazz) {

        // 资源名称供字段遍历循环内使用
        String resourceName = getResourceName();

        Field[] fields = ReflectUtils.getFields(clazz);
        for (Field field : fields) {

            QueryMapping annotation = getRelationAnnotation(field, resourceName);
            if (Objects.isNull(annotation)) {
                continue;
            }

            setSingleRelationField(data, field, resolveServiceBean(annotation, resourceName),
                annotation.functionName(), annotation.relationField());

        }

    }

    /**
     * 批量模式：设置单个字段的关联数据
     * <p>
     * 按字段类型分发：functionName 自定义方法、List 一对多、DropDownResult 下拉、
     * 其余一对一；批量收集 ID 统一调用服务后分发回各响应对象
     * （一对多以对象自身主键为关联值）。
     * </p>
     *
     * @param responses 响应数据列表
     * @param field 当前字段
     * @param service 服务 Bean
     * @param functionName 自定义方法名
     * @param relationFieldName 关联字段名
     * @param resourceName 资源名称
     */
    private void setBatchRelationField(List<?> responses, Field field, Object service,
                                       String functionName, String relationFieldName, String resourceName) {

        Class<?> type = field.getType();

        if (StringUtils.isNotEmpty(functionName)) {
            setBatchRelationFieldByFunction(responses, field, service, functionName, relationFieldName);
        } else if (List.class.equals(type)) {
            setBatchListRelationField(responses, field, service, relationFieldName, resourceName);
        } else if (DropDownResult.class.equals(type)) {
            setBatchDropDownRelationField(responses, field, service, relationFieldName, resourceName);
        } else {
            setBatchOneToOneRelationField(responses, field, type, service, relationFieldName, resourceName);
        }

    }

    /**
     * 批量模式-自定义方法：按关联字段收集去重参数统一调用，再按关联键值分发回填结果
     *
     * @param responses 响应数据列表
     * @param field 当前字段
     * @param service 服务 Bean
     * @param functionName 自定义方法名
     * @param relationFieldName 关联字段名
     */
    private void setBatchRelationFieldByFunction(List<?> responses, Field field, Object service,
                                                 String functionName, String relationFieldName) {

        int responseSize = responses.size();
        // 按响应顺序记录关联键值并过滤 null，供回填阶段使用
        Object[] relationKeys = new Object[responseSize];
        Set<Object> param = CollectionUtils.newHashSet(responseSize);
        int index = 0;
        for (Object response : responses) {
            Object key = ReflectUtils.invokeGet(response, relationFieldName);
            relationKeys[index++] = key;
            if (Objects.nonNull(key)) {
                param.add(key);
            }
        }

        if (CollectionUtils.isEmpty(param)) {
            return;
        }

        Map<Long, Object> result = ReflectUtils.invoke(service, functionName, param, relationFieldName);

        fillRelationFieldByKeys(responses, relationKeys, field.getName(), result);

    }

    /**
     * 批量模式-一对多：以对象自身主键 ID 作为关联值，按关联字段分组取回列表
     *
     * @param responses 响应数据列表
     * @param field 当前字段
     * @param service 服务 Bean
     * @param relationFieldName 关联字段名
     * @param resourceName 资源名称
     */
    private void setBatchListRelationField(List<?> responses, Field field, Object service,
                                           String relationFieldName, String resourceName) {

        int responseSize = responses.size();
        // 按响应顺序记录每条记录的 ID，供回填阶段直接复用
        Long[] responseIds = new Long[responseSize];
        Set<Long> relationIds = CollectionUtils.newHashSet(responseSize);
        int index = 0;
        for (Object response : responses) {
            Long id = ReflectUtils.invokeFunGetId(response);
            responseIds[index++] = id;
            if (Objects.nonNull(id)) {
                relationIds.add(id);
            }
        }

        if (CollectionUtils.isEmpty(relationIds)) {
            return;
        }

        // 目标字段类型为 List，此处不按接口 List.class 反射字段，直接传空列名数组查目标全部列
        AbstractBaseResult<Map<Long, List<?>>> rpcResult = ReflectUtils.invoke(
            service, ResultMethodConstants.LIST_BY_RELATION_IDS_RESULT, relationIds,
            relationFieldName, ALL_COLUMNS);
        Map<Long, List<?>> resultData = rpcResult.getResultNotNullDataThrowError(resourceName);

        // 目标字段名供回填循环内使用
        String fieldName = field.getName();
        index = 0;
        for (Object response : responses) {
            Long id = responseIds[index++];
            if (Objects.isNull(id)) {
                continue;
            }
            List<?> list = resultData.get(id);
            if (CollectionUtils.isNotEmpty(list)) {
                ReflectUtils.invokeSet(response, fieldName, list);
            }
        }

    }

    /**
     * 批量模式-下拉关联：按关联字段批量取回下拉选项，转 Map 后按 ID 分发
     *
     * @param responses 响应数据列表
     * @param field 当前字段
     * @param service 服务 Bean
     * @param relationFieldName 关联字段名
     * @param resourceName 资源名称
     */
    private void setBatchDropDownRelationField(List<?> responses, Field field, Object service,
                                               String relationFieldName, String resourceName) {

        Long[] relationKeys = new Long[responses.size()];
        Set<Long> relationIds = collectRelationIds(responses, relationFieldName, relationKeys);
        if (CollectionUtils.isEmpty(relationIds)) {
            return;
        }

        AbstractBaseResult<List<DropDownResult>> rpcResult = ReflectUtils.invoke(
            service, ResultMethodConstants.DROP_DOWN_LIST_RESULT, relationIds);
        List<DropDownResult> resultData = rpcResult.getResultNotNullDataThrowError(resourceName);

        Map<Long, DropDownResult> relationsMap = toMapByIds(resultData, DropDownResult::getId);

        fillRelationFieldByKeys(responses, relationKeys, field.getName(), relationsMap);

    }

    /**
     * 批量模式-一对一：按关联字段批量取回关联对象 Map 后按 ID 分发
     *
     * @param responses 响应数据列表
     * @param field 当前字段
     * @param fieldType 字段类型
     * @param service 服务 Bean
     * @param relationFieldName 关联字段名
     * @param resourceName 资源名称
     */
    private void setBatchOneToOneRelationField(List<?> responses, Field field, Class<?> fieldType, Object service,
                                               String relationFieldName, String resourceName) {

        Long[] relationKeys = new Long[responses.size()];
        Set<Long> relationIds = collectRelationIds(responses, relationFieldName, relationKeys);
        if (CollectionUtils.isEmpty(relationIds)) {
            return;
        }

        AbstractBaseResult<Map<Long, Object>> rpcResult = ReflectUtils.invoke(
            service, ResultMethodConstants.LIST_BY_IDS_RESULT, relationIds, getColumns(fieldType));
        Map<Long, Object> resultData = rpcResult.getResultNotNullDataThrowError(resourceName);

        fillRelationFieldByKeys(responses, relationKeys, field.getName(), resultData);

    }

    /**
     * 按关联字段批量收集非空关联 ID（去重），按序存入数组供回填阶段使用
     *
     * @param responses 响应数据列表
     * @param relationFieldName 关联字段名
     * @param relationKeys 输出数组，按响应顺序保存每条记录的关联 ID
     * @return 非空关联 ID 集合
     */
    private Set<Long> collectRelationIds(List<?> responses, String relationFieldName, Long[] relationKeys) {

        Set<Long> relationIds = CollectionUtils.newHashSet(responses.size());
        int index = 0;
        for (Object response : responses) {
            Long relationId = ReflectUtils.invokeGet(response, relationFieldName);
            relationKeys[index++] = relationId;
            if (Objects.nonNull(relationId)) {
                relationIds.add(relationId);
            }
        }
        return relationIds;

    }

    /**
     * 按关联键值数组从结果 Map 中取值并回填到目标字段
     *
     * @param responses 响应数据列表
     * @param relationKeys 与响应列表等长的关联键值数组
     * @param fieldName 回填目标字段名
     * @param resultData 以关联 ID 为键的结果 Map
     */
    private void fillRelationFieldByKeys(List<?> responses, Object[] relationKeys, String fieldName,
                                         Map<Long, ?> resultData) {

        int index = 0;
        for (Object response : responses) {
            Object key = relationKeys[index++];
            if (Objects.isNull(key)) {
                continue;
            }
            Object data = resultData.get(key);
            if (ObjectUtils.isNotNull(data)) {
                ReflectUtils.invokeSet(response, fieldName, data);
            }
        }

    }

    /**
     * 单对象模式：设置单个字段的关联数据
     * <p>
     * 按字段类型分发：functionName 自定义方法、List 一对多、DropDownResult 下拉、
     * 其余一对一。
     * </p>
     *
     * @param data 响应数据对象
     * @param field 当前字段
     * @param service 服务 Bean
     * @param functionName 自定义方法名
     * @param relationFieldName 关联字段名
     */
    private void setSingleRelationField(Object data, Field field, Object service,
                                        String functionName, String relationFieldName) {

        Class<?> type = field.getType();

        if (StringUtils.isNotEmpty(functionName)) {
            setSingleRelationFieldByFunction(data, field, service, functionName, relationFieldName);
        } else if (List.class.equals(type)) {
            setSingleListRelationField(data, field, service, relationFieldName);
        } else if (DropDownResult.class.equals(type)) {
            setSingleDropDownRelationField(data, field, service, relationFieldName);
        } else {
            setSingleOneToOneRelationField(data, field, type, service, relationFieldName);
        }

    }

    /**
     * 单对象模式-自定义方法：配置了关联字段则携带其值调用，否则无参调用
     *
     * @param data 响应数据对象
     * @param field 当前字段
     * @param service 服务 Bean
     * @param functionName 自定义方法名
     * @param relationFieldName 关联字段名
     */
    private void setSingleRelationFieldByFunction(Object data, Field field, Object service,
                                                  String functionName, String relationFieldName) {

        Object result;
        if (StringUtils.isNotEmpty(relationFieldName)) {
            // 先赋值给 Object 类型局部变量，避免泛型返回值直接传入可变参数时
            // 被编译器推断为 Object[] 并插入 checkcast，导致运行时 ClassCastException
            Object relationValue = ReflectUtils.invokeGet(data, relationFieldName);
            result = ReflectUtils.invoke(service, functionName, relationValue);
        } else {
            result = ReflectUtils.invoke(service, functionName);
        }

        if (ObjectUtils.isNotNull(result)) {
            ReflectUtils.invokeSet(data, field.getName(), result);
        }

    }

    /**
     * 单对象模式-一对多：以对象自身主键作为关联值查询关联列表
     *
     * @param data 响应数据对象
     * @param field 当前字段
     * @param service 服务 Bean
     * @param relationFieldName 关联字段名
     */
    private void setSingleListRelationField(Object data, Field field, Object service,
                                            String relationFieldName) {

        Long id = ReflectUtils.invokeFunGetId(data);

        // 目标字段类型为 List，此处不按接口 List.class 反射字段，直接传空列名数组查目标全部列
        AbstractBaseResult<List<?>> rpcResult = ReflectUtils.invoke(
            service, ResultMethodConstants.LIST_BY_RELATION_ID_RESULT, id, relationFieldName, ALL_COLUMNS);
        List<?> resultData = rpcResult.getResultDataThrowError();

        if (CollectionUtils.isNotEmpty(resultData)) {
            ReflectUtils.invokeSet(data, field.getName(), resultData);
        }

    }

    /**
     * 单对象模式-下拉关联：按关联字段值查询单个下拉选项
     *
     * @param data 响应数据对象
     * @param field 当前字段
     * @param service 服务 Bean
     * @param relationFieldName 关联字段名
     */
    private void setSingleDropDownRelationField(Object data, Field field, Object service,
                                                String relationFieldName) {

        Long relationId = ReflectUtils.invokeGet(data, relationFieldName);
        if (ObjectUtils.isNull(relationId)) {
            return;
        }

        AbstractBaseResult<DropDownResult> rpcResult = ReflectUtils.invoke(
            service, ResultMethodConstants.DROP_DOWN_RESULT, relationId);
        DropDownResult resultData = rpcResult.getResultDataThrowError();

        if (ObjectUtils.isNotNull(resultData)) {
            ReflectUtils.invokeSet(data, field.getName(), resultData);
        }

    }

    /**
     * 单对象模式-一对一：按关联字段值查询单个关联对象
     *
     * @param data 响应数据对象
     * @param field 当前字段
     * @param fieldType 字段类型
     * @param service 服务 Bean
     * @param relationFieldName 关联字段名
     */
    private void setSingleOneToOneRelationField(Object data, Field field, Class<?> fieldType, Object service,
                                                String relationFieldName) {

        Long relationId = ReflectUtils.invokeGet(data, relationFieldName);
        if (ObjectUtils.isNull(relationId)) {
            return;
        }

        AbstractBaseResult<Object> rpcResult = ReflectUtils.invoke(
            service, ResultMethodConstants.GET_BY_ID_RESULT, relationId, getColumns(fieldType));
        Object resultData = rpcResult.getResultDataThrowError();

        if (ObjectUtils.isNotNull(resultData)) {
            ReflectUtils.invokeSet(data, field.getName(), resultData);
        }

    }

    /**
     * 校验指定 ID 的记录存在（携带 ID 的更新场景前置校验）
     *
     * @param id 实体 ID
     * @param resourceName 资源名称，用于异常提示
     * @throws BusinessResultException 记录不存在时抛出异常
     */
    private void checkIdExists(Long id, String resourceName) {
        QueryWrapper<T> wrapper = Wrappers.query();
        wrapper.eq(getColumn(AbstractBaseDomain::getId), id);

        ErrorCode errorCode = SystemErrorCode.DATA_NOT_EXIST_ERROR;
        ObjectUtils.checkConditionThrowError(super.count(wrapper) > 0, errorCode,
            resourceName + errorCode.getMessage());
    }

    /**
     * 校验实体未被禁用
     *
     * @param domain 实体对象
     * @param resourceName 资源名称，用于异常提示
     * @throws BusinessResultException 实体状态为禁用时抛出异常
     */
    private void checkNotDisabled(T domain, String resourceName) {
        if (domain.getStatus() == StatusEnum.DISABLE) {
            throw new BusinessResultException(SystemErrorCode.FORBIDDEN_ERROR)
                .setResource(resourceName);
        }
    }
}
