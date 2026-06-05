package xxqqyyy.community.modules.analytics.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Data;

/**
 * Analytics report generation coverage for one complex.
 */
@Data
@Builder
@Schema(description = "Analytics report generation coverage item")
public class AnalyticsReportCoverageItemVO {

    @Schema(description = "Complex org id")
    private Long complexOrgId;

    @Schema(description = "Complex org name")
    private String complexOrgName;

    @Schema(description = "Report period type")
    private String reportType;

    @Schema(description = "Report date")
    private LocalDate reportDate;

    @Schema(description = "Period start time")
    private LocalDateTime periodStart;

    @Schema(description = "Period end time")
    private LocalDateTime periodEnd;

    @Schema(description = "Whether the report has been generated")
    private Boolean generated;

    @Schema(description = "Report id when generated")
    private Long reportId;

    @Schema(description = "Report generation time")
    private LocalDateTime generatedAt;

    @Schema(description = "AI mode")
    private String aiMode;

    @Schema(description = "Report status")
    private String status;
}
