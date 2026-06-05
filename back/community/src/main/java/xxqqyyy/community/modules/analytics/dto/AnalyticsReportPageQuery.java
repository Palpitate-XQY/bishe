package xxqqyyy.community.modules.analytics.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * Analytics report page query.
 */
@Data
@Schema(description = "Analytics report page query")
public class AnalyticsReportPageQuery {

    @Min(value = 1, message = "current must be at least 1")
    @Schema(description = "Current page")
    private long current = 1;

    @Min(value = 1, message = "size must be at least 1")
    @Max(value = 100, message = "size must be at most 100")
    @Schema(description = "Page size")
    private long size = 10;

    @Schema(description = "Report period type: DAILY/WEEKLY")
    private String periodType = "DAILY";

    @Schema(description = "Target complex org id")
    private Long complexOrgId;
}

