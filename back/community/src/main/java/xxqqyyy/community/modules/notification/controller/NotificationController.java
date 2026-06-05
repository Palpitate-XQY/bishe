package xxqqyyy.community.modules.notification.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xxqqyyy.community.common.api.ApiResponse;
import xxqqyyy.community.common.api.PageResult;
import xxqqyyy.community.modules.notification.dto.NotificationPageQuery;
import xxqqyyy.community.modules.notification.service.NotificationService;
import xxqqyyy.community.modules.notification.vo.NotificationVO;

/**
 * In-app notification controller.
 */
@Tag(name = "站内通知")
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @Operation(summary = "我的通知分页")
    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<PageResult<NotificationVO>> pageMine(@Valid NotificationPageQuery query) {
        return ApiResponse.success(notificationService.pageMine(query));
    }

    @Operation(summary = "未读通知数量")
    @GetMapping("/unread-count")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Long> unreadCount() {
        return ApiResponse.success(notificationService.unreadCount());
    }

    @Operation(summary = "标记单条通知已读")
    @PutMapping("/{id}/read")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> markRead(@PathVariable("id") Long id) {
        notificationService.markRead(id);
        return ApiResponse.success();
    }

    @Operation(summary = "全部标记已读")
    @PutMapping("/read-all")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> markAllRead() {
        notificationService.markAllRead();
        return ApiResponse.success();
    }
}
