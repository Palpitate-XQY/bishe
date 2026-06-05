package xxqqyyy.community.modules.analytics.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Builder;
import lombok.Data;

/**
 * Hotspot insight view object.
 */
@Data
@Builder
@Schema(description = "Analytics hotspot insight")
public class AnalyticsWordCloudVO {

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

    @Schema(description = "Generated time")
    private LocalDateTime generatedAt;

    @Schema(description = "Hotspot insight summary")
    private String insightSummary;

    @Schema(description = "Overall risk level")
    private String overallRiskLevel;

    @Schema(description = "Hotspot topics")
    private List<AnalyticsHotspotTopicVO> hotspots;

    @Schema(description = "Source composition")
    private List<AnalyticsHotspotSourceVO> sourceStats;

    @Schema(description = "Word cloud items")
    private List<WordCloudItemVO> items;
}
