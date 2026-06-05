package xxqqyyy.community.modules.notification.service.impl;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import xxqqyyy.community.common.api.PageResult;
import xxqqyyy.community.common.enums.ErrorCode;
import xxqqyyy.community.common.exception.BizException;
import xxqqyyy.community.modules.notification.dto.NotificationPageQuery;
import xxqqyyy.community.modules.notification.entity.BizNotification;
import xxqqyyy.community.modules.notification.mapper.BizNotificationMapper;
import xxqqyyy.community.modules.notification.service.NotificationService;
import xxqqyyy.community.modules.notification.vo.NotificationVO;
import xxqqyyy.community.security.SecurityContextHelper;
import xxqqyyy.community.security.model.LoginPrincipal;

/**
 * In-app notification service implementation.
 */
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private final BizNotificationMapper bizNotificationMapper;

    @Override
    public PageResult<NotificationVO> pageMine(NotificationPageQuery query) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        long total = bizNotificationMapper.countMine(query, principal.getUserId());
        if (total == 0) {
            return PageResult.empty(query.getCurrent(), query.getSize());
        }
        long offset = (query.getCurrent() - 1) * query.getSize();
        List<NotificationVO> records = bizNotificationMapper.selectMine(query, principal.getUserId(), offset, query.getSize())
            .stream()
            .map(this::toNotificationVO)
            .toList();
        return PageResult.<NotificationVO>builder()
            .records(records)
            .total(total)
            .current(query.getCurrent())
            .size(query.getSize())
            .build();
    }

    @Override
    public long unreadCount() {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        return bizNotificationMapper.countUnread(principal.getUserId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markRead(Long id) {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        int updated = bizNotificationMapper.markRead(id, principal.getUserId());
        if (updated == 0) {
            throw new BizException(ErrorCode.NOT_FOUND, "notification not found");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markAllRead() {
        LoginPrincipal principal = SecurityContextHelper.getCurrentPrincipal();
        bizNotificationMapper.markAllRead(principal.getUserId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void sendToUser(Long userId, String title, String content, String bizType, Long bizId, String actionUrl, Long operatorId) {
        if (userId == null || userId <= 0) {
            return;
        }
        BizNotification notification = buildNotification(userId, title, content, bizType, bizId, actionUrl, operatorId);
        bizNotificationMapper.insert(notification);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void sendToUsers(
        Collection<Long> userIds,
        String title,
        String content,
        String bizType,
        Long bizId,
        String actionUrl,
        Long operatorId
    ) {
        if (CollectionUtils.isEmpty(userIds)) {
            return;
        }
        Set<Long> distinctUserIds = new LinkedHashSet<>();
        for (Long userId : userIds) {
            if (userId != null && userId > 0) {
                distinctUserIds.add(userId);
            }
        }
        if (distinctUserIds.isEmpty()) {
            return;
        }
        List<BizNotification> notifications = distinctUserIds.stream()
            .map(userId -> buildNotification(userId, title, content, bizType, bizId, actionUrl, operatorId))
            .toList();
        bizNotificationMapper.batchInsert(notifications);
    }

    private BizNotification buildNotification(
        Long userId,
        String title,
        String content,
        String bizType,
        Long bizId,
        String actionUrl,
        Long operatorId
    ) {
        BizNotification notification = new BizNotification();
        notification.setRecipientUserId(userId);
        notification.setTitle(title);
        notification.setContent(content);
        notification.setBizType(bizType);
        notification.setBizId(bizId);
        notification.setActionUrl(actionUrl);
        notification.setReadFlag(0);
        notification.setCreateBy(operatorId == null ? 0L : operatorId);
        notification.setUpdateBy(operatorId == null ? 0L : operatorId);
        return notification;
    }

    private NotificationVO toNotificationVO(BizNotification notification) {
        return NotificationVO.builder()
            .id(notification.getId())
            .title(notification.getTitle())
            .content(notification.getContent())
            .bizType(notification.getBizType())
            .bizId(notification.getBizId())
            .actionUrl(notification.getActionUrl())
            .readFlag(notification.getReadFlag())
            .readTime(notification.getReadTime())
            .createTime(notification.getCreateTime())
            .build();
    }
}
