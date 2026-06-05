<script setup lang="ts">
import { computed } from 'vue'
import { Bell, CheckCircle2, ChevronRight } from 'lucide-vue-next'
import type { NotificationVO } from '@/types/notification'

const props = defineProps<{
  item: NotificationVO
}>()

const emit = defineEmits<{
  open: [item: NotificationVO]
  markRead: [item: NotificationVO]
}>()

const isUnread = computed(() => props.item.readFlag === 0)

const bizLabel = computed(() => {
  const map: Record<string, string> = {
    NOTICE: '公告',
    ACTIVITY: '活动',
    ACTIVITY_SIGNUP: '报名',
    REPAIR: '报修',
    REPAIR_SLA: 'SLA',
  }
  return map[props.item.bizType] || props.item.bizType
})

function handleOpen() {
  emit('open', props.item)
}
</script>

<template>
  <article
    class="notification-item"
    :class="{ 'notification-item--unread': isUnread }"
    @click="handleOpen"
  >
    <div class="notification-item__icon">
      <Bell v-if="isUnread" :size="18" />
      <CheckCircle2 v-else :size="18" />
    </div>

    <div class="notification-item__body">
      <div class="notification-item__meta">
        <span class="notification-item__badge">{{ bizLabel }}</span>
        <span>{{ item.createTime }}</span>
        <span v-if="item.readTime">已读 {{ item.readTime }}</span>
      </div>
      <h3 class="notification-item__title">{{ item.title }}</h3>
      <p v-if="item.content" class="notification-item__content">{{ item.content }}</p>
    </div>

    <button
      v-if="isUnread"
      class="notification-item__read"
      type="button"
      title="标记已读"
      @click.stop="emit('markRead', item)"
    >
      <CheckCircle2 :size="16" />
    </button>
    <ChevronRight class="notification-item__arrow" :size="18" />
  </article>
</template>

<style scoped>
.notification-item {
  display: grid;
  grid-template-columns: 42px minmax(0, 1fr) auto auto;
  gap: 12px;
  align-items: center;
  padding: 16px;
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: 18px;
  background:
    radial-gradient(110% 120% at 0% 0%, rgba(125, 211, 252, 0.08), rgba(125, 211, 252, 0) 42%),
    rgba(255, 255, 255, 0.045);
  color: #e5e7eb;
  cursor: pointer;
  backdrop-filter: blur(18px);
  transition: border-color 160ms ease, background-color 160ms ease, transform 160ms ease, box-shadow 160ms ease;
}

.notification-item:hover {
  border-color: rgba(255, 255, 255, 0.28);
  background-color: rgba(255, 255, 255, 0.07);
  box-shadow: 0 16px 36px rgba(0, 0, 0, 0.16);
  transform: translateY(-1px);
}

.notification-item--unread {
  border-color: rgba(125, 211, 252, 0.44);
}

.notification-item__icon {
  display: grid;
  width: 42px;
  height: 42px;
  place-items: center;
  border-radius: 50%;
  background: rgba(125, 211, 252, 0.14);
  color: #d8f7ff;
}

.notification-item__body {
  min-width: 0;
}

.notification-item__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  color: rgba(226, 232, 240, 0.58);
  font-size: 12px;
}

.notification-item__badge {
  border-radius: 9999px;
  background: rgba(255, 255, 255, 0.08);
  padding: 2px 8px;
  color: #d8f7ff;
}

.notification-item__title {
  margin: 8px 0 0;
  overflow-wrap: anywhere;
  font-size: 16px;
  font-weight: 700;
}

.notification-item__content {
  margin: 6px 0 0;
  color: rgba(226, 232, 240, 0.72);
  font-size: 13px;
  line-height: 1.7;
}

.notification-item__read {
  display: grid;
  width: 34px;
  height: 34px;
  place-items: center;
  border: 1px solid rgba(255, 255, 255, 0.18);
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.07);
  color: #d8f7ff;
}

.notification-item__arrow {
  color: rgba(226, 232, 240, 0.45);
}

@media (max-width: 640px) {
  .notification-item {
    grid-template-columns: 38px minmax(0, 1fr) auto;
  }

  .notification-item__read {
    display: none;
  }
}
</style>
