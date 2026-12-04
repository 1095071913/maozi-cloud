package com.maozi.db.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 在基础字段之上扩展 name 字段的实体抽象父类
 * <p>
 * 适用于角色、权限、分类、配置项等需要名称属性的业务实体。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder(toBuilder = true)
@EqualsAndHashCode(callSuper = true)
@JsonIgnoreProperties(ignoreUnknown = true)
public abstract class AbstractBaseNameDomain extends AbstractBaseDomain {

    /** 序列化标识 */
    @Serial
    private static final long serialVersionUID = 1L;

    /** 名称（如角色名称、权限名称、分类名称） */
    private String name;

}
