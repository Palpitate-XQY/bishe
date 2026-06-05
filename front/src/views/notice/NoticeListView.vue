<script setup lang="ts">
/**
 * 居民端公告列表页。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Search, Pin, ChevronLeft, ChevronRight } from 'lucide-vue-next'
import { residentNoticePage } from '@/api/notice'
import type { NoticeVO } from '@/types/notice'
import { buildFilePreviewUrl, withFileAccessToken } from '@/utils/file-url'

const router = useRouter()

const loading = ref(false)
const list = ref<NoticeVO[]>([])
const total = ref(0)
const query = reactive({ current: 1, size: 10, keyword: '' })
let latestRequestId = 0

async function fetchData() {
  const requestId = ++latestRequestId
  loading.value = true
  try {
    const res = await residentNoticePage(query)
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
  return new Date(value).toLocaleDateString('zh-CN', { year: 'numeric', month: '2-digit', day: '2-digit' })
}

function noticeTypeLabel(type: string) {
  const map: Record<string, string> = {
    STREET_COMMUNITY: '街道/社区公告',
    PROPERTY: '物业公告',
  }
  return map[type] || type
}

function resolveNoticeCover(item: NoticeVO) {
  if (item.coverFileId) {
    return buildFilePreviewUrl(item.coverFileId)
  }
  const attachment = item.attachments?.find((entry) => entry.contentType?.startsWith('image/'))
  return withFileAccessToken(attachment?.previewUrl || attachment?.accessUrl)
}

onMounted(fetchData)
</script>

<template>
  <div class="min-h-screen pt-24 pb-12 px-4 md:px-8 lg:px-16">
    <div class="max-w-5xl mx-auto">
      <div class="mb-8">
        <h1 class="text-3xl md:text-4xl font-heading italic text-white tracking-tight">社区公告</h1>
        <p class="text-white/50 text-sm font-body mt-2">来自社区与物业的最新通知。</p>
      </div>

      <div class="flex items-center gap-3 mb-6">
        <div class="flex-1 relative">
          <Search class="absolute left-4 top-1/2 -translate-y-1/2 text-white/30" :size="18" />
          <input
            v-model="query.keyword"
            placeholder="请输入公告标题关键词..."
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
        <p class="text-white/40 text-sm font-body">暂无公告</p>
      </div>

      <div v-else class="space-y-4">
        <div
          v-for="item in list"
          :key="item.id"
          class="liquid-glass rounded-2xl p-5 md:p-6 cursor-pointer
                 hover:bg-white/5 transition-all duration-300 group"
          @click="router.push(`/notices/${item.id}`)"
        >
          <div class="flex items-start gap-4">
            <img
              v-if="resolveNoticeCover(item)"
              :src="resolveNoticeCover(item)"
              :alt="item.title"
              class="h-20 w-32 shrink-0 rounded-xl border border-white/10 object-cover"
            >

            <div class="min-w-0 flex-1">
              <div class="flex items-center gap-2 mb-2">
                <Pin v-if="item.topFlag === 1" :size="14" class="text-amber-400 shrink-0" />
                <span
                  class="inline-block px-2.5 py-0.5 rounded-full text-xs font-body
                         bg-white/10 text-white/70"
                >
                  {{ noticeTypeLabel(item.noticeType) }}
                </span>
                <span
                  v-if="item.readFlag === false"
                  class="inline-block rounded-full bg-teal-400/15 px-2.5 py-0.5 text-xs font-body text-teal-200"
                >
                  未读
                </span>
                <span
                  v-else
                  class="inline-block rounded-full bg-white/5 px-2.5 py-0.5 text-xs font-body text-white/40"
                >
                  已读
                </span>
              </div>
              <h3 class="text-white text-base font-body font-medium truncate group-hover:text-white/90 transition-colors">
                {{ item.title }}
              </h3>
            </div>

            <span class="mt-1 shrink-0 text-xs font-body text-white/30">
              {{ formatDate(item.publishTime || item.createTime) }}
            </span>
          </div>
        </div>
      </div>

      <div v-if="totalPages > 1" class="flex items-center justify-center gap-3 mt-8">
        <button
          :disabled="query.current <= 1"
          class="p-2 rounded-full text-white/50 hover:text-white hover:bg-white/10
                 transition-all cursor-pointer disabled:opacity-30 disabled:cursor-default"
          @click="goPage(query.current - 1)"
        >
          <ChevronLeft :size="18" />
        </button>
        <span class="text-white/60 text-sm font-body">{{ query.current }} / {{ totalPages }}</span>
        <button
          :disabled="query.current >= totalPages"
          class="p-2 rounded-full text-white/50 hover:text-white hover:bg-white/10
                 transition-all cursor-pointer disabled:opacity-30 disabled:cursor-default"
          @click="goPage(query.current + 1)"
        >
          <ChevronRight :size="18" />
        </button>
      </div>
    </div>
  </div>
</template>
