package xxqqyyy.community.modules.analytics.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

/**
 * AI report client status.
 */
@Data
@Builder
@Schema(description = "AI report client status")
public class AnalyticsAiStatusVO {

    @Schema(description = "Whether AI generation is enabled")
    private Boolean enabled;

    @Schema(description = "Provider: DEEPSEEK/OPENAI/GEMINI")
    private String provider;

    @Schema(description = "Whether current provider has a usable configuration")
    private Boolean configured;

    @Schema(description = "Current base URL or endpoint")
    private String endpoint;

    @Schema(description = "Current model")
    private String model;

    @Schema(description = "Whether OpenAI response_format json mode is enabled")
    private Boolean responseFormatEnabled;

    @Schema(description = "Human-readable status message")
    private String message;
}
