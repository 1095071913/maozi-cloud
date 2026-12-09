package com.maozi.system.image.param;

import com.maozi.base.validator.image.ImageFile;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 图片上传参数
 * <p>
 * 接收 multipart/form-data 表单提交的图片文件列表与对象存储目录前缀；仅用于 HTTP 表单绑定，不实现 {@link java.io.Serializable}。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ImageUploadParam {

    /** 上传的图片文件列表（必填，每项通过 {@link ImageFile} 校验为图片格式） */
    @Schema(description = "上传的图片文件列表")
    @NotEmpty(message = "上传文件不能为空")
    private List<@ImageFile MultipartFile> files;

    /** 保存路径（必填，对象存储目录前缀，如 avatar、product/banner） */
    @Schema(description = "保存路径（对象存储目录前缀）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "保存路径不能为空")
    private String path;

}
