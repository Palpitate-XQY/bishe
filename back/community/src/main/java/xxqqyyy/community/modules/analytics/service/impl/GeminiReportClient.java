package xxqqyyy.community.modules.analytics.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import xxqqyyy.community.common.exception.BizException;
import xxqqyyy.community.modules.analytics.enums.AnalyticsAiModeEnum;
import xxqqyyy.community.modules.analytics.model.AiReportRequest;
import xxqqyyy.community.modules.analytics.model.AiReportResult;
import xxqqyyy.community.modules.analytics.model.AnalyticsAiRuntimeConfig;
import xxqqyyy.community.modules.analytics.service.AnalyticsAiConfigService;
import xxqqyyy.community.modules.analytics.service.AiReportClient;

/**
 * Gemini API report generator.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GeminiReportClient implements AiReportClient {

    private static final String SYSTEM_PROMPT = """
        你是“智慧社区运营分析助手”。请根据输入的结构化指标与词频数据输出 JSON 格式的报告。
        你的输出必须是合法的 JSON 对象，包含以下两个字段：
        "adminReport": 给后台物业管理人员看的 Markdown 报告（突出风险防范与物业改进建议，结构包含：整体概览、热点洞察、风险提醒、行动建议，专业严谨）
        "residentReport": 给前台小区居民看的 Markdown 报告（语气亲切温暖，淡化风险预警，强调社区服务与和谐，例如“社区动态扫描”、“您关心的热门话题”、“近期社区改善”、“温馨提示或好消息”）
        
        注意：
        1. adminReport 和 residentReport 必须各自是完整的 Markdown 字符串。
        2. 基于给定数据生成，不编造事实。
        3. 2到4个要点每章节。
        """;

    private final AnalyticsAiConfigService analyticsAiConfigService;
    private final ObjectMapper objectMapper;

    @Override
    public boolean isEnabled() {
        AnalyticsAiRuntimeConfig aiConfig = analyticsAiConfigService.resolveRuntimeConfig();
        return aiConfig.isEnabled()
            && aiConfig.isGeminiProvider()
            && aiConfig.hasApiKey();
    }

    @Override
    public AiReportResult generate(AiReportRequest request) {
        if (!isEnabled()) {
            throw new BizException(400, "Gemini report client disabled");
        }
        try {
            AnalyticsAiRuntimeConfig aiConfig = analyticsAiConfigService.resolveRuntimeConfig();
            HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(aiConfig.getTimeoutMs()))
                .build();

            String userPrompt = buildUserPrompt(request);
            Map<String, Object> payload = new HashMap<>();
            payload.put("systemInstruction", Map.of("parts", List.of(Map.of("text", buildSystemPrompt(aiConfig)))));
            payload.put("contents", List.of(Map.of(
                "role", "user",
                "parts", List.of(Map.of("text", userPrompt))
            )));
            payload.put("generationConfig", Map.of(
                "temperature", 0.2,
                "responseMimeType", "application/json"
            ));

            String model = aiConfig.resolveGeminiModel();
            String endpoint = aiConfig.resolveGeminiBaseUrl()
                + "/models/"
                + URLEncoder.encode(model, StandardCharsets.UTF_8)
                + ":generateContent";

            HttpRequest httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(Duration.ofMillis(aiConfig.getTimeoutMs()))
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", aiConfig.getApiKey())
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                .build();

            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new BizException(500, "Gemini API status: " + response.statusCode() + ", body: " + abbreviate(response.body()));
            }

            JsonNode root = objectMapper.readTree(response.body());
            JsonNode candidates = root.path("candidates");
            if (!candidates.isArray() || candidates.isEmpty()) {
                throw new BizException(500, "Gemini response candidates is empty");
            }

            JsonNode parts = candidates.get(0).path("content").path("parts");
            StringBuilder markdownBuilder = new StringBuilder();
            if (parts.isArray()) {
                for (JsonNode part : parts) {
                    String text = part.path("text").asText("");
                    if (StringUtils.isBlank(text)) {
                        continue;
                    }
                    if (!markdownBuilder.isEmpty()) {
                        markdownBuilder.append("\n");
                    }
                    markdownBuilder.append(text.trim());
                }
            }

            String rawContent = markdownBuilder.toString().trim();
            if (StringUtils.isBlank(rawContent)) {
                throw new BizException(500, "Gemini response content is empty: " + abbreviate(response.body()));
            }

            AiReportResponseParser.ParsedReport parsedReport = AiReportResponseParser.parse(objectMapper, rawContent);

            String modelName = root.path("modelVersion").asText(model);
            return AiReportResult.builder()
                .markdown(parsedReport.adminMarkdown())
                .residentMarkdown(parsedReport.residentMarkdown())
                .aiMode(AnalyticsAiModeEnum.AI.getCode())
                .modelName(modelName)
                .build();
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Gemini report generation failed: {}", ex.getMessage());
            throw new BizException(500, "Gemini report generation failed");
        }
    }

    private String buildUserPrompt(AiReportRequest request) throws Exception {
        Map<String, Object> promptData = new HashMap<>();
        promptData.put("reportType", request.getReportType());
        promptData.put("scopeKind", request.getScopeKind());
        promptData.put("periodStart", request.getPeriodStart());
        promptData.put("periodEnd", request.getPeriodEnd());
        promptData.put("metrics", request.getMetrics());
        promptData.put("topWords", request.getTopWords());
        return "Generate markdown report from following JSON:\n```json\n"
            + objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(promptData)
            + "\n```";
    }

    private String buildSystemPrompt(AnalyticsAiRuntimeConfig aiConfig) {
        String adminPrompt = StringUtils.defaultIfBlank(aiConfig.getAdminPrompt(), "生成面向后台管理端的专业运营分析报告。");
        String residentPrompt = StringUtils.defaultIfBlank(aiConfig.getResidentPrompt(), "生成面向居民前台的亲切社区简报。");
        return """
            你是“智慧社区运营分析助手”。请根据输入的结构化指标与词频数据，输出 JSON 格式报告。
            输出必须是合法 JSON 对象，并且只能包含以下两个字段：
            "adminReport": 面向后台管理端的 Markdown 报告。
            "residentReport": 面向居民前台的 Markdown 报告。

            后台管理端提示词：
            %s

            居民前台提示词：
            %s

            注意：
            1. adminReport 和 residentReport 必须分别遵守对应提示词。
            2. 两个字段都必须是完整 Markdown 字符串。
            3. 只能基于给定数据生成，不得编造事实。
            4. 直接输出 JSON，不要输出额外说明或 Markdown 代码块。
            """.formatted(adminPrompt, residentPrompt);
    }

    private String abbreviate(String text) {
        return StringUtils.abbreviate(StringUtils.defaultString(text).replaceAll("\\s+", " "), 300);
    }
}
