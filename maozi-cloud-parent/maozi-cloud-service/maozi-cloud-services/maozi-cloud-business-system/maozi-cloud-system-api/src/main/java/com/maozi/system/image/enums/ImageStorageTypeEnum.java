package com.maozi.system.image.enums;

import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.enums.BaseEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;

/**
 * 图片存储类型枚举
 * <p>
 * 标识图片上传采用的存储渠道，配置项 {@code oss.store-type} 通过 {@link #getCode()} 匹配对应存储处理器。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Schema(description = "图片存储类型", type = "integer")
public enum ImageStorageTypeEnum implements BaseEnum {

    /** 阿里云对象存储 */
    ALIYUN_OSS(0, "aliyun", "阿里云OSS"),

    ;

    /** 存储类型的数值编码 */
    @Getter
    private final Integer value;

    /** 存储类型的字符串编码，与配置文件中的 store-type 值对应 */
    @Getter
    private final String code;

    /** 存储类型的中文描述 */
    @Getter
    private final String desc;

    /**
     * 以数值编码、字符串编码与中文描述构造存储类型枚举
     *
     * @param value 存储类型的数值编码
     * @param code  存储类型的字符串编码，与配置文件中的 store-type 值对应
     * @param desc  存储类型的中文描述
     */
    ImageStorageTypeEnum(Integer value, String code, String desc) {

        this.value = value;

        this.code = code;

        this.desc = desc;

    }

    /**
     * 根据字符串编码获取存储类型枚举
     *
     * @param code 存储类型的字符串编码（如 aliyun），忽略大小写
     * @return 对应的存储类型枚举，未匹配时返回 null
     */
    public static ImageStorageTypeEnum get(String code) {

        for (ImageStorageTypeEnum type : values()) {
            if (type.code.equalsIgnoreCase(code)) {
                return type;
            }
        }

        return null;

    }

    /**
     * 输出枚举的字符串表示
     *
     * @return 格式为 "数值编码.描述" 的字符串，例如 "0.阿里云OSS"
     */
    @Override
    public String toString() {
        return value + SymbolConstants.DOT + desc;
    }

}
