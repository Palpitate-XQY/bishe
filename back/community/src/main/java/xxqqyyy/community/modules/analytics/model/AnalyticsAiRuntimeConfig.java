package xxqqyyy.community.modules.analytics.model;

import java.util.Locale;
import lombok.Builder;
import lombok.Data;
import org.springframework.util.StringUtils;

/**
 * Merged AI configuration used by report generators.
 */
@Data
@Builder
public class AnalyticsAiRuntimeConfig {

    private boolean enabled;

    private String provider;

    private String apiKey;

    private String apiKeySource;

    private String baseUrl;

    private String model;

    private boolean responseFormatEnabled;

    private int maxTokens;

    private String geminiBaseUrl;

    private String geminiModel;

    private long timeoutMs;

    private String adminPrompt;

    private String residentPrompt;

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

    public boolean hasApiKey() {
        return StringUtils.hasText(apiKey);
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

    public String resolveGeminiModel() {
        if (StringUtils.hasText(geminiModel)) {
            return normalizeGeminiModel(geminiModel);
        }
        if (StringUtils.hasText(model)) {
            return normalizeGeminiModel(model);
        }
        return "gemini-2.5-flash";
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
