package com.maozi.common;

/**
 * 序列化工具常量类
 * <p>
 * 定义 JDK 序列化内置成员的名称常量（serialVersionUID 字段、writeReplace 方法），
 * 用于反射操作时识别并排除序列化内置成员。
 * </p>
 *
 * @author pengjinlong
 * @date 2026/4/29
 */
public final class SerializeUtils {

    /** 序列化版本号字段名 */
    public static final String SERIAL_VERSION_UID_FIELD_NAME = "serialVersionUID";

    /** writeReplace 方法名 */
    public static final String WRITE_REPLACE_FIELD_NAME = "writeReplace";

    /** 私有构造器，防止工具类被实例化 */
    private SerializeUtils() {}

}
