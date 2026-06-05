import { computed, reactive, readonly, ref, shallowRef } from 'vue'
import {
  markAllNotificationsRead,
  markNotificationRead,
  notificationPage,
  unreadNotificationCount,
} from '@/api/notification'
import type { NotificationPageQuery, NotificationVO } from '@/types/notification'

export function useNotifications() {
  const loading = shallowRef(false)
  const unreadCount = shallowRef(0)
  const records = ref<NotificationVO[]>([])
  const total = shallowRef(0)
  const query = reactive<NotificationPageQuery>({
    current: 1,
    size: 10,
    keyword: '',
    bizType: '',
    readFlag: -1,
  })

  const hasUnread = computed(() => unreadCount.value > 0)

  async function fetchUnreadCount() {
    const res = await unreadNotificationCount()
    unreadCount.value = res.data || 0
  }

  async function fetchPage() {
    loading.value = true
    try {
      const params: NotificationPageQuery = {
        current: query.current,
        size: query.size,
        keyword: query.keyword?.trim() || undefined,
        bizType: query.bizType || undefined,
        readFlag: query.readFlag === -1 ? undefined : query.readFlag,
      }
      const res = await notificationPage(params)
      records.value = res.data.records
      total.value = res.data.total
    } finally {
      loading.value = false
    }
  }

  async function refresh() {
    await Promise.all([fetchPage(), fetchUnreadCount()])
  }

  async function markRead(item: NotificationVO) {
    if (item.readFlag === 1) return
    await markNotificationRead(item.id)
    item.readFlag = 1
    unreadCount.value = Math.max(0, unreadCount.value - 1)
  }

  async function markAllRead() {
    await markAllNotificationsRead()
    records.value = records.value.map((item) => ({ ...item, readFlag: 1 }))
    unreadCount.value = 0
  }

  function resetAndFetch() {
    query.current = 1
    return refresh()
  }

  return {
    loading: readonly(loading),
    unreadCount: readonly(unreadCount),
    hasUnread,
    records,
    total: readonly(total),
    query,
    refresh,
    resetAndFetch,
    markRead,
    markAllRead,
  }
}
