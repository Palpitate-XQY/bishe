package xxqqyyy.community.modules.analytics.service;

import xxqqyyy.community.modules.analytics.dto.AnalyticsAiConfigUpdateRequest;
import xxqqyyy.community.modules.analytics.model.AnalyticsAiRuntimeConfig;
import xxqqyyy.community.modules.analytics.vo.AnalyticsAiConfigVO;

/**
 * AI configuration service.
 */
public interface AnalyticsAiConfigService {

    AnalyticsAiConfigVO currentForAdmin();

    void update(AnalyticsAiConfigUpdateRequest request);

    AnalyticsAiRuntimeConfig resolveRuntimeConfig();
}
