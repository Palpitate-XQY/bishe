<script setup lang="ts">
/**
 * 居民端我的活动页：查看报名记录、筛选活动状态、取消报名。
 */
import { computed, onMounted, reactive, ref, shallowRef } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ArrowLeft,
  CalendarCheck,
  ChevronLeft,
  ChevronRight,
  Clock,
  MapPin,
  Search,
  Users,
  XCircle,
} from 'lucide-vue-next'
import { cancelSignup, myActivityPage } from '@/api/activity'
import type { ActivityVO } from '@/types/activity'
import { buildFilePreviewUrl, withFileAccessToken } from '@/utils/file-url'

const router = useRouter()
const loading = shallowRef(false)
const actionId = shallowRef<number | null>(null)
const list = ref<ActivityVO[]>([])
const total = shallowRef(0)
const query = reactive({
  current: 1,
  size: 8,
  keyword: '',
  status: '',
})

let latestRequestId = 0

const statusTabs = [
  { label: '全部', value: '' },
  { label: '进行中', value: 'PUBLISHED' },
  { label: '已结束', value: 'FINISHED' },
]

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / query.size)))
const activeCount = computed(() => list.value.filter((item) => activityProgressLabel(item) === '进行中').length)
const signedCount = computed(() => list.value.filter((item) => item.signedByMe || item.signupStatus === 'SIGNED').length)

function formatDate(value?: string | null) {
  if (!value) return '-'
  return new Date(value).toLocaleString('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  })
}

function resolveActivityCover(item: ActivityVO) {
  if (item.coverFileId) {
    return buildFilePreviewUrl(item.coverFileId)
  }
  const attachment = item.attachments?.find((entry) => entry.contentType?.startsWith('image/'))
  return withFileAccessToken(attachment?.previewUrl || attachment?.accessUrl) || '/images/smart_community_bg.png'
}

function activityProgressLabel(item: ActivityVO) {
  if (item.status === 'FINISHED') return '已结束'
  if (item.status === 'RECALLED') return '已撤回'

  const start = item.activityStartTime ? new Date(item.activityStartTime).getTime() : 0
  const end = item.activityEndTime ? new Date(item.activityEndTime).getTime() : 0
  const now = Date.now()
  if (start && now < start) return '待开始'
  if (end && now > end) return '已结束'
  return '进行中'
}

function progressClass(item: ActivityVO) {
  const label = activityProgressLabel(item)
  if (label === '进行中') return 'bg-sky-500/20 text-sky-200'
  if (label === '待开始') return 'bg-amber-500/20 text-amber-200'
  if (label === '已撤回') return 'bg-rose-500/20 text-rose-200'
  return 'bg-white/10 text-white/55'
}

function canCancelSignup(item: ActivityVO) {
  return Boolean(item.signedByMe || item.signupStatus === 'SIGNED')
}

async function fetchData() {
  const requestId = ++latestRequestId
  loading.value = true
  try {
    const res = await myActivityPage({
      current: query.current,
      size: query.size,
      keyword: query.keyword.trim() || undefined,
      status: query.status || undefined,
    })
    if (requestId !== latestRequestId) return
    list.value = res.data.records || []
    total.value = Number(res.data.total || 0)
  } catch {
    if (requestId !== latestRequestId) return
    list.value = []
    total.value = 0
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

function changeStatus(status: string) {
  if (query.status === status) return
  query.status = status
  query.current = 1
  fetchData()
}

function goPage(page: number) {
  const nextPage = Math.min(Math.max(1, page), totalPages.value)
  if (nextPage === query.current) return
  query.current = nextPage
  fetchData()
}

async function handleCancel(item: ActivityVO) {
  if (!canCancelSignup(item)) return
  try {
    await ElMessageBox.confirm(`确定取消报名“${item.title}”吗？`, '取消报名', {
      confirmButtonText: '取消报名',
      cancelButtonText: '再想想',
      type: 'warning',
    })
    actionId.value = item.id
    await cancelSignup(item.id)
    ElMessage.success('已取消报名')
    await fetchData()
  } catch {
    // 用户取消或接口层已提示。
  } finally {
    actionId.value = null
  }
}

onMounted(fetchData)
</script>

<template>
  <div class="min-h-screen px-4 pb-12 pt-24 md:px-8 lg:px-16">
    <div class="mx-auto max-w-6xl">
      <button
        type="button"
        class="mb-6 flex cursor-pointer items-center gap-2 text-sm font-body text-white/55 transition-colors hover:text-white"
        @click="router.push('/activities')"
      >
        <ArrowLeft :size="16" />
        返回活动大厅
      </button>

      <section class="mb-6 rounded-[28px] border border-white/18 bg-white/[0.04] p-5 backdrop-blur-xl md:p-7">
        <div class="flex flex-col gap-5 md:flex-row md:items-end md:justify-between">
          <div>
            <p class="mb-2 inline-flex items-center gap-2 rounded-full bg-sky-500/15 px-3 py-1 text-xs font-body text-sky-100">
              <CalendarCheck :size="14" />
              我的报名
            </p>
            <h1 class="text-3xl font-heading italic tracking-tight text-white md:text-5xl">
              我的社区活动
            </h1>
            <p class="mt-2 max-w-2xl text-sm font-body text-white/58">
              集中查看已报名活动、活动时间和状态，需要调整时可以直接取消报名。
            </p>
          </div>

          <div class="grid grid-cols-2 gap-3 text-right md:min-w-[260px]">
            <div class="rounded-2xl border border-white/12 bg-black/15 p-3">
              <p class="text-xs font-body text-white/45">当前页报名</p>
              <p class="mt-1 text-2xl font-heading italic text-white">{{ signedCount }}</p>
            </div>
            <div class="rounded-2xl border border-white/12 bg-black/15 p-3">
              <p class="text-xs font-body text-white/45">进行中</p>
              <p class="mt-1 text-2xl font-heading italic text-white">{{ activeCount }}</p>
            </div>
          </div>
        </div>
      </section>

      <section class="mb-6 rounded-3xl border border-white/12 bg-black/15 p-4 backdrop-blur-xl">
        <div class="flex flex-col gap-3 md:flex-row md:items-center">
          <div class="relative flex-1">
            <Search class="absolute left-4 top-1/2 -translate-y-1/2 text-white/30" :size="18" />
            <input
              v-model="query.keyword"
              placeholder="搜索已报名活动..."
              class="w-full rounded-full border border-white/10 bg-white/5 py-3 pl-11 pr-4 text-sm font-body text-white placeholder-white/30 transition-all focus:border-white/25 focus:outline-none"
              @keyup.enter="handleSearch"
            />
          </div>

          <div class="flex flex-wrap gap-2">
            <button
              v-for="tab in statusTabs"
              :key="tab.value || 'all'"
              type="button"
              :class="[
                'rounded-full px-4 py-2 text-sm font-body transition',
                query.status === tab.value
                  ? 'bg-white/18 text-white'
                  : 'bg-white/5 text-white/60 hover:bg-white/10 hover:text-white',
              ]"
              @click="changeStatus(tab.value)"
            >
              {{ tab.label }}
            </button>
          </div>

          <button
            type="button"
            class="rounded-full border border-white/16 bg-white/8 px-5 py-3 text-sm font-body text-white transition hover:bg-white/12"
            @click="handleSearch"
          >
            搜索
          </button>
        </div>
      </section>

      <div v-if="loading" class="flex justify-center py-20">
        <div class="h-8 w-8 animate-spin rounded-full border-2 border-white/20 border-t-white/70" />
      </div>

      <div v-else-if="list.length === 0" class="rounded-3xl border border-white/12 bg-white/[0.04] py-16 text-center">
        <CalendarCheck class="mx-auto text-white/30" :size="42" />
        <p class="mt-4 text-sm font-body text-white/50">暂无报名活动</p>
        <button
          type="button"
          class="mt-5 rounded-full bg-white/12 px-5 py-2.5 text-sm font-body text-white transition hover:bg-white/18"
          @click="router.push('/activities')"
        >
          去活动大厅看看
        </button>
      </div>

      <div v-else class="grid grid-cols-1 gap-4 md:grid-cols-2">
        <article
          v-for="item in list"
          :key="item.id"
          class="group overflow-hidden rounded-3xl border border-white/12 bg-white/[0.04] backdrop-blur-xl transition hover:border-white/22 hover:bg-white/[0.06]"
        >
          <button type="button" class="block w-full text-left" @click="router.push(`/activities/${item.id}`)">
            <div class="relative h-44 overflow-hidden bg-black/20">
              <img
                :src="resolveActivityCover(item)"
                :alt="item.title"
                class="h-full w-full object-cover transition duration-500 group-hover:scale-105"
              />
              <span
                :class="['absolute left-4 top-4 rounded-full px-3 py-1 text-xs font-body backdrop-blur', progressClass(item)]"
              >
                {{ activityProgressLabel(item) }}
              </span>
            </div>
          </button>

          <div class="p-5">
            <div class="mb-3 flex items-start justify-between gap-3">
              <button type="button" class="min-w-0 text-left" @click="router.push(`/activities/${item.id}`)">
                <h2 class="truncate text-2xl font-heading italic leading-tight text-white">
                  {{ item.title }}
                </h2>
                <p v-if="item.mySignupTime" class="mt-1 text-xs font-body text-sky-100/75">
                  报名时间 {{ formatDate(item.mySignupTime) }}
                </p>
              </button>
            </div>

            <div class="space-y-2 text-sm font-body text-white/55">
              <p class="flex items-center gap-2">
                <Clock :size="15" class="shrink-0 text-white/35" />
                {{ formatDate(item.activityStartTime) }} - {{ formatDate(item.activityEndTime) }}
              </p>
              <p v-if="item.location" class="flex items-center gap-2">
                <MapPin :size="15" class="shrink-0 text-white/35" />
                <span class="truncate">{{ item.location }}</span>
              </p>
              <p v-if="item.maxParticipants" class="flex items-center gap-2">
                <Users :size="15" class="shrink-0 text-white/35" />
                人数上限 {{ item.maxParticipants }} 人
              </p>
            </div>

            <div class="mt-5 flex flex-wrap gap-2">
              <button
                type="button"
                class="rounded-full bg-white/10 px-4 py-2 text-sm font-body text-white transition hover:bg-white/16"
                @click="router.push(`/activities/${item.id}`)"
              >
                查看详情
              </button>
              <button
                v-if="canCancelSignup(item)"
                type="button"
                :disabled="actionId === item.id"
                class="inline-flex items-center gap-2 rounded-full border border-rose-200/20 bg-rose-500/10 px-4 py-2 text-sm font-body text-rose-100 transition hover:bg-rose-500/16 disabled:cursor-not-allowed disabled:opacity-60"
                @click="handleCancel(item)"
              >
                <XCircle :size="15" />
                {{ actionId === item.id ? '处理中...' : '取消报名' }}
              </button>
              <span
                v-else
                class="rounded-full border border-white/12 bg-white/5 px-4 py-2 text-sm font-body text-white/48"
              >
                {{ item.signupStatus === 'CANCELED' ? '已取消' : '不可取消' }}
              </span>
            </div>
          </div>
        </article>
      </div>

      <div v-if="totalPages > 1" class="mt-8 flex items-center justify-center gap-3">
        <button
          type="button"
          :disabled="query.current <= 1"
          class="rounded-full p-2 text-white/50 transition hover:bg-white/10 hover:text-white disabled:opacity-30"
          @click="goPage(query.current - 1)"
        >
          <ChevronLeft :size="18" />
        </button>
        <span class="text-sm font-body text-white/60">{{ query.current }} / {{ totalPages }}</span>
        <button
          type="button"
          :disabled="query.current >= totalPages"
          class="rounded-full p-2 text-white/50 transition hover:bg-white/10 hover:text-white disabled:opacity-30"
          @click="goPage(query.current + 1)"
        >
          <ChevronRight :size="18" />
        </button>
      </div>
    </div>
  </div>
</template>
