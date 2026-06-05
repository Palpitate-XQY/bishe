package xxqqyyy.community.modules.repair.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import xxqqyyy.community.modules.repair.config.RepairAutoCloseProperties;
import xxqqyyy.community.modules.repair.service.RepairOrderService;

/**
 * 报修工单自动关闭任务。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RepairOrderAutoCloseScheduler {

    private final RepairOrderService repairOrderService;
    private final RepairAutoCloseProperties autoCloseProperties;

    @Scheduled(
        cron = "${community.repair.auto-close.cron:0 10 * * * ?}",
        zone = "${community.repair.auto-close.zone:Asia/Shanghai}"
    )
    public void runAutoClose() {
        if (!autoCloseProperties.isEnabled()) {
            return;
        }
        log.info("Start repair order auto-close task.");
        repairOrderService.autoCloseTimeoutOrders();
    }
}
