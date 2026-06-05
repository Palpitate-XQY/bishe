package xxqqyyy.community.modules.analytics.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.huaban.analysis.jieba.JiebaSegmenter;
import com.huaban.analysis.jieba.JiebaSegmenter.SegMode;
import com.huaban.analysis.jieba.SegToken;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import xxqqyyy.community.common.api.PageResult;
import xxqqyyy.community.common.enums.ErrorCode;
import xxqqyyy.community.common.exception.BizException;
import xxqqyyy.community.common.util.MarkdownRenderService;
import xxqqyyy.community.modules.activity.mapper.BizActivityMapper;
import xxqqyyy.community.modules.analytics.config.AnalyticsProperties;
import xxqqyyy.community.modules.analytics.dto.AnalyticsBatchGenerateRequest;
import xxqqyyy.community.modules.analytics.dto.AnalyticsGenerateRequest;
import xxqqyyy.community.modules.analytics.dto.AnalyticsReportPageQuery;
import xxqqyyy.community.modules.analytics.dto.AnalyticsReportUpdateRequest;
import xxqqyyy.community.modules.analytics.entity.BizAnalyticsReport;
import xxqqyyy.community.modules.analytics.enums.AnalyticsReportTypeEnum;
import xxqqyyy.community.modules.analytics.enums.AnalyticsScopeKindEnum;
import xxqqyyy.community.modules.analytics.mapper.BizAnalyticsReportMapper;
import xxqqyyy.community.modules.analytics.model.AiReportRequest;
import xxqqyyy.community.modules.analytics.model.AiReportResult;
import xxqqyyy.community.modules.analytics.model.AnalyticsPeriodWindow;
import xxqqyyy.community.modules.analytics.model.AnalyticsAiRuntimeConfig;
import xxqqyyy.community.modules.analytics.model.AnalyticsScopeContext;
import xxqqyyy.community.modules.analytics.service.AnalyticsAiConfigService;
import xxqqyyy.community.modules.analytics.service.AnalyticsService;
import xxqqyyy.community.modules.analytics.vo.AnalyticsAiStatusVO;
import xxqqyyy.community.modules.analytics.vo.AnalyticsBatchGenerateResultVO;
import xxqqyyy.community.modules.analytics.vo.AnalyticsHotspotSourceVO;
import xxqqyyy.community.modules.analytics.vo.AnalyticsHotspotTopicVO;
import xxqqyyy.community.modules.analytics.vo.AnalyticsReportCoverageItemVO;
import xxqqyyy.community.modules.analytics.vo.AnalyticsReportVO;
import xxqqyyy.community.modules.analytics.vo.AnalyticsWordCloudVO;
import xxqqyyy.community.modules.analytics.vo.WordCloudItemVO;
import xxqqyyy.community.modules.notice.mapper.BizNoticeMapper;
import xxqqyyy.community.modules.org.dto.OrgQuery;
import xxqqyyy.community.modules.org.entity.BizComplexPropertyRel;
import xxqqyyy.community.modules.org.entity.SysOrg;
import xxqqyyy.community.modules.org.enums.OrgTypeEnum;
import xxqqyyy.community.modules.org.mapper.BizComplexPropertyRelMapper;
import xxqqyyy.community.modules.org.mapper.SysOrgMapper;
import xxqqyyy.community.modules.repair.mapper.BizRepairOrderLogMapper;
import xxqqyyy.community.modules.repair.mapper.BizRepairOrderMapper;
import xxqqyyy.community.modules.system.model.DataScopeResult;
import xxqqyyy.community.modules.system.service.DataScopeService;
import xxqqyyy.community.security.SecurityContextHelper;
import xxqqyyy.community.security.model.LoginPrincipal;

@Slf4j
@Service
@RequiredArgsConstructor
public class AnalyticsServiceImpl implements AnalyticsService {

    private static final String DEFAULT_REPORT_STATUS = "SUCCESS";
    private static final String DAILY = AnalyticsReportTypeEnum.DAILY.getCode();
    private static final String WEEKLY = AnalyticsReportTypeEnum.WEEKLY.getCode();
    private static final String COMPLEX_SCOPE_KIND = AnalyticsScopeKindEnum.COMPLEX.getCode();
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int HOTSPOT_TOPIC_LIMIT = 8;
    private static final String SOURCE_NOTICE = "NOTICE";
    private static final String SOURCE_ACTIVITY = "ACTIVITY";
    private static final String SOURCE_REPAIR = "REPAIR";
    private static final Set<String> RISK_WORDS = Set.of(
        "电梯", "漏水", "停水", "停电", "消防", "安全", "故障", "投诉", "噪音", "积水",
        "堵塞", "破损", "异味", "门禁", "停车", "高空", "燃气", "维修", "报修", "催办"
    );
    private static final Set<String> STOP_WORDS = Set.of(
        "the", "and", "for", "with", "from", "that", "this", "is", "are", "was", "were", "to", "of", "in", "on",
        "a", "an", "or", "at", "by", "as", "be", "it"
    );

    private final BizAnalyticsReportMapper bizAnalyticsReportMapper;
    private final BizNoticeMapper bizNoticeMapper;
    private final BizActivityMapper bizActivityMapper;
    private final BizRepairOrderMapper bizRepairOrderMapper;
    private final BizRepairOrderLogMapper bizRepairOrderLogMapper;
    private final SysOrgMapper sysOrgMapper;
    private final BizComplexPropertyRelMapper bizComplexPropertyRelMapper;
    private final DataScopeService dataScopeService;
    private final AnalyticsProperties analyticsProperties;
    private final AnalyticsAiConfigService analyticsAiConfigService;
    private final GeminiReportClient geminiReportClient;
    private final OpenAiCompatibleReportClient openAiCompatibleReportClient;
    private final FallbackRuleReportGenerator fallbackRuleReportGenerator;
    private final MarkdownRenderService markdownRenderService;
    private final ObjectMapper objectMapper;

    private final JiebaSegmenter jiebaSegmenter = new JiebaSegmenter();

    @Override
    public AnalyticsAiStatusVO getAiStatus() {
        AnalyticsAiRuntimeConfig aiConfig = analyticsAiConfigService.resolveRuntimeConfig();
        String provider = aiConfig.getProvider();
        boolean gemini = aiConfig.isGeminiProvider();
        boolean configured = gemini ? geminiReportClient.isEnabled() : openAiCompatibleReportClient.isEnabled();
        String endpoint = gemini ? aiConfig.resolveGeminiBaseUrl() : aiConfig.resolveOpenAiChatEndpoint();
        String model = gemini ? aiConfig.resolveGeminiModel() : aiConfig.resolveOpenAiModel();
        String message = buildAiStatusMessage(aiConfig, configured);
        return AnalyticsAiStatusVO.builder()
            .enabled(aiConfig.isEnabled())
            .provider(provider)
            .configured(configured)
            .endpoint(endpoint)
            .model(model)
            .responseFormatEnabled(aiConfig.isResponseFormatEnabled())
            .message(message)
            .build();
    }

    @Override
    public AnalyticsWordCloudVO getWordCloud(String periodType, LocalDate anchorDate, Long complexOrgId) {
        assertEnabled();
        String reportType = normalizeReportType(periodType);
        LocalDate safeAnchorDate = anchorDate == null ? LocalDate.now(resolveZoneId()) : anchorDate;
        AnalyticsScopeContext scope = resolveReadableComplexScope(complexOrgId);
        AnalyticsPeriodWindow periodWindow = buildPeriodWindow(reportType, safeAnchorDate);
        BizAnalyticsReport report = bizAnalyticsReportMapper.selectByUnique(
            periodWindow.getReportType(),
            periodWindow.getReportDate(),
            scope.getScopeKey()
        );
        if (report == null) {
            return emptyWordCloudVO(periodWindow, scope);
        }
        return toWordCloudVO(report, scope, periodWindow);
    }

    @Override
    public AnalyticsReportVO getLatestReport(String periodType, Long complexOrgId) {
        assertEnabled();
        String reportType = normalizeReportType(periodType);
        AnalyticsScopeContext scope = resolveReadableComplexScope(complexOrgId);
        BizAnalyticsReport latest = bizAnalyticsReportMapper.selectLatest(reportType, scope.getScopeKey());
        if (latest == null) return null;
        return toReportVO(latest, scope.getComplexOrgName());
    }

    @Override
    public AnalyticsReportVO getReport(String periodType, LocalDate anchorDate, Long complexOrgId) {
        assertEnabled();
        String reportType = normalizeReportType(periodType);
        LocalDate safeAnchorDate = anchorDate == null ? LocalDate.now(resolveZoneId()) : anchorDate;
        AnalyticsScopeContext scope = resolveReadableComplexScope(complexOrgId);
        AnalyticsPeriodWindow periodWindow = buildPeriodWindow(reportType, safeAnchorDate);
        BizAnalyticsReport report = bizAnalyticsReportMapper.selectByUnique(
            periodWindow.getReportType(),
            periodWindow.getReportDate(),
            scope.getScopeKey()
        );
        return report == null ? null : toReportVO(report, scope.getComplexOrgName());
    }

    @Override
    public List<AnalyticsReportCoverageItemVO> getReportCoverage(String periodType, LocalDate anchorDate) {
        assertEnabled();
        String reportType = normalizeReportType(periodType);
        LocalDate safeAnchorDate = anchorDate == null ? LocalDate.now(resolveZoneId()) : anchorDate;
        AnalyticsPeriodWindow periodWindow = buildPeriodWindow(reportType, safeAnchorDate);
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        List<AnalyticsScopeContext> scopes = resolveAccessibleComplexScopes(principal);
        return scopes.stream()
            .map(scope -> {
                BizAnalyticsReport report = bizAnalyticsReportMapper.selectByUnique(
                    periodWindow.getReportType(),
                    periodWindow.getReportDate(),
                    scope.getScopeKey()
                );
                return toCoverageItem(periodWindow, scope, report);
            })
            .toList();
    }

    @Override
    public PageResult<AnalyticsReportVO> pageReports(AnalyticsReportPageQuery query) {
        assertEnabled();
        String reportType = normalizeReportType(query == null ? null : query.getPeriodType());
        long current = query == null || query.getCurrent() < 1 ? 1L : query.getCurrent();
        long size = query == null || query.getSize() < 1 ? DEFAULT_PAGE_SIZE : Math.min(100, query.getSize());
        Long complexOrgId = query == null ? null : query.getComplexOrgId();
        AnalyticsScopeContext scope = resolveReadableComplexScope(complexOrgId);
        long total = bizAnalyticsReportMapper.countPage(reportType, scope.getScopeKey());
        if (total == 0) {
            return PageResult.empty(current, size);
        }
        long offset = (current - 1) * size;
        List<BizAnalyticsReport> reportEntities = bizAnalyticsReportMapper.selectPage(reportType, scope.getScopeKey(), offset, size);
        Map<Long, String> complexNameMap = loadComplexNameMap(reportEntities);
        List<AnalyticsReportVO> records = reportEntities.stream()
            .map(report -> toReportVO(report, complexNameMap.get(parseComplexOrgIdFromScopeKey(report.getScopeKey()))))
            .toList();
        return PageResult.<AnalyticsReportVO>builder()
            .records(records)
            .total(total)
            .current(current)
            .size(size)
            .build();
    }

    @Override
    public AnalyticsReportVO generateReport(AnalyticsGenerateRequest request) {
        assertEnabled();
        assertCanGenerate();
        String reportType = normalizeReportType(request == null ? null : request.getPeriodType());
        LocalDate anchorDate = request == null || request.getAnchorDate() == null
            ? LocalDate.now(resolveZoneId())
            : request.getAnchorDate();
        boolean force = request != null && Boolean.TRUE.equals(request.getForce());
        Long complexOrgId = request == null ? null : request.getComplexOrgId();
        if (complexOrgId == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "complexOrgId is required for manual generation");
        }
        AnalyticsScopeContext scope = resolveReadableComplexScope(complexOrgId);
        BizAnalyticsReport report = loadOrGenerate(reportType, anchorDate, scope, force);
        return toReportVO(report, scope.getComplexOrgName());
    }

    @Override
    public AnalyticsBatchGenerateResultVO generateReportsBatch(AnalyticsBatchGenerateRequest request) {
        assertEnabled();
        assertCanGenerate();
        String reportType = normalizeReportType(request == null ? null : request.getPeriodType());
        LocalDate anchorDate = request == null || request.getAnchorDate() == null
            ? LocalDate.now(resolveZoneId())
            : request.getAnchorDate();
        boolean force = request != null && Boolean.TRUE.equals(request.getForce());
        AnalyticsPeriodWindow periodWindow = buildPeriodWindow(reportType, anchorDate);
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        Set<Long> accessibleComplexIds = resolveAccessibleComplexIds(principal);
        if (CollectionUtils.isEmpty(accessibleComplexIds)) {
            throw new BizException(ErrorCode.DATA_SCOPE_DENIED, "No complex in current data scope");
        }

        List<Long> requestedComplexIds = normalizeRequestedComplexIds(request == null ? null : request.getComplexOrgIds(), accessibleComplexIds);
        List<AnalyticsReportVO> reports = new ArrayList<>();
        List<AnalyticsBatchGenerateResultVO.Failure> failures = new ArrayList<>();
        for (Long complexOrgId : requestedComplexIds) {
            String complexOrgName = resolveComplexName(complexOrgId);
            if (!accessibleComplexIds.contains(complexOrgId)) {
                failures.add(AnalyticsBatchGenerateResultVO.Failure.builder()
                    .complexOrgId(complexOrgId)
                    .complexOrgName(complexOrgName)
                    .message("complexOrgId out of data scope")
                    .build());
                continue;
            }
            try {
                AnalyticsScopeContext scope = buildComplexScopeContext(principal.getUserId(), complexOrgId);
                BizAnalyticsReport report = loadOrGenerate(reportType, anchorDate, scope, force);
                reports.add(toReportVO(report, scope.getComplexOrgName()));
            } catch (Exception ex) {
                failures.add(AnalyticsBatchGenerateResultVO.Failure.builder()
                    .complexOrgId(complexOrgId)
                    .complexOrgName(complexOrgName)
                    .message(ex.getMessage())
                    .build());
            }
        }
        return AnalyticsBatchGenerateResultVO.builder()
            .reportType(periodWindow.getReportType())
            .reportDate(periodWindow.getReportDate())
            .periodStart(periodWindow.getStartTime())
            .periodEnd(periodWindow.getEndTime())
            .requestedCount(requestedComplexIds.size())
            .successCount(reports.size())
            .failedCount(failures.size())
            .reports(reports)
            .failures(failures)
            .build();
    }

    @Override
    public AnalyticsReportVO updateReport(Long reportId, AnalyticsReportUpdateRequest request) {
        assertEnabled();
        assertSuperAdmin();
        BizAnalyticsReport existing = bizAnalyticsReportMapper.selectById(reportId);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "Report not found");
        }
        int updated = bizAnalyticsReportMapper.updateSummaryById(reportId, request.getSummaryMarkdown(), request.getResidentSummaryMarkdown(), request.getStatus());
        if (updated <= 0) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "Update report failed");
        }
        BizAnalyticsReport latest = bizAnalyticsReportMapper.selectById(reportId);
        return toReportVO(latest, resolveComplexName(parseComplexOrgIdFromScopeKey(latest.getScopeKey())));
    }

    @Override
    public void deleteReport(Long reportId) {
        assertEnabled();
        assertSuperAdmin();
        int deleted = bizAnalyticsReportMapper.deleteById(reportId);
        if (deleted <= 0) {
            throw new BizException(ErrorCode.NOT_FOUND, "Report not found");
        }
    }

    @Override
    public void generateTemplateReports(String periodType, LocalDate anchorDate) {
        if (!analyticsProperties.isEnabled()) {
            return;
        }
        String reportType = normalizeReportType(periodType);
        LocalDate safeAnchorDate = anchorDate == null ? LocalDate.now(resolveZoneId()) : anchorDate;
        List<AnalyticsScopeContext> contexts = resolveTemplateComplexScopes();
        for (AnalyticsScopeContext context : contexts) {
            try {
                loadOrGenerate(reportType, safeAnchorDate, context, false);
            } catch (Exception ex) {
                log.warn("Generate analytics report failed. reportType={}, anchorDate={}, scopeKey={}, reason={}",
                    reportType, safeAnchorDate, context.getScopeKey(), ex.getMessage());
            }
        }
    }

    private BizAnalyticsReport loadOrGenerate(String reportType, LocalDate anchorDate, AnalyticsScopeContext scope, boolean force) {
        AnalyticsPeriodWindow periodWindow = buildPeriodWindow(reportType, anchorDate);
        if (!force) {
            BizAnalyticsReport existing = bizAnalyticsReportMapper.selectByUnique(
                periodWindow.getReportType(),
                periodWindow.getReportDate(),
                scope.getScopeKey()
            );
            if (existing != null) {
                return existing;
            }
        }
        generateAndSave(periodWindow, scope);
        BizAnalyticsReport generated = bizAnalyticsReportMapper.selectByUnique(
            periodWindow.getReportType(),
            periodWindow.getReportDate(),
            scope.getScopeKey()
        );
        if (generated == null) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "Generate analytics report failed");
        }
        return generated;
    }

    private void generateAndSave(AnalyticsPeriodWindow periodWindow, AnalyticsScopeContext scope) {
        MetricSnapshot currentMetrics = aggregateMetrics(periodWindow.getStartTime(), periodWindow.getEndTime(), scope);
        MetricSnapshot previousMetrics = aggregateMetrics(periodWindow.getPreviousStartTime(), periodWindow.getPreviousEndTime(), scope);
        Map<String, Object> metrics = mergeMetrics(periodWindow, scope, currentMetrics, previousMetrics);
        List<WordCloudItemVO> wordCloudItems = buildWordCloudItems(periodWindow, scope);
        AiReportResult aiResult = generateSummary(periodWindow, scope, metrics, wordCloudItems);

        BizAnalyticsReport report = new BizAnalyticsReport();
        report.setReportType(periodWindow.getReportType());
        report.setReportDate(periodWindow.getReportDate());
        report.setScopeKey(scope.getScopeKey());
        report.setScopeKind(scope.getScopeKind());
        report.setPeriodStart(periodWindow.getStartTime());
        report.setPeriodEnd(periodWindow.getEndTime());
        report.setMetricsJson(writeJson(metrics));
        report.setWordcloudJson(writeJson(wordCloudItems));
        report.setSummaryMarkdown(aiResult.getMarkdown());
        report.setResidentSummaryMarkdown(aiResult.getResidentMarkdown());
        report.setAiMode(aiResult.getAiMode());
        report.setModelName(aiResult.getModelName());
        report.setStatus(DEFAULT_REPORT_STATUS);
        report.setGeneratedAt(LocalDateTime.now(resolveZoneId()));
        bizAnalyticsReportMapper.upsert(report);
    }

    private AiReportResult generateSummary(
        AnalyticsPeriodWindow periodWindow,
        AnalyticsScopeContext scope,
        Map<String, Object> metrics,
        List<WordCloudItemVO> words
    ) {
        List<AiReportRequest.WordFrequency> topWords = words.stream()
            .map(item -> AiReportRequest.WordFrequency.builder().word(item.getWord()).weight(item.getWeight()).build())
            .toList();
        AiReportRequest request = AiReportRequest.builder()
            .reportType(periodWindow.getReportType())
            .scopeKind(scope.getScopeKind())
            .periodStart(periodWindow.getStartTime())
            .periodEnd(periodWindow.getEndTime())
            .metrics(metrics)
            .topWords(topWords)
            .build();
        String fallbackReason = null;
        try {
            AnalyticsAiRuntimeConfig aiConfig = analyticsAiConfigService.resolveRuntimeConfig();
            if (aiConfig.isGeminiProvider() && geminiReportClient.isEnabled()) {
                return geminiReportClient.generate(request);
            }
            if (openAiCompatibleReportClient.isEnabled()) {
                return openAiCompatibleReportClient.generate(request);
            }
            fallbackReason = buildAiStatusMessage(aiConfig, false);
        } catch (Exception ex) {
            fallbackReason = ex.getMessage();
            log.warn("AI report generation failed, fallback to rule mode. scopeKey={}, provider={}, reason={}",
                scope.getScopeKey(), analyticsAiConfigService.resolveRuntimeConfig().getProvider(), ex.getMessage());
        }
        AiReportResult fallback = fallbackRuleReportGenerator.generate(request);
        if (StringUtils.isNotBlank(fallbackReason)) {
            fallback.setModelName(fallback.getModelName() + " | " + StringUtils.abbreviate(fallbackReason, 120));
        }
        return fallback;
    }

    private Map<String, Object> mergeMetrics(
        AnalyticsPeriodWindow periodWindow,
        AnalyticsScopeContext scope,
        MetricSnapshot current,
        MetricSnapshot previous
    ) {
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("reportType", periodWindow.getReportType());
        metrics.put("reportDate", periodWindow.getReportDate());
        metrics.put("scopeKind", scope.getScopeKind());
        metrics.put("scopeKey", scope.getScopeKey());
        metrics.put("complexOrgId", scope.getComplexOrgId());
        metrics.put("complexOrgName", scope.getComplexOrgName());
        metrics.put("periodStart", periodWindow.getStartTime());
        metrics.put("periodEnd", periodWindow.getEndTime());

        metrics.put("noticePublishedCount", current.noticePublishedCount());
        metrics.put("noticePublishedTrend", trend(current.noticePublishedCount(), previous.noticePublishedCount()));
        metrics.put("activityPublishedCount", current.activityPublishedCount());
        metrics.put("activityPublishedTrend", trend(current.activityPublishedCount(), previous.activityPublishedCount()));
        metrics.put("activitySignupCount", current.activitySignupCount());
        metrics.put("activitySignupTrend", trend(current.activitySignupCount(), previous.activitySignupCount()));
        metrics.put("repairCreatedCount", current.repairCreatedCount());
        metrics.put("repairCreatedTrend", trend(current.repairCreatedCount(), previous.repairCreatedCount()));
        metrics.put("repairFinishedCount", current.repairFinishedCount());
        metrics.put("repairFinishedTrend", trend(current.repairFinishedCount(), previous.repairFinishedCount()));
        metrics.put("repairReopenedCount", current.repairReopenedCount());
        metrics.put("repairReopenedTrend", trend(current.repairReopenedCount(), previous.repairReopenedCount()));
        metrics.put("repairUrgeCount", current.repairUrgeCount());
        metrics.put("repairUrgeTrend", trend(current.repairUrgeCount(), previous.repairUrgeCount()));
        metrics.put("repairAvgHandleMinutes", roundDouble(current.repairAvgHandleMinutes(), 2));
        metrics.put("repairAvgHandleTrend", trend(current.repairAvgHandleMinutes(), previous.repairAvgHandleMinutes()));
        return metrics;
    }

    private MetricSnapshot aggregateMetrics(LocalDateTime startTime, LocalDateTime endTime, AnalyticsScopeContext scope) {
        Long complexOrgId = scope.getComplexOrgId();
        String ancestorPath = resolveAncestorPath(complexOrgId);
        Set<Long> repairComplexIds = complexOrgId == null ? Collections.emptySet() : Set.of(complexOrgId);
        long noticePublishedCount = bizNoticeMapper.countVisibleToComplexInPeriod(startTime, endTime, complexOrgId, ancestorPath);
        long activityPublishedCount = bizActivityMapper.countVisibleToComplexInPeriod(startTime, endTime, complexOrgId, ancestorPath);
        long activitySignupCount = bizActivityMapper.countSignupVisibleToComplexInPeriod(startTime, endTime, complexOrgId, ancestorPath);
        long repairCreatedCount = bizRepairOrderMapper.countCreatedInPeriod(startTime, endTime, false, repairComplexIds);
        long repairFinishedCount = bizRepairOrderMapper.countFinishedInPeriod(startTime, endTime, false, repairComplexIds);
        long repairReopenedCount = bizRepairOrderLogMapper.countOperationInPeriod("REOPEN", startTime, endTime, false, repairComplexIds);
        long repairUrgeCount = bizRepairOrderLogMapper.countOperationInPeriod("URGE", startTime, endTime, false, repairComplexIds);
        double repairAvgHandleMinutes = defaultZero(bizRepairOrderMapper.avgHandleMinutesInPeriod(startTime, endTime, false, repairComplexIds));
        return new MetricSnapshot(
            noticePublishedCount,
            activityPublishedCount,
            activitySignupCount,
            repairCreatedCount,
            repairFinishedCount,
            repairReopenedCount,
            repairUrgeCount,
            repairAvgHandleMinutes
        );
    }

    private List<WordCloudItemVO> buildWordCloudItems(AnalyticsPeriodWindow periodWindow, AnalyticsScopeContext scope) {
        return buildHotspotInsight(periodWindow, scope).wordCloudItems();
    }

    private HotspotInsight buildHotspotInsight(AnalyticsPeriodWindow periodWindow, AnalyticsScopeContext scope) {
        int maxCorpusPerSource = Math.max(50, analyticsProperties.getMaxCorpusPerSource());
        Long complexOrgId = scope.getComplexOrgId();
        String ancestorPath = resolveAncestorPath(complexOrgId);
        Set<Long> repairComplexIds = complexOrgId == null ? Collections.emptySet() : Set.of(complexOrgId);
        List<String> noticeCorpus = bizNoticeMapper.selectTextCorpusVisibleToComplexInPeriod(
            periodWindow.getStartTime(), periodWindow.getEndTime(), complexOrgId, ancestorPath, maxCorpusPerSource
        );
        List<String> activityCorpus = bizActivityMapper.selectTextCorpusVisibleToComplexInPeriod(
            periodWindow.getStartTime(), periodWindow.getEndTime(), complexOrgId, ancestorPath, maxCorpusPerSource
        );
        List<String> repairCorpus = bizRepairOrderMapper.selectTextCorpusInPeriod(
            periodWindow.getStartTime(), periodWindow.getEndTime(), false, repairComplexIds, maxCorpusPerSource
        );
        Map<String, SourceCounter> counter = new HashMap<>();
        countSourceWords(noticeCorpus, SOURCE_NOTICE, counter);
        countSourceWords(activityCorpus, SOURCE_ACTIVITY, counter);
        countSourceWords(repairCorpus, SOURCE_REPAIR, counter);
        if (counter.isEmpty()) {
            return HotspotInsight.empty();
        }

        int minWordFrequency = Math.max(1, analyticsProperties.getMinWordFrequency());
        List<Map.Entry<String, SourceCounter>> entries = sortedHotspotEntries(counter, minWordFrequency);
        int topN = Math.max(20, analyticsProperties.getWordCloudTopN());
        List<WordCloudItemVO> wordCloudItems = entries.stream()
            .limit(topN)
            .map(entry -> WordCloudItemVO.builder()
                .word(entry.getKey())
                .weight(entry.getValue().total())
                .build())
            .toList();
        List<AnalyticsHotspotTopicVO> topics = entries.stream()
            .limit(HOTSPOT_TOPIC_LIMIT)
            .map(entry -> buildHotspotTopic(entry.getKey(), entry.getValue()))
            .toList();
        List<AnalyticsHotspotSourceVO> sourceStats = buildSourceStats(counter.values());
        return new HotspotInsight(
            wordCloudItems,
            topics,
            sourceStats,
            resolveOverallRiskLevel(topics),
            buildInsightSummary(topics, sourceStats)
        );
    }

    private void countSourceWords(List<String> corpus, String source, Map<String, SourceCounter> counter) {
        if (CollectionUtils.isEmpty(corpus)) {
            return;
        }
        for (String text : corpus) {
            if (StringUtils.isBlank(text)) {
                continue;
            }
            List<SegToken> tokens = jiebaSegmenter.process(text, SegMode.SEARCH);
            for (SegToken token : tokens) {
                String normalized = normalizeWord(token.word);
                if (normalized == null) {
                    continue;
                }
                counter.computeIfAbsent(normalized, key -> new SourceCounter()).increment(source);
            }
        }
    }

    private List<Map.Entry<String, SourceCounter>> sortedHotspotEntries(Map<String, SourceCounter> counter, int minWordFrequency) {
        List<Map.Entry<String, SourceCounter>> entries = counter.entrySet().stream()
            .filter(item -> item.getValue().total() >= minWordFrequency)
            .sorted(Comparator
                .<Map.Entry<String, SourceCounter>>comparingLong(item -> item.getValue().total())
                .reversed()
                .thenComparing(Map.Entry::getKey))
            .toList();
        if (entries.isEmpty() && minWordFrequency > 1) {
            entries = counter.entrySet().stream()
                .sorted(Comparator
                    .<Map.Entry<String, SourceCounter>>comparingLong(item -> item.getValue().total())
                    .reversed()
                    .thenComparing(Map.Entry::getKey))
                .toList();
        }
        return entries;
    }

    private AnalyticsHotspotTopicVO buildHotspotTopic(String topic, SourceCounter counter) {
        String dominantSource = counter.dominantSource();
        int riskScore = calculateRiskScore(topic, counter);
        String riskLevel = riskLevel(riskScore);
        return AnalyticsHotspotTopicVO.builder()
            .topic(topic)
            .heat(counter.total())
            .riskLevel(riskLevel)
            .riskScore(riskScore)
            .noticeCount(counter.noticeCount)
            .activityCount(counter.activityCount)
            .repairCount(counter.repairCount)
            .sourceType(dominantSource)
            .sourceLabel(sourceName(dominantSource))
            .insight(buildTopicInsight(dominantSource, riskLevel))
            .suggestion(buildTopicSuggestion(topic, dominantSource, riskLevel))
            .build();
    }

    private List<AnalyticsHotspotSourceVO> buildSourceStats(Collection<SourceCounter> counters) {
        long noticeTotal = counters.stream().mapToLong(item -> item.noticeCount).sum();
        long activityTotal = counters.stream().mapToLong(item -> item.activityCount).sum();
        long repairTotal = counters.stream().mapToLong(item -> item.repairCount).sum();
        long total = noticeTotal + activityTotal + repairTotal;
        if (total <= 0) {
            return Collections.emptyList();
        }
        List<AnalyticsHotspotSourceVO> stats = new ArrayList<>();
        stats.add(buildSourceStat(SOURCE_NOTICE, noticeTotal, total));
        stats.add(buildSourceStat(SOURCE_ACTIVITY, activityTotal, total));
        stats.add(buildSourceStat(SOURCE_REPAIR, repairTotal, total));
        return stats.stream()
            .filter(item -> item.getCount() > 0)
            .sorted(Comparator.comparingLong(AnalyticsHotspotSourceVO::getCount).reversed())
            .toList();
    }

    private AnalyticsHotspotSourceVO buildSourceStat(String source, long count, long total) {
        return AnalyticsHotspotSourceVO.builder()
            .source(source)
            .sourceName(sourceName(source))
            .count(count)
            .ratio(total <= 0 ? 0 : Math.round(count * 10000.0 / total) / 100.0)
            .build();
    }

    private int calculateRiskScore(String topic, SourceCounter counter) {
        int heatScore = (int) Math.min(35, counter.total() * 4);
        int repairScore = (int) Math.min(40, counter.repairCount * 10);
        int keywordScore = RISK_WORDS.contains(topic) ? 20 : 0;
        int balanceScore = counter.repairCount > 0 && counter.noticeCount == 0 ? 5 : 0;
        return Math.min(100, heatScore + repairScore + keywordScore + balanceScore);
    }

    private String riskLevel(int riskScore) {
        if (riskScore >= 70) {
            return "HIGH";
        }
        if (riskScore >= 45) {
            return "MEDIUM";
        }
        return "LOW";
    }

    private String resolveOverallRiskLevel(List<AnalyticsHotspotTopicVO> topics) {
        if (CollectionUtils.isEmpty(topics)) {
            return "LOW";
        }
        boolean hasHigh = topics.stream().anyMatch(item -> "HIGH".equals(item.getRiskLevel()));
        if (hasHigh) {
            return "HIGH";
        }
        boolean hasMedium = topics.stream().anyMatch(item -> "MEDIUM".equals(item.getRiskLevel()));
        return hasMedium ? "MEDIUM" : "LOW";
    }

    private String buildInsightSummary(List<AnalyticsHotspotTopicVO> topics, List<AnalyticsHotspotSourceVO> sourceStats) {
        if (CollectionUtils.isEmpty(topics)) {
            return "当前周期暂无明显社区热点，可继续关注公告、活动与报修数据变化。";
        }
        AnalyticsHotspotTopicVO top = topics.get(0);
        String sourceName = CollectionUtils.isEmpty(sourceStats) ? "多源数据" : sourceStats.get(0).getSourceName();
        return "当前周期最高热度主题为“" + top.getTopic() + "”，主要来自" + sourceName
            + "，整体风险等级为" + riskLevelName(resolveOverallRiskLevel(topics)) + "。";
    }

    private String buildTopicInsight(String source, String riskLevel) {
        String sourceInsight;
        if (SOURCE_REPAIR.equals(source)) {
            sourceInsight = "报修内容占比较高，说明居民服务诉求较集中";
        } else if (SOURCE_ACTIVITY.equals(source)) {
            sourceInsight = "活动内容占比较高，说明社区参与和活动触达较活跃";
        } else if (SOURCE_NOTICE.equals(source)) {
            sourceInsight = "公告内容占比较高，说明该主题主要由通知发布带动";
        } else {
            sourceInsight = "该主题由多类数据共同带动";
        }
        return sourceInsight + "，当前风险等级为" + riskLevelName(riskLevel) + "。";
    }

    private String buildTopicSuggestion(String topic, String source, String riskLevel) {
        if ("HIGH".equals(riskLevel)) {
            return "建议将“" + topic + "”纳入专项跟进，明确责任人、处理时限，并通过公告同步处置进展。";
        }
        if ("MEDIUM".equals(riskLevel)) {
            return "建议持续观察“" + topic + "”相关反馈，结合报修闭环和公告触达情况安排跟进。";
        }
        if (SOURCE_ACTIVITY.equals(source)) {
            return "可围绕“" + topic + "”复盘活动参与情况，用于后续活动策划和名额安排。";
        }
        if (SOURCE_NOTICE.equals(source)) {
            return "可关注“" + topic + "”公告阅读和居民反馈，必要时通过消息中心补充提醒。";
        }
        return "建议作为日常服务主题关注，保持数据观察并在日报/周报中持续跟踪。";
    }

    private String sourceName(String source) {
        if (SOURCE_NOTICE.equals(source)) {
            return "公告";
        }
        if (SOURCE_ACTIVITY.equals(source)) {
            return "活动";
        }
        if (SOURCE_REPAIR.equals(source)) {
            return "报修";
        }
        return "多源数据";
    }

    private String riskLevelName(String riskLevel) {
        if ("HIGH".equals(riskLevel)) {
            return "高";
        }
        if ("MEDIUM".equals(riskLevel)) {
            return "中";
        }
        return "低";
    }

    private String normalizeWord(String token) {
        if (StringUtils.isBlank(token)) {
            return null;
        }
        String normalized = token.trim().toLowerCase(Locale.ROOT);
        normalized = normalized.replaceAll("[\\p{Punct}\\p{IsPunctuation}\\s]+", "");
        if (StringUtils.isBlank(normalized)) {
            return null;
        }
        if (normalized.startsWith("http") || normalized.startsWith("www")) {
            return null;
        }
        if (STOP_WORDS.contains(normalized)) {
            return null;
        }
        if (normalized.matches("^[0-9]+$")) {
            return null;
        }
        boolean simpleAscii = normalized.matches("^[a-z0-9_-]+$");
        if (simpleAscii && normalized.length() < 3) {
            return null;
        }
        if (!simpleAscii && normalized.length() < 2) {
            return null;
        }
        if (normalized.length() > 30) {
            return null;
        }
        return normalized;
    }

    private AnalyticsScopeContext resolveReadableComplexScope(Long requestedComplexOrgId) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        Set<Long> accessibleComplexIds = resolveAccessibleComplexIds(principal);
        if (CollectionUtils.isEmpty(accessibleComplexIds)) {
            throw new BizException(ErrorCode.DATA_SCOPE_DENIED, "No complex in current data scope");
        }
        Long targetComplexId = requestedComplexOrgId;
        if (targetComplexId == null) {
            targetComplexId = accessibleComplexIds.stream().sorted().findFirst().orElse(null);
        }
        if (targetComplexId == null || !accessibleComplexIds.contains(targetComplexId)) {
            throw new BizException(ErrorCode.DATA_SCOPE_DENIED, "complexOrgId out of data scope");
        }
        return buildComplexScopeContext(principal.getUserId(), targetComplexId);
    }

    private Set<Long> resolveAccessibleComplexIds(LoginPrincipal principal) {
        Set<Long> activeComplexIds = resolveAllActiveComplexOrgIds();
        if (principal.isSuperAdmin()) {
            return activeComplexIds;
        }

        DataScopeResult dataScopeResult = dataScopeService.resolveByUserId(principal.getUserId());
        if (dataScopeResult.isAllAccess()) {
            return activeComplexIds;
        }
        Set<Long> orgIds = new LinkedHashSet<>(dataScopeResult.getSafeOrgIds());
        if (orgIds.isEmpty() && principal.getOrgId() != null) {
            orgIds.addAll(resolveSelfVisibleOrgIds(principal.getOrgId()));
        }

        Set<Long> complexIds = new LinkedHashSet<>();
        if (!orgIds.isEmpty()) {
            complexIds.addAll(sysOrgMapper.selectIdsByTypeInIds(COMPLEX_SCOPE_KIND, orgIds));
        }
        if (principal.getOrgId() != null) {
            SysOrg ownOrg = sysOrgMapper.selectById(principal.getOrgId());
            if (ownOrg != null && COMPLEX_SCOPE_KIND.equalsIgnoreCase(ownOrg.getOrgType())) {
                complexIds.add(ownOrg.getId());
            }
        }
        complexIds.retainAll(activeComplexIds);
        return complexIds;
    }

    private List<AnalyticsScopeContext> resolveAccessibleComplexScopes(LoginPrincipal principal) {
        Set<Long> accessibleComplexIds = resolveAccessibleComplexIds(principal);
        if (CollectionUtils.isEmpty(accessibleComplexIds)) {
            throw new BizException(ErrorCode.DATA_SCOPE_DENIED, "No complex in current data scope");
        }
        Map<Long, SysOrg> orgMap = new HashMap<>();
        for (SysOrg org : sysOrgMapper.selectByIds(accessibleComplexIds)) {
            if (org == null || org.getId() == null) {
                continue;
            }
            orgMap.put(org.getId(), org);
        }
        return accessibleComplexIds.stream()
            .map(orgMap::get)
            .filter(Objects::nonNull)
            .filter(org -> org.getStatus() != null && org.getStatus() == 1)
            .filter(org -> COMPLEX_SCOPE_KIND.equalsIgnoreCase(org.getOrgType()))
            .sorted(Comparator.comparing((SysOrg org) -> org.getSort() == null ? Integer.MAX_VALUE : org.getSort()).thenComparing(SysOrg::getId))
            .map(org -> buildComplexScopeContext(principal.getUserId(), org.getId()))
            .toList();
    }

    private List<Long> normalizeRequestedComplexIds(List<Long> requestedComplexIds, Set<Long> fallbackComplexIds) {
        LinkedHashSet<Long> result = new LinkedHashSet<>();
        Collection<Long> source = CollectionUtils.isEmpty(requestedComplexIds) ? fallbackComplexIds : requestedComplexIds;
        for (Long complexOrgId : source) {
            if (complexOrgId != null && complexOrgId > 0) {
                result.add(complexOrgId);
            }
        }
        if (result.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "No complex selected for report generation");
        }
        return new ArrayList<>(result);
    }

    private Set<Long> resolveAllActiveComplexOrgIds() {
        Set<Long> result = new LinkedHashSet<>();
        for (SysOrg org : listAllActiveComplexOrgs()) {
            if (org == null || org.getId() == null) {
                continue;
            }
            result.add(org.getId());
        }
        return result;
    }

    private List<SysOrg> listAllActiveComplexOrgs() {
        OrgQuery query = new OrgQuery();
        query.setStatus(1);
        query.setOrgType(OrgTypeEnum.COMPLEX.getCode());
        return sysOrgMapper.selectTree(query, true, Collections.emptySet());
    }

    private List<AnalyticsScopeContext> resolveTemplateComplexScopes() {
        List<AnalyticsScopeContext> contexts = new ArrayList<>();
        for (SysOrg complexOrg : listAllActiveComplexOrgs()) {
            if (complexOrg == null || complexOrg.getId() == null) {
                continue;
            }
            try {
                contexts.add(buildComplexScopeContext(null, complexOrg.getId()));
            } catch (Exception ex) {
                log.warn("Skip analytics template scope for complexId={}, reason={}", complexOrg.getId(), ex.getMessage());
            }
        }
        return contexts;
    }

    private AnalyticsScopeContext buildComplexScopeContext(Long userId, Long complexOrgId) {
        SysOrg complexOrg = loadComplexOrgOrThrow(complexOrgId);
        Set<Long> orgIds = resolveOrgIdsForComplex(complexOrgId);
        return AnalyticsScopeContext.builder()
            .scopeKey(COMPLEX_SCOPE_KIND + ":" + complexOrgId)
            .scopeKind(COMPLEX_SCOPE_KIND)
            .complexOrgId(complexOrgId)
            .complexOrgName(complexOrg.getOrgName())
            .allAccess(false)
            .userId(userId)
            .orgIds(orgIds)
            .build();
    }

    private SysOrg loadComplexOrgOrThrow(Long complexOrgId) {
        if (complexOrgId == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "complexOrgId is required");
        }
        SysOrg complexOrg = sysOrgMapper.selectById(complexOrgId);
        if (complexOrg == null || !COMPLEX_SCOPE_KIND.equalsIgnoreCase(complexOrg.getOrgType())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "complexOrgId is invalid");
        }
        if (complexOrg.getStatus() == null || complexOrg.getStatus() != 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "complex org is disabled");
        }
        return complexOrg;
    }

    private Set<Long> resolveOrgIdsForComplex(Long complexOrgId) {
        Set<Long> orgIds = resolveSelfVisibleOrgIds(complexOrgId);
        List<BizComplexPropertyRel> relList = bizComplexPropertyRelMapper.selectByComplexOrgId(complexOrgId);
        for (BizComplexPropertyRel rel : relList) {
            if (rel == null || rel.getStatus() == null || rel.getStatus() != 1 || rel.getPropertyCompanyOrgId() == null) {
                continue;
            }
            Long propertyCompanyOrgId = rel.getPropertyCompanyOrgId();
            orgIds.add(propertyCompanyOrgId);
            orgIds.addAll(sysOrgMapper.selectDescendantIds(propertyCompanyOrgId));
        }
        return orgIds;
    }

    private Set<Long> resolveSelfVisibleOrgIds(Long orgId) {
        if (orgId == null) {
            return Collections.emptySet();
        }
        Set<Long> orgIds = new LinkedHashSet<>();
        orgIds.add(orgId);
        orgIds.addAll(sysOrgMapper.selectDescendantIds(orgId));
        SysOrg org = sysOrgMapper.selectById(orgId);
        if (org != null && StringUtils.isNotBlank(org.getAncestorPath())) {
            String[] parts = org.getAncestorPath().split("/");
            for (String part : parts) {
                if (StringUtils.isBlank(part)) {
                    continue;
                }
                try {
                    orgIds.add(Long.parseLong(part));
                } catch (NumberFormatException ignore) {
                    // ignored
                }
            }
        }
        return orgIds;
    }

    private String resolveAncestorPath(Long complexOrgId) {
        if (complexOrgId == null) {
            return "";
        }
        SysOrg complexOrg = sysOrgMapper.selectById(complexOrgId);
        return complexOrg == null ? "" : StringUtils.defaultString(complexOrg.getAncestorPath());
    }

    private AnalyticsPeriodWindow buildPeriodWindow(String reportType, LocalDate anchorDate) {
        ZoneId zoneId = resolveZoneId();
        LocalDate safeAnchorDate = anchorDate == null ? LocalDate.now(zoneId) : anchorDate;
        if (WEEKLY.equalsIgnoreCase(reportType)) {
            LocalDate weekStartDate = safeAnchorDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            LocalDateTime startTime = weekStartDate.atStartOfDay();
            LocalDateTime endTime = startTime.plusWeeks(1);
            return AnalyticsPeriodWindow.builder()
                .reportType(WEEKLY)
                .anchorDate(safeAnchorDate)
                .reportDate(weekStartDate)
                .startTime(startTime)
                .endTime(endTime)
                .previousStartTime(startTime.minusWeeks(1))
                .previousEndTime(startTime)
                .build();
        }
        LocalDateTime startTime = safeAnchorDate.atStartOfDay();
        LocalDateTime endTime = startTime.plusDays(1);
        return AnalyticsPeriodWindow.builder()
            .reportType(DAILY)
            .anchorDate(safeAnchorDate)
            .reportDate(safeAnchorDate)
            .startTime(startTime)
            .endTime(endTime)
            .previousStartTime(startTime.minusDays(1))
            .previousEndTime(startTime)
            .build();
    }

    private AnalyticsWordCloudVO toWordCloudVO(
        BizAnalyticsReport report,
        AnalyticsScopeContext scope,
        AnalyticsPeriodWindow periodWindow
    ) {
        Long complexOrgId = scope != null ? scope.getComplexOrgId() : parseComplexOrgIdFromScopeKey(report.getScopeKey());
        String complexOrgName = scope != null ? scope.getComplexOrgName() : resolveComplexName(complexOrgId);
        HotspotInsight insight = scope == null ? HotspotInsight.empty() : buildHotspotInsight(periodWindow, scope);
        List<WordCloudItemVO> items = parseWordCloud(report.getWordcloudJson());
        if (CollectionUtils.isEmpty(items)) {
            items = insight.wordCloudItems();
        }
        return AnalyticsWordCloudVO.builder()
            .reportType(report.getReportType())
            .reportDate(report.getReportDate())
            .scopeKind(report.getScopeKind())
            .scopeKey(report.getScopeKey())
            .complexOrgId(complexOrgId)
            .complexOrgName(complexOrgName)
            .generatedAt(report.getGeneratedAt())
            .insightSummary(insight.insightSummary())
            .overallRiskLevel(insight.overallRiskLevel())
            .hotspots(insight.topics())
            .sourceStats(insight.sourceStats())
            .items(items)
            .build();
    }

    private AnalyticsWordCloudVO emptyWordCloudVO(AnalyticsPeriodWindow periodWindow, AnalyticsScopeContext scope) {
        return AnalyticsWordCloudVO.builder()
            .reportType(periodWindow.getReportType())
            .reportDate(periodWindow.getReportDate())
            .scopeKind(scope.getScopeKind())
            .scopeKey(scope.getScopeKey())
            .complexOrgId(scope.getComplexOrgId())
            .complexOrgName(scope.getComplexOrgName())
            .insightSummary("当前周期尚未生成分析报告，暂无热点洞察。")
            .overallRiskLevel("LOW")
            .hotspots(Collections.emptyList())
            .sourceStats(Collections.emptyList())
            .items(Collections.emptyList())
            .build();
    }

    private AnalyticsReportCoverageItemVO toCoverageItem(
        AnalyticsPeriodWindow periodWindow,
        AnalyticsScopeContext scope,
        BizAnalyticsReport report
    ) {
        boolean generated = report != null;
        return AnalyticsReportCoverageItemVO.builder()
            .complexOrgId(scope.getComplexOrgId())
            .complexOrgName(scope.getComplexOrgName())
            .reportType(periodWindow.getReportType())
            .reportDate(periodWindow.getReportDate())
            .periodStart(periodWindow.getStartTime())
            .periodEnd(periodWindow.getEndTime())
            .generated(generated)
            .reportId(generated ? report.getId() : null)
            .generatedAt(generated ? report.getGeneratedAt() : null)
            .aiMode(generated ? report.getAiMode() : null)
            .status(generated ? StringUtils.defaultIfBlank(report.getStatus(), DEFAULT_REPORT_STATUS) : "MISSING")
            .build();
    }

    private AnalyticsReportVO toReportVO(BizAnalyticsReport report, String complexOrgName) {
        Map<String, Object> metrics = parseMetrics(report.getMetricsJson());
        String markdown = report.getSummaryMarkdown();
        Long complexOrgId = parseComplexOrgIdFromScopeKey(report.getScopeKey());
        return AnalyticsReportVO.builder()
            .id(report.getId())
            .reportType(report.getReportType())
            .reportDate(report.getReportDate())
            .scopeKind(report.getScopeKind())
            .scopeKey(report.getScopeKey())
            .complexOrgId(complexOrgId)
            .complexOrgName(StringUtils.defaultIfBlank(complexOrgName, resolveComplexName(complexOrgId)))
            .periodStart(report.getPeriodStart())
            .periodEnd(report.getPeriodEnd())
            .metrics(metrics)
            .summaryMarkdown(markdown)
            .summaryHtml(markdownRenderService.renderToHtml(markdown))
            .residentSummaryMarkdown(report.getResidentSummaryMarkdown())
            .residentSummaryHtml(markdownRenderService.renderToHtml(report.getResidentSummaryMarkdown()))
            .aiMode(report.getAiMode())
            .modelName(report.getModelName())
            .status(report.getStatus())
            .generatedAt(report.getGeneratedAt())
            .build();
    }

    private Map<Long, String> loadComplexNameMap(List<BizAnalyticsReport> reports) {
        if (CollectionUtils.isEmpty(reports)) {
            return Collections.emptyMap();
        }
        Set<Long> ids = new LinkedHashSet<>();
        for (BizAnalyticsReport report : reports) {
            Long complexOrgId = parseComplexOrgIdFromScopeKey(report.getScopeKey());
            if (complexOrgId != null) {
                ids.add(complexOrgId);
            }
        }
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, String> result = new HashMap<>();
        List<SysOrg> orgs = sysOrgMapper.selectByIds(ids);
        for (SysOrg org : orgs) {
            if (org == null || org.getId() == null) {
                continue;
            }
            result.put(org.getId(), org.getOrgName());
        }
        return result;
    }

    private Long parseComplexOrgIdFromScopeKey(String scopeKey) {
        if (StringUtils.isBlank(scopeKey)) {
            return null;
        }
        String[] parts = scopeKey.split(":");
        if (parts.length != 2 || !COMPLEX_SCOPE_KIND.equalsIgnoreCase(parts[0])) {
            return null;
        }
        try {
            return Long.parseLong(parts[1]);
        } catch (NumberFormatException ignore) {
            return null;
        }
    }

    private String resolveComplexName(Long complexOrgId) {
        if (complexOrgId == null) {
            return null;
        }
        SysOrg complexOrg = sysOrgMapper.selectById(complexOrgId);
        return complexOrg == null ? null : complexOrg.getOrgName();
    }

    private Map<String, Object> parseMetrics(String metricsJson) {
        if (StringUtils.isBlank(metricsJson)) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(metricsJson, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception ex) {
            log.warn("Parse metrics json failed: {}", ex.getMessage());
            return Collections.emptyMap();
        }
    }

    private List<WordCloudItemVO> parseWordCloud(String wordCloudJson) {
        if (StringUtils.isBlank(wordCloudJson)) {
            return Collections.emptyList();
        }
        try {
            List<Map<String, Object>> items = objectMapper.readValue(wordCloudJson, new TypeReference<List<Map<String, Object>>>() {
            });
            if (CollectionUtils.isEmpty(items)) {
                return Collections.emptyList();
            }
            List<WordCloudItemVO> result = new ArrayList<>();
            for (Map<String, Object> item : items) {
                String word = Objects.toString(item.get("word"), "");
                long weight = parseLong(item.get("weight"));
                if (StringUtils.isBlank(word) || weight <= 0) {
                    continue;
                }
                result.add(WordCloudItemVO.builder().word(word).weight(weight).build());
            }
            return result;
        } catch (Exception ex) {
            log.warn("Parse word cloud json failed: {}", ex.getMessage());
            return Collections.emptyList();
        }
    }

    private record HotspotInsight(
        List<WordCloudItemVO> wordCloudItems,
        List<AnalyticsHotspotTopicVO> topics,
        List<AnalyticsHotspotSourceVO> sourceStats,
        String overallRiskLevel,
        String insightSummary
    ) {
        static HotspotInsight empty() {
            return new HotspotInsight(
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                "LOW",
                "当前周期暂无明显社区热点，可继续关注公告、活动与报修数据变化。"
            );
        }
    }

    private static class SourceCounter {
        private long noticeCount;
        private long activityCount;
        private long repairCount;

        void increment(String source) {
            if (SOURCE_NOTICE.equals(source)) {
                noticeCount++;
            } else if (SOURCE_ACTIVITY.equals(source)) {
                activityCount++;
            } else if (SOURCE_REPAIR.equals(source)) {
                repairCount++;
            }
        }

        long total() {
            return noticeCount + activityCount + repairCount;
        }

        String dominantSource() {
            if (repairCount >= noticeCount && repairCount >= activityCount) {
                return SOURCE_REPAIR;
            }
            if (activityCount >= noticeCount) {
                return SOURCE_ACTIVITY;
            }
            return SOURCE_NOTICE;
        }
    }

    private String normalizeReportType(String periodType) {
        String safeType = StringUtils.defaultIfBlank(periodType, DAILY).toUpperCase(Locale.ROOT);
        if (!AnalyticsReportTypeEnum.valid(safeType)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "periodType only supports DAILY/WEEKLY");
        }
        return safeType;
    }

    private void assertEnabled() {
        if (!analyticsProperties.isEnabled()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "Analytics module is disabled");
        }
    }

    private void assertSuperAdmin() {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        if (!principal.isSuperAdmin()) {
            throw new BizException(ErrorCode.FORBIDDEN, "Only super admin can operate analytics reports");
        }
    }

    private void assertCanGenerate() {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        if (principal.isSuperAdmin()) {
            return;
        }
        if (principal.getPermissionCodes() == null || !principal.getPermissionCodes().contains("analytics:report:generate")) {
            throw new BizException(ErrorCode.FORBIDDEN, "No permission to generate analytics reports");
        }
    }

    private String buildAiStatusMessage(AnalyticsAiRuntimeConfig aiConfig, boolean configured) {
        if (!aiConfig.isEnabled()) {
            return "AI generation is disabled in admin AI configuration";
        }
        if (!aiConfig.hasApiKey()) {
            return "AI API key is missing. Configure it in super admin AI settings";
        }
        if (!configured) {
            return "AI provider is not configured for " + aiConfig.getProvider();
        }
        return "AI provider is configured from " + aiConfig.getApiKeySource();
    }

    private ZoneId resolveZoneId() {
        try {
            return ZoneId.of(analyticsProperties.getReport().getZone());
        } catch (Exception ex) {
            return ZoneId.of("Asia/Shanghai");
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "Serialize analytics payload failed");
        }
    }

    private long parseLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text) {
            try {
                return Long.parseLong(text);
            } catch (NumberFormatException ignore) {
                return 0L;
            }
        }
        return 0L;
    }

    private double defaultZero(Double value) {
        return value == null || Double.isNaN(value) || Double.isInfinite(value) ? 0D : value;
    }

    private double trend(double current, double previous) {
        if (previous <= 0D) {
            return current <= 0D ? 0D : 100D;
        }
        return roundDouble(((current - previous) / previous) * 100D, 2);
    }

    private double roundDouble(double value, int scale) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return 0D;
        }
        double factor = Math.pow(10, scale);
        return Math.round(value * factor) / factor;
    }

    private record MetricSnapshot(
        long noticePublishedCount,
        long activityPublishedCount,
        long activitySignupCount,
        long repairCreatedCount,
        long repairFinishedCount,
        long repairReopenedCount,
        long repairUrgeCount,
        double repairAvgHandleMinutes
    ) {
    }
}
