package com.maozi.db.config;

import com.maozi.base.enums.DeletedEnum;
import com.maozi.base.enums.StatusEnum;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * MyBatis-Plus 字段自动填充处理器
 * <p>
 * 在执行插入操作时自动填充状态（默认启用）、逻辑删除（默认未删除）
 * 和创建时间字段。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
public class MetaObjectHandler implements com.baomidou.mybatisplus.core.handlers.MetaObjectHandler {

    /** 状态字段名 */
    private static final String STATUS = "status";

    /** 逻辑删除字段名 */
    private static final String DELETED = "deleted";

    /** 创建时间字段名 */
    private static final String CREATE_TIME = "createTime";

    /**
     * 插入时自动填充字段
     *
     * @param metaObject 元对象
     */
    @Override
    public void insertFill(MetaObject metaObject) {
        // 自动填充状态字段，默认值为启用（ENABLE）
        this.strictInsertFill(metaObject, STATUS, StatusEnum.class, StatusEnum.ENABLE);
        // 自动填充逻辑删除字段，默认值为未删除（NONE）
        this.strictInsertFill(metaObject, DELETED, DeletedEnum.class, DeletedEnum.NONE);
        // 自动填充创建时间字段，默认值为当前时间
        this.strictInsertFill(metaObject, CREATE_TIME, LocalDateTime.class, LocalDateTime.now());
    }

    /**
     * 更新时自动填充字段（暂无实现）
     *
     * @param metaObject 元对象
     */
    @Override
    public void updateFill(MetaObject metaObject) {
        // 当前公共实体不含更新自动填充字段，暂不处理
    }
}
