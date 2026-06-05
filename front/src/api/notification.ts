import request from '@/utils/request'
import type { ApiResponse, PageResult } from '@/types/common'
import type { NotificationPageQuery, NotificationVO } from '@/types/notification'

export const notificationPage = (params: NotificationPageQuery) =>
  request.get<any, ApiResponse<PageResult<NotificationVO>>>('/api/notifications', { params })

export const unreadNotificationCount = () =>
  request.get<any, ApiResponse<number>>('/api/notifications/unread-count')

export const markNotificationRead = (id: number) =>
  request.put<any, ApiResponse<void>>(`/api/notifications/${id}/read`)

export const markAllNotificationsRead = () =>
  request.put<any, ApiResponse<void>>('/api/notifications/read-all')
