<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { storeToRefs } from 'pinia'
import { getLatestAnalyticsReport } from '@/api/analytics'
import type { AnalyticsReportVO } from '@/types/analytics'
import { useAppStore } from '@/stores/app'
import { useUserStore } from '@/stores/user'
import { resolveAdminMenus } from '@/utils/permission'
import { renderSummaryMarkdown } from '@/utils/markdown'

const router = useRouter()
const route = useRoute()
const appStore = useAppStore()
const userStore = useUserStore()

const { dashboardOverview } = storeToRefs(appStore)
const { permissionCodes } = storeToRefs(userStore)

const latestAnalyticsReport = ref<AnalyticsReportVO | null>(null)
const analyticsLoading = ref(false)

const cards = computed(() => dashboardOverview.value?.cards || [])
const menuItems = computed(() => resolveAdminMenus(permissionCodes.value).flatMap((group) => group.items).slice(0, 6))
const dashboardTitle = computed(() => (route.meta.title as string) || '角色看板')
const dashboardCode = computed(() => dashboardOverview.value?.dashboardCode || 'DASH_GENERAL')
const canViewAnalytics = computed(
  () =>
    permissionCodes.value.includes('analytics:report:view') ||
    permissionCodes.value.includes('analytics:wordcloud:view'),
)
const analyticsSummaryHtml = computed(() =>
  renderSummaryMarkdown(latestAnalyticsReport.value?.summaryHtml, latestAnalyticsReport.value?.summaryMarkdown),
)

async function loadLatestAnalytics() {
  if (!canViewAnalytics.value) {
    latestAnalyticsReport.value = null
    return
  }
  analyticsLoading.value = true
  try {
    const res = await getLatestAnalyticsReport('DAILY')
    latestAnalyticsReport.value = res.data
  } catch {
    latestAnalyticsReport.value = null
  } finally {
    analyticsLoading.value = false
  }
}

onMounted(async () => {
  if (!dashboardOverview.value) {
    await appStore.fetchDashboardOverview()
  }
  await loadLatestAnalytics()
})
</script>

<template>
  <div class="dashboard-page space-y-5">
    <section class="dashboard-panel dashboard-hero liquid-glass rounded-3xl p-6 md:p-8">
      <p class="text-xs uppercase tracking-wider text-white/72 font-body">Dashboard</p>
      <h2 class="mt-2 text-3xl font-heading italic tracking-tight text-white">{{ dashboardTitle }}</h2>
      <p class="mt-2 text-sm text-white/82 font-body">
        当前看板编码：{{ dashboardCode }}，默认首页路由：{{ dashboardOverview?.defaultHomeRoute || '/dashboard/general' }}
      </p>
    </section>

    <section class="grid grid-cols-1 gap-4 md:grid-cols-2 xl:grid-cols-4">
      <article v-for="card in cards" :key="card.code" class="dashboard-card liquid-glass rounded-2xl p-5">
        <p class="text-xs text-white/76 font-body">{{ card.title }}</p>
        <p class="mt-3 text-3xl font-heading italic text-white">{{ card.value }}</p>
        <p class="mt-2 text-xs text-white/72 font-body">{{ card.description }}</p>
      </article>
      <article v-if="cards.length === 0" class="dashboard-card liquid-glass rounded-2xl p-5 md:col-span-2 xl:col-span-4">
        <p class="text-sm text-white/82 font-body">当前角色暂无可展示卡片，后续可由后端看板策略动态下发。</p>
      </article>
    </section>

    <section v-if="canViewAnalytics" class="dashboard-panel liquid-glass rounded-3xl p-6">
      <div class="flex items-center justify-between gap-3">
        <h3 class="text-sm text-white/90 font-body">智能日报摘要</h3>
        <el-button size="small" @click="router.push('/dashboard/analytics')">进入分析中心</el-button>
      </div>
      <div v-loading="analyticsLoading" class="mt-3">
        <p v-if="!latestAnalyticsReport" class="text-sm text-white/82 font-body">暂无分析摘要</p>
        <div
          v-else
          class="report-markdown rounded-xl border border-white/12 bg-black/30 p-3 text-sm text-white/88 font-body"
          v-html="analyticsSummaryHtml"
        />
      </div>
    </section>

    <section class="dashboard-panel liquid-glass rounded-3xl p-6">
      <h3 class="mb-4 text-sm text-white/90 font-body">常用管理入口</h3>
      <div class="flex flex-wrap gap-3">
        <button
          v-for="item in menuItems"
          :key="item.key"
          type="button"
          class="dashboard-shortcut liquid-glass rounded-full px-4 py-2 text-sm text-white/92 font-body hover:text-white transition-all"
          @click="router.push(item.route)"
        >
          {{ item.label }}
        </button>
      </div>
    </section>
  </div>
</template>

<style scoped>
.dashboard-panel,
.dashboard-card,
.dashboard-shortcut {
  background:
    linear-gradient(145deg, rgba(7, 22, 36, 0.62), rgba(8, 28, 38, 0.42)),
    rgba(5, 15, 24, 0.46);
  border: 1px solid rgba(215, 245, 255, 0.2);
  box-shadow:
    0 18px 42px rgba(0, 0, 0, 0.24),
    inset 0 1px 0 rgba(255, 255, 255, 0.12);
  -webkit-backdrop-filter: blur(18px);
  backdrop-filter: blur(18px);
}

.dashboard-hero {
  background:
    linear-gradient(145deg, rgba(7, 22, 36, 0.68), rgba(8, 31, 42, 0.48)),
    rgba(4, 13, 22, 0.5);
}

.dashboard-card {
  min-height: 8.75rem;
}

.dashboard-shortcut {
  background:
    linear-gradient(145deg, rgba(13, 43, 55, 0.7), rgba(8, 25, 38, 0.52)),
    rgba(5, 15, 24, 0.5);
}

.dashboard-shortcut:hover {
  border-color: rgba(219, 250, 255, 0.34);
  box-shadow:
    0 14px 34px rgba(0, 0, 0, 0.26),
    inset 0 1px 0 rgba(255, 255, 255, 0.16);
}

.report-markdown :deep(h1),
.report-markdown :deep(h2),
.report-markdown :deep(h3) {
  margin: 0.5rem 0 0.35rem;
  font-family: var(--font-heading);
  font-style: italic;
  color: rgba(255, 255, 255, 0.94);
}

.report-markdown :deep(p) {
  margin: 0.35rem 0;
}
.report-markdown :deep(p),
.report-markdown :deep(li),
.report-markdown :deep(strong) {
  color: rgba(255, 255, 255, 0.86);
  font-family: var(--font-body);
}

.report-markdown :deep(ul) {
  margin: 0.35rem 0;
  padding-left: 1.25rem;
  list-style-type: disc;
}

.report-markdown :deep(ol) {
  margin: 0.35rem 0;
  padding-left: 1.25rem;
  list-style-type: decimal;
}

.report-markdown :deep(table) {
  width: 100%;
  margin: 0.45rem 0;
  border-collapse: collapse;
  font-size: 0.78rem;
}

.report-markdown :deep(th),
.report-markdown :deep(td) {
  border: 1px solid rgba(255, 255, 255, 0.16);
  padding: 0.25rem 0.35rem;
  text-align: left;
}
</style>
