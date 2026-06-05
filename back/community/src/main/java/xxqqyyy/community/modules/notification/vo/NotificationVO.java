package xxqqyyy.community.modules.notification.vo;

import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Data;

/**
 * In-app notification view object.
 */
@Data
@Builder
public class NotificationVO {

    private Long id;

    private String title;

    private String content;

    private String bizType;

    private Long bizId;

    private String actionUrl;

    private Integer readFlag;

    private LocalDateTime readTime;

    private LocalDateTime createTime;
}
