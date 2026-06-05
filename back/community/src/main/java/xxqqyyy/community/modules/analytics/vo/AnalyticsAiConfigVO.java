package xxqqyyy.community.modules.analytics.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Data;

/**
 * AI configuration for super admin.
 */
@Data
@Builder
@Schema(description = "AI configuration")
public class AnalyticsAiConfigVO {

    @Schema(description = "Whether AI generation is enabled")
    private Boolean enabled;

    @Schema(description = "Provider: DEEPSEEK/OPENAI/GEMINI")
    private String provider;

    @Schema(description = "Masked API key")
    private String apiKeyMasked;

    @Schema(description = "Whether API key is configured from DB or environment")
    private Boolean apiKeyConfigured;

    @Schema(description = "API key source: DATABASE/ENV/NONE")
    private String apiKeySource;

    @Schema(description = "OpenAI-compatible base URL")
    private String baseUrl;

    @Schema(description = "OpenAI-compatible model name")
    private String model;

    @Schema(description = "Whether response_format json_object is enabled")
    private Boolean responseFormatEnabled;

    @Schema(description = "Maximum generated tokens")
    private Integer maxTokens;

    @Schema(description = "Gemini API base URL")
    private String geminiBaseUrl;

    @Schema(description = "Gemini model name")
    private String geminiModel;

    @Schema(description = "Request timeout in milliseconds")
    private Long timeoutMs;

    @Schema(description = "Resolved endpoint")
    private String endpoint;

    @Schema(description = "Prompt for admin report")
    private String adminPrompt;

    @Schema(description = "Prompt for resident report")
    private String residentPrompt;

    @Schema(description = "Remark")
    private String remark;

    @Schema(description = "Update time")
    private LocalDateTime updateTime;
}
