package xxqqyyy.community.modules.repair.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Repair SLA configuration.
 */
@Data
@ConfigurationProperties(prefix = "community.repair.sla")
public class RepairSlaProperties {

    private boolean enabled = true;

    private String cron = "0 */10 * * * ?";

    private String zone = "Asia/Shanghai";

    private int batchSize = 200;

    private int warningBeforeMinutes = 60;

    private int urgentAcceptMinutes = 30;

    private int normalAcceptMinutes = 120;

    private int lowAcceptMinutes = 240;

    private int urgentAssignMinutes = 60;

    private int normalAssignMinutes = 240;

    private int lowAssignMinutes = 480;

    private int urgentFinishHours = 4;

    private int normalFinishHours = 24;

    private int lowFinishHours = 72;
}
