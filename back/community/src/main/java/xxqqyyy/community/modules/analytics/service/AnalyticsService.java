package xxqqyyy.community.modules.analytics.service;

import java.time.LocalDate;
import java.util.List;
import xxqqyyy.community.common.api.PageResult;
import xxqqyyy.community.modules.analytics.dto.AnalyticsBatchGenerateRequest;
import xxqqyyy.community.modules.analytics.dto.AnalyticsGenerateRequest;
import xxqqyyy.community.modules.analytics.dto.AnalyticsReportPageQuery;
import xxqqyyy.community.modules.analytics.dto.AnalyticsReportUpdateRequest;
import xxqqyyy.community.modules.analytics.vo.AnalyticsAiStatusVO;
import xxqqyyy.community.modules.analytics.vo.AnalyticsBatchGenerateResultVO;
import xxqqyyy.community.modules.analytics.vo.AnalyticsReportCoverageItemVO;
import xxqqyyy.community.modules.analytics.vo.AnalyticsReportVO;
import xxqqyyy.community.modules.analytics.vo.AnalyticsWordCloudVO;

/**
 * Analytics service.
 */
public interface AnalyticsService {

    AnalyticsAiStatusVO getAiStatus();

    AnalyticsWordCloudVO getWordCloud(String periodType, LocalDate anchorDate, Long complexOrgId);

    AnalyticsReportVO getLatestReport(String periodType, Long complexOrgId);

    AnalyticsReportVO getReport(String periodType, LocalDate anchorDate, Long complexOrgId);

    List<AnalyticsReportCoverageItemVO> getReportCoverage(String periodType, LocalDate anchorDate);

    PageResult<AnalyticsReportVO> pageReports(AnalyticsReportPageQuery query);

    AnalyticsReportVO generateReport(AnalyticsGenerateRequest request);

    AnalyticsBatchGenerateResultVO generateReportsBatch(AnalyticsBatchGenerateRequest request);

    AnalyticsReportVO updateReport(Long reportId, AnalyticsReportUpdateRequest request);

    void deleteReport(Long reportId);

    void generateTemplateReports(String periodType, LocalDate anchorDate);
}
