package com.maozi.system.image.api.impl.rest;

import com.maozi.common.ResultUtil;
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
 * 组合委托注入的 {@link ImageServiceImpl} 完成图片上传业务处理
 * （组合优于继承，避免继承具体实现类造成的重复 Bean 注册与重复初始化）。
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
        return ResultUtil.success(service.upload(param));
    }

}
