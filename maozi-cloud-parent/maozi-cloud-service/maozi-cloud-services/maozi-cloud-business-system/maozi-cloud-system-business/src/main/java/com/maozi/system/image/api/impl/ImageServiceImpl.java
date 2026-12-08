package com.maozi.system.image.api.impl;

import com.maozi.common.CollectionUtil;
import com.maozi.common.ObjectUtil;
import com.maozi.common.result.error.exception.BusinessResultException;
import com.maozi.system.image.api.ImageService;
import com.maozi.system.image.enums.ImageStorageTypeEnum;
import com.maozi.system.image.handler.ImageStorageHandler;
import com.maozi.system.image.param.ImageUploadParam;
import com.maozi.system.image.properties.ImageStorageProperties;
import com.maozi.system.image.result.ImageUploadResult;
import jakarta.annotation.PostConstruct;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 图片服务实现类
 * <p>
 * 实现图片上传的业务逻辑，初始化时收集容器内全部 {@link ImageStorageHandler} 实现并按存储类型索引，
 * 上传时根据配置项 oss.store-type 匹配存储类型并路由到对应的处理器，
 * 逐个文件调用处理器完成上传。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Service
public class ImageServiceImpl implements ImageService {

    /** 存储类型未配置时默认使用的存储类型编码 */
    private static final String DEFAULT_IMAGE_STORAGE_TYPE_CODE = ImageStorageTypeEnum.ALIYUN_OSS.getCode();

    /** 未知存储类型异常提示语前缀 */
    private static final String UNKNOWN_STORAGE_TYPE_MESSAGE_PREFIX = "未知的图片存储类型：";

    /** 上传参数为空异常提示语 */
    private static final String UPLOAD_PARAM_NULL_MESSAGE = "上传参数不能为空";

    /** 上传文件列表为空异常提示语 */
    private static final String UPLOAD_FILES_EMPTY_MESSAGE = "上传文件不能为空";

    /** 图片存储配置属性 */
    private final ImageStorageProperties imageStorageProperties;

    /** 存储处理器索引，键为存储类型，值为对应处理器 */
    private final Map<ImageStorageTypeEnum, ImageStorageHandler> handlerMap = new EnumMap<>(ImageStorageTypeEnum.class);

    /** 容器内的存储处理器列表，由构造器注入，初始化时建立索引后不再使用 */
    private final List<ImageStorageHandler> handlers;

    /**
     * 构造方法
     * <p>
     * 仅注入配置属性与容器内的存储处理器列表，不在构造方法内执行业务逻辑。
     * </p>
     *
     * @param imageStorageProperties 图片存储配置属性
     * @param handlers 容器内的存储处理器列表
     */
    public ImageServiceImpl(ImageStorageProperties imageStorageProperties, List<ImageStorageHandler> handlers) {
        this.imageStorageProperties = imageStorageProperties;
        this.handlers = handlers;
    }

    /**
     * 初始化存储处理器索引
     * <p>
     * 收集容器内全部存储处理器实现，按其支持的存储类型建立索引，
     * 供上传时按配置路由。
     * </p>
     */
    @PostConstruct
    private void initHandlerMap() {
        handlers.forEach(handler -> handlerMap.put(handler.getType(), handler));
    }

    /**
     * 上传图片
     * <p>
     * 根据配置的存储类型路由到对应的存储处理器处理，
     * 逐个文件调用处理器完成上传，保存路径作为目录前缀传递给处理器；
     * 存储类型未配置时默认使用阿里云 OSS，无对应处理器时抛出业务异常。
     * </p>
     *
     * @param param 图片上传参数，包含上传的图片文件列表与保存路径
     * @return 上传结果列表，每张图片对应一项，
     * 包含文件原始名称、对象存储路径、访问地址与文件大小
     * @throws BusinessResultException 上传参数或文件列表为空、存储类型未知时抛出
     */
    @Override
    public List<ImageUploadResult> upload(ImageUploadParam param) {

        // 公共方法无法约束调用方传参，先对参数与文件列表判空防御
        if (ObjectUtil.isNull(param)) {
            throw new BusinessResultException(UPLOAD_PARAM_NULL_MESSAGE);
        }
        List<MultipartFile> files = param.getFiles();
        if (CollectionUtil.isEmpty(files)) {
            throw new BusinessResultException(UPLOAD_FILES_EMPTY_MESSAGE);
        }

        // 存储类型未配置时默认使用阿里云 OSS
        String storeTypeCode = StringUtils.defaultIfEmpty(imageStorageProperties.getStoreType(),
                DEFAULT_IMAGE_STORAGE_TYPE_CODE);

        ImageStorageTypeEnum storeType = ImageStorageTypeEnum.get(storeTypeCode);

        ImageStorageHandler handler = handlerMap.get(storeType);
        if (Objects.isNull(handler)) {
            throw new BusinessResultException(UNKNOWN_STORAGE_TYPE_MESSAGE_PREFIX + storeTypeCode);
        }

        List<ImageUploadResult> results = CollectionUtil.newArrayList(files.size());

        // 保存路径为所有文件共用的目录前缀，循环外获取一次即可
        String path = param.getPath();

        files.forEach(file -> results.add(handler.upload(file, path)));

        return results;

    }

}
