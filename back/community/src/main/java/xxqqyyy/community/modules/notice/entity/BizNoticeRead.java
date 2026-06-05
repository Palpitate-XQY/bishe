package xxqqyyy.community.modules.notice.entity;

import java.time.LocalDateTime;
import lombok.Data;

/**
 * Notice read receipt.
 */
@Data
public class BizNoticeRead {

    private Long id;

    private Long noticeId;

    private Long userId;

    private LocalDateTime readTime;

    private LocalDateTime createTime;
}
