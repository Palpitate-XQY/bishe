<script setup lang="ts">
/**
 * 居民端活动列表页。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Search, MapPin, Clock, Users, ChevronLeft, ChevronRight, CalendarCheck } from 'lucide-vue-next'
import { residentActivityPage } from '@/api/activity'
import { useUserStore } from '@/stores/user'
import type { ActivityVO } from '@/types/activity'
import { buildFilePreviewUrl, withFileAccessToken } from '@/utils/file-url'

const router = useRouter()
const userStore = useUserStore()
const loading = ref(false)
const list = ref<ActivityVO[]>([])
const total = ref(0)
const query = reactive({ current: 1, size: 8, keyword: '' })
let latestRequestId = 0
const canViewMyActivities = computed(() => userStore.hasPermission('activity:signup'))

async function fetchData() {
  const requestId = ++latestRequestId
  loading.value = true
  try {
    const res = await residentActivityPage(query)
    if (requestId !== latestRequestId) return
    list.value = res.data.records || []
    total.value = Number(res.data.total || 0)
  } catch {
    // 失败态由页面空态兜底，不阻断渲染。
  } finally {
    if (requestId === latestRequestId) {
      loading.value = false
    }
  }
}

function handleSearch() {
  query.current = 1
  fetchData()
}

function goPage(page: number) {
  const nextPage = Math.min(Math.max(1, page), totalPages.value)
  if (nextPage === query.current) return
  query.current = nextPage
  fetchData()
}

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / query.size)))

function formatDate(value: string | null) {
  if (!value) return '-'
  return new Date(value).toLocaleString('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  })
}

function statusLabel(status: string) {
  const map: Record<string, string> = {
    DRAFT: '草稿',
    PUBLISHED: '已发布',
    RECALLED: '已撤回',
    FINISHED: '已结束',
  }
  return map[status] || status
}

function statusColor(status: string) {
  const map: Record<string, string> = {
    DRAFT: 'bg-gray-500/20 text-gray-300',
    PUBLISHED: 'bg-emerald-500/20 text-emerald-300',
    RECALLED: 'bg-amber-500/20 text-amber-300',
    FINISHED: 'bg-white/10 text-white/50',
  }
  return map[status] || 'bg-white/10 text-white/60'
}

function displayStatusLabel(item: ActivityVO) {
  if (item.signedByMe || item.signupStatus === 'SIGNED') {
    return '已报名'
  }
  return statusLabel(item.status)
}

function displayStatusColor(item: ActivityVO) {
  if (item.signedByMe || item.signupStatus === 'SIGNED') {
    return 'bg-sky-500/20 text-sky-300'
  }
  return statusColor(item.status)
}

function resolveActivityCover(item: ActivityVO) {
  if (item.coverFileId) {
    return buildFilePreviewUrl(item.coverFileId)
  }
  const attachment = item.attachments?.find((entry) => entry.contentType?.startsWith('image/'))
  return withFileAccessToken(attachment?.previewUrl || attachment?.accessUrl) || '/images/smart_community_bg.png'
}

onMounted(fetchData)
</script>

<template>
  <div class="min-h-screen pt-24 pb-12 px-4 md:px-8 lg:px-16">
    <div class="max-w-6xl mx-auto">
      <div class="mb-8 flex flex-col gap-4 md:flex-row md:items-end md:justify-between">
        <div>
          <h1 class="text-3xl md:text-4xl font-heading italic text-white tracking-tight">社区活动</h1>
          <p class="text-white/50 text-sm font-body mt-2">发现并报名你关心的社区活动。</p>
        </div>
        <button
          v-if="canViewMyActivities"
          type="button"
          class="inline-flex w-fit items-center gap-2 rounded-full border border-white/16 bg-white/8 px-4 py-2.5 text-sm font-body text-white/82 transition hover:bg-white/12"
          @click="router.push('/activities/my')"
        >
          <CalendarCheck :size="16" />
          我的报名
        </button>
      </div>

      <div class="flex items-center gap-3 mb-6">
        <div class="flex-1 relative">
          <Search class="absolute left-4 top-1/2 -translate-y-1/2 text-white/30" :size="18" />
          <input
            v-model="query.keyword"
            placeholder="请输入活动标题关键词..."
            class="w-full pl-11 pr-4 py-3 rounded-full bg-white/5 border border-white/10
                   text-white text-sm font-body placeholder-white/30
                   focus:outline-none focus:border-white/25 transition-all"
            @keyup.enter="handleSearch"
          />
        </div>
        <button
          class="px-5 py-3 rounded-full liquid-glass text-white text-sm font-body
                 hover:bg-white/10 transition-all cursor-pointer"
          @click="handleSearch"
        >
          搜索
        </button>
      </div>

      <div v-if="loading" class="flex justify-center py-20">
        <div class="w-8 h-8 border-2 border-white/20 border-t-white/70 rounded-full animate-spin" />
      </div>

      <div v-else-if="list.length === 0" class="text-center py-20">
        <p class="text-white/40 text-sm font-body">暂无活动</p>
      </div>

      <div v-else class="grid grid-cols-1 md:grid-cols-2 gap-4">
        <div
          v-for="item in list"
          :key="item.id"
          class="liquid-glass rounded-2xl p-5 md:p-6 cursor-pointer
                 hover:bg-white/5 transition-all duration-300 group"
          @click="router.push(`/activities/${item.id}`)"
        >
          <div class="mb-4 overflow-hidden rounded-xl border border-white/10 bg-black/20">
            <img
              :src="resolveActivityCover(item)"
              :alt="item.title"
              class="h-40 w-full object-cover transition duration-500 group-hover:scale-105"
            >
          </div>

          <div class="flex items-center justify-between mb-3">
            <span :class="['inline-block px-2.5 py-0.5 rounded-full text-xs font-body', displayStatusColor(item)]">
              {{ displayStatusLabel(item) }}
            </span>
            <span class="text-white/30 text-xs font-body">{{ formatDate(item.createTime) }}</span>
          </div>

          <h3 class="text-white text-base font-body font-medium mb-3 truncate group-hover:text-white/90 transition-colors">
            {{ item.title }}
          </h3>

          <div class="space-y-1.5 text-white/50 text-xs font-body">
            <div v-if="item.location" class="flex items-center gap-1.5">
              <MapPin :size="13" class="shrink-0" />
              <span class="truncate">{{ item.location }}</span>
            </div>
            <div class="flex items-center gap-1.5">
              <Clock :size="13" class="shrink-0" />
              {{ formatDate(item.activityStartTime) }} - {{ formatDate(item.activityEndTime) }}
            </div>
            <div v-if="item.maxParticipants" class="flex items-center gap-1.5">
              <Users :size="13" class="shrink-0" />
              最多 {{ item.maxParticipants }} 人
            </div>
          </div>
        </div>
      </div>

      <div v-if="totalPages > 1" class="flex items-center justify-center gap-3 mt-8">
        <button
          :disabled="query.current <= 1"
          class="p-2 rounded-full text-white/50 hover:text-white hover:bg-white/10 transition-all cursor-pointer disabled:opacity-30"
          @click="goPage(query.current - 1)"
        >
          <ChevronLeft :size="18" />
        </button>
        <span class="text-white/60 text-sm font-body">{{ query.current }} / {{ totalPages }}</span>
        <button
          :disabled="query.current >= totalPages"
          class="p-2 rounded-full text-white/50 hover:text-white hover:bg-white/10 transition-all cursor-pointer disabled:opacity-30"
          @click="goPage(query.current + 1)"
        >
          <ChevronRight :size="18" />
        </button>
      </div>
    </div>
  </div>
</template>
