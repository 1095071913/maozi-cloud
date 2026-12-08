package com.maozi.ai.ai.api.impl;

import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import com.alibaba.cloud.ai.dashscope.chat.MessageFormat;
import com.alibaba.cloud.ai.dashscope.common.DashScopeApiConstants;
import com.maozi.ai.ai.api.ChatConversationService;
import com.maozi.ai.ai.api.ChatService;
import com.maozi.ai.ai.config.ChatMemoryRepository;
import com.maozi.ai.ai.constant.ChatMessageConstant;
import com.maozi.ai.ai.enums.ChatMessageTypeEnum;
import com.maozi.ai.ai.enums.ChatTypeEnum;
import com.maozi.ai.ai.param.ChatGenerateImageParam;
import com.maozi.ai.ai.param.ChatParam;
import com.maozi.ai.ai.result.ChatGenerateImageResult;
import com.maozi.ai.ai.result.ChatItemResult;
import com.maozi.ai.ai.result.ChatListResult;
import com.maozi.ai.ai.result.ChatResult;
import com.maozi.common.CollectionUtil;
import com.maozi.common.ObjectUtil;
import com.maozi.common.ResultUtil;
import com.maozi.common.constant.SymbolConstant;
import com.maozi.common.result.AbstractBaseResult;
import com.maozi.common.result.error.code.ErrorCode;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import com.maozi.redis.utils.RedisUtil;
import com.maozi.service.api.annotation.RemoteResource;
import com.maozi.system.config.api.rpc.RpcConfigService;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.content.Media;
import org.springframework.ai.image.Image;
import org.springframework.ai.image.ImageGeneration;
import org.springframework.ai.image.ImageModel;
import org.springframework.ai.image.ImageOptions;
import org.springframework.ai.image.ImageOptionsBuilder;
import org.springframework.ai.image.ImagePrompt;
import org.springframework.ai.image.ImageResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.stereotype.Service;
import org.springframework.util.MimeType;
import org.springframework.util.MimeTypeUtils;
import reactor.core.publisher.Flux;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * AI对话服务基础实现
 * <p>
 * 提供流式对话、文生图与消息查询等基础能力，供 REST 层实现类持有并委托调用。
 * </p>
 *
 * @author maozi
 * @date 2026/11/14
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatServiceImpl implements ChatService {

    /** 文生图默认生成图片数量，同时也是单次生成数量的下限 */
    private static final int DEFAULT_IMAGE_COUNT = 1;

    /**
     * 文生图单次生成图片数量上限
     * （阿里云百炼文生图单次最多生成 4 张，更换供应商时按其上限调整）
     */
    private static final int MAX_IMAGE_COUNT = 4;

    /** 新建助手消息元数据的初始容量（预留 ID 与写入时间等键） */
    private static final int ASSISTANT_METADATA_INITIAL_CAPACITY = 4;

    /** 入参校验失败提示语：生成数量非法 */
    private static final String IMAGE_COUNT_INVALID_MESSAGE =
            "生成数量必须在 " + DEFAULT_IMAGE_COUNT + " 到 " + MAX_IMAGE_COUNT + " 之间";

    /** 入参校验失败提示语：图片高度非法 */
    private static final String IMAGE_HEIGHT_INVALID_MESSAGE = "图片高度必须大于 0";

    /** 入参校验失败提示语：图片宽度非法 */
    private static final String IMAGE_WIDTH_INVALID_MESSAGE = "图片宽度必须大于 0";

    /** 图片模型未返回任何生成结果时的异常提示语 */
    private static final String IMAGE_GENERATE_FAILED_MESSAGE = "图片生成失败";

    /** 文生图默认图片尺寸（宽与高相同） */
    private static final int DEFAULT_IMAGE_SIZE = 1024;

    /** 视觉模型（图生文）对话温度参数 */
    private static final double VISION_MODEL_TEMPERATURE = 0.7D;

    /** 对话进行中标记的过期时间（秒），防止异常导致标记残留 */
    private static final long CHAT_STOP_KEY_EXPIRE_SECONDS = 60L;

    /** 对话进行中标记 key 前缀：key 存在表示该会话正在对话，删除即停止对话 */
    private static final String AI_CHAT_STOP_KEY = RedisUtil.REDIS_KEY_PREFIX + "chat:status:";

    /** 文生图进行中标记 key 前缀：key 被删除表示文生图请求已被停止 */
    private static final String AI_CHAT_GENERATE_IMAGE_STOP_KEY = RedisUtil.REDIS_KEY_PREFIX
            + "chat:generate:image:status:";

    /** 文生图完成后的默认回复文案，会写入会话记忆并返回给用户 */
    private static final String IMAGE_GENERATE_FINISH_MESSAGE = "图片生成完成 ...";

    /** 支持的图片后缀与 MIME 类型映射 */
    private static final Map<String, MimeType> IMAGE_MIME_TYPE_MAP = Map.of(
            ".png", MimeTypeUtils.IMAGE_PNG,
            ".jpg", MimeTypeUtils.IMAGE_JPEG,
            ".jpeg", MimeTypeUtils.IMAGE_JPEG,
            ".gif", MimeTypeUtils.IMAGE_GIF
    );

    /** 图片模型，用于文生图 */
    @Resource
    private ImageModel imageModel;

    /** 对话记忆，用于保存和读取会话上下文 */
    @Resource
    private ChatMemory chatMemory;

    /** 对话客户端，用于与 AI 模型交互 */
    @Resource
    private ChatClient chatClient;

    /** 系统配置 RPC 服务，用于获取提示词配置 */
    @RemoteResource
    private RpcConfigService rpcConfigService;

    /** 对话记忆存储，直接操作底层会话消息数据 */
    @Resource
    private ChatMemoryRepository chatMemoryRepository;

    /** 会话记录服务，用于校验会话是否存在 */
    @Resource(name = "chatConversationServiceImpl")
    private ChatConversationService chatConversationService;

    /** 图生文（视觉理解）模型名称 */
    @Value("${spring.ai.dashscope.chat.options.text_image_model:}")
    private String imageModelName;

    /**
     * AI流式对话
     * <p>
     * 支持携带 png/jpg/jpeg/gif 图片进行多模态对话（有图片时切换为图生文模型），
     * 可按配置 key 从系统配置服务获取提示词作为系统消息；
     * 通过 Redis 标记支持中途停止对话，客户端断开时已生成的部分回复仍写入会话记忆。
     * </p>
     *
     * @param conversationId 会话 ID
     * @param param 对话参数（会话 ID、消息内容、图片列表、提示词配置 key）
     * @return AI 回复的分片流（SSE），最后追加一条对话完成（FINISH）消息
     * @throws BusinessResultException 会话不存在、图片类型不受支持或提示词配置获取失败时抛出
     */
    public Flux<AbstractBaseResult<ChatResult>> chatResult(Long conversationId, ChatParam param) {

        // 校验会话是否存在且归属于当前登录用户
        chatConversationService.checkExist(conversationId);

        UserMessage userMessage = buildUserMessage(param);

        ChatClient.ChatClientRequestSpec chatClientRequest =
                buildChatClientRequest(userMessage, CollectionUtil.isNotEmpty(param.getImages()), param);

        String chatStopLockKey = AI_CHAT_STOP_KEY + conversationId;
        StringRedisTemplate redisClient = RedisUtil.getRedisClient();
        ValueOperations<String, String> stringValueOperations = redisClient.opsForValue();

        // 累积 AI 已输出的内容，用于客户端断开时保存部分回复；
        // 流数据回调与取消订阅回调可能运行在不同线程，使用线程安全的 StringBuffer
        StringBuffer aiChatOutputMessage = new StringBuffer();
        final String conversationIdFinal = conversationId.toString();
        return chatClientRequest

                // 携带会话 ID 参数，供对话记忆 Advisor 定位当前会话并读写上下文消息
                .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, conversationIdFinal))

                .stream()
                .chatResponse()

                // 请求前处理：写入对话进行中标记
                // （60 秒过期兜底，防止异常导致标记残留）
                .doFirst(() -> stringValueOperations.setIfAbsent(
                        chatStopLockKey, Boolean.TRUE.toString(), CHAT_STOP_KEY_EXPIRE_SECONDS, TimeUnit.SECONDS))

                // 异常时处理：清除对话进行中标记
                .doOnError(throwable -> redisClient.delete(chatStopLockKey))

                // 请求正常结束后处理：清除对话进行中标记
                .doOnComplete(() -> redisClient.delete(chatStopLockKey))

                // 对话进行中标记被删除（调用 stop 停止对话）时结束对话流通道
                .takeWhile(chatResponse -> Boolean.TRUE.equals(redisClient.hasKey(chatStopLockKey)))

                // 客户端取消订阅（断开连接）后执行：
                // 将已生成的部分回复写入会话记忆，并清除对话进行中标记
                .doOnCancel(() -> {
                    chatMemory.add(conversationIdFinal, new AssistantMessage(aiChatOutputMessage.toString()));
                    redisClient.delete(chatStopLockKey);
                })

                // 每次获取到流数据后的处理：累积回复内容并向下发送分片
                .map(chatResponse -> {

                    Generation result = chatResponse.getResult();
                    AssistantMessage output = ObjectUtil.isNull(result) ? null : result.getOutput();

                    // 模型仅返回工具调用等场景下文本为 null，按空串处理，
                    // 避免把字面量 "null" 写入回复
                    String outputText = ObjectUtil.isNull(output) ? null : output.getText();
                    String aiChat = StringUtils.isEmpty(outputText) ? SymbolConstant.EMPTY : outputText;

                    aiChatOutputMessage.append(aiChat);

                    return (AbstractBaseResult<ChatResult>) ResultUtil.success(
                            new ChatResult(ChatTypeEnum.OUTPUT, aiChat));

                })

                // 追加完成消息，告知前端对话流已结束，可关闭连接
                .concatWith(Flux.just(ResultUtil.success(ChatResult.builder().type(ChatTypeEnum.FINISH).build())));

    }

    /**
     * 构建用户消息
     * <p>
     * 携带图片时构建多模态消息，根据图片后缀解析对应的 MIME 类型
     * </p>
     *
     * @param param 对话参数
     * @return 用户消息
     * @throws BusinessResultException 图片类型不受支持或图片地址非法时抛出
     */
    private UserMessage buildUserMessage(ChatParam param) {
        UserMessage.Builder userMessageBuilder = UserMessage.builder().text(param.getMessage());

        // 携带图片时构建多模态消息
        List<String> images = param.getImages();
        if (CollectionUtil.isNotEmpty(images)) {
            List<Media> medias = CollectionUtil.newArrayList(images.size());
            // 缓存图片后缀与 MIME 类型映射条目，避免遍历图片列表时重复调用 entrySet()
            Set<Map.Entry<String, MimeType>> imageMimeTypeEntries = IMAGE_MIME_TYPE_MAP.entrySet();
            for (String image : images) {
                // 根据图片后缀解析对应的 MIME 类型
                MimeType mimeType = imageMimeTypeEntries.stream()
                        .filter(entry -> image.endsWith(entry.getKey()))
                        .map(Map.Entry::getValue)
                        .findFirst()
                        .orElseThrow(() -> new BusinessResultException("不支持该图片类型"));
                medias.add(new Media(mimeType, parseImageUri(image)));
            }
            userMessageBuilder.media(medias);
        }

        return userMessageBuilder.build();
    }

    /**
     * 解析图片 URI，地址格式非法时转换为业务异常抛出
     *
     * @param imageUrl 图片地址字符串
     * @return 解析后的 URI 对象
     * @throws BusinessResultException 图片地址格式非法时抛出
     */
    private static URI parseImageUri(String imageUrl) {
        try {
            return new URI(imageUrl);
        } catch (URISyntaxException e) {
            throw new BusinessResultException(new ErrorCode("图片地址非法"), e);
        }
    }

    /**
     * 构建对话客户端请求
     * <p>
     * 有图片时切换为图生文（视觉理解）模型并启用多模态与高分辨率图片处理；
     * 配置了提示词 key 时，从系统配置服务获取提示词内容作为系统消息
     * </p>
     *
     * @param userMessage 用户消息
     * @param hasImage 是否携带图片
     * @param param 对话参数
     * @return 对话客户端请求
     */
    private ChatClient.ChatClientRequestSpec buildChatClientRequest(UserMessage userMessage,
            boolean hasImage, ChatParam param) {
        ChatClient.ChatClientRequestSpec chatClientRequest;
        if (hasImage) {

            userMessage.getMetadata().put(DashScopeApiConstants.MESSAGE_FORMAT, MessageFormat.IMAGE);

            // 有图片时使用图生文（视觉理解）模型，启用多模态与高分辨率图片处理
            Prompt chatPrompt = new Prompt(userMessage,
                    DashScopeChatOptions.builder()
                            .withModel(imageModelName)
                            .withMultiModel(true)
                            .withVlHighResolutionImages(true)
                            .withTemperature(VISION_MODEL_TEMPERATURE)
                            .build());

            chatClientRequest = chatClient.prompt(chatPrompt);

        } else {
            // 纯文本对话使用默认模型
            chatClientRequest = chatClient.prompt(new Prompt(userMessage));
        }

        // 配置了提示词 key 时，从系统配置服务获取提示词内容作为系统消息
        String promptConfig = param.getPromptConfig();
        if (StringUtils.isNotBlank(promptConfig)) {
            AbstractBaseResult<String> configResult = rpcConfigService.getResult(promptConfig);
            if (ObjectUtil.isNull(configResult)) {
                throw new BusinessResultException(SystemErrorCode.SERVICE_RPC_ERROR);
            }
            String promptContent = configResult.getResultDataThrowError();
            if (StringUtils.isNotBlank(promptContent)) {
                chatClientRequest.system(promptContent);
            }
        }

        return chatClientRequest;
    }

    /**
     * 将会话记忆中的消息对象转换为前端展示的消息结果列表
     * <p>
     * 从消息元数据中取出消息 ID 与创建时间，
     * 并收集用户消息与 AI 消息携带的媒体（图片）地址。
     * </p>
     *
     * @param messages 会话记忆中的消息列表
     * @return 前端展示的消息结果列表
     */
    protected List<ChatItemResult> convertMessageList(List<Message> messages) {

        // 缓存系统默认时区，避免遍历消息列表转换时间戳时重复获取
        ZoneId systemZoneId = ZoneId.systemDefault();

        return messages.stream()
                .map(message -> {

                    Map<String, Object> metadata = message.getMetadata();

                    // 元数据缺失 ID/写入时间的消息视为脏数据（历史/外部写入），
                    // 跳过避免级联调用 NPE
                    Object idValue = metadata.get(ChatMessageConstant.ID);
                    Object createTimeValue = metadata.get(ChatMessageConstant.CREATE_TIME);
                    if (idValue == null || createTimeValue == null) {
                        return null;
                    }

                    String id = idValue.toString();
                    LocalDateTime createTime = Instant.ofEpochMilli(Long.parseLong(createTimeValue.toString()))
                            .atZone(systemZoneId)
                            .toLocalDateTime();

                    List<String> images = CollectionUtil.newArrayList();
                    if (message instanceof UserMessage userMessage) {
                        appendMediaUrls(userMessage.getMedia(), images);
                    }

                    if (message instanceof AssistantMessage assistantMessage) {
                        appendMediaUrls(assistantMessage.getMedia(), images);
                    }

                    ChatMessageTypeEnum chatMessageType = message.getMessageType() == MessageType.ASSISTANT
                            ? ChatMessageTypeEnum.AI : ChatMessageTypeEnum.USER;
                    return new ChatItemResult(id, chatMessageType, message.getText(), images, createTime);

                })

                // 过滤脏数据映射出的 null 元素，返回标准 ArrayList 兼容 RPC 序列化
                .filter(Objects::nonNull)

                .collect(Collectors.toList());

    }

    /**
     * 提取媒体列表中的有效数据地址并追加至图片列表（跳过数据为空的项）
     *
     * @param mediaList 媒体列表
     * @param images 目标图片地址列表
     */
    private static void appendMediaUrls(List<Media> mediaList, List<String> images) {
        if (CollectionUtil.isEmpty(mediaList)) {
            return;
        }
        for (Media media : mediaList) {
            Object mediaData = media.getData();
            if (Objects.nonNull(mediaData)) {
                images.add(mediaData.toString());
            }
        }
    }

    /**
     * AI文生图
     * <p>
     * 写入对话与文生图进行中标记后执行生成，生成期间标记被删除则丢弃结果；
     * 用户输入与生成结果均写入会话记忆，结束后清除标记。
     * </p>
     *
     * @param param 文生图参数（继承对话参数，另有生成数量与宽高）
     * @return 提示消息与生成图片的地址列表（被停止时提示消息为 null、图片列表为空）
     * @throws BusinessResultException 会话不存在或不属于当前登录用户、
     * 生成数量或图片尺寸非法、模型未返回生成结果时抛出
     */
    public ChatGenerateImageResult adminGenerateImage(ChatGenerateImageParam param) {

        // 校验会话是否存在且归属于当前登录用户
        Long conversationIdParam = param.getConversationId();
        chatConversationService.checkExist(conversationIdParam);

        // 生成数量：未传时取默认值
        Integer countParam = param.getCount();
        int count = ObjectUtil.isNotNull(countParam) ? countParam : DEFAULT_IMAGE_COUNT;

        // 生成数量与图片尺寸来自请求参数，不可信任，先做有效性校验
        Integer height = param.getHeight();
        Integer width = param.getWidth();
        validateGenerateImageParam(count, height, width);

        StringRedisTemplate redisClient = RedisUtil.getRedisClient();
        ValueOperations<String, String> stringValueOperations = redisClient.opsForValue();

        String conversationId = conversationIdParam.toString();

        String chatStopLockKey = AI_CHAT_STOP_KEY + conversationId;
        String chatGenerateImageStopLockKey = AI_CHAT_GENERATE_IMAGE_STOP_KEY + conversationId;

        // 缓存标记值，避免同一方法内重复调用；
        // 过期时间按生成数量放大，防止异常导致标记残留
        String stopFlag = Boolean.TRUE.toString();
        stringValueOperations.setIfAbsent(chatStopLockKey, stopFlag,
                CHAT_STOP_KEY_EXPIRE_SECONDS * count, TimeUnit.SECONDS);
        stringValueOperations.setIfAbsent(chatGenerateImageStopLockKey, stopFlag,
                CHAT_STOP_KEY_EXPIRE_SECONDS * count, TimeUnit.SECONDS);

        try {

            // 用户输入写入会话记忆
            String message = param.getMessage();
            chatMemory.add(conversationId, new UserMessage(message));

            // 构建图片生成参数，未指定时使用默认值
            ImageOptions options = ImageOptionsBuilder.builder()
                    .height(ObjectUtil.isNotNull(height) ? height : DEFAULT_IMAGE_SIZE)
                    .width(ObjectUtil.isNotNull(width) ? width : DEFAULT_IMAGE_SIZE)
                    .N(count)
                    .build();

            // 调用图片模型生成图片，并收集有效的图片地址（远程调用返回结果逐级判空）
            ImageResponse response = imageModel.call(new ImagePrompt(message, options));
            Set<String> images = collectImageUrls(ObjectUtil.isNull(response) ? null : response.getResults());

            // 模型未返回任何有效图片，视为生成失败
            if (CollectionUtil.isEmpty(images)) {
                throw new BusinessResultException(SystemErrorCode.SYSTEM_ERROR)
                        .setExceptionMessage(IMAGE_GENERATE_FAILED_MESSAGE);
            }

            List<Media> medias = CollectionUtil.newArrayList(images.size());
            for (String image : images) {
                medias.add(new Media(MimeTypeUtils.IMAGE_PNG, parseImageUri(image)));
            }

            // 文生图标记已被删除，说明生成期间用户调用了停止接口，不保存结果
            if (!Boolean.TRUE.equals(redisClient.hasKey(chatGenerateImageStopLockKey))) {
                return new ChatGenerateImageResult(null, Collections.emptySet());
            }

            // 生成结果（回复与图片）写入会话记忆（元数据需为可变 Map，供记忆仓储写入 ID 与时间戳）
            String responseMessage = IMAGE_GENERATE_FINISH_MESSAGE;
            chatMemory.add(conversationId, new AssistantMessage(
                    responseMessage, new HashMap<>(ASSISTANT_METADATA_INITIAL_CAPACITY), List.of(), medias));

            return new ChatGenerateImageResult(responseMessage, images);

        } finally {

            // 无论成功与否，最后清除对话与文生图进行中标记；
            // 清理异常单独隔离，避免覆盖 try 块中的原始业务异常
            try {
                redisClient.delete(List.of(chatStopLockKey, chatGenerateImageStopLockKey));
            } catch (Exception e) {
                log.warn("Clean generate image lock failed, conversationId={}", conversationId, e);
            }

        }
    }

    /**
     * 从图片模型的生成结果中收集有效的图片地址
     * <p>
     * 输出为空或地址为空白的分片跳过；模型未返回生成结果时返回空集合。
     * </p>
     *
     * @param imageGenerations 图片模型返回的生成结果，可能为 null
     * @return 去重后的图片地址集合
     */
    private static Set<String> collectImageUrls(List<ImageGeneration> imageGenerations) {

        if (CollectionUtil.isEmpty(imageGenerations)) {
            return Collections.emptySet();
        }

        return imageGenerations.stream()
                .map(ImageGeneration::getOutput)
                .filter(Objects::nonNull)
                .map(Image::getUrl)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.toSet());

    }

    /**
     * 校验文生图请求参数
     * <p>
     * 生成数量限制在 1 到 {@link #MAX_IMAGE_COUNT} 之间
     * （非法值会导致 Redis 过期时间非法或模型配额滥用）；
     * 图片宽高未传时由调用方取默认值，传入时必须为正数。
     * </p>
     *
     * @param count 生成数量
     * @param height 图片高度（像素），可为 null
     * @param width 图片宽度（像素），可为 null
     * @throws BusinessResultException 生成数量或图片尺寸非法时抛出
     */
    private static void validateGenerateImageParam(int count, Integer height, Integer width) {

        if (count < DEFAULT_IMAGE_COUNT || count > MAX_IMAGE_COUNT) {
            throw new BusinessResultException(IMAGE_COUNT_INVALID_MESSAGE);
        }

        if (ObjectUtil.isNotNull(height) && height <= 0) {
            throw new BusinessResultException(IMAGE_HEIGHT_INVALID_MESSAGE);
        }

        if (ObjectUtil.isNotNull(width) && width <= 0) {
            throw new BusinessResultException(IMAGE_WIDTH_INVALID_MESSAGE);
        }

    }

    /**
     * 查询会话的对话消息列表
     *
     * @param conversationId 会话 ID
     * @return 会话是否正在对话中以及该会话的对话消息列表
     * @throws BusinessResultException 会话不存在或不属于当前登录用户时抛出
     */
    public ChatListResult adminList(Long conversationId) {

        // 校验会话是否存在且归属于当前登录用户
        chatConversationService.checkExist(conversationId);

        // 是否对话中：对话进行中标记存在即正在对话
        boolean isLocked = Boolean.TRUE.equals(RedisUtil.getRedisClient().hasKey(AI_CHAT_STOP_KEY + conversationId));

        List<Message> messages = chatMemoryRepository.findRecordByConversationId(conversationId.toString());
        if (CollectionUtil.isEmpty(messages)) {
            return new ChatListResult(isLocked, Collections.emptyList());
        }

        return new ChatListResult(
                isLocked,
                convertMessageList(messages)
        );

    }

    /**
     * 停止会话进行中的对话或文生图（删除进行中标记）
     *
     * @param conversationId 会话 ID
     * @throws BusinessResultException 会话不存在或不属于当前登录用户时抛出
     */
    public void adminStop(Long conversationId) {

        // 校验会话是否存在且归属于当前登录用户
        chatConversationService.checkExist(conversationId);

        RedisUtil.getRedisClient().delete(List.of(
                AI_CHAT_STOP_KEY + conversationId,
                AI_CHAT_GENERATE_IMAGE_STOP_KEY + conversationId
        ));
    }

    /**
     * 查询会话中指定时间之后的消息列表
     *
     * @param conversationId 会话 ID
     * @param createTime 时间毫秒值，查询写入时间晚于该值的消息
     * @return 该时间之后写入的增量消息列表
     * @throws BusinessResultException 会话不存在或不属于当前登录用户时抛出
     */
    public List<ChatItemResult> adminGetAfterMessages(Long conversationId, Long createTime) {

        // 校验会话是否存在且归属于当前登录用户
        chatConversationService.checkExist(conversationId);

        List<Message> messages = chatMemoryRepository.findRecordAfterTimestamp(conversationId.toString(), createTime);
        if (CollectionUtil.isEmpty(messages)) {
            return Collections.emptyList();
        }

        return convertMessageList(messages);

    }

    /**
     * 删除会话中的指定消息
     *
     * @param conversationId 会话 ID
     * @param messageId 消息 ID
     * @throws BusinessResultException 会话不存在或不属于当前登录用户时抛出
     */
    public void adminRemoveMessage(Long conversationId, Long messageId) {

        // 校验会话是否存在且归属于当前登录用户
        chatConversationService.checkExist(conversationId);

        chatMemoryRepository.deleteByMessageId(conversationId.toString(), messageId.toString());
    }

}
