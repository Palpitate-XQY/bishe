package xxqqyyy.community.modules.analytics.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import lombok.Builder;
import lombok.Data;

/**
 * Analytics report view object.
 */
@Data
@Builder
@Schema(description = "Analytics report")
public class AnalyticsReportVO {

    @Schema(description = "Report id")
    private Long id;

    @Schema(description = "Report period type")
    private String reportType;

    @Schema(description = "Report date")
    private LocalDate reportDate;

    @Schema(description = "Scope kind")
    private String scopeKind;

    @Schema(description = "Scope key")
    private String scopeKey;

    @Schema(description = "Complex org id")
    private Long complexOrgId;

    @Schema(description = "Complex org name")
    private String complexOrgName;

    @Schema(description = "Period start time")
    private LocalDateTime periodStart;

    @Schema(description = "Period end time")
    private LocalDateTime periodEnd;

    @Schema(description = "Metrics payload")
    private Map<String, Object> metrics;

    @Schema(description = "Summary markdown")
    private String summaryMarkdown;

    @Schema(description = "Resident summary markdown")
    private String residentSummaryMarkdown;

    @Schema(description = "Summary html")
    private String summaryHtml;

    @Schema(description = "Resident summary html")
    private String residentSummaryHtml;

    @Schema(description = "AI mode")
    private String aiMode;

    @Schema(description = "Model name")
    private String modelName;

    @Schema(description = "Report status")
    private String status;

    @Schema(description = "Generated time")
    private LocalDateTime generatedAt;
}

