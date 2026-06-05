package xxqqyyy.community.modules.analytics.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Builder;
import lombok.Data;

/**
 * Batch analytics report generation result.
 */
@Data
@Builder
@Schema(description = "Batch analytics report generation result")
public class AnalyticsBatchGenerateResultVO {

    @Schema(description = "Report period type")
    private String reportType;

    @Schema(description = "Report date")
    private LocalDate reportDate;

    @Schema(description = "Period start time")
    private LocalDateTime periodStart;

    @Schema(description = "Period end time")
    private LocalDateTime periodEnd;

    @Schema(description = "Requested complex count")
    private Integer requestedCount;

    @Schema(description = "Success count")
    private Integer successCount;

    @Schema(description = "Failed count")
    private Integer failedCount;

    @Schema(description = "Generated reports")
    private List<AnalyticsReportVO> reports;

    @Schema(description = "Generation failures")
    private List<Failure> failures;

    @Data
    @Builder
    @Schema(description = "Batch generation failure")
    public static class Failure {

        @Schema(description = "Complex org id")
        private Long complexOrgId;

        @Schema(description = "Complex org name")
        private String complexOrgName;

        @Schema(description = "Failure message")
        private String message;
    }
}
