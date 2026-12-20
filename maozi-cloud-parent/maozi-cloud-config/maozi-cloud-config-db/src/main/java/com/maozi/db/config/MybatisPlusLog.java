package com.maozi.db.config;

import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.context.SqlLogContext;
import com.maozi.common.context.SqlTemplateContext;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.ibatis.logging.Log;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * MyBatis-Plus 自定义日志实现
 * <p>
 * 拦截 MyBatis-Plus 的 SQL 日志输出，将 SQL 语句和参数收集到线程变量中，
 * 用于在请求结束时统一记录完整的 SQL 日志。仅当日志内容包含 SQL 准备语句
 * （==&gt;  Preparing:）或参数信息（==&gt; Parameters:）时才进行收集。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
public class MybatisPlusLog implements Log {

    /** MyBatis SQL 准备语句日志前缀 */
    private static final String PREPARING_PREFIX = "==>  Preparing: ";

    /** MyBatis SQL 参数日志前缀 */
    private static final String PARAMETERS_PREFIX = "==> Parameters: ";

    /** SQL 参数拆分正则（右括号 + 逗号 + 空格，连同 MyBatis 参数分隔符 ", " 的空格一并消费，避免参数值携带前导空格），预编译避免重复编译开销 */
    private static final Pattern PARAM_SPLIT_PATTERN = Pattern.compile("\\),\\s");

    /**
     * 空实现构造方法，仅为满足 MyBatis 反射实例化日志类所需的单 String 参数构造契约
     *
     * @param clazz 类名（MyBatis 内部传入，当前实现不使用）
     */
    public MybatisPlusLog(String clazz) {
        // MyBatis 按反射契约要求提供单 String 参数构造方法，当前实现无需记录日志器类名
    }

    /**
     * 是否启用 debug 级别
     * <p>
     * 返回 true 使 MyBatis 将 SQL 日志交给 {@link #debug(String)} 收集
     * </p>
     *
     * @return 始终返回 true
     */
    @Override
    public boolean isDebugEnabled() {
        return true;
    }

    /**
     * 是否启用 trace 级别
     *
     * @return 始终返回 true
     */
    @Override
    public boolean isTraceEnabled() {
        return true;
    }

    /**
     * 记录 error 日志（含异常堆栈）
     *
     * @param s 日志内容
     * @param e 异常对象
     */
    @Override
    public void error(String s, Throwable e) {
        log.error(s, e);
    }

    /**
     * 记录 error 日志
     *
     * @param s 日志内容
     */
    @Override
    public void error(String s) {
        log.error(s);
    }

    /**
     * 收集 SQL 日志
     * <p>
     * 提取 Preparing 与 Parameters 日志并替换占位符，拼装完整 SQL 写入线程变量；
     * 仅匹配 SQL 日志时才延迟初始化线程变量，避免非 SQL 输出残留空构建器。
     * </p>
     *
     * @param s SQL 日志内容
     */
    @Override
    public void debug(String s) {

        // 入参为 null 时直接返回，避免调用 contains 抛 NPE
        if (Objects.isNull(s)) {
            return;
        }

        // 复用判断结果，非 SQL 准备语句或参数行直接忽略
        boolean preparing = s.contains(PREPARING_PREFIX);
        boolean parameters = !preparing && s.contains(PARAMETERS_PREFIX);
        if (!preparing && !parameters) {
            return;
        }

        // 确认是 SQL 日志后再延迟初始化线程变量构建器
        StringBuilder sqlLog = SqlLogContext.CONTEXT.get();
        if (Objects.isNull(sqlLog)) {
            sqlLog = new StringBuilder();
            SqlLogContext.CONTEXT.set(sqlLog);
        }

        // 准备语句：提取含 ? 占位符的 SQL 模板并暂存，供批处理重复参数行重建完整 SQL
        if (preparing) {
            String preparingSql = s.replace(PREPARING_PREFIX, SymbolConstants.EMPTY);
            SqlTemplateContext.CONTEXT.set(preparingSql);
            sqlLog.append(preparingSql);

        // 参数行：按序将参数值替换至 SQL 模板的 ? 占位符（与准备语句互斥）
        } else {

            // 批处理复用语句：BATCH/REUSE 执行器复用同一 Statement 时，首行之后仅输出
            // 参数行不再输出准备语句，此时占位符已全部替换完毕；重新追加暂存模板以重建
            // 本行完整 SQL，保证批量执行的每一行都被记录（无模板可复用时跳过，
            // 避免追加仅含分隔符的空语句）
            if (sqlLog.indexOf(SymbolConstants.QUESTION_MARK) == -1) {

                String template = SqlTemplateContext.CONTEXT.get();
                if (StringUtils.isEmpty(template)) {
                    return;
                }
                sqlLog.append(template);

            }

            String parameterLine = s.replace(PARAMETERS_PREFIX, SymbolConstants.EMPTY);

            if (StringUtils.isNotEmpty(parameterLine)) {

                // 参数格式为 "value(Type),value(Type),..."，按 ")," 拆分
                String[] params = PARAM_SPLIT_PATTERN.split(parameterLine);

                for (String param : params) {

                    // 提取 "(" 前的参数值并加单引号；不含 "(类型)" 后缀（如 MyBatis 输出的 null）时保留原值
                    int typeIndex = param.indexOf(SymbolConstants.LEFT_PARENTHESIS);
                    String formattedParam = typeIndex != -1
                            ? SymbolConstants.SINGLE_QUOTE + param.substring(0, typeIndex)
                                    + SymbolConstants.SINGLE_QUOTE
                            : param;

                    // 替换 SQL 模板中首个 "?" 占位符
                    int index = sqlLog.indexOf(SymbolConstants.QUESTION_MARK);
                    if (index != -1) {
                        sqlLog.replace(index, index + 1, formattedParam);
                    }

                }

            }

            // 单条 SQL 拼接完成后追加分号分隔
            sqlLog.append(SymbolConstants.SEMICOLON);

        }

    }

    /**
     * trace 日志（空实现）
     *
     * @param s 日志内容
     */
    @Override
    public void trace(String s) {
        // 仅收集 debug 级别的 SQL 日志，trace 级别不处理
    }

    /**
     * warn 日志（空实现）
     *
     * @param s 日志内容
     */
    @Override
    public void warn(String s) {
        // 仅收集 debug 级别的 SQL 日志，warn 级别不处理
    }

}
