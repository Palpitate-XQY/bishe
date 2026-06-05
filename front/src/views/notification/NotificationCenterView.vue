<script setup lang="ts">
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Inbox, RotateCw } from 'lucide-vue-next'
import NotificationListItem from '@/components/notification/NotificationListItem.vue'
import { useNotifications } from '@/composables/useNotifications'
import type { NotificationVO } from '@/types/notification'

const router = useRouter()
const {
  loading,
  unreadCount,
  hasUnread,
  records,
  total,
  query,
  refresh,
  resetAndFetch,
  markRead,
  markAllRead,
} = useNotifications()

const typeOptions = [
  { label: '全部类型', value: '' },
  { label: '公告', value: 'NOTICE' },
  { label: '活动', value: 'ACTIVITY' },
  { label: '报名', value: 'ACTIVITY_SIGNUP' },
  { label: '报修', value: 'REPAIR' },
  { label: 'SLA', value: 'REPAIR_SLA' },
]

const readOptions = [
  { label: '全部', value: -1 },
  { label: '未读', value: 0 },
  { label: '已读', value: 1 },
]

async function handleOpen(item: NotificationVO) {
  await markRead(item)
  if (item.actionUrl) {
    await router.push(item.actionUrl)
    return
  }
  ElMessage.info('该通知没有配置跳转地址')
}

function handlePageChange(page: number) {
  query.current = page
  refresh()
}

onMounted(refresh)
</script>

<template>
  <main class="notification-page">
    <section class="notification-page__header">
      <div>
        <p class="notification-page__eyebrow">Message Center</p>
        <h1 class="notification-page__title">消息中心</h1>
      </div>
      <div class="notification-page__summary">
        <span>未读</span>
        <strong>{{ unreadCount }}</strong>
      </div>
    </section>

    <section class="notification-page__toolbar">
      <el-input
        v-model="query.keyword"
        class="notification-page__search"
        clearable
        placeholder="搜索通知标题或内容"
        @keyup.enter="resetAndFetch"
        @clear="resetAndFetch"
      />
      <el-select v-model="query.bizType" class="notification-page__select" @change="resetAndFetch">
        <el-option v-for="option in typeOptions" :key="option.value" :label="option.label" :value="option.value" />
      </el-select>
      <el-segmented v-model="query.readFlag" :options="readOptions" @change="resetAndFetch" />
      <el-button :icon="RotateCw" :loading="loading" @click="refresh">刷新</el-button>
      <el-button type="primary" :disabled="!hasUnread" @click="markAllRead">全部已读</el-button>
    </section>

    <section v-loading="loading" class="notification-page__list">
      <NotificationListItem
        v-for="item in records"
        :key="item.id"
        :item="item"
        @open="handleOpen"
        @mark-read="markRead"
      />

      <el-empty v-if="!loading && records.length === 0" description="暂无通知">
        <template #image>
          <Inbox :size="58" />
        </template>
      </el-empty>
    </section>

    <footer v-if="total > 0" class="notification-page__footer">
      <el-pagination
        background
        layout="prev, pager, next"
        :current-page="query.current"
        :page-size="query.size"
        :total="total"
        @current-change="handlePageChange"
      />
    </footer>
  </main>
</template>

<style scoped>
.notification-page {
  min-height: 100vh;
  padding: 96px clamp(16px, 5vw, 64px) 48px;
  color: #f8fafc;
}

.notification-page__header {
  display: flex;
  max-width: 1080px;
  margin: 0 auto 28px;
  align-items: flex-end;
  justify-content: space-between;
  gap: 18px;
}

.notification-page__eyebrow {
  margin: 0 0 8px;
  color: rgba(255, 255, 255, 0.52);
  font-size: 12px;
  font-family: var(--font-body);
  font-weight: 500;
  letter-spacing: 0;
  text-transform: uppercase;
}

.notification-page__title {
  margin: 0;
  color: #fff;
  font-family: var(--font-heading);
  font-size: clamp(32px, 4vw, 48px);
  font-style: italic;
  font-weight: 400;
  line-height: 1.05;
}

.notification-page__summary {
  display: grid;
  min-width: 120px;
  place-items: center;
  border: 1px solid rgba(255, 255, 255, 0.18);
  border-radius: 18px;
  background: rgba(255, 255, 255, 0.055);
  backdrop-filter: blur(18px);
  padding: 14px 18px;
}

.notification-page__summary span {
  color: rgba(255, 255, 255, 0.54);
  font-size: 12px;
}

.notification-page__summary strong {
  color: #d8f7ff;
  font-size: 28px;
}

.notification-page__toolbar {
  display: flex;
  max-width: 1080px;
  margin: 0 auto 18px;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: 22px;
  background: rgba(255, 255, 255, 0.045);
  backdrop-filter: blur(20px);
  padding: 12px;
}

.notification-page__toolbar :deep(.el-input__wrapper),
.notification-page__toolbar :deep(.el-select__wrapper) {
  border-radius: 9999px;
  border: 1px solid rgba(255, 255, 255, 0.12);
  background: rgba(255, 255, 255, 0.06);
  box-shadow: none;
}

.notification-page__toolbar :deep(.el-input__inner),
.notification-page__toolbar :deep(.el-select__placeholder) {
  color: rgba(255, 255, 255, 0.86);
}

.notification-page__toolbar :deep(.el-button) {
  border-radius: 9999px;
}

.notification-page__toolbar :deep(.el-segmented) {
  border-radius: 9999px;
  background: rgba(255, 255, 255, 0.06);
}

.notification-page__search {
  width: min(360px, 100%);
}

.notification-page__select {
  width: 140px;
}

.notification-page__list {
  display: grid;
  max-width: 1080px;
  min-height: 280px;
  margin: 0 auto;
  gap: 12px;
}

.notification-page__footer {
  display: flex;
  max-width: 1080px;
  margin: 22px auto 0;
  justify-content: flex-end;
}

@media (max-width: 720px) {
  .notification-page {
    padding-top: 96px;
  }

  .notification-page__header {
    align-items: stretch;
    flex-direction: column;
  }

  .notification-page__summary {
    justify-items: start;
  }

  .notification-page__toolbar {
    align-items: stretch;
    flex-direction: column;
  }

  .notification-page__search,
  .notification-page__select {
    width: 100%;
  }
}
</style>
