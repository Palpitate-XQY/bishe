package xxqqyyy.community.modules.notification.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * Notification page query.
 */
@Data
public class NotificationPageQuery {

    @Min(value = 1, message = "current must be greater than 0")
    private long current = 1;

    @Min(value = 1, message = "size must be greater than 0")
    @Max(value = 100, message = "size must be less than or equal to 100")
    private long size = 10;

    private String keyword;

    private String bizType;

    private Integer readFlag;
}
