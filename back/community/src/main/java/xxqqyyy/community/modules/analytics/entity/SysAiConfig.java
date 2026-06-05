package xxqqyyy.community.modules.analytics.entity;

import lombok.Data;
import lombok.EqualsAndHashCode;
import xxqqyyy.community.common.model.BaseAuditEntity;

/**
 * AI provider configuration.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SysAiConfig extends BaseAuditEntity {

    private Integer enabled;

    private String provider;

    private String apiKey;

    private String baseUrl;

    private String model;

    private Integer responseFormatEnabled;

    private Integer maxTokens;

    private String geminiBaseUrl;

    private String geminiModel;

    private Long timeoutMs;

    private String adminPrompt;

    private String residentPrompt;

    private String remark;
}
