package com.maozi.system.image.handler.impl;

import com.aliyun.sdk.service.oss2.OSSClient;
import com.aliyun.sdk.service.oss2.OSSClientBuilder;
import com.aliyun.sdk.service.oss2.credentials.StaticCredentialsProvider;
import com.aliyun.sdk.service.oss2.models.PutObjectRequest;
import com.aliyun.sdk.service.oss2.transport.BinaryData;
import com.maozi.common.ObjectUtil;
import com.maozi.common.constant.SymbolConstant;
import com.maozi.common.result.error.code.ErrorCode;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import com.maozi.system.image.enums.ImageStorageTypeEnum;
import com.maozi.system.image.handler.ImageStorageHandler;
import com.maozi.system.image.properties.ImageStorageProperties;
import com.maozi.system.image.result.ImageUploadResult;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.UUID;

/**
 * 阿里云 OSS 图片存储处理器
 * <p>
 * 基于 OSS Java SDK V2 实现图片的简单上传（PutObject），
 * 客户端在应用启动时根据配置初始化，应用关闭时释放资源。
 * 上传的对象路径格式为 目录前缀/日期目录/UUID.扩展名
 * （目录前缀取上传参数的保存路径，为空时默认 image），
 * 避免同名覆盖与顺序前缀。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
@Component
public class AliyunOssImageStorageHandler implements ImageStorageHandler {

    /** 图片存储配置属性 */
    @Resource
    private ImageStorageProperties imageStorageProperties;

    /** OSS 同步客户端，应用启动时初始化 */
    private OSSClient ossClient;

    /** 目录前缀为空时的默认目录 */
    private static final String DEFAULT_DIRECTORY = "image";

    /** 对象路径中的日期目录格式（预编译复用，避免每次调用重新解析 pattern） */
    private static final DateTimeFormatter DATE_PATH_FORMATTER = DateTimeFormatter.ofPattern("yyyy/MM/dd");

    /** 默认公网访问协议前缀 */
    private static final String HTTPS_SCHEME_PREFIX = "https://";

    /** 协议分隔符 */
    private static final String PROTOCOL_SEPARATOR = "://";

    /** 公网访问域名中的地域前缀（如 bucket.oss-cn-hangzhou.aliyuncs.com） */
    private static final String OSS_REGION_PREFIX = ".oss-";

    /** 阿里云公网访问域名后缀 */
    private static final String ALIYUN_PUBLIC_DOMAIN_SUFFIX = "aliyuncs.com";

    /** 初始化失败提示语：阿里云连接配置缺失 */
    private static final String CONFIG_MISSING_MESSAGE = "图片存储配置 oss.aliyun 未配置，无法初始化阿里云 OSS 客户端";

    /** 上传校验失败提示语：上传文件为空 */
    private static final String UPLOAD_FILE_EMPTY_MESSAGE = "上传文件不能为空";

    /** 上传失败提示语 */
    private static final String UPLOAD_FAILED_MESSAGE = "文件上传失败";

    /** 保存路径校验失败提示语 */
    private static final String INVALID_PATH_MESSAGE = "保存路径不能包含路径穿越符（..）或反斜杠";

    /** 上级目录路径穿越符 */
    private static final String PARENT_DIRECTORY_SEGMENT = "..";

    /**
     * 初始化 OSS 客户端
     * <p>
     * 根据配置的地域、访问域名与访问凭证创建客户端，
     * 访问域名未配置时由 SDK 根据地域自动解析。
     * </p>
     */
    @PostConstruct
    public void init() {

        ImageStorageProperties.Aliyun aliyun = imageStorageProperties.getAliyun();

        // 阿里云连接配置缺失时快速失败，给出明确的配置提示
        if (aliyun == null) {
            throw new IllegalStateException(CONFIG_MISSING_MESSAGE);
        }

        OSSClientBuilder builder = OSSClient.newBuilder()
                .region(aliyun.getRegion());

        String endpoint = aliyun.getEndpoint();

        if (StringUtils.isNotEmpty(endpoint)) {
            builder.endpoint(endpoint);
        }

        StaticCredentialsProvider credentialsProvider =
                new StaticCredentialsProvider(aliyun.getAccessKeyId(), aliyun.getAccessKeySecret());
        ossClient = builder
                .credentialsProvider(credentialsProvider)
                .build();

    }

    /**
     * 释放 OSS 客户端资源
     */
    @PreDestroy
    public void destroy() {
        if (ossClient != null) {
            try {
                ossClient.close();
            } catch (Exception e) {
                // 应用关闭阶段，客户端资源释放失败时忽略
                log.warn("close oss client failed on shutdown", e);
            }
        }
    }

    /**
     * 获取处理器支持的存储类型
     *
     * @return 阿里云 OSS 存储类型
     */
    @Override
    public ImageStorageTypeEnum getType() {
        return ImageStorageTypeEnum.ALIYUN_OSS;
    }

    /**
     * 上传图片到阿里云 OSS
     * <p>
     * 校验文件非空后，按生成的对象路径将文件流写入配置的 Bucket，
     * 上传成功后返回文件原始名称、对象存储路径、访问地址与文件大小。
     * </p>
     *
     * @param file 上传的图片文件
     * @param path 保存路径（目录前缀）
     * @return 上传结果，包含文件原始名称、对象存储路径、访问地址与文件大小
     * @throws BusinessResultException 上传文件为空或上传过程发生异常时抛出
     */
    @Override
    public ImageUploadResult upload(MultipartFile file, String path) {

        // 上传文件为空时抛出业务异常
        if (Objects.isNull(file) || file.isEmpty()) {
            throw new BusinessResultException(new ErrorCode(UPLOAD_FILE_EMPTY_MESSAGE));
        }

        String originalFilename = file.getOriginalFilename();

        long fileSize = file.getSize();

        try {

            ImageStorageProperties.Aliyun aliyun = imageStorageProperties.getAliyun();

            String fileKey = buildObjectKey(path, originalFilename);

            // 文件输入流用完即关，避免请求构建或上传异常时流资源泄漏
            try (InputStream inputStream = file.getInputStream()) {

                PutObjectRequest request = PutObjectRequest.newBuilder()
                        .bucket(aliyun.getBucket())
                        .key(fileKey)
                        .contentType(file.getContentType())
                        .body(BinaryData.fromStream(inputStream, fileSize))
                        .build();

                ossClient.putObject(request);

            }

            // 对象存储路径统一补上前导斜杠后返回
            return new ImageUploadResult(originalFilename,
                    SymbolConstant.SLASH + fileKey, buildAccessUrl(fileKey), fileSize);

        } catch (Exception e) {
            // 上传过程中的任意异常统一转换为业务异常抛出，并保留原始异常堆栈便于排查
            log.error("Upload file to oss failed, file: {}", originalFilename, e);
            throw new BusinessResultException(
                    new ErrorCode(SystemErrorCode.SYSTEM_ERROR_DEFAULT_CODE, UPLOAD_FAILED_MESSAGE), e);
        }

    }

    /**
     * 构建对象存储路径
     * <p>
     * 格式为 目录前缀/yyyy/MM/dd/UUID.扩展名，
     * 目录前缀取入参传递的保存路径（接口层已校验非空，首尾斜杠会被清除，
     * 清除后为空时默认 image），
     * 使用随机 UUID 避免同名文件覆盖（UUID 中的连字符会被去除），
     * 扩展名统一转为小写（文件无扩展名时省略），日期目录便于按时间归类管理。
     * </p>
     *
     * @param path 保存路径（目录前缀），不能包含路径穿越符（..）与反斜杠
     * @param originalFilename 文件原始名称
     * @return 对象存储路径（Object Key）
     * @throws BusinessResultException 保存路径包含路径穿越符或反斜杠时抛出
     */
    private String buildObjectKey(String path, String originalFilename) {

        String directory = StringUtils.defaultIfEmpty(StringUtils.strip(path, SymbolConstant.SLASH), DEFAULT_DIRECTORY);

        // 保存路径来自请求参数：禁止路径穿越符与反斜杠，防止对象键越出预期目录
        ObjectUtil.checkConditionThrowError(
                !directory.contains(PARENT_DIRECTORY_SEGMENT) && !directory.contains(SymbolConstant.BACKSLASH),
                SystemErrorCode.PARAM_ERROR, INVALID_PATH_MESSAGE);

        String extension = StringUtils.substringAfterLast(originalFilename, SymbolConstant.DOT);

        String datePath = LocalDate.now().format(DATE_PATH_FORMATTER);

        String fileName = UUID.randomUUID().toString().replace(SymbolConstant.HYPHEN, SymbolConstant.EMPTY);

        return directory + SymbolConstant.SLASH + datePath + SymbolConstant.SLASH + fileName
                + (StringUtils.isNotEmpty(extension)
                        ? SymbolConstant.DOT + extension.toLowerCase()
                        : SymbolConstant.EMPTY);

    }

    /**
     * 构建文件访问地址
     * <p>
     * 配置了自定义访问域名时基于该域名生成；
     * 否则基于访问域名（Endpoint）拼接 Bucket 子域名生成；
     * 两者均未配置时按地域默认公网域名生成。
     * </p>
     *
     * @param fileKey 对象存储路径（Object Key）
     * @return 文件访问地址
     */
    private String buildAccessUrl(String fileKey) {

        ImageStorageProperties.Aliyun aliyun = imageStorageProperties.getAliyun();

        String bucket = aliyun.getBucket();

        String domain = aliyun.getDomain();

        if (StringUtils.isNotEmpty(domain)) {
            return StringUtils.removeEnd(domain, SymbolConstant.SLASH) + SymbolConstant.SLASH + fileKey;
        }

        String endpoint = aliyun.getEndpoint();
        if (StringUtils.isNotEmpty(endpoint)) {
            // 配置的访问域名可能未带协议头，统一补齐 https 后再解析，否则解析出的协议与主机均为 null
            boolean hasProtocol = endpoint.contains(PROTOCOL_SEPARATOR);
            String normalizedEndpoint = hasProtocol ? endpoint : HTTPS_SCHEME_PREFIX + endpoint;
            URI endpointUri = URI.create(normalizedEndpoint);
            String endpointHost = endpointUri.getHost();

            // 域名格式非法解析不出主机时，回退为按地域生成的默认公网域名
            if (StringUtils.isNotEmpty(endpointHost)) {
                return endpointUri.getScheme() + PROTOCOL_SEPARATOR + bucket
                        + SymbolConstant.DOT + endpointHost + SymbolConstant.SLASH + fileKey;
            }
        }

        return HTTPS_SCHEME_PREFIX + bucket + OSS_REGION_PREFIX + aliyun.getRegion()
                + SymbolConstant.DOT + ALIYUN_PUBLIC_DOMAIN_SUFFIX + SymbolConstant.SLASH + fileKey;

    }

}
