package com.maozi.db.constant;

/**
 * 数据库表字段名常量
 * <p>
 * 集中维护跨模块复用的数据库列名，避免 SQL / MyBatis-Plus 查询中硬编码字符串。
 * </p>
 *
 * @author pengjinlong
 * @date 2026/6/16
 */
public final class TableColumnNameConstants {

    /** 租户标识列名，用作 MyBatis-Plus 多租户隔离字段及 OAuth2 客户端关联字段 */
    public static final String CLIENT_ID = "client_id";

    /** 私有构造器，防止常量类被实例化 */
    private TableColumnNameConstants() {}

}
