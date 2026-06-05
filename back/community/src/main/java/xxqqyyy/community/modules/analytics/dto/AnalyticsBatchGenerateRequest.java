package xxqqyyy.community.modules.analytics.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;
import java.util.List;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

/**
 * Batch analytics report generation request.
 */
@Data
@Schema(description = "Batch analytics report generation request")
public class AnalyticsBatchGenerateRequest {

    @Pattern(regexp = "^(DAILY|WEEKLY)$", message = "periodType only supports DAILY/WEEKLY")
    @Schema(description = "Report period type: DAILY/WEEKLY")
    private String periodType = "DAILY";

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    @Schema(description = "Anchor date, defaults to today when omitted")
    private LocalDate anchorDate;

    @Schema(description = "Whether to force regeneration")
    private Boolean force = Boolean.FALSE;

    @Schema(description = "Target complex org ids. Empty means all accessible complexes")
    private List<Long> complexOrgIds;
}
