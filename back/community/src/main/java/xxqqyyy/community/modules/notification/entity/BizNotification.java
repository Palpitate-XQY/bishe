package xxqqyyy.community.modules.notification.entity;

import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xxqqyyy.community.common.model.BaseAuditEntity;

/**
 * In-app notification entity.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class BizNotification extends BaseAuditEntity {

    private Long recipientUserId;

    private String title;

    private String content;

    private String bizType;

    private Long bizId;

    private String actionUrl;

    private Integer readFlag;

    private LocalDateTime readTime;
}
