package com.maozi.system.image.api.rest;

import com.maozi.common.result.AbstractBaseResult;
import com.maozi.service.annotation.http.Post;
import com.maozi.system.image.param.ImageUploadParam;
import com.maozi.system.image.result.ImageUploadResult;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;

import java.util.List;

/**
 * 图片模块 REST 接口
 * <p>
 * 上传的图片根据 oss.store-type 配置路由到对应的存储处理器（当前支持阿里云 OSS）。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Tag(name = "文件存储模块")
public interface RestImageService {

    /** 图片模块请求路径前缀 */
    String PATH = "/image";

    /**
     * 上传图片
     * <p>
     * 以 multipart/form-data 形式上传一个或多个图片文件（表单字段 files），
     * 保存路径（表单字段 path，必填）作为对象存储的目录前缀。
     * </p>
     *
     * @param param 图片上传参数（含文件列表与保存路径）
     * @return 上传结果列表（每张图片对应一项）
     */
    @Post(value = PATH + "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, description = "图片上传")
    AbstractBaseResult<List<ImageUploadResult>> uploadResult(@Valid ImageUploadParam param);

}
