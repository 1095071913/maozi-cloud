package com.maozi.ai.ai.api.rest;

import com.maozi.ai.ai.param.ChatConversationListParam;
import com.maozi.ai.ai.result.ChatConversationListResult;
import com.maozi.base.param.PageParam;
import com.maozi.base.param.RequestParam;
import com.maozi.base.result.PageResult;
import com.maozi.common.result.AbstractBaseResult;
import com.maozi.service.annotation.http.Delete;
import com.maozi.service.annotation.http.Patch;
import com.maozi.service.annotation.http.Post;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * AI会话管理服务 REST 接口
 *
 * @author maozi
 * @date 2026/11/14
 */
@Tag(name = "AI会话模块")
public interface RestChatConversationService {

    /** 接口基础路径 */
    String PATH = "/chat/conversation";

    /**
     * 查询当前用户的会话分页列表
     *
     * @param pageParam 分页查询参数
     * @return 当前用户的会话分页列表，条目包含会话 ID 与标题
     */
    @Post(value = PATH + "/list", description = "列表")
    AbstractBaseResult<PageResult<ChatConversationListResult>> listResult(
            @RequestBody PageParam<ChatConversationListParam> pageParam);

    /**
     * 创建会话
     *
     * @param param 携带首条消息内容的请求参数，该消息内容作为会话标题
     * @return 返回新建会话的 ID
     */
    @Post(value = PATH + "/create", description = "保存")
    AbstractBaseResult<Long> createResult(@RequestBody RequestParam<String> param);

    /** 当前会话基础路径，携带会话 ID 路径变量 */
    String CURRENT_PATH = PATH + "/{conversationId}";

    /**
     * 更新会话标题
     *
     * @param conversationId 会话 ID
     * @param param 携带新标题的请求参数
     * @return 空结果
     */
    @Patch(value = CURRENT_PATH + "/updateTitle", description = "更新标题")
    AbstractBaseResult<Void> updateTitleResult(@PathVariable Long conversationId,
            @RequestBody RequestParam<String> param);

    /**
     * 删除会话
     *
     * @param conversationId 会话 ID
     * @return 空结果
     */
    @Delete(value = CURRENT_PATH + "/remove", description = "删除")
    AbstractBaseResult<Void> removeResult(@PathVariable Long conversationId);

}
