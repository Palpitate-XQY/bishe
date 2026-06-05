package xxqqyyy.community.modules.analytics.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

/**
 * Manual analytics report generation request.
 */
@Data
@Schema(description = "Manual analytics report generation request")
public class AnalyticsGenerateRequest {

    @Pattern(regexp = "^(DAILY|WEEKLY)$", message = "periodType only supports DAILY/WEEKLY")
    @Schema(description = "Report period type: DAILY/WEEKLY")
    private String periodType = "DAILY";

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    @Schema(description = "Anchor date, defaults to today when omitted")
    private LocalDate anchorDate;

    @Schema(description = "Whether to force regeneration")
    private Boolean force = Boolean.FALSE;

    @Schema(description = "Target complex org id")
    private Long complexOrgId;
}

