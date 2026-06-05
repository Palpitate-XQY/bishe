package xxqqyyy.community.modules.analytics.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import xxqqyyy.community.common.api.ApiResponse;
import xxqqyyy.community.common.api.PageResult;
import xxqqyyy.community.modules.analytics.dto.AnalyticsBatchGenerateRequest;
import xxqqyyy.community.modules.analytics.dto.AnalyticsGenerateRequest;
import xxqqyyy.community.modules.analytics.dto.AnalyticsReportPageQuery;
import xxqqyyy.community.modules.analytics.dto.AnalyticsReportUpdateRequest;
import xxqqyyy.community.modules.analytics.service.AnalyticsService;
import xxqqyyy.community.modules.analytics.vo.AnalyticsAiStatusVO;
import xxqqyyy.community.modules.analytics.vo.AnalyticsBatchGenerateResultVO;
import xxqqyyy.community.modules.analytics.vo.AnalyticsReportCoverageItemVO;
import xxqqyyy.community.modules.analytics.vo.AnalyticsReportVO;
import xxqqyyy.community.modules.analytics.vo.AnalyticsWordCloudVO;
import xxqqyyy.community.modules.log.annotation.OperationLog;

/**
 * Analytics controller.
 */
@Tag(name = "Analytics Center")
@RestController
@RequestMapping("/api/system/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @Operation(summary = "Get AI status")
    @GetMapping("/ai/status")
    @PreAuthorize("hasAuthority('analytics:report:view')")
    public ApiResponse<AnalyticsAiStatusVO> aiStatus() {
        return ApiResponse.success(analyticsService.getAiStatus());
    }

    @Operation(summary = "Get hotspot insight")
    @GetMapping("/wordcloud")
    @PreAuthorize("hasAuthority('analytics:wordcloud:view')")
    public ApiResponse<AnalyticsWordCloudVO> wordCloud(
        @RequestParam(value = "periodType", defaultValue = "DAILY") String periodType,
        @RequestParam(value = "anchorDate", required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate anchorDate,
        @RequestParam(value = "complexOrgId", required = false) Long complexOrgId
    ) {
        return ApiResponse.success(analyticsService.getWordCloud(periodType, anchorDate, complexOrgId));
    }

    @Operation(summary = "Get latest report")
    @GetMapping("/reports/latest")
    @PreAuthorize("hasAuthority('analytics:report:view')")
    public ApiResponse<AnalyticsReportVO> latest(
        @RequestParam(value = "periodType", defaultValue = "DAILY") String periodType,
        @RequestParam(value = "complexOrgId", required = false) Long complexOrgId
    ) {
        return ApiResponse.success(analyticsService.getLatestReport(periodType, complexOrgId));
    }

    @Operation(summary = "Get report by period date")
    @GetMapping("/reports/current")
    @PreAuthorize("hasAuthority('analytics:report:view')")
    public ApiResponse<AnalyticsReportVO> current(
        @RequestParam(value = "periodType", defaultValue = "DAILY") String periodType,
        @RequestParam(value = "anchorDate", required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate anchorDate,
        @RequestParam(value = "complexOrgId", required = false) Long complexOrgId
    ) {
        return ApiResponse.success(analyticsService.getReport(periodType, anchorDate, complexOrgId));
    }

    @Operation(summary = "Get report generation coverage")
    @GetMapping("/reports/coverage")
    @PreAuthorize("hasAuthority('analytics:report:view')")
    public ApiResponse<List<AnalyticsReportCoverageItemVO>> coverage(
        @RequestParam(value = "periodType", defaultValue = "DAILY") String periodType,
        @RequestParam(value = "anchorDate", required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate anchorDate
    ) {
        return ApiResponse.success(analyticsService.getReportCoverage(periodType, anchorDate));
    }

    @Operation(summary = "Page reports")
    @GetMapping("/reports/page")
    @PreAuthorize("hasAuthority('analytics:report:view')")
    public ApiResponse<PageResult<AnalyticsReportVO>> page(@Valid AnalyticsReportPageQuery query) {
        return ApiResponse.success(analyticsService.pageReports(query));
    }

    @Operation(summary = "Generate report manually")
    @PostMapping("/reports/generate")
    @PreAuthorize("hasAuthority('analytics:report:generate')")
    @OperationLog(module = "Analytics", type = "Generate Report")
    public ApiResponse<AnalyticsReportVO> generate(@Valid @RequestBody AnalyticsGenerateRequest request) {
        return ApiResponse.success(analyticsService.generateReport(request));
    }

    @Operation(summary = "Generate reports manually in batch")
    @PostMapping("/reports/generate/batch")
    @PreAuthorize("hasAuthority('analytics:report:generate')")
    @OperationLog(module = "Analytics", type = "Batch Generate Reports")
    public ApiResponse<AnalyticsBatchGenerateResultVO> generateBatch(@Valid @RequestBody AnalyticsBatchGenerateRequest request) {
        return ApiResponse.success(analyticsService.generateReportsBatch(request));
    }

    @Operation(summary = "Update report summary (super admin)")
    @PutMapping("/reports/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @OperationLog(module = "Analytics", type = "Update Report")
    public ApiResponse<AnalyticsReportVO> updateReport(
        @PathVariable("id") Long id,
        @Valid @RequestBody AnalyticsReportUpdateRequest request
    ) {
        return ApiResponse.success(analyticsService.updateReport(id, request));
    }

    @Operation(summary = "Delete report (super admin)")
    @DeleteMapping("/reports/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @OperationLog(module = "Analytics", type = "Delete Report")
    public ApiResponse<Void> deleteReport(@PathVariable("id") Long id) {
        analyticsService.deleteReport(id);
        return ApiResponse.success();
    }
}
