package xxqqyyy.community.modules.notice.vo;

import lombok.Builder;
import lombok.Data;

/**
 * Notice read statistics.
 */
@Data
@Builder
public class NoticeReadStatsVO {

    private Long noticeId;

    private Long readCount;

    private Long visibleUserCount;

    private Long unreadCount;
}
