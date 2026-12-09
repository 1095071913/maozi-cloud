package com.maozi;

import java.io.PrintStream;
import java.util.List;

/**
 * 启动 banner 过滤输出流
 * <p>
 * 由 {@link BaseApplication} 在启动最初阶段安装的全局唯一标准输出包装器：
 * 实时匹配各组件通过 {@link BaseApplication#addBannerFilter(String)} 注册的特征片段，命中则丢弃，其余透传。
 * 仅允许单层包装，多层嵌套会导致外层直接写字节流而绕过内层过滤。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public class BannerFilterPrintStream extends PrintStream {

    /** banner 过滤特征列表（来自 BaseApplication 的共享字段），过滤时实时读取，支持启动过程中动态注册 */
    private final List<String> bannerFilters;

    /**
     * 以原标准输出流为底层输出构造过滤器
     *
     * @param delegate 原标准输出流
     * @param bannerFilters banner 过滤特征列表
     */
    public BannerFilterPrintStream(PrintStream delegate, List<String> bannerFilters) {
        super(delegate, true);
        this.bannerFilters = bannerFilters;
    }

    /**
     * 输出字符串（不换行），命中 banner 特征时丢弃，其余透传
     *
     * @param x 待输出字符串
     */
    @Override
    public void print(String x) {
        if (isBanner(x)) {
            return;
        }
        super.print(x);
    }

    /**
     * 输出一行字符串（换行），命中 banner 特征时丢弃，其余透传
     *
     * @param x 待输出字符串
     */
    @Override
    public void println(String x) {
        if (isBanner(x)) {
            return;
        }
        super.println(x);
    }

    /**
     * 判断输出内容是否命中任一 banner 过滤特征
     *
     * @param x 待输出字符串
     * @return 命中返回 true；null 或空串不视为 banner
     */
    private boolean isBanner(String x) {
        if (x == null || x.isEmpty()) {
            return false;
        }
        for (String flag : bannerFilters) {
            if (x.contains(flag)) {
                return true;
            }
        }
        return false;
    }

}
