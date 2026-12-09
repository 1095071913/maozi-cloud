package com.maozi.service.api.rpc;

import com.maozi.base.enums.StatusEnum;
import com.maozi.base.param.RequestParam;
import com.maozi.base.param.SaveUpdateBatch;
import com.maozi.base.result.DropDownResult;
import com.maozi.common.result.AbstractBaseResult;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 基础数据库服务结果接口
 * <p>
 * 定义通用 CRUD、状态更新、可用性校验及下拉列表等标准服务签名，由 {@code BaseDbDtoServiceResultImpl} 统一实现。
 * </p>
 *
 * @param <D> 数据传输对象类型
 * @author maozi
 * @date 2026/11/08
 */
public interface BaseDbServiceResult<D> {

    /**
     * 根据 ID 查询单条记录
     *
     * @param id 主键 ID
     * @param columns 查询字段列表
     * @return 查询结果；记录不存在时数据为 null
     */
    AbstractBaseResult<D> getByIdResult(Long id, String... columns);

    /**
     * 根据 ID 集合批量查询记录
     *
     * @param ids 主键 ID 集合
     * @param columns 查询字段列表
     * @return 以 ID 为键、数据为值的映射
     */
    AbstractBaseResult<Map<Long, D>> listByIdsResult(Collection<Long> ids, String... columns);

    /**
     * 根据关联 ID 查询关联记录列表
     *
     * @param id 关联 ID
     * @param relationField 关联字段的 Java 属性名（查询时转为下划线列名）
     * @param columns 查询字段列表
     * @return 关联记录列表
     */
    AbstractBaseResult<List<D>> listByRelationIdResult(Long id, String relationField, String... columns);

    /**
     * 根据关联 ID 集合批量查询关联记录
     *
     * @param ids 关联 ID 集合
     * @param relationField 关联字段的 Java 属性名（查询时转为下划线列名）
     * @param columns 查询字段列表
     * @return 以关联 ID 为键、记录列表为值的映射
     */
    AbstractBaseResult<Map<Long, List<D>>> listByRelationIdsResult(Collection<Long> ids,
            String relationField, String... columns);

    /**
     * 根据条件统计记录数
     *
     * @param dto 查询条件
     * @return 记录总数
     */
    AbstractBaseResult<Long> countByParamResult(D dto);

    /**
     * 新增或更新记录
     *
     * @param id 主键 ID（新增时为 null）
     * @param param 请求参数
     * @param <P> 参数类型
     * @return 操作后的记录 ID
     */
    <P> AbstractBaseResult<Long> saveUpdateResult(Long id, P param);

    /**
     * 批量新增或更新记录
     *
     * @param params 批量操作参数列表
     * @return 操作结果
     */
    AbstractBaseResult<Void> saveUpdateBatchResult(List<SaveUpdateBatch> params);

    /**
     * 更新记录状态
     * <p>
     * 目标状态为禁用（DISABLE）时会先校验记录的绑定关系，随后仅更新状态字段。
     * </p>
     *
     * @param id 主键 ID
     * @param param 携带目标状态的请求参数
     * @return 操作结果
     * @throws com.maozi.common.result.error.exception.BusinessResultException
     *         参数、ID 或目标状态为空，或禁用时存在绑定关系时抛出
     */
    AbstractBaseResult<Void> updateStatusResult(Long id, RequestParam<StatusEnum> param);

    /**
     * 根据 ID 删除记录
     *
     * @param id 主键 ID
     * @return 操作结果
     */
    AbstractBaseResult<Void> removeByIdResult(Long id);

    /**
     * 根据 ID 集合批量删除记录
     *
     * @param ids 主键 ID 集合
     * @return 操作结果
     */
    AbstractBaseResult<Void> removeByIdBatchResult(List<Long> ids);

    /**
     * 校验单条记录是否可用
     *
     * @param id 主键 ID
     * @return 校验通过的空结果
     * @throws com.maozi.common.result.error.exception.BusinessResultException 记录不存在或已禁用时抛出
     */
    AbstractBaseResult<Void> checkAvailableResult(Long id);

    /**
     * 校验多条记录是否可用
     *
     * @param ids 主键 ID 集合
     * @return 校验通过的空结果
     * @throws com.maozi.common.result.error.exception.BusinessResultException
     *         集合为空或任一已存在记录已禁用时抛出
     */
    AbstractBaseResult<Void> checkAvailableResult(List<Long> ids);

    /**
     * 根据 ID 查询可用的单条记录
     *
     * @param id 主键 ID
     * @param columns 查询字段列表
     * @return 查询结果
     * @throws com.maozi.common.result.error.exception.BusinessResultException 记录不存在或已禁用时抛出
     */
    AbstractBaseResult<D> getAvailableByIdResult(Long id, String... columns);

    /**
     * 根据 ID 获取下拉选择项
     *
     * @param id 主键 ID
     * @return 下拉选择结果
     */
    AbstractBaseResult<DropDownResult> dropDownResult(Long id);

    /**
     * 根据 ID 集合批量获取下拉选择项
     *
     * @param ids 主键 ID 集合，为空时返回空列表
     * @return 下拉选择列表
     */
    AbstractBaseResult<List<DropDownResult>> dropDownListResult(Collection<Long> ids);

    /**
     * 获取全部启用状态记录的下拉选择项
     *
     * @return 下拉选择列表
     */
    AbstractBaseResult<List<DropDownResult>> dropDownListResult();

}
