package xxqqyyy.community.modules.analytics.config;

import java.util.Locale;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * AI report client properties.
 */
@Data
@ConfigurationProperties(prefix = "community.ai")
public class CommunityAiProperties {

    /**
     * AI provider: DEEPSEEK, OPENAI or GEMINI.
     */
    private String provider = "DEEPSEEK";

    /**
     * Whether AI generation is enabled.
     */
    private boolean enabled = true;

    /**
     * OpenAI-compatible base URL.
     */
    private String baseUrl = "https://api.deepseek.com";

    /**
     * API key.
     */
    private String apiKey;

    /**
     * Chat model name.
     */
    private String model = "deepseek-v4-flash";

    /**
     * Whether to request strict JSON mode. Some compatible gateways do not support this parameter.
     */
    private boolean responseFormatEnabled = true;

    /**
     * Maximum generated tokens for JSON report output.
     */
    private int maxTokens = 4096;

    /**
     * Gemini API base URL.
     */
    private String geminiBaseUrl = "https://generativelanguage.googleapis.com/v1beta";

    /**
     * Gemini model name.
     */
    private String geminiModel = "gemini-2.5-flash";

    /**
     * Request timeout in milliseconds.
     */
    private long timeoutMs = 10000;

    public String getProvider() {
        return normalizeProvider(provider);
    }

    public boolean isOpenAiProvider() {
        return "OPENAI".equals(getProvider());
    }

    public boolean isDeepSeekProvider() {
        return "DEEPSEEK".equals(getProvider());
    }

    public boolean isOpenAiCompatibleProvider() {
        return isOpenAiProvider() || isDeepSeekProvider();
    }

    public boolean isGeminiProvider() {
        return "GEMINI".equals(getProvider());
    }

    public String resolveGeminiModel() {
        if (StringUtils.hasText(geminiModel)) {
            return normalizeGeminiModel(geminiModel);
        }
        if (StringUtils.hasText(model)) {
            return normalizeGeminiModel(model);
        }
        return "gemini-2.5-flash";
    }

    public String resolveOpenAiModel() {
        if (StringUtils.hasText(model)) {
            return model.trim();
        }
        return isDeepSeekProvider() ? "deepseek-v4-flash" : "gpt-4o-mini";
    }

    public String resolveOpenAiChatEndpoint() {
        String defaultBaseUrl = isDeepSeekProvider() ? "https://api.deepseek.com" : "https://api.openai.com/v1";
        String value = StringUtils.hasText(baseUrl) ? baseUrl.trim() : defaultBaseUrl;
        if (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        if (value.endsWith("/chat/completions")) {
            return value;
        }
        return value + "/chat/completions";
    }

    public int resolveMaxTokens() {
        return Math.max(512, maxTokens);
    }

    public String resolveGeminiBaseUrl() {
        String value = StringUtils.hasText(geminiBaseUrl) ? geminiBaseUrl.trim() : "";
        if (!StringUtils.hasText(value) && StringUtils.hasText(baseUrl)) {
            value = baseUrl.trim();
        }
        if (!StringUtils.hasText(value)) {
            value = "https://generativelanguage.googleapis.com/v1beta";
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    public boolean hasApiKey() {
        return StringUtils.hasText(apiKey);
    }

    private String normalizeProvider(String value) {
        if (!StringUtils.hasText(value)) {
            return "DEEPSEEK";
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if ("GEMINI".equals(normalized)) {
            return "GEMINI";
        }
        if ("OPENAI".equals(normalized)) {
            return "OPENAI";
        }
        return "DEEPSEEK";
    }

    private String normalizeGeminiModel(String value) {
        String normalized = value.trim();
        if (normalized.startsWith("models/")) {
            return normalized.substring("models/".length());
        }
        return normalized;
    }
}
