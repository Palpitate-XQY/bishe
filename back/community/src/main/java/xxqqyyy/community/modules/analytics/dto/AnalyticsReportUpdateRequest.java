package xxqqyyy.community.modules.analytics.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Super admin report update request.
 */
@Data
@Schema(description = "Super admin report update request")
public class AnalyticsReportUpdateRequest {

    @NotBlank(message = "summaryMarkdown cannot be empty")
    @Schema(description = "Report summary markdown")
    private String summaryMarkdown;

    @NotBlank(message = "residentSummaryMarkdown cannot be empty")
    @Schema(description = "Resident report summary markdown")
    private String residentSummaryMarkdown;

    @Size(max = 32, message = "status length must be <= 32")
    @Schema(description = "Optional report status")
    private String status;
}

