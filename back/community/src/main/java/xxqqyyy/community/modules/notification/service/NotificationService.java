package xxqqyyy.community.modules.notification.service;

import java.util.Collection;
import xxqqyyy.community.common.api.PageResult;
import xxqqyyy.community.modules.notification.dto.NotificationPageQuery;
import xxqqyyy.community.modules.notification.vo.NotificationVO;

/**
 * In-app notification service.
 */
public interface NotificationService {

    PageResult<NotificationVO> pageMine(NotificationPageQuery query);

    long unreadCount();

    void markRead(Long id);

    void markAllRead();

    void sendToUser(Long userId, String title, String content, String bizType, Long bizId, String actionUrl, Long operatorId);

    void sendToUsers(Collection<Long> userIds, String title, String content, String bizType, Long bizId, String actionUrl, Long operatorId);
}
