package xxqqyyy.community.modules.analytics.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

/**
 * Hotspot source composition item.
 */
@Data
@Builder
@Schema(description = "Analytics hotspot source composition")
public class AnalyticsHotspotSourceVO {

    @Schema(description = "Source code")
    private String source;

    @Schema(description = "Source display name")
    private String sourceName;

    @Schema(description = "Mention count")
    private long count;

    @Schema(description = "Ratio in all mentions")
    private double ratio;
}
