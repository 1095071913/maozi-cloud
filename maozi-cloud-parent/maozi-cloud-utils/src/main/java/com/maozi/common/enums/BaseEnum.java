package com.maozi.common.enums;

import com.baomidou.mybatisplus.annotation.IEnum;

/**
 * 基础枚举接口
 * <p>
 * 项目所有业务枚举的统一抽象，继承 MyBatis-Plus {@link IEnum}，
 * 实现类可与数据库整型字段自动相互转换，无需编写 TypeHandler。
 * </p>
 *
 * @author maozi
 * @date 2024/09/17
 * @see IEnum MyBatis-Plus 枚举接口
 */
public interface BaseEnum extends IEnum<Integer> {

    /**
     * 获取枚举描述（实现类应返回用于展示、序列化或配置匹配的描述文本）
     *
     * @return 枚举描述文本
     */
    String getDesc();

}
