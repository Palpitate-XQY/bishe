package xxqqyyy.community.modules.analytics.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * AI configuration update request.
 */
@Data
@Schema(description = "AI configuration update request")
public class AnalyticsAiConfigUpdateRequest {

    @Schema(description = "Whether AI generation is enabled")
    private Boolean enabled;

    @NotBlank(message = "provider is required")
    @Schema(description = "Provider: DEEPSEEK/OPENAI/GEMINI", requiredMode = Schema.RequiredMode.REQUIRED)
    private String provider;

    @Schema(description = "API key. Empty value keeps the existing key")
    private String apiKey;

    @Schema(description = "OpenAI-compatible base URL")
    private String baseUrl;

    @Schema(description = "OpenAI-compatible model name")
    private String model;

    @Schema(description = "Whether response_format json_object is enabled")
    private Boolean responseFormatEnabled;

    @Min(value = 512, message = "maxTokens must be at least 512")
    @Max(value = 32768, message = "maxTokens must be at most 32768")
    @Schema(description = "Maximum generated tokens")
    private Integer maxTokens;

    @Schema(description = "Gemini API base URL")
    private String geminiBaseUrl;

    @Schema(description = "Gemini model name")
    private String geminiModel;

    @Min(value = 1000, message = "timeoutMs must be at least 1000")
    @Max(value = 120000, message = "timeoutMs must be at most 120000")
    @Schema(description = "Request timeout in milliseconds")
    private Long timeoutMs;

    @Schema(description = "Prompt for admin report")
    private String adminPrompt;

    @Schema(description = "Prompt for resident report")
    private String residentPrompt;

    @Schema(description = "Remark")
    private String remark;
}
