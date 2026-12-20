package com.maozi.system.config.api.impl;

import cn.hutool.extra.cglib.CglibUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.maozi.base.enums.StatusEnum;
import com.maozi.common.ObjectUtils;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.service.api.impl.BaseServiceImpl;
import com.maozi.system.config.api.ConfigService;
import com.maozi.system.config.domain.ConfigDO;
import com.maozi.system.config.mapper.ConfigMapper;
import com.maozi.system.config.param.ConfigSaveUpdateParam;
import com.maozi.system.config.result.ConfigDropDownResult;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * 全局配置服务实现类
 * <p>
 * 继承 BaseServiceImpl，提供全局配置的基础业务操作实现。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Service
public class ConfigServiceImpl extends BaseServiceImpl<ConfigMapper, ConfigDO> implements ConfigService {

    /** 资源名称，用于日志和异常信息中标识当前操作的资源类型 */
    private static final String RESOURCE_NAME = "配置";

    /** 资源名称后缀：类型，用于异常提示信息 */
    private static final String RESOURCE_SUFFIX_TYPE = "类型";

    /** 参数校验提示语后缀：名称不能为空 */
    private static final String NAME_NOT_EMPTY_SUFFIX = "名称不能为空";

    /** 参数校验提示语后缀：名称不能为空白 */
    private static final String NAME_NOT_BLANK_SUFFIX = "名称不能为空白";

    /** 参数校验提示语后缀：不能为空 */
    private static final String NOT_EMPTY_SUFFIX = "不能为空";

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
     * 根据配置名称获取配置信息
     *
     * @param name 配置名称
     * @return 配置信息，包含配置 ID、名称、别名与配置值；配置不存在时返回 null
     * @throws com.maozi.common.result.error.exception.BusinessResultException 配置名称为空或空白串时抛出
     */
    @Override
    public ConfigDropDownResult commonGetConfigByName(String name) {

        // 配置名称为 null 或空白串时均视为参数非法（空白串会发起无效数据库查询）
        ObjectUtils.checkConditionThrowError(StringUtils.isNotBlank(name),
                SystemErrorCode.PARAM_ERROR, getResourceName() + NAME_NOT_EMPTY_SUFFIX);

        LambdaQueryWrapper<ConfigDO> wrapper = Wrappers.lambdaQuery();

        wrapper.select(ConfigDO::getId, ConfigDO::getName, ConfigDO::getAlias, ConfigDO::getValue);
        wrapper.eq(ConfigDO::getName, name);

        // 名称无唯一约束兜底：并发下出现重名时取第一条而非抛出异常
        ConfigDO domain = super.getOne(wrapper, false);
        if (Objects.isNull(domain)) {
            return null;
        }

        return CglibUtil.copy(domain, ConfigDropDownResult.class);

    }

    /**
     * 根据配置类型获取启用状态的下拉列表数据
     * <p>
     * 按排序序号升序、创建时间升序排列。
     * </p>
     *
     * @param type 配置类型
     * @return 下拉列表数据，每项包含配置 ID、名称、别名、配置值与排序
     * @throws com.maozi.common.result.error.exception.BusinessResultException 配置类型为空或空白串时抛出
     */
    public List<ConfigDropDownResult> commonDropDownList(String type) {

        // 配置类型为 null 或空白串时均视为参数非法（空白串会发起无效数据库查询）
        ObjectUtils.checkConditionThrowError(StringUtils.isNotBlank(type),
                SystemErrorCode.PARAM_ERROR, getResourceName() + RESOURCE_SUFFIX_TYPE + NOT_EMPTY_SUFFIX);

        LambdaQueryWrapper<ConfigDO> wrapper = Wrappers.lambdaQuery();

        wrapper.select(ConfigDO::getId, ConfigDO::getName, ConfigDO::getAlias, ConfigDO::getValue, ConfigDO::getSort);
        wrapper.eq(ConfigDO::getType, type);

        wrapper.eq(ConfigDO::getStatus, StatusEnum.ENABLE);

        wrapper.orderByAsc(ConfigDO::getSort, ConfigDO::getCreateTime);

        return super.list(wrapper, ConfigDropDownResult::new);

    }

    /**
     * 保存/更新配置
     * <p>
     * 传入配置名称时校验其唯一性，更新时排除自身记录；
     * 其余新增或更新校验由基类 {@code saveUpdate} 完成。
     * </p>
     *
     * @param id    配置 ID，为空时执行新增
     * @param param 配置保存/更新参数
     * @return 新增或更新后的配置 ID
     * @throws com.maozi.common.result.error.exception.BusinessResultException 参数为空、配置名称为空白串、名称重复或更新记录不存在时抛出
     */
    @Transactional(rollbackFor = Exception.class)
    public Long commonSaveUpdate(Long id, ConfigSaveUpdateParam param) {

        // 公共方法无法约束调用方传参，先判空防御（基类 saveUpdate 的判空晚于本方法对参数的读取）
        ObjectUtils.isNullThrowError(param, getResourceName());

        // 名称传入为非空的空白串时拦截：否则会绕过唯一性校验并将非法名称写入数据库
        String name = param.getName();
        ObjectUtils.checkConditionThrowError(ObjectUtils.isNull(name) || StringUtils.isNotBlank(name),
                SystemErrorCode.PARAM_ERROR, getResourceName() + NAME_NOT_BLANK_SUFFIX);

        // 传入配置名称时校验唯一性，更新时排除自身记录
        if (StringUtils.isNotBlank(name)) {

            LambdaQueryWrapper<ConfigDO> wrapper = Wrappers.lambdaQuery();
            wrapper.eq(ConfigDO::getName, name);

            if (ObjectUtils.isNotNull(id)) {
                wrapper.ne(ConfigDO::getId, id);
            }

            super.checkNotHas(wrapper);

        }

        return super.saveUpdate(id, param);

    }

}
