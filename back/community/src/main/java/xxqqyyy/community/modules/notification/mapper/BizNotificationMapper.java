package xxqqyyy.community.modules.notification.mapper;

import java.util.Collection;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import xxqqyyy.community.modules.notification.dto.NotificationPageQuery;
import xxqqyyy.community.modules.notification.entity.BizNotification;

/**
 * Notification mapper.
 */
@Mapper
public interface BizNotificationMapper {

    int insert(BizNotification notification);

    int batchInsert(@Param("notifications") Collection<BizNotification> notifications);

    long countMine(@Param("query") NotificationPageQuery query, @Param("recipientUserId") Long recipientUserId);

    List<BizNotification> selectMine(
        @Param("query") NotificationPageQuery query,
        @Param("recipientUserId") Long recipientUserId,
        @Param("offset") long offset,
        @Param("size") long size
    );

    long countUnread(@Param("recipientUserId") Long recipientUserId);

    int markRead(@Param("id") Long id, @Param("recipientUserId") Long recipientUserId);

    int markAllRead(@Param("recipientUserId") Long recipientUserId);
}
