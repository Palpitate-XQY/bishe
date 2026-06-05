package xxqqyyy.community.modules.analytics.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xxqqyyy.community.common.api.ApiResponse;
import xxqqyyy.community.modules.analytics.dto.AnalyticsAiConfigUpdateRequest;
import xxqqyyy.community.modules.analytics.service.AnalyticsAiConfigService;
import xxqqyyy.community.modules.analytics.vo.AnalyticsAiConfigVO;
import xxqqyyy.community.modules.log.annotation.OperationLog;

/**
 * AI configuration controller.
 */
@Tag(name = "Analytics AI Configuration")
@RestController
@RequestMapping("/api/system/analytics/ai/config")
@RequiredArgsConstructor
public class AnalyticsAiConfigController {

    private final AnalyticsAiConfigService analyticsAiConfigService;

    @Operation(summary = "Get AI configuration for super admin")
    @GetMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<AnalyticsAiConfigVO> current() {
        return ApiResponse.success(analyticsAiConfigService.currentForAdmin());
    }

    @Operation(summary = "Update AI configuration for super admin")
    @PutMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @OperationLog(module = "Analytics AI Config", type = "Update")
    public ApiResponse<Void> update(@Valid @RequestBody AnalyticsAiConfigUpdateRequest request) {
        analyticsAiConfigService.update(request);
        return ApiResponse.success();
    }
}
