package xxqqyyy.community.modules.analytics.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

/**
 * Hotspot topic insight item.
 */
@Data
@Builder
@Schema(description = "Analytics hotspot topic")
public class AnalyticsHotspotTopicVO {

    @Schema(description = "Topic keyword")
    private String topic;

    @Schema(description = "Topic heat score")
    private long heat;

    @Schema(description = "Risk level: LOW/MEDIUM/HIGH")
    private String riskLevel;

    @Schema(description = "Risk score, 0-100")
    private int riskScore;

    @Schema(description = "Notice mention count")
    private long noticeCount;

    @Schema(description = "Activity mention count")
    private long activityCount;

    @Schema(description = "Repair mention count")
    private long repairCount;

    @Schema(description = "Dominant source code")
    private String sourceType;

    @Schema(description = "Dominant source display name")
    private String sourceLabel;

    @Schema(description = "Insight summary")
    private String insight;

    @Schema(description = "Operation suggestion")
    private String suggestion;
}
