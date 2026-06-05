package xxqqyyy.community.modules.analytics.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.commons.lang3.StringUtils;

/**
 * Parses AI report responses from strict JSON or markdown-wrapped JSON.
 */
final class AiReportResponseParser {

    private AiReportResponseParser() {
    }

    static ParsedReport parse(ObjectMapper objectMapper, String rawContent) {
        String content = StringUtils.trimToEmpty(rawContent);
        if (StringUtils.isBlank(content)) {
            return new ParsedReport("", "");
        }
        String json = extractJson(content);
        if (StringUtils.isNotBlank(json)) {
            try {
                JsonNode root = objectMapper.readTree(json);
                String admin = firstText(root, "adminReport", "admin_report", "managementReport", "summaryMarkdown", "summary", "report");
                String resident = firstText(root, "residentReport", "resident_report", "userReport", "residentSummary", "residentSummaryMarkdown");
                if (StringUtils.isNotBlank(admin)) {
                    return new ParsedReport(admin.trim(), StringUtils.defaultIfBlank(resident, admin).trim());
                }
            } catch (Exception ignore) {
                // Some compatible providers return almost-JSON text. Use the raw AI output instead of dropping to fallback.
            }
        }
        return new ParsedReport(content, content);
    }

    private static String extractJson(String content) {
        String text = content.trim();
        if (text.startsWith("```")) {
            int firstLineEnd = text.indexOf('\n');
            int lastFence = text.lastIndexOf("```");
            if (firstLineEnd >= 0 && lastFence > firstLineEnd) {
                text = text.substring(firstLineEnd + 1, lastFence).trim();
            }
        }
        if (text.startsWith("{") && text.endsWith("}")) {
            return text;
        }
        int firstBrace = text.indexOf('{');
        int lastBrace = text.lastIndexOf('}');
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            return text.substring(firstBrace, lastBrace + 1);
        }
        return "";
    }

    private static String firstText(JsonNode root, String... keys) {
        for (String key : keys) {
            String value = root.path(key).asText("");
            if (StringUtils.isNotBlank(value)) {
                return value;
            }
        }
        return "";
    }

    record ParsedReport(String adminMarkdown, String residentMarkdown) {
    }
}
