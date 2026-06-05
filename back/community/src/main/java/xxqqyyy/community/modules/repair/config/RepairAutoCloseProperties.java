package xxqqyyy.community.modules.repair.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 报修自动关闭配置。
 */
@Data
@ConfigurationProperties(prefix = "community.repair.auto-close")
public class RepairAutoCloseProperties {

    /**
     * 是否启用自动关闭任务。
     */
    private boolean enabled = true;

    /**
     * 任务调度表达式。
     */
    private String cron = "0 10 * * * ?";

    /**
     * 调度时区。
     */
    private String zone = "Asia/Shanghai";

    /**
     * 完成后超时未评价天数。
     */
    private int timeoutDays = 7;

    /**
     * 单次任务批量处理上限。
     */
    private int batchSize = 200;
}
