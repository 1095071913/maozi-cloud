package com.maozi.oauth.token.config.service.impl;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.Module;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import com.fasterxml.jackson.databind.jsontype.PolymorphicTypeValidator;
import com.fasterxml.jackson.databind.jsontype.TypeResolverBuilder;
import com.maozi.common.CollectionUtils;
import com.maozi.common.constant.SymbolConstants;
import com.maozi.oauth.client.enums.AuthTypeEnum;
import com.maozi.oauth.token.config.service.Oauth2AuthorizationService;
import com.maozi.oauth.token.param.ClientUserParam;
import com.maozi.redis.utils.RedisUtils;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.lang.Nullable;
import org.springframework.security.jackson2.SecurityJackson2Modules;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2DeviceCode;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.OAuth2Token;
import org.springframework.security.oauth2.core.OAuth2UserCode;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationCode;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.jackson2.OAuth2AuthorizationServerJackson2Module;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 基于Redis的OAuth2授权信息服务实现
 * <p>
 * 将OAuth2授权信息序列化后存入Redis，模拟JDBC服务行为：
 * authorization:{id} 键存储完整授权数据，
 * authorization:index:{tokenType}:{tokenValue} 键作为state和令牌值的辅助查找索引，
 * authorization:principal:{clientId}:{principalName} 键作为用户主体索引（以上键均带
 * {@code RedisUtils.REDIS_KEY_PREFIX} 前缀）。支持按ID或按令牌（可选令牌类型）查找，
 * 并实现{@link Oauth2AuthorizationService}扩展的按用户单个/批量注销授权能力。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Service
public class RedisOauth2AuthorizationServiceImpl implements Oauth2AuthorizationService {

    /** 授权数据的Redis键前缀 */
    private static final String AUTHORIZATION_KEY_PREFIX = RedisUtils.REDIS_KEY_PREFIX + "authorization:";

    /** 令牌索引的Redis键前缀 */
    private static final String INDEX_KEY_PREFIX = RedisUtils.REDIS_KEY_PREFIX + "authorization:index:";

    /** 用户主体索引的Redis键前缀，用于按客户端和用户名查找授权 */
    private static final String PRINCIPAL_INDEX_KEY_PREFIX = RedisUtils.REDIS_KEY_PREFIX + "authorization:principal:";

    /** state类型的标识常量 */
    private static final String STATE_TYPE = "state";

    /** OIDC ID令牌类型的标识常量 */
    private static final String OIDC_ID_TOKEN_TYPE = "oidc_id_token";

    /** 批量注销时授权 ID 集合的最小初始容量 */
    private static final int AUTH_ID_MIN_CAPACITY = 16;

    /** 批量注销时按用户数预估授权 ID 数量的放大系数 */
    private static final int AUTH_IDS_PER_USER = 8;

    /** Base64 URL 编码器（无状态且线程安全，提取常量避免高频路径重复创建） */
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();

    /** 授权码类型的标识常量，值须与 {@link AuthTypeEnum#AUTHORIZATION_CODE} 的 auth 值保持一致
     * （switch case 标签要求编译期常量，无法直接引用枚举的运行时取值） */
    private static final String AUTHORIZATION_CODE_TYPE = "authorization_code";

    /** JSON序列化/反序列化对象映射器 */
    private final ObjectMapper objectMapper;

    /** Redis字符串操作模板 */
    private final StringRedisTemplate redisTemplate;

    /** 已注册客户端仓库，用于重建授权对象时查找客户端信息 */
    private final RegisteredClientRepository registeredClientRepository;

    /**
     * 构造 Redis 授权存储服务并初始化专用的 JSON 序列化器
     *
     * @param redisTemplate              Redis 字符串操作模板
     * @param registeredClientRepository 已注册客户端仓库
     */
    public RedisOauth2AuthorizationServiceImpl(StringRedisTemplate redisTemplate,
            RegisteredClientRepository registeredClientRepository) {
        this.objectMapper = createObjectMapper();
        this.redisTemplate = redisTemplate;
        this.registeredClientRepository = registeredClientRepository;
    }

    /**
     * 创建配置了安全模块的ObjectMapper实例
     * <p>
     * 注册Spring Security的Jackson模块和OAuth2授权服务器的Jackson模块，
     * 以支持OAuth2相关对象的正确序列化和反序列化。
     * </p>
     *
     * @return 配置好的ObjectMapper实例
     */
    private static ObjectMapper createObjectMapper() {
        ObjectMapper objectMapper = new ObjectMapper();
        ClassLoader classLoader = RedisOauth2AuthorizationServiceImpl.class.getClassLoader();
        List<Module> securityModules = SecurityJackson2Modules.getModules(classLoader);
        objectMapper.registerModules(securityModules);
        objectMapper.registerModule(new OAuth2AuthorizationServerJackson2Module());
        objectMapper.setDefaultTyping(trustedDefaultTyping());
        return objectMapper;
    }

    /**
     * 构建受信任的 default typing，收窄 {@link SecurityJackson2Modules} 内置严格白名单的放行范围
     * <p>
     * 授权数据由服务端自行序列化写入 Redis（受信任来源），其 attributes 与 token claims 以
     * {@code Map<String, Object>} 存储，default typing 会对声明类型为 Object 的值强制写入 @class，
     * 而内置的 AllowlistTypeIdResolver 仅放行少数预定义类，故按来源包前缀收窄放行范围。
     * </p>
     *
     * @return 配置好的 TypeResolverBuilder 实例
     */
    private static TypeResolverBuilder<?> trustedDefaultTyping() {
        PolymorphicTypeValidator typeValidator = BasicPolymorphicTypeValidator.builder()
                .allowIfSubType("com.maozi.")
                .allowIfSubType("org.springframework.")
                .allowIfSubType("java.util.")
                .allowIfSubType("java.time.")
                .allowIfSubType("java.lang.")
                .allowIfSubType("java.math.")
                .allowIfSubType(URL.class)
                .allowIfSubType(URI.class)
                .allowIfSubType(String[].class)
                .build();
        return new ObjectMapper.DefaultTypeResolverBuilder(ObjectMapper.DefaultTyping.NON_FINAL, typeValidator)
                .init(JsonTypeInfo.Id.CLASS, null)
                .inclusion(JsonTypeInfo.As.PROPERTY);
    }

    /**
     * 保存OAuth2授权信息到Redis
     * <p>
     * 将授权数据序列化后存储到Redis，同时创建令牌索引和用户主体索引。
     * 保存前会先清理同一客户端下同一用户的旧授权记录，
     * 确保每个用户每个客户端只保留最新的授权。
     * </p>
     *
     * @param authorization OAuth2授权信息，不能为空
     */
    @Override
    public void save(OAuth2Authorization authorization) {
        Assert.notNull(authorization, "authorization cannot be null");
        String id = authorization.getId();
        AuthorizationData data = AuthorizationData.from(authorization);
        String authKey = authorizationKey(id);
        String payload = write(data);

        String registeredClientId = data.registeredClientId();
        String principalName = data.principalName();

        removeExistingAuthorizations(registeredClientId, principalName, id);

        // 同 ID 旧授权先行清理（按主键直接删除，无需重建授权对象）
        removeById(id);

        Duration authorizationTtl = resolveAuthorizationTtl(data);

        ValueOperations<String, String> valueOperations = this.redisTemplate.opsForValue();
        setValue(valueOperations, authKey, payload, authorizationTtl);

        for (TokenIndex index : data.indexes()) {
            String type = index.type();
            String value = index.value();
            String indexKey = indexKey(type, value);
            Duration ttl = resolveIndexTtl(data, type, value);
            setValue(valueOperations, indexKey, id, ttl);
        }

        String principalIndexKey = principalIndexKey(registeredClientId, principalName);
        this.redisTemplate.opsForSet().add(principalIndexKey, id);
        setTtl(principalIndexKey, authorizationTtl);
    }

    /**
     * 从Redis中删除OAuth2授权信息
     * <p>
     * 删除授权数据主键及所有关联的令牌索引键，同时从用户主体索引中移除该授权ID。
     * </p>
     *
     * @param authorization 要删除的OAuth2授权信息，不能为空
     */
    @Override
    public void remove(OAuth2Authorization authorization) {
        Assert.notNull(authorization, "authorization cannot be null");
        removeById(authorization.getId());
    }

    /**
     * 按授权 ID 直接删除其在 Redis 中的主键、全部令牌索引键与主体索引记录
     * <p>
     * 直接读取主键载荷解析索引信息，无需查询客户端仓库重建授权对象，
     * 消除"先 findById 再 remove"造成的重复读取与多余数据库访问。
     * </p>
     *
     * @param id 授权ID
     */
    private void removeById(String id) {
        String payload = this.redisTemplate.opsForValue().get(authorizationKey(id));
        if (!StringUtils.hasText(payload)) {
            return;
        }
        AuthorizationData data = read(payload);
        List<TokenIndex> indexes = data.indexes();
        // 列表大小已知：主键 1 个 + 全部令牌索引，按此指定初始容量避免扩容
        List<String> keys = CollectionUtils.newArrayList(indexes.size() + 1);
        keys.add(authorizationKey(id));
        for (TokenIndex index : indexes) {
            keys.add(indexKey(index.type(), index.value()));
        }
        this.redisTemplate.delete(keys);
        this.redisTemplate.opsForSet().remove(
                principalIndexKey(data.registeredClientId(), data.principalName()), id);
    }

    /**
     * 根据授权ID查找OAuth2授权信息
     *
     * @param id 授权ID，不能为空
     * @return 匹配的OAuth2授权信息，如果不存在则返回null
     */
    @Nullable
    @Override
    public OAuth2Authorization findById(String id) {
        Assert.hasText(id, "id cannot be empty");
        String payload = this.redisTemplate.opsForValue().get(authorizationKey(id));
        if (!StringUtils.hasText(payload)) {
            return null;
        }
        return rebuild(read(payload));
    }

    /**
     * 根据令牌值和令牌类型查找OAuth2授权信息
     * <p>
     * 如果未指定令牌类型，则按所有已知令牌类型依次查找。
     * 支持的令牌类型包括：state、authorization_code、access_token、
     * oidc_id_token、refresh_token、user_code、device_code。
     * </p>
     *
     * @param token     令牌值，不能为空
     * @param tokenType 令牌类型，可为null（表示按所有类型查找）
     * @return 匹配的OAuth2授权信息，如果不存在则返回null
     */
    @Nullable
    @Override
    public OAuth2Authorization findByToken(String token, @Nullable OAuth2TokenType tokenType) {
        Assert.hasText(token, "token cannot be empty");
        if (tokenType == null) {
            return findByTokenIndex(STATE_TYPE, token,
                    AUTHORIZATION_CODE_TYPE, OAuth2ParameterNames.ACCESS_TOKEN, OIDC_ID_TOKEN_TYPE,
                    OAuth2ParameterNames.REFRESH_TOKEN, OAuth2ParameterNames.USER_CODE,
                    OAuth2ParameterNames.DEVICE_CODE);
        }

        // 按令牌类型值分发到对应的索引类型，未知类型无法命中任何索引
        return switch (tokenType.getValue()) {
            case OAuth2ParameterNames.STATE -> findByTokenIndex(STATE_TYPE, token);
            case OAuth2ParameterNames.CODE -> findByTokenIndex(AUTHORIZATION_CODE_TYPE, token);
            case OAuth2ParameterNames.ACCESS_TOKEN -> findByTokenIndex(OAuth2ParameterNames.ACCESS_TOKEN, token);
            case OidcParameterNames.ID_TOKEN -> findByTokenIndex(OIDC_ID_TOKEN_TYPE, token);
            case OAuth2ParameterNames.REFRESH_TOKEN -> findByTokenIndex(OAuth2ParameterNames.REFRESH_TOKEN, token);
            case OAuth2ParameterNames.USER_CODE -> findByTokenIndex(OAuth2ParameterNames.USER_CODE, token);
            case OAuth2ParameterNames.DEVICE_CODE -> findByTokenIndex(OAuth2ParameterNames.DEVICE_CODE, token);
            default -> null;
        };
    }

    /**
     * 通过令牌索引查找授权信息
     * <p>
     * 按照指定的令牌类型依次查找，如果第一种类型未找到，则尝试后续的备用类型。
     * </p>
     *
     * @param type          首选令牌类型
     * @param token         令牌值
     * @param fallbackTypes 备用的令牌类型列表
     * @return 匹配的OAuth2授权信息，如果全部未找到则返回null
     */
    @Nullable
    private OAuth2Authorization findByTokenIndex(String type, String token, String... fallbackTypes) {
        // 列表大小已知：首选类型 1 个 + 全部备用类型，按此指定初始容量避免扩容
        List<String> types = CollectionUtils.newArrayList(fallbackTypes.length + 1);
        types.add(type);
        Collections.addAll(types, fallbackTypes);
        ValueOperations<String, String> valueOperations = this.redisTemplate.opsForValue();
        String encodedToken = encode(token);
        for (String candidateType : types) {
            String id = valueOperations.get(indexKeyOfType(candidateType, encodedToken));
            if (StringUtils.hasText(id)) {
                return findById(id);
            }
        }
        return null;
    }

    /**
     * 从授权数据重建OAuth2Authorization对象
     * <p>
     * 根据Redis中存储的授权数据，查找对应的已注册客户端，
     * 重建包括授权码、AccessToken、IDToken、RefreshToken、UserCode、
     * DeviceCode在内的完整授权对象。
     * </p>
     *
     * @param data Redis中存储的授权数据
     * @return 重建的OAuth2Authorization对象，如果客户端不存在则返回null
     */
    private OAuth2Authorization rebuild(AuthorizationData data) {
        RegisteredClient registeredClient = this.registeredClientRepository.findById(data.registeredClientId());
        if (registeredClient == null) {
            return null;
        }

        OAuth2Authorization.Builder builder = OAuth2Authorization.withRegisteredClient(registeredClient);
        builder.id(data.id())
                .principalName(data.principalName())
                .authorizationGrantType(new AuthorizationGrantType(data.authorizationGrantType()))
                .authorizedScopes(data.authorizedScopes())
                .attributes(attrs -> attrs.putAll(data.attributes()));

        String state = data.state();
        if (StringUtils.hasText(state)) {
            builder.attribute(OAuth2ParameterNames.STATE, state);
        }

        applyToken(builder, data.authorizationCode());
        applyToken(builder, data.accessToken());
        applyToken(builder, data.oidcIdToken());
        applyToken(builder, data.refreshToken());
        applyToken(builder, data.userCode());
        applyToken(builder, data.deviceCode());
        return builder.build();
    }

    /**
     * 将令牌数据应用到OAuth2Authorization构建器中
     * <p>
     * 根据令牌类型（授权码、AccessToken、IDToken、RefreshToken、UserCode、DeviceCode）
     * 创建对应的令牌对象并设置到构建器中。
     * </p>
     *
     * @param builder   OAuth2Authorization构建器
     * @param tokenData 令牌数据，包含令牌类型、值、签发时间、过期时间和元数据
     */
    private void applyToken(OAuth2Authorization.Builder builder, @Nullable TokenData tokenData) {
        String tokenValue = tokenData != null ? tokenData.value() : null;
        if (tokenValue == null) {
            return;
        }

        TokenKindEnum tokenKind = tokenData.type();
        Instant issuedAt = tokenData.issuedAt();
        Instant expiresAt = tokenData.expiresAt();
        Map<String, Object> tokenMetadata = tokenData.metadata();

        switch (tokenKind) {
            case AUTHORIZATION_CODE -> {
                OAuth2AuthorizationCode token = new OAuth2AuthorizationCode(tokenValue, issuedAt, expiresAt);
                builder.token(token, metadata -> metadata.putAll(tokenMetadata));
            }
            case ACCESS_TOKEN -> {
                OAuth2AccessToken.TokenType tokenType = OAuth2AccessToken.TokenType.BEARER;
                Set<String> tokenScopes = tokenData.scopes();
                Set<String> scopes = tokenScopes != null ? tokenScopes : Collections.emptySet();
                OAuth2AccessToken token = new OAuth2AccessToken(tokenType, tokenValue, issuedAt, expiresAt, scopes);
                builder.token(token, metadata -> metadata.putAll(tokenMetadata));
            }
            case OIDC_ID_TOKEN -> {
                @SuppressWarnings("unchecked")
                Map<String, Object> claims = (Map<String, Object>) tokenMetadata
                        .getOrDefault(OAuth2Authorization.Token.CLAIMS_METADATA_NAME, Collections.emptyMap());
                OidcIdToken token = new OidcIdToken(tokenValue, issuedAt, expiresAt, claims);
                builder.token(token, metadata -> metadata.putAll(tokenMetadata));
            }
            case REFRESH_TOKEN -> {
                OAuth2RefreshToken token = new OAuth2RefreshToken(tokenValue, issuedAt, expiresAt);
                builder.token(token, metadata -> metadata.putAll(tokenMetadata));
            }
            case USER_CODE -> {
                OAuth2UserCode token = new OAuth2UserCode(tokenValue, issuedAt, expiresAt);
                builder.token(token, metadata -> metadata.putAll(tokenMetadata));
            }
            case DEVICE_CODE -> {
                OAuth2DeviceCode token = new OAuth2DeviceCode(tokenValue, issuedAt, expiresAt);
                builder.token(token, metadata -> metadata.putAll(tokenMetadata));
            }
            default -> {
                // 未知令牌类型不处理
            }
        }
    }

    /**
     * 设置Redis键值对，支持可选的过期时间
     * <p>
     * ttl 为 null 表示无过期时间（正常落盘）；ttl 为零或负值表示令牌已过期，
     * 此时绝不以无 TTL 方式落盘（会造成 Redis 键永久累积泄漏），
     * 而是直接删除可能存在的旧键后跳过写入。
     * </p>
     *
     * @param valueOperations Redis String 操作句柄
     * @param key   Redis键
     * @param value Redis值
     * @param ttl   过期时间，null 表示永不过期，零或负值表示已过期（跳过写入）
     */
    private void setValue(ValueOperations<String, String> valueOperations, String key, String value,
            @Nullable Duration ttl) {
        if (ttl != null && !ttl.isNegative() && !ttl.isZero()) {
            valueOperations.set(key, value, ttl);
            return;
        }
        if (ttl == null) {
            valueOperations.set(key, value);
            return;
        }
        // 已过期的数据不落盘，同时清理可能残留的旧键
        this.redisTemplate.delete(key);
    }

    /**
     * 为Redis键设置过期时间
     * <p>
     * ttl 为 null 表示不调整；ttl 为零或负值表示已过期，直接删除键，
     * 避免刚写入的索引键因跳过过期设置而永久残留。
     * </p>
     *
     * @param key Redis键
     * @param ttl 过期时间，null 表示不调整，零或负值表示已过期（删除键）
     */
    private void setTtl(String key, @Nullable Duration ttl) {
        if (ttl != null && !ttl.isNegative() && !ttl.isZero()) {
            this.redisTemplate.expire(key, ttl);
            return;
        }
        if (ttl != null) {
            this.redisTemplate.delete(key);
        }
    }

    /**
     * 解析授权数据的TTL（存活时间）
     * <p>
     * 根据所有令牌中最晚的过期时间计算授权数据的整体TTL。
     * </p>
     *
     * @param data 授权数据
     * @return 授权数据的TTL，如果没有任何令牌有过期时间则返回null，
     * 若最晚过期时间已过则返回零时长
     */
    private Duration resolveAuthorizationTtl(AuthorizationData data) {
        Instant maxExpiry = null;
        for (TokenData token : data.tokens()) {
            if (token != null) {
                Instant expiresAt = token.expiresAt();
                // 令牌有过期时间，且（尚无记录，或晚于已记录的最晚过期时间）
                boolean laterThanKnown = expiresAt != null
                        && (maxExpiry == null || expiresAt.isAfter(maxExpiry));
                if (laterThanKnown) {
                    maxExpiry = expiresAt;
                }
            }
        }
        if (maxExpiry == null) {
            return null;
        }
        Duration ttl = Duration.between(Instant.now(), maxExpiry);
        return ttl.isNegative() ? Duration.ZERO : ttl;
    }

    /**
     * 解析令牌索引的TTL（存活时间）
     * <p>
     * 根据令牌类型找到对应的令牌数据，计算从当前时间到令牌过期时间的TTL。
     * </p>
     *
     * @param data  授权数据
     * @param type  令牌类型
     * @param value 令牌值
     * @return 令牌索引的TTL，如果令牌不存在、令牌值不匹配或无过期时间则返回null，
     * 若令牌已过期则返回零时长
     */
    private Duration resolveIndexTtl(AuthorizationData data, String type, String value) {
        TokenData token = switch (type) {
            case AUTHORIZATION_CODE_TYPE -> data.authorizationCode();
            case OAuth2ParameterNames.ACCESS_TOKEN -> data.accessToken();
            case OIDC_ID_TOKEN_TYPE -> data.oidcIdToken();
            case OAuth2ParameterNames.REFRESH_TOKEN -> data.refreshToken();
            case OAuth2ParameterNames.USER_CODE -> data.userCode();
            case OAuth2ParameterNames.DEVICE_CODE -> data.deviceCode();
            default -> null;
        };
        if (token == null || !Objects.equals(token.value(), value)) {
            return null;
        }
        Instant expiresAt = token.expiresAt();
        if (expiresAt == null) {
            return null;
        }
        Duration ttl = Duration.between(Instant.now(), expiresAt);
        return ttl.isNegative() ? Duration.ZERO : ttl;
    }

    /**
     * 生成授权数据的Redis键
     *
     * @param id 授权ID
     * @return 授权数据的Redis键
     */
    private String authorizationKey(String id) {
        return AUTHORIZATION_KEY_PREFIX + id;
    }

    /**
     * 生成令牌索引的Redis键
     *
     * @param type  令牌类型
     * @param value 令牌值
     * @return 令牌索引的Redis键（令牌值经过Base64编码）
     */
    private String indexKey(String type, String value) {
        return indexKeyOfType(type, encode(value));
    }

    /**
     * 按已编码的令牌值生成令牌索引的Redis键（供多类型查找时复用编码结果）
     *
     * @param type 令牌类型
     * @param encodedValue 已 Base64 编码的令牌值
     * @return 令牌索引的Redis键
     */
    private String indexKeyOfType(String type, String encodedValue) {
        return INDEX_KEY_PREFIX + type + SymbolConstants.COLON + encodedValue;
    }

    /**
     * 生成用户主体索引的Redis键
     *
     * @param registeredClientId 已注册客户端ID
     * @param principalName      用户主体名称
     * @return 用户主体索引的Redis键（各部分经过Base64编码）
     */
    private String principalIndexKey(String registeredClientId, String principalName) {
        return PRINCIPAL_INDEX_KEY_PREFIX + encode(registeredClientId) + SymbolConstants.COLON + encode(principalName);
    }

    /**
     * 移除同一客户端下同一用户的授权记录
     * <p>
     * 通过用户主体索引查找该用户在该客户端下的所有授权ID，
     * 移除除当前授权ID以外的所有旧授权记录；当前授权ID为 null 时不保留任何授权（全部移除）。
     * </p>
     *
     * @param registeredClientId     已注册客户端ID
     * @param principalName          用户主体名称
     * @param currentAuthorizationId 当前要保留的授权ID，为 null 时移除该用户在该客户端下的全部授权
     */
    private void removeExistingAuthorizations(String registeredClientId, String principalName,
            String currentAuthorizationId) {
        Set<String> ids = this.redisTemplate.opsForSet().members(principalIndexKey(registeredClientId, principalName));
        if (CollectionUtils.isEmpty(ids)) {
            return;
        }
        for (String id : ids) {
            if (!Objects.equals(id, currentAuthorizationId)) {
                removeById(id);
            }
        }
    }

    /**
     * 移除指定客户端下指定用户的所有授权记录（注销）
     * <p>
     * 通过用户主体索引查找该用户在该客户端下的所有授权ID，
     * 并逐一移除，实现用户注销功能。
     * </p>
     *
     * @param registeredClientId 已注册客户端ID，为空时不做任何处理
     * @param principalName      用户主体名称（用户名），为空白时不做任何处理
     */
    @Override
    public void removeAllByPrincipal(Long registeredClientId, String principalName) {
        // 入参缺失时无法定位用户主体索引，直接返回，避免后续拼接索引键时抛 NPE
        if (registeredClientId == null || !StringUtils.hasText(principalName)) {
            return;
        }

        // 与"移除同一用户旧授权"逻辑一致，只是不排除任何授权ID，直接复用
        removeExistingAuthorizations(registeredClientId.toString(), principalName, null);
    }

    /**
     * 批量移除多个用户的所有授权记录（批量注销）
     * <p>
     * 通过MGET一次性获取所有授权数据，解析出所有需要删除的键
     * （授权主键 + 令牌索引键 + 主体索引键），
     * 最终通过一次批量DEL完成删除，适用于角色禁用等需要同时注销多个用户的场景；
     * 客户端ID或用户名缺失的条目会被跳过。
     * </p>
     *
     * @param clientUsers 客户端用户参数列表，每项包含clientId和username
     */
    @Override
    public void removeAllByPrincipals(List<ClientUserParam> clientUsers) {
        if (CollectionUtils.isEmpty(clientUsers)) {
            return;
        }

        // 1. 根据每个用户的clientId和username计算主体索引键，SMEMBERS获取其全部授权ID
        int clientUserSize = clientUsers.size();

        List<String> principalIndexKeys = CollectionUtils.newArrayList(clientUserSize);
        // 预估容量：每个用户可能持有多个授权 ID，按用户数放大预分配减少扩容 rehash
        Set<String> allAuthIds = CollectionUtils.newHashSet(
                Math.max(AUTH_ID_MIN_CAPACITY, clientUserSize * AUTH_IDS_PER_USER));
        SetOperations<String, String> setOperations = this.redisTemplate.opsForSet();
        for (ClientUserParam clientUser : clientUsers) {
            if (clientUser == null) {
                continue;
            }
            Long clientId = clientUser.getClientId();
            String username = clientUser.getUsername();
            // 客户端ID或用户名缺失时无法定位授权记录，跳过
            if (clientId == null || !StringUtils.hasText(username)) {
                continue;
            }

            String principalKey = principalIndexKey(clientId.toString(), username);
            principalIndexKeys.add(principalKey);
            Set<String> ids = setOperations.members(principalKey);
            if (ids != null) {
                allAuthIds.addAll(ids);
            }
        }

        // 所有用户均无授权记录，仅删除主体索引键后返回
        if (allAuthIds.isEmpty()) {
            this.redisTemplate.delete(principalIndexKeys);
            return;
        }

        // 2. 根据授权ID计算授权主键，通过MGET一次性获取所有授权数据的JSON字符串
        List<String> authKeys = allAuthIds.stream().map(this::authorizationKey).toList();
        List<String> payloads = this.redisTemplate.opsForValue().multiGet(authKeys);

        /* 3. 反序列化授权数据，提取令牌索引键（access_token、refresh_token等），
         *    与授权主键、主体索引键合并为待删除列表
         *    （按 主体索引 + 主键 + 每个授权最多 7 个令牌索引 预分配容量，避免多次扩容拷贝） */
        List<String> keysToDelete = CollectionUtils.newArrayList(
                principalIndexKeys.size() + authKeys.size() + allAuthIds.size() * AuthorizationData.MAX_INDEX_COUNT);
        keysToDelete.addAll(principalIndexKeys);
        keysToDelete.addAll(authKeys);
        if (payloads != null) {
            for (String payload : payloads) {
                if (StringUtils.hasText(payload)) {
                    AuthorizationData data = read(payload);
                    for (TokenIndex index : data.indexes()) {
                        keysToDelete.add(indexKey(index.type(), index.value()));
                    }
                }
            }
        }

        // 4. 一次批量DEL删除所有Redis键，完成注销
        this.redisTemplate.delete(keysToDelete);

    }

    /**
     * 将JSON字符串反序列化为AuthorizationData对象
     *
     * @param payload JSON格式的授权数据字符串
     * @return 反序列化后的AuthorizationData对象
     * @throws IllegalArgumentException 反序列化失败时抛出
     */
    private AuthorizationData read(String payload) {
        try {
            return this.objectMapper.readValue(payload, AuthorizationData.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException(ex.getMessage(), ex);
        }
    }

    /**
     * 将AuthorizationData对象序列化为JSON字符串
     *
     * @param data 授权数据对象
     * @return JSON格式的字符串
     * @throws IllegalArgumentException 序列化失败时抛出
     */
    private String write(AuthorizationData data) {
        try {
            return this.objectMapper.writeValueAsString(data);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException(ex.getMessage(), ex);
        }
    }

    /**
     * 使用Base64 URL安全编码对字符串进行编码（无填充）
     *
     * @param value 要编码的字符串
     * @return 编码后的字符串
     */
    private static String encode(String value) {
        return URL_ENCODER.encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 令牌类型枚举，用于标识不同种类的OAuth2令牌
     *
     * @author maozi
     * @date 2026/11/08
     */
    private enum TokenKindEnum {
        /** 授权码 */
        AUTHORIZATION_CODE,
        /** 访问令牌 */
        ACCESS_TOKEN,
        /** OIDC ID令牌 */
        OIDC_ID_TOKEN,
        /** 刷新令牌 */
        REFRESH_TOKEN,
        /** 用户码（设备授权流程） */
        USER_CODE,
        /** 设备码（设备授权流程） */
        DEVICE_CODE
    }

    /**
     * 令牌索引记录，包含令牌类型和令牌值
     *
     * @param type  令牌类型标识（如 access_token、refresh_token）
     * @param value 令牌值
     * @author maozi
     * @date 2026/11/08
     */
    private record TokenIndex(String type, String value) {}

    /**
     * 令牌数据记录，包含令牌的完整信息
     *
     * @param type      令牌类型枚举
     * @param value     令牌值
     * @param issuedAt  签发时间，可为null
     * @param expiresAt 过期时间，可为null
     * @param metadata  令牌元数据（含claims等）
     * @param scopes    授权范围，仅访问令牌有值，可为null
     * @author maozi
     * @date 2026/11/08
     */
    private record TokenData(TokenKindEnum type, String value,
            @Nullable Instant issuedAt, @Nullable Instant expiresAt,
            Map<String, Object> metadata, @Nullable Set<String> scopes) {
    }

    /**
     * 授权数据记录，用于Redis中OAuth2Authorization的序列化存储
     *
     * @param id                     授权ID
     * @param registeredClientId     已注册客户端ID
     * @param principalName          用户主体名称
     * @param authorizationGrantType 授权类型标识
     * @param authorizedScopes       已授权的scope集合
     * @param attributes             授权属性集合
     * @param state                  state值，可为null
     * @param authorizationCode      授权码令牌数据，可为null
     * @param accessToken            访问令牌数据，可为null
     * @param oidcIdToken            OIDC ID令牌数据，可为null
     * @param refreshToken           刷新令牌数据，可为null
     * @param userCode               用户码令牌数据（设备授权流程），可为null
     * @param deviceCode             设备码令牌数据（设备授权流程），可为null
     * @author maozi
     * @date 2026/11/08
     */
    private record AuthorizationData(String id, String registeredClientId, String principalName,
            String authorizationGrantType, Set<String> authorizedScopes,
            Map<String, Object> attributes, @Nullable String state,
            @Nullable TokenData authorizationCode,
            @Nullable TokenData accessToken,
            @Nullable TokenData oidcIdToken,
            @Nullable TokenData refreshToken,
            @Nullable TokenData userCode,
            @Nullable TokenData deviceCode) {

        /** 令牌索引上限：state 加 6 种令牌 */
        private static final int MAX_INDEX_COUNT = 7;

        /** 令牌种类数 */
        private static final int TOKEN_KIND_COUNT = 6;

        /**
         * 从OAuth2Authorization对象创建AuthorizationData记录
         *
         * @param authorization OAuth2授权对象
         * @return 转换后的AuthorizationData记录
         */
        private static AuthorizationData from(OAuth2Authorization authorization) {
            Map<String, Object> attributes = CollectionUtils.newHashMap(authorization.getAttributes());
            String state = authorization.getAttribute(OAuth2ParameterNames.STATE);
            Set<String> authorizedScopes = authorization.getAuthorizedScopes();
            return new AuthorizationData(
                    authorization.getId(),
                    authorization.getRegisteredClientId(),
                    authorization.getPrincipalName(),
                    authorization.getAuthorizationGrantType().getValue(),
                    authorizedScopes != null
                            ? new HashSet<>(authorizedScopes)
                            : Collections.emptySet(),
                    attributes,
                    state,
                    toTokenData(TokenKindEnum.AUTHORIZATION_CODE,
                            authorization.getToken(OAuth2AuthorizationCode.class)),
                    toTokenData(TokenKindEnum.ACCESS_TOKEN, authorization.getToken(OAuth2AccessToken.class)),
                    toTokenData(TokenKindEnum.OIDC_ID_TOKEN, authorization.getToken(OidcIdToken.class)),
                    toTokenData(TokenKindEnum.REFRESH_TOKEN, authorization.getRefreshToken()),
                    toTokenData(TokenKindEnum.USER_CODE, authorization.getToken(OAuth2UserCode.class)),
                    toTokenData(TokenKindEnum.DEVICE_CODE, authorization.getToken(OAuth2DeviceCode.class)));
        }

        /**
         * 获取所有需要建立索引的令牌索引列表
         * <p>
         * 包括state、授权码、AccessToken、IDToken、RefreshToken、UserCode、DeviceCode。
         * </p>
         *
         * @return 令牌索引列表
         */
        private List<TokenIndex> indexes() {
            // 索引上限固定（state + 6 种令牌），按此指定初始容量避免扩容
            List<TokenIndex> indexes = CollectionUtils.newArrayList(MAX_INDEX_COUNT);
            if (StringUtils.hasText(this.state)) {
                indexes.add(new TokenIndex(STATE_TYPE, this.state));
            }
            addIndex(indexes, AUTHORIZATION_CODE_TYPE, this.authorizationCode);
            addIndex(indexes, OAuth2ParameterNames.ACCESS_TOKEN, this.accessToken);
            addIndex(indexes, OIDC_ID_TOKEN_TYPE, this.oidcIdToken);
            addIndex(indexes, OAuth2ParameterNames.REFRESH_TOKEN, this.refreshToken);
            addIndex(indexes, OAuth2ParameterNames.USER_CODE, this.userCode);
            addIndex(indexes, OAuth2ParameterNames.DEVICE_CODE, this.deviceCode);
            return indexes;
        }

        /**
         * 获取所有非空的令牌数据列表
         *
         * @return 令牌数据列表
         */
        private List<TokenData> tokens() {
            // 令牌数据上限固定为令牌种类数，按此指定初始容量避免扩容
            List<TokenData> tokens = CollectionUtils.newArrayList(TOKEN_KIND_COUNT);
            if (this.authorizationCode != null) {
                tokens.add(this.authorizationCode);
            }
            if (this.accessToken != null) {
                tokens.add(this.accessToken);
            }
            if (this.oidcIdToken != null) {
                tokens.add(this.oidcIdToken);
            }
            if (this.refreshToken != null) {
                tokens.add(this.refreshToken);
            }
            if (this.userCode != null) {
                tokens.add(this.userCode);
            }
            if (this.deviceCode != null) {
                tokens.add(this.deviceCode);
            }
            return tokens;
        }

        /**
         * 如果令牌数据不为空且令牌值有效，则添加到索引列表中
         *
         * @param indexes 索引列表
         * @param type    令牌类型标识
         * @param token   令牌数据
         */
        private static void addIndex(List<TokenIndex> indexes, String type, @Nullable TokenData token) {
            if (token != null) {
                String value = token.value();
                if (StringUtils.hasText(value)) {
                    indexes.add(new TokenIndex(type, value));
                }
            }
        }

        /**
         * 将OAuth2Authorization.Token转换为TokenData记录
         *
         * @param kind  令牌类型枚举
         * @param token OAuth2授权令牌，可为null
         * @return 转换后的TokenData记录，如果输入token为null则返回null
         */
        private static TokenData toTokenData(TokenKindEnum kind,
                @Nullable OAuth2Authorization.Token<?> token) {
            if (token == null) {
                return null;
            }
            OAuth2Token authToken = token.getToken();
            Set<String> scopes = authToken instanceof OAuth2AccessToken accessToken
                    ? accessToken.getScopes() : null;
            return new TokenData(kind,
                    authToken.getTokenValue(),
                    authToken.getIssuedAt(),
                    authToken.getExpiresAt(),
                    CollectionUtils.newHashMap(token.getMetadata()),
                    scopes != null ? new HashSet<>(scopes) : null);
        }
    }
}
