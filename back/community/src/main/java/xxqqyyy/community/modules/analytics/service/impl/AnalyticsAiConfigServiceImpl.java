package xxqqyyy.community.modules.analytics.service.impl;

import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xxqqyyy.community.common.enums.ErrorCode;
import xxqqyyy.community.common.exception.BizException;
import xxqqyyy.community.modules.analytics.config.CommunityAiProperties;
import xxqqyyy.community.modules.analytics.dto.AnalyticsAiConfigUpdateRequest;
import xxqqyyy.community.modules.analytics.entity.SysAiConfig;
import xxqqyyy.community.modules.analytics.mapper.SysAiConfigMapper;
import xxqqyyy.community.modules.analytics.model.AnalyticsAiRuntimeConfig;
import xxqqyyy.community.modules.analytics.service.AnalyticsAiConfigService;
import xxqqyyy.community.modules.analytics.vo.AnalyticsAiConfigVO;
import xxqqyyy.community.security.SecurityContextHelper;
import xxqqyyy.community.security.model.LoginPrincipal;

/**
 * AI configuration service implementation.
 */
@Service
@RequiredArgsConstructor
public class AnalyticsAiConfigServiceImpl implements AnalyticsAiConfigService {

    private static final String PROVIDER_DEEPSEEK = "DEEPSEEK";
    private static final String PROVIDER_OPENAI = "OPENAI";
    private static final String PROVIDER_GEMINI = "GEMINI";
    private static final String API_KEY_SOURCE_DATABASE = "DATABASE";
    private static final String API_KEY_SOURCE_ENV = "ENV";
    private static final String API_KEY_SOURCE_NONE = "NONE";
    private static final String DEFAULT_ADMIN_PROMPT = """
        生成面向物业/社区管理端的运营分析报告。
        重点关注风险、异常趋势、服务短板、报修处置效率、公告/活动触达效果和下一步管理动作。
        语气专业、克制，结构建议包含：整体概览、重点数据、风险提醒、处置建议。
        """;
    private static final String DEFAULT_RESIDENT_PROMPT = """
        生成面向小区居民前台查看的社区简报。
        重点呈现居民关心的公告、活动、公共服务进展、报修改善情况和温馨提示。
        语气亲切、清晰，避免内部管理术语和负面渲染，结构建议包含：社区动态、热门事项、服务进展、温馨提示。
        """;

    private final SysAiConfigMapper sysAiConfigMapper;
    private final CommunityAiProperties aiProperties;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AnalyticsAiConfigVO currentForAdmin() {
        LoginPrincipal principal = assertSuperAdmin();
        SysAiConfig config = ensureCurrentConfig(principal.getUserId());
        return toVO(config, mergeRuntimeConfig(config));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(AnalyticsAiConfigUpdateRequest request) {
        LoginPrincipal principal = assertSuperAdmin();
        SysAiConfig current = ensureCurrentConfig(principal.getUserId());
        String currentProvider = normalizeProvider(current.getProvider());
        String provider = normalizeProviderForRequest(request.getProvider());

        boolean enabled = request.getEnabled() == null ? isEnabled(current) : request.getEnabled();
        String apiKey = StringUtils.isNotBlank(request.getApiKey()) ? request.getApiKey().trim() : current.getApiKey();
        String baseUrl = resolveProviderText(request.getBaseUrl(), current.getBaseUrl(), provider, currentProvider, defaultOpenAiBaseUrl(provider));
        String model = resolveProviderText(request.getModel(), current.getModel(), provider, currentProvider, defaultOpenAiModel(provider));
        String geminiBaseUrl = resolveProviderText(
            request.getGeminiBaseUrl(),
            current.getGeminiBaseUrl(),
            provider,
            currentProvider,
            defaultGeminiBaseUrl()
        );
        String geminiModel = resolveProviderText(
            request.getGeminiModel(),
            current.getGeminiModel(),
            provider,
            currentProvider,
            defaultGeminiModel()
        );
        Integer maxTokens = request.getMaxTokens() == null ? resolveMaxTokens(current.getMaxTokens()) : request.getMaxTokens();
        Long timeoutMs = request.getTimeoutMs() == null ? resolveTimeoutMs(current.getTimeoutMs()) : request.getTimeoutMs();
        boolean responseFormatEnabled = request.getResponseFormatEnabled() == null
            ? isResponseFormatEnabled(current)
            : request.getResponseFormatEnabled();
        String adminPrompt = resolvePrompt(request.getAdminPrompt(), current.getAdminPrompt(), DEFAULT_ADMIN_PROMPT);
        String residentPrompt = resolvePrompt(request.getResidentPrompt(), current.getResidentPrompt(), DEFAULT_RESIDENT_PROMPT);

        validateConfig(enabled, provider, apiKey, baseUrl, model, geminiBaseUrl, geminiModel);

        current.setEnabled(enabled ? 1 : 0);
        current.setProvider(provider);
        current.setApiKey(StringUtils.trimToNull(apiKey));
        current.setBaseUrl(StringUtils.trimToNull(baseUrl));
        current.setModel(StringUtils.trimToNull(model));
        current.setResponseFormatEnabled(responseFormatEnabled ? 1 : 0);
        current.setMaxTokens(maxTokens);
        current.setGeminiBaseUrl(StringUtils.trimToNull(geminiBaseUrl));
        current.setGeminiModel(StringUtils.trimToNull(geminiModel));
        current.setTimeoutMs(timeoutMs);
        current.setAdminPrompt(adminPrompt);
        current.setResidentPrompt(residentPrompt);
        current.setRemark(StringUtils.trimToNull(request.getRemark()));
        current.setUpdateBy(principal.getUserId());
        sysAiConfigMapper.update(current);
    }

    @Override
    public AnalyticsAiRuntimeConfig resolveRuntimeConfig() {
        return mergeRuntimeConfig(sysAiConfigMapper.selectCurrent());
    }

    private SysAiConfig ensureCurrentConfig(Long operatorUserId) {
        SysAiConfig config = sysAiConfigMapper.selectCurrent();
        if (config != null) {
            return config;
        }
        SysAiConfig initConfig = new SysAiConfig();
        initConfig.setEnabled(aiProperties.isEnabled() ? 1 : 0);
        initConfig.setProvider(normalizeProvider(aiProperties.getProvider()));
        initConfig.setBaseUrl(defaultOpenAiBaseUrl(initConfig.getProvider()));
        initConfig.setModel(defaultOpenAiModel(initConfig.getProvider()));
        initConfig.setResponseFormatEnabled(aiProperties.isResponseFormatEnabled() ? 1 : 0);
        initConfig.setMaxTokens(aiProperties.resolveMaxTokens());
        initConfig.setGeminiBaseUrl(defaultGeminiBaseUrl());
        initConfig.setGeminiModel(defaultGeminiModel());
        initConfig.setTimeoutMs(resolveTimeoutMs(aiProperties.getTimeoutMs()));
        initConfig.setAdminPrompt(DEFAULT_ADMIN_PROMPT);
        initConfig.setResidentPrompt(DEFAULT_RESIDENT_PROMPT);
        initConfig.setCreateBy(operatorUserId);
        initConfig.setUpdateBy(operatorUserId);
        sysAiConfigMapper.insert(initConfig);
        return initConfig;
    }

    private AnalyticsAiRuntimeConfig mergeRuntimeConfig(SysAiConfig config) {
        String provider = normalizeProvider(firstText(config == null ? null : config.getProvider(), aiProperties.getProvider()));
        String apiKey = firstText(config == null ? null : config.getApiKey(), aiProperties.getApiKey());
        String apiKeySource = resolveApiKeySource(config);
        return AnalyticsAiRuntimeConfig.builder()
            .enabled(config == null || config.getEnabled() == null ? aiProperties.isEnabled() : config.getEnabled() == 1)
            .provider(provider)
            .apiKey(apiKey)
            .apiKeySource(apiKeySource)
            .baseUrl(firstText(config == null ? null : config.getBaseUrl(), aiProperties.getBaseUrl(), defaultOpenAiBaseUrl(provider)))
            .model(firstText(config == null ? null : config.getModel(), aiProperties.getModel(), defaultOpenAiModel(provider)))
            .responseFormatEnabled(config == null || config.getResponseFormatEnabled() == null
                ? aiProperties.isResponseFormatEnabled()
                : config.getResponseFormatEnabled() == 1)
            .maxTokens(config == null || config.getMaxTokens() == null ? aiProperties.resolveMaxTokens() : config.getMaxTokens())
            .geminiBaseUrl(firstText(config == null ? null : config.getGeminiBaseUrl(), aiProperties.getGeminiBaseUrl(), defaultGeminiBaseUrl()))
            .geminiModel(firstText(config == null ? null : config.getGeminiModel(), aiProperties.getGeminiModel(), defaultGeminiModel()))
            .timeoutMs(config == null || config.getTimeoutMs() == null ? resolveTimeoutMs(aiProperties.getTimeoutMs()) : config.getTimeoutMs())
            .adminPrompt(firstText(config == null ? null : config.getAdminPrompt(), DEFAULT_ADMIN_PROMPT))
            .residentPrompt(firstText(config == null ? null : config.getResidentPrompt(), DEFAULT_RESIDENT_PROMPT))
            .build();
    }

    private AnalyticsAiConfigVO toVO(SysAiConfig config, AnalyticsAiRuntimeConfig runtimeConfig) {
        String endpoint = runtimeConfig.isGeminiProvider()
            ? runtimeConfig.resolveGeminiBaseUrl()
            : runtimeConfig.resolveOpenAiChatEndpoint();
        return AnalyticsAiConfigVO.builder()
            .enabled(runtimeConfig.isEnabled())
            .provider(runtimeConfig.getProvider())
            .apiKeyMasked(maskSecret(runtimeConfig.getApiKey()))
            .apiKeyConfigured(runtimeConfig.hasApiKey())
            .apiKeySource(runtimeConfig.getApiKeySource())
            .baseUrl(runtimeConfig.getBaseUrl())
            .model(runtimeConfig.resolveOpenAiModel())
            .responseFormatEnabled(runtimeConfig.isResponseFormatEnabled())
            .maxTokens(runtimeConfig.resolveMaxTokens())
            .geminiBaseUrl(runtimeConfig.resolveGeminiBaseUrl())
            .geminiModel(runtimeConfig.resolveGeminiModel())
            .timeoutMs(runtimeConfig.getTimeoutMs())
            .endpoint(endpoint)
            .adminPrompt(runtimeConfig.getAdminPrompt())
            .residentPrompt(runtimeConfig.getResidentPrompt())
            .remark(config == null ? null : config.getRemark())
            .updateTime(config == null ? null : config.getUpdateTime())
            .build();
    }

    private void validateConfig(
        boolean enabled,
        String provider,
        String apiKey,
        String baseUrl,
        String model,
        String geminiBaseUrl,
        String geminiModel
    ) {
        if (!enabled) {
            return;
        }
        if (StringUtils.isBlank(firstText(apiKey, aiProperties.getApiKey()))) {
            throw new BizException(ErrorCode.BAD_REQUEST, "API key is required when AI generation is enabled");
        }
        if (PROVIDER_GEMINI.equals(provider)) {
            if (StringUtils.isAnyBlank(geminiBaseUrl, geminiModel)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "Gemini base URL and model are required");
            }
            return;
        }
        if (StringUtils.isAnyBlank(baseUrl, model)) {
            throw new BizException(ErrorCode.BAD_REQUEST, provider + " base URL and model are required");
        }
    }

    private String resolveApiKeySource(SysAiConfig config) {
        if (config != null && StringUtils.isNotBlank(config.getApiKey())) {
            return API_KEY_SOURCE_DATABASE;
        }
        if (aiProperties.hasApiKey()) {
            return API_KEY_SOURCE_ENV;
        }
        return API_KEY_SOURCE_NONE;
    }

    private boolean isEnabled(SysAiConfig config) {
        return config.getEnabled() == null ? aiProperties.isEnabled() : config.getEnabled() == 1;
    }

    private boolean isResponseFormatEnabled(SysAiConfig config) {
        return config.getResponseFormatEnabled() == null
            ? aiProperties.isResponseFormatEnabled()
            : config.getResponseFormatEnabled() == 1;
    }

    private Integer resolveMaxTokens(Integer value) {
        if (value == null || value < 512) {
            return aiProperties.resolveMaxTokens();
        }
        return value;
    }

    private Long resolveTimeoutMs(Long value) {
        if (value == null || value < 1000L) {
            return resolveTimeoutMs(aiProperties.getTimeoutMs());
        }
        return value;
    }

    private long resolveTimeoutMs(long value) {
        return Math.max(1000L, value);
    }

    private String resolveProviderText(String requestValue, String currentValue, String provider, String currentProvider, String fallback) {
        if (StringUtils.isNotBlank(requestValue)) {
            return requestValue.trim();
        }
        if (provider.equals(currentProvider) && StringUtils.isNotBlank(currentValue)) {
            return currentValue.trim();
        }
        return fallback;
    }

    private String resolvePrompt(String requestValue, String currentValue, String fallback) {
        if (requestValue != null) {
            return StringUtils.defaultIfBlank(requestValue.trim(), fallback);
        }
        return StringUtils.defaultIfBlank(currentValue, fallback);
    }

    private String firstText(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (StringUtils.isNotBlank(value)) {
                return value.trim();
            }
        }
        return null;
    }

    private String defaultOpenAiBaseUrl(String provider) {
        if (PROVIDER_OPENAI.equals(provider)) {
            return "https://api.openai.com/v1";
        }
        return "https://api.deepseek.com";
    }

    private String defaultOpenAiModel(String provider) {
        if (PROVIDER_OPENAI.equals(provider)) {
            return "gpt-4o-mini";
        }
        return "deepseek-v4-flash";
    }

    private String defaultGeminiBaseUrl() {
        return StringUtils.defaultIfBlank(aiProperties.getGeminiBaseUrl(), "https://generativelanguage.googleapis.com/v1beta");
    }

    private String defaultGeminiModel() {
        return StringUtils.defaultIfBlank(aiProperties.getGeminiModel(), "gemini-2.5-flash");
    }

    private String maskSecret(String secret) {
        if (StringUtils.isBlank(secret)) {
            return null;
        }
        if (secret.length() <= 8) {
            return "********";
        }
        return secret.substring(0, 4) + "****" + secret.substring(secret.length() - 4);
    }

    private String normalizeProviderForRequest(String value) {
        if (StringUtils.isBlank(value)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "provider is required");
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (PROVIDER_DEEPSEEK.equals(normalized) || PROVIDER_OPENAI.equals(normalized) || PROVIDER_GEMINI.equals(normalized)) {
            return normalized;
        }
        throw new BizException(ErrorCode.BAD_REQUEST, "Unsupported AI provider: " + value);
    }

    private String normalizeProvider(String value) {
        if (StringUtils.isBlank(value)) {
            return PROVIDER_DEEPSEEK;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (PROVIDER_GEMINI.equals(normalized)) {
            return PROVIDER_GEMINI;
        }
        if (PROVIDER_OPENAI.equals(normalized)) {
            return PROVIDER_OPENAI;
        }
        return PROVIDER_DEEPSEEK;
    }

    private LoginPrincipal assertSuperAdmin() {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        if (!principal.isSuperAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "Only super admin can operate AI configuration");
        }
        return principal;
    }
}
