package com.maozi.oauth.client.api.impl.rest;

import com.maozi.base.param.PageParam;
import com.maozi.base.result.PageResult;
import com.maozi.common.ResultUtils;
import com.maozi.common.result.AbstractBaseResult;
import com.maozi.oauth.client.api.impl.ClientServiceImpl;
import com.maozi.oauth.client.api.rest.RestClientService;
import com.maozi.oauth.client.dto.ClientDTO;
import com.maozi.oauth.client.param.ClientListParam;
import com.maozi.oauth.client.param.ClientSaveUpdateParam;
import com.maozi.oauth.client.result.ClientInfoResult;
import com.maozi.oauth.client.result.ClientListResult;
import com.maozi.service.api.annotation.RestService;
import com.maozi.service.api.impl.result.BaseDbDtoServiceResultImpl;

/**
 * OAuth2客户端REST接口实现类
 * <p>
 * 委托注入的 ClientServiceImpl 完成业务处理，
 * 未覆写的方法沿用 BaseDbDtoServiceResultImpl 的通用实现。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@RestService
public class RestClientServiceImpl extends BaseDbDtoServiceResultImpl<ClientServiceImpl, ClientDTO>
        implements RestClientService {

    /**
     * 分页查询客户端列表
     *
     * @param pageParam 分页查询参数
     * @return 客户端分页列表的统一响应结果
     */
    @Override
    public AbstractBaseResult<PageResult<ClientListResult>> listResult(PageParam<ClientListParam> pageParam) {
        return ResultUtils.success(service.adminList(pageParam));
    }

    /**
     * 新增客户端
     *
     * @param param 客户端保存参数
     * @return 新增客户端主键ID的统一响应结果
     */
    @Override
    public AbstractBaseResult<Long> saveResult(ClientSaveUpdateParam param) {
        return ResultUtils.success(service.adminSaveUpdate(null, param));
    }

    /**
     * 根据主键ID获取客户端详细信息
     *
     * @param id 客户端主键ID
     * @return 客户端详细信息的统一响应结果
     */
    @Override
    public AbstractBaseResult<ClientInfoResult> getResult(Long id) {
        return ResultUtils.success(service.adminGet(id));
    }

    /**
     * 更新客户端信息
     *
     * @param id 客户端主键ID
     * @param param 客户端更新参数
     * @return 无数据的统一响应结果
     */
    @Override
    public AbstractBaseResult<Void> updateResult(Long id, ClientSaveUpdateParam param) {
        service.adminSaveUpdate(id, param);
        return ResultUtils.success();
    }

}
