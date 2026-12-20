package com.maozi.ai.chat.api.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.github.yulichang.wrapper.MPJLambdaWrapper;
import com.maozi.ai.chat.api.ChatConversationService;
import com.maozi.ai.chat.domain.ChatConversationDO;
import com.maozi.ai.chat.mapper.ChatConversationMapper;
import com.maozi.ai.chat.param.ChatConversationListParam;
import com.maozi.ai.chat.result.ChatConversationListResult;
import com.maozi.base.param.PageParam;
import com.maozi.base.param.BaseParam;
import com.maozi.base.result.PageResult;
import com.maozi.common.ObjectUtils;
import com.maozi.common.context.CurrentUserInfoContext;
import com.maozi.common.dto.CurrentUserInfoDTO;
import com.maozi.common.result.error.code.ErrorCode;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import com.maozi.service.api.impl.BaseServiceImpl;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * AI交互会话服务实现类
 *
 * @author maozi
 * @date 2026/11/08
 */
@Service
@RequiredArgsConstructor
public class ChatConversationServiceImpl
        extends BaseServiceImpl<ChatConversationMapper, ChatConversationDO>
        implements ChatConversationService {

    /** 资源名称，用于异常提示信息 */
    public static final String RESOURCE_NAME = "AI聊天会话记录";

    /** 会话标题最大长度 */
    private static final int TITLE_MAX_LENGTH = 20;

    /** 标题超长截断后的省略号后缀 */
    private static final String TITLE_ELLIPSIS = "...";

    /** 对话记忆，用于删除会话时清空该会话的对话记忆 */
    private final ChatMemory chatMemory;

    /**
     * 获取资源名称
     *
     * @return 资源名称
     */
    @Override
    public String getResourceName() {
        return RESOURCE_NAME;
    }

    /**
     * 校验会话是否存在且归属于当前登录用户
     * <p>
     * 会话属于用户个人数据，按会话 ID 与归属用户双重限定校验，
     * 防止越权访问他人会话。
     * </p>
     *
     * @param conversationId 会话 ID
     * @throws BusinessResultException 会话不存在或不属于当前登录用户时抛出
     */
    @Override
    public void checkExist(Long conversationId) {
        LambdaQueryWrapper<ChatConversationDO> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(ChatConversationDO::getId, conversationId);
        wrapper.eq(ChatConversationDO::getUserId, CurrentUserInfoContext.CONTEXT.get(CurrentUserInfoDTO::getUserId));
        super.checkHas(wrapper);
    }

    /**
     * 查询当前用户的会话分页列表
     *
     * @param pageParam 分页查询参数
     * @return 会话分页列表
     */
    public PageResult<ChatConversationListResult> adminList(
            PageParam<ChatConversationListParam> pageParam) {

        Long userId = CurrentUserInfoContext.CONTEXT.get(CurrentUserInfoDTO::getUserId);

        MPJLambdaWrapper<ChatConversationDO> wrapper =
                super.buildQueryWrapper(pageParam, ChatConversationListResult.class);
        wrapper.eq(ChatConversationDO::getUserId, userId);

        Page<ChatConversationListResult> page = super.selectJoinListPage(
                super.convertPage(pageParam),
                ChatConversationListResult.class,
                wrapper
        );

        // 转换分页结果并填充关联数据
        PageResult<ChatConversationListResult> pageResult = super.convertPageResult(page);
        super.setRelationData(pageResult, ChatConversationListResult.class);

        return pageResult;
    }

    /**
     * 创建会话
     * <p>
     * 以首条消息作为会话标题，超过 20 字时截断前 20 字并追加省略号；
     * 会话归属当前登录用户。
     * </p>
     *
     * @param param 携带首条消息内容的请求参数
     * @return 新建会话 ID
     * @throws BusinessResultException 消息内容为空时抛出
     */
    public Long adminSave(BaseParam<String> param) {

        String title = param.getData();
        if (StringUtils.isBlank(title)) {
            throw new BusinessResultException("消息不能为空");
        }

        ChatConversationDO domain = new ChatConversationDO();
        domain.setTitle(title.length() > TITLE_MAX_LENGTH
                ? StrUtil.subPre(title, TITLE_MAX_LENGTH) + TITLE_ELLIPSIS : title);
        domain.setUserId(CurrentUserInfoContext.CONTEXT.get(CurrentUserInfoDTO::getUserId));

        super.save(domain);

        return domain.getId();

    }

    /**
     * 更新会话标题
     * <p>
     * 按会话 ID 与归属用户双重限定更新，仅能修改当前登录用户名下的会话标题。
     * </p>
     *
     * @param conversationId 会话 ID
     * @param param 携带新标题的请求参数
     * @throws BusinessResultException 标题为空、长度超过 20 字符，
     * 或会话不存在/不属于当前登录用户时抛出
     */
    public void adminUpdateTitle(Long conversationId, BaseParam<String> param) {

        String title = param.getData();
        if (StringUtils.isBlank(title)) {
            throw new BusinessResultException("标题不能为空");
        }

        if (title.length() > TITLE_MAX_LENGTH) {
            throw new BusinessResultException("标题不能大于" + TITLE_MAX_LENGTH + "字符");
        }

        // 按会话 ID 与归属用户双重限定，仅更新标题
        LambdaUpdateWrapper<ChatConversationDO> wrapper = Wrappers.lambdaUpdate();
        wrapper.eq(ChatConversationDO::getId, conversationId);
        wrapper.eq(ChatConversationDO::getUserId, CurrentUserInfoContext.CONTEXT.get(CurrentUserInfoDTO::getUserId));

        ChatConversationDO domain = new ChatConversationDO();
        domain.setTitle(title);

        // 会话不存在或不属于当前登录用户时更新行数为 0
        ErrorCode errorCode = SystemErrorCode.DATA_NOT_EXIST_ERROR;
        ObjectUtils.checkConditionThrowError(super.update(domain, wrapper), errorCode,
                getResourceName() + errorCode.getMessage());

    }

    /**
     * 删除会话，同时清空该会话的对话记忆
     *
     * @param conversationId 会话 ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void adminRemove(Long conversationId) {

        LambdaQueryWrapper<ChatConversationDO> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(ChatConversationDO::getId, conversationId);
        wrapper.eq(ChatConversationDO::getUserId, CurrentUserInfoContext.CONTEXT.get(CurrentUserInfoDTO::getUserId));
        if (super.remove(wrapper)) {
            chatMemory.clear(conversationId.toString());
        }
    }

}
