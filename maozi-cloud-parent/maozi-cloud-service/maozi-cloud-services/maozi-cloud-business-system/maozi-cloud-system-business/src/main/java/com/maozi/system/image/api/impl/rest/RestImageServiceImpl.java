package com.maozi.system.image.api.impl.rest;

import com.maozi.common.ResultUtils;
import com.maozi.common.result.AbstractBaseResult;
import com.maozi.service.api.annotation.RestService;
import com.maozi.service.api.impl.rest.BaseServiceResultImpl;
import com.maozi.system.image.api.impl.ImageServiceImpl;
import com.maozi.system.image.api.rest.RestImageService;
import com.maozi.system.image.param.ImageUploadParam;
import com.maozi.system.image.result.ImageUploadResult;

import java.util.List;

/**
 * 图片模块 REST 服务实现类
 * <p>
 * 委托注入的 {@link ImageServiceImpl} 提供图片上传的 RESTful 接口。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@RestService
public class RestImageServiceImpl extends BaseServiceResultImpl<ImageServiceImpl> implements RestImageService {

    /**
     * 上传图片
     *
     * @param param 图片上传参数，包含图片文件列表与保存路径
     * @return 上传结果列表，每张图片对应一项
     */
    @Override
    public AbstractBaseResult<List<ImageUploadResult>> uploadResult(ImageUploadParam param) {
        return ResultUtils.success(service.upload(param));
    }

}
