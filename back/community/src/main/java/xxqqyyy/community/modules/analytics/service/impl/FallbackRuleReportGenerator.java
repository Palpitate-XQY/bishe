package xxqqyyy.community.modules.analytics.service.impl;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import xxqqyyy.community.modules.analytics.enums.AnalyticsAiModeEnum;
import xxqqyyy.community.modules.analytics.model.AiReportRequest;
import xxqqyyy.community.modules.analytics.model.AiReportResult;
import xxqqyyy.community.modules.analytics.service.AiReportClient;

/**
 * Rule-based fallback report generator.
 */
@Component
public class FallbackRuleReportGenerator implements AiReportClient {

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public AiReportResult generate(AiReportRequest request) {
        Map<String, Object> metrics = request.getMetrics();
        String complexName = getString(metrics, "complexOrgName", "当前小区");
        String periodLabel = "DAILY".equalsIgnoreCase(request.getReportType()) ? "日报" : "周报";
        String residentPeriodLabel = "DAILY".equalsIgnoreCase(request.getReportType()) ? "今日" : "本周";
        long noticeCount = getLong(metrics, "noticePublishedCount");
        double noticeTrend = getDouble(metrics, "noticePublishedTrend");
        long activityCount = getLong(metrics, "activityPublishedCount");
        double activityTrend = getDouble(metrics, "activityPublishedTrend");
        long signupCount = getLong(metrics, "activitySignupCount");
        double signupTrend = getDouble(metrics, "activitySignupTrend");
        long repairCreated = getLong(metrics, "repairCreatedCount");
        double repairCreatedTrend = getDouble(metrics, "repairCreatedTrend");
        long repairFinished = getLong(metrics, "repairFinishedCount");
        double repairFinishedTrend = getDouble(metrics, "repairFinishedTrend");
        long repairReopened = getLong(metrics, "repairReopenedCount");
        double repairReopenedTrend = getDouble(metrics, "repairReopenedTrend");
        long urgeCount = getLong(metrics, "repairUrgeCount");
        double urgeTrend = getDouble(metrics, "repairUrgeTrend");
        double avgMinutes = getDouble(metrics, "repairAvgHandleMinutes");
        double avgMinutesTrend = getDouble(metrics, "repairAvgHandleTrend");
        double finishRate = repairCreated <= 0 ? 0D : (double) repairFinished / (double) repairCreated * 100D;

        StringBuilder markdown = new StringBuilder();
        markdown.append("# ").append(complexName).append("运营").append(periodLabel).append("\n\n");
        markdown.append("**统计区间：** ")
            .append(request.getPeriodStart().format(TIME_FORMATTER))
            .append(" ~ ")
            .append(request.getPeriodEnd().format(TIME_FORMATTER))
            .append("\n\n");

        markdown.append("## 一、本期判断\n");
        if (noticeCount + activityCount + repairCreated == 0) {
            markdown.append("- 本期暂无公告、活动或报修新增，运营侧重点应放在日常巡检、居民触达和基础信息维护。\n");
        } else if (repairCreated > repairFinished || repairReopened > 0 || urgeCount > 0) {
            markdown.append("- 本期服务压力需要关注，建议优先处理未闭环报修、催单和重开工单。\n");
        } else {
            markdown.append("- 本期整体运行平稳，公告、活动与报修处置处于可跟踪状态。\n");
        }
        markdown.append("- 面向居民端建议突出已发布通知、可参与活动和已解决问题，避免直接放大内部处置压力。\n\n");

        markdown.append("## 二、关键数据\n");
        markdown.append("- 本期公告发布 **").append(noticeCount).append("** 条，活动发布 **").append(activityCount).append("** 场，活动报名 **")
            .append(signupCount).append("** 人次。\n");
        markdown.append("- 报修新增 **").append(repairCreated).append("** 单，完结 **").append(repairFinished).append("** 单，完结率 **")
            .append(formatDouble(finishRate)).append("%**。\n");
        markdown.append("- 平均处理时长 **").append(formatDouble(avgMinutes)).append("** 分钟，催单 **").append(urgeCount).append("** 次。\n\n");

        markdown.append("### 核心指标看板\n");
        markdown.append("| 指标 | 本期值 | 环比 |\n");
        markdown.append("|---|---:|---:|\n");
        markdown.append("| 公告发布 | ").append(noticeCount).append(" | ").append(formatTrend(noticeTrend)).append(" |\n");
        markdown.append("| 活动发布 | ").append(activityCount).append(" | ").append(formatTrend(activityTrend)).append(" |\n");
        markdown.append("| 活动报名 | ").append(signupCount).append(" | ").append(formatTrend(signupTrend)).append(" |\n");
        markdown.append("| 报修新增 | ").append(repairCreated).append(" | ").append(formatTrend(repairCreatedTrend)).append(" |\n");
        markdown.append("| 报修完结 | ").append(repairFinished).append(" | ").append(formatTrend(repairFinishedTrend)).append(" |\n");
        markdown.append("| 报修重开 | ").append(repairReopened).append(" | ").append(formatTrend(repairReopenedTrend)).append(" |\n");
        markdown.append("| 催单次数 | ").append(urgeCount).append(" | ").append(formatTrend(urgeTrend)).append(" |\n");
        markdown.append("| 平均处理时长(分钟) | ").append(formatDouble(avgMinutes)).append(" | ").append(formatTrend(avgMinutesTrend)).append(" |\n\n");

        markdown.append("## 三、热点洞察解读\n");
        List<AiReportRequest.WordFrequency> topWords = new ArrayList<>(request.getTopWords() == null ? List.of() : request.getTopWords());
        topWords.sort(Comparator.comparingLong(AiReportRequest.WordFrequency::getWeight).reversed());
        if (topWords.isEmpty()) {
            markdown.append("- 本期有效语料较少，建议补充公告、活动和工单文本描述质量。\n");
        } else {
            int limit = Math.min(8, topWords.size());
            for (int i = 0; i < limit; i++) {
                AiReportRequest.WordFrequency item = topWords.get(i);
                markdown.append("- `").append(item.getWord()).append("` 词频 ").append(item.getWeight()).append("，建议纳入专项跟进。\n");
            }
        }
        markdown.append("\n");

        markdown.append("## 四、风险提醒\n");
        if (repairReopened > 0) {
            markdown.append("- 本期存在重开工单，建议复盘维修闭环与沟通记录，降低重复返修。\n");
        } else {
            markdown.append("- 本期未出现重开工单，建议保持验收标准并持续追踪满意度。\n");
        }
        if (urgeCount > 0) {
            markdown.append("- 存在催单行为，需关注响应时效和高频故障点位。\n");
        } else {
            markdown.append("- 本期无催单记录，说明响应稳定，但仍需关注峰值时段承载能力。\n");
        }
        if (repairCreated > repairFinished) {
            markdown.append("- 报修新增高于完结，建议调度更多执行角色参与处置。\n");
        } else {
            markdown.append("- 报修完结效率较稳，建议继续优化预防性巡检。\n");
        }
        markdown.append("\n");

        markdown.append("## 五、行动建议\n");
        markdown.append("- 建议按热点主题建立“问题专题看板”，跟踪责任人和处置时限。\n");
        markdown.append("- 对催单与重开工单设置日常预警阈值，超阈值自动触发班组复盘。\n");
        markdown.append("- 将高频公告与活动主题同步到居民端，形成“通知-活动-服务”联动闭环。\n");

        StringBuilder residentMarkdown = new StringBuilder();
        residentMarkdown.append("### ").append(complexName).append(residentPeriodLabel).append("社区简报\n\n");
        residentMarkdown.append("**社区动态：**\n");
        residentMarkdown.append("- 新发布了 **").append(noticeCount).append("** 条社区通知，欢迎查看最新动态！\n");
        residentMarkdown.append("- 有 **").append(activityCount).append("** 场精彩社区活动上线，已吸引 **").append(signupCount).append("** 人次报名，期待您的参与！\n");
        residentMarkdown.append("- 物业团队共收到了 **").append(repairCreated).append("** 单报修，我们已为您解决了 **").append(repairFinished).append("** 个问题。\n");

        if (topWords.isEmpty()) {
            residentMarkdown.append("\n愿您有一个美好的一天！");
        } else {
            residentMarkdown.append("\n**大家都在关注：**\n");
            int limit = Math.min(3, topWords.size());
            for (int i = 0; i < limit; i++) {
                residentMarkdown.append("- **").append(topWords.get(i).getWord()).append("**\n");
            }
            residentMarkdown.append("\n感谢您对社区建设的支持！");
        }

        return AiReportResult.builder()
            .markdown(markdown.toString())
            .residentMarkdown(residentMarkdown.toString())
            .aiMode(AnalyticsAiModeEnum.FALLBACK.getCode())
            .modelName("rule-fallback-v1")
            .build();
    }

    private long getLong(Map<String, Object> metrics, String key) {
        if (metrics == null) {
            return 0L;
        }
        Object value = metrics.get(key);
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

    private String getString(Map<String, Object> metrics, String key, String defaultValue) {
        if (metrics == null) {
            return defaultValue;
        }
        Object value = metrics.get(key);
        if (value == null) {
            return defaultValue;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? defaultValue : text;
    }

    private double getDouble(Map<String, Object> metrics, String key) {
        if (metrics == null) {
            return 0D;
        }
        Object value = metrics.get(key);
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value instanceof String text) {
            try {
                return Double.parseDouble(text);
            } catch (NumberFormatException ignore) {
                return 0D;
            }
        }
        return 0D;
    }

    private String formatDouble(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return "0";
        }
        return String.format("%.1f", value);
    }

    private String formatTrend(double value) {
        String symbol = value > 0 ? "↑" : (value < 0 ? "↓" : "→");
        return symbol + formatDouble(Math.abs(value)) + "%";
    }
}
