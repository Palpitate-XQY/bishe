package xxqqyyy.community.modules.repair.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import xxqqyyy.community.modules.repair.config.RepairSlaProperties;
import xxqqyyy.community.modules.repair.service.RepairOrderService;

/**
 * Repair SLA warning scanner.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RepairSlaScheduler {

    private final RepairOrderService repairOrderService;
    private final RepairSlaProperties slaProperties;

    @Scheduled(
        cron = "${community.repair.sla.cron:0 */10 * * * ?}",
        zone = "${community.repair.sla.zone:Asia/Shanghai}"
    )
    public void runSlaScan() {
        if (!slaProperties.isEnabled()) {
            return;
        }
        log.info("Start repair SLA scan task.");
        repairOrderService.scanAndNotifySlaWarnings();
    }
}
