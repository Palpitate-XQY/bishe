<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AdminPageShell from '@/components/admin/AdminPageShell.vue'
import AdminTablePager from '@/components/admin/AdminTablePager.vue'
import AnalyticsCoverageGrid from '@/components/analytics/AnalyticsCoverageGrid.vue'
import { useAdminTable } from '@/composables/useAdminTable'
import { useActionPermission } from '@/composables/useActionPermission'
import { useUserStore } from '@/stores/user'
import {
  analyticsReportCoverage,
  analyticsReportPage,
  deleteAnalyticsReport,
  generateAnalyticsReport,
  generateAnalyticsReportsBatch,
  getAnalyticsAiStatus,
  getAnalyticsReport,
  getAnalyticsWordCloud,
  updateAnalyticsReport,
} from '@/api/analytics'
import { orgTree } from '@/api/org'
import type { AnalyticsAiStatusVO, AnalyticsPeriodType, AnalyticsReportCoverageItemVO, AnalyticsReportVO, AnalyticsWordCloudVO } from '@/types/analytics'
import type { OrgTreeVO } from '@/types/org'
import { renderSummaryMarkdown } from '@/utils/markdown'

interface ComplexOption {
  id: number
  name: string
}

const { can } = useActionPermission()
const userStore = useUserStore()

const anchorDate = ref(formatDate(new Date()))
const periodType = ref<AnalyticsPeriodType>(suggestPeriodType(anchorDate.value))
const activeTab = ref<'reports' | 'wordcloud'>('reports')
const selectedComplexOrgId = ref<number>()
const complexOptions = ref<ComplexOption[]>([])
const loadingComplex = ref(false)

const selectedReport = ref<AnalyticsReportVO | null>(null)
const reportLoading = ref(false)
const reportError = ref('')
const wordCloudLoading = ref(false)
const generatingType = ref<AnalyticsPeriodType | ''>('')
const batchGenerating = ref(false)
const wordCloudError = ref('')
const wordCloudData = ref<AnalyticsWordCloudVO | null>(null)
const coverageLoading = ref(false)
const coverageError = ref('')
const coverageItems = ref<AnalyticsReportCoverageItemVO[]>([])
const aiStatus = ref<AnalyticsAiStatusVO | null>(null)
const aiStatusLoading = ref(false)

const wordCloudRef = ref<HTMLDivElement | null>(null)
let echartsModule: typeof import('echarts') | null = null
let echartsLoader: Promise<void> | null = null
let wordCloudChart: import('echarts').ECharts | null = null
let syncingSelection = false

const table = useAdminTable<
  AnalyticsReportVO,
  { current: number; size: number; periodType: AnalyticsPeriodType; complexOrgId?: number }
>(
  {
    current: 1,
    size: 10,
    periodType: periodType.value,
    complexOrgId: undefined,
  },
  (query) => analyticsReportPage(query),
)

const detailVisible = ref(false)
const detailReport = ref<AnalyticsReportVO | null>(null)
const editVisible = ref(false)
const editSubmitting = ref(false)
const editForm = ref({
  id: 0,
  summaryMarkdown: '',
  residentSummaryMarkdown: '',
  status: 'SUCCESS',
})

const canGenerate = computed(() => userStore.roleCodes.includes('SUPER_ADMIN') || can('analytics:report:generate'))
const canViewWordCloud = computed(() => can('analytics:wordcloud:view'))
const canViewReports = computed(() => can('analytics:report:view'))
const canManageReports = computed(() => userStore.roleCodes.includes('SUPER_ADMIN'))
const selectedPeriodLabel = computed(() => (periodType.value === 'DAILY' ? '日报' : '周报'))
const selectedComplexName = computed(() => complexOptions.value.find((item) => item.id === selectedComplexOrgId.value)?.name || '-')
const reportWindowLabel = computed(() => buildWindowLabel(anchorDate.value, periodType.value))
const selectedReportAdminHtml = computed(() => renderReportSummary(selectedReport.value))
const selectedReportResidentHtml = computed(() => renderReportSummary(selectedReport.value, 'resident'))
const hasSelectedReport = computed(() => Boolean(selectedReport.value?.id))
const generationLoading = computed(() => Boolean(generatingType.value))
const suggestedType = computed(() => suggestPeriodType(anchorDate.value))
const suggestedText = computed(() => (suggestedType.value === 'DAILY' ? '周一至周六默认生成日报' : '周日默认生成周报'))
const coverageTotalCount = computed(() => coverageItems.value.length)
const coverageGeneratedCount = computed(() => coverageItems.value.filter((item) => item.generated).length)
const missingCoverageItems = computed(() => coverageItems.value.filter((item) => !item.generated))
const currentCoverageItem = computed(() => coverageItems.value.find((item) => item.complexOrgId === selectedComplexOrgId.value))
const currentReportStateLabel = computed(() => (currentCoverageItem.value?.generated ? '本周期已生成' : '本周期未生成'))
const batchGenerateDisabled = computed(() => !canGenerate.value || batchGenerating.value || missingCoverageItems.value.length === 0)
const hotspotItems = computed(() => wordCloudData.value?.hotspots || [])
const sourceStats = computed(() => wordCloudData.value?.sourceStats || [])
const topWordItems = computed(() => wordCloudData.value?.items?.slice(0, 10) || [])
const overallRiskTagType = computed(() => riskTagType(wordCloudData.value?.overallRiskLevel))
const aiStatusTagType = computed(() => {
  if (!aiStatus.value) return 'info'
  if (!aiStatus.value.enabled || !aiStatus.value.configured) return 'danger'
  return 'success'
})
const aiStatusLabel = computed(() => {
  if (!aiStatus.value) return 'AI状态未知'
  if (!aiStatus.value.enabled) return 'AI未启用'
  return aiStatus.value.configured ? `${aiStatus.value.provider} 已配置` : `${aiStatus.value.provider} 未配置`
})

watch(periodType, async (value) => {
  table.query.periodType = value
  table.query.current = 1
  await refreshAll()
})

watch(anchorDate, async (value) => {
  const nextType = suggestPeriodType(value)
  if (periodType.value !== nextType) {
    periodType.value = nextType
    return
  }
  await refreshAll()
})

watch(selectedComplexOrgId, async (value) => {
  table.query.complexOrgId = value
  table.query.current = 1
  if (!syncingSelection) {
    await refreshSelectedScope()
  }
})

watch(activeTab, async () => {
  await nextTick()
  await renderWordCloud()
})

watch(wordCloudData, async () => {
  await renderWordCloud()
})

function parseLocalDate(value: string) {
  return new Date(`${value}T00:00:00`)
}

function formatDate(date: Date) {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

function suggestPeriodType(value: string): AnalyticsPeriodType {
  const day = parseLocalDate(value).getDay()
  return day === 0 ? 'WEEKLY' : 'DAILY'
}

function buildWindowLabel(value: string, type: AnalyticsPeriodType) {
  const date = parseLocalDate(value)
  if (type === 'DAILY') {
    return formatDate(date)
  }
  const day = date.getDay()
  const mondayOffset = day === 0 ? -6 : 1 - day
  const start = new Date(date)
  start.setDate(date.getDate() + mondayOffset)
  const end = new Date(start)
  end.setDate(start.getDate() + 6)
  return `${formatDate(start)} 至 ${formatDate(end)}`
}

function renderReportSummary(report: AnalyticsReportVO | null | undefined, audience: 'admin' | 'resident' = 'admin') {
  if (!report) return ''
  if (audience === 'resident') {
    return renderSummaryMarkdown(report.residentSummaryHtml, report.residentSummaryMarkdown)
  }
  return renderSummaryMarkdown(report.summaryHtml, report.summaryMarkdown)
}

function flattenComplexes(nodes: OrgTreeVO[], collector: ComplexOption[] = []) {
  for (const node of nodes || []) {
    if (node.orgType === 'COMPLEX' && node.status === 1) {
      collector.push({ id: node.id, name: node.orgName })
    }
    if (node.children?.length) {
      flattenComplexes(node.children, collector)
    }
  }
  return collector
}

function metricValue(key: string) {
  const value = selectedReport.value?.metrics?.[key]
  if (typeof value === 'number') return value
  if (typeof value === 'string' && value.trim()) return Number(value)
  return 0
}

function formatAiMode(report: AnalyticsReportVO | null | undefined) {
  if (!report) return '-'
  return report.aiMode === 'AI' ? `AI生成 · ${report.modelName || '-'}` : `模板兜底 · ${report.modelName || '-'}`
}

function riskLabel(level?: string | null) {
  if (level === 'HIGH') return '高风险'
  if (level === 'MEDIUM') return '中风险'
  return '低风险'
}

function riskTagType(level?: string | null) {
  if (level === 'HIGH') return 'danger'
  if (level === 'MEDIUM') return 'warning'
  return 'success'
}

async function loadComplexOptions() {
  loadingComplex.value = true
  try {
    const res = await orgTree({ status: 1 })
    complexOptions.value = flattenComplexes(res.data || [])
    if (!selectedComplexOrgId.value && complexOptions.value.length > 0) {
      syncingSelection = true
      selectedComplexOrgId.value = complexOptions.value[0].id
      await nextTick()
      syncingSelection = false
    }
    table.query.complexOrgId = selectedComplexOrgId.value
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载小区列表失败')
  } finally {
    loadingComplex.value = false
  }
}

async function loadAiStatus() {
  if (!canViewReports.value) return
  aiStatusLoading.value = true
  try {
    const res = await getAnalyticsAiStatus()
    aiStatus.value = res.data
  } catch {
    aiStatus.value = null
  } finally {
    aiStatusLoading.value = false
  }
}

function syncSelectionWithCoverage(items: AnalyticsReportCoverageItemVO[]) {
  if (!items.length) return
  const ids = new Set(items.map((item) => item.complexOrgId))
  if (selectedComplexOrgId.value && ids.has(selectedComplexOrgId.value)) return
  syncingSelection = true
  selectedComplexOrgId.value = items[0].complexOrgId
  table.query.complexOrgId = selectedComplexOrgId.value
  nextTick(() => {
    syncingSelection = false
  })
}

async function loadCoverage() {
  if (!canViewReports.value) {
    coverageItems.value = []
    return
  }
  coverageLoading.value = true
  coverageError.value = ''
  try {
    const res = await analyticsReportCoverage({
      periodType: periodType.value,
      anchorDate: anchorDate.value || undefined,
    })
    coverageItems.value = res.data || []
    syncSelectionWithCoverage(coverageItems.value)
  } catch (error) {
    coverageItems.value = []
    coverageError.value = error instanceof Error ? error.message : '报表覆盖状态加载失败'
  } finally {
    coverageLoading.value = false
  }
}

async function ensureEchartsLoaded() {
  if (echartsModule) return
  if (!echartsLoader) {
    echartsLoader = Promise.all([import('echarts'), import('echarts-wordcloud')])
      .then(([module]) => {
        echartsModule = module
      })
      .finally(() => {
        echartsLoader = null
      })
  }
  await echartsLoader
}

async function ensureWordCloudChart() {
  if (!wordCloudRef.value) return null
  await ensureEchartsLoaded()
  if (!echartsModule) return null
  if (!wordCloudChart) {
    wordCloudChart = echartsModule.init(wordCloudRef.value)
  }
  return wordCloudChart
}

async function renderWordCloud() {
  if (!canViewWordCloud.value) return
  const chart = await ensureWordCloudChart()
  if (!chart) return
  const items = wordCloudData.value?.items || []
  chart.setOption(
    {
      backgroundColor: 'transparent',
      tooltip: { show: true },
      series: [
        {
          type: 'wordCloud',
          shape: 'circle',
          gridSize: 10,
          sizeRange: [14, 52],
          rotationRange: [-45, 90],
          drawOutOfBound: false,
          textStyle: {
            color: () => {
              const palette = ['#d6f7ff', '#9ad9ff', '#7dd3fc', '#a7f3d0', '#dbeafe', '#f8fafc']
              return palette[Math.floor(Math.random() * palette.length)]
            },
            fontFamily: 'Barlow, sans-serif',
            fontWeight: 600,
          },
          emphasis: {
            textStyle: {
              shadowBlur: 8,
              shadowColor: 'rgba(255,255,255,0.4)',
            },
          },
          data: items.map((item) => ({
            name: item.word,
            value: item.weight,
          })),
        },
      ],
    } as any,
    true,
  )
  chart.resize()
}

async function loadSelectedReport() {
  if (!canViewReports.value || !selectedComplexOrgId.value) {
    selectedReport.value = null
    return
  }
  reportLoading.value = true
  reportError.value = ''
  try {
    const res = await getAnalyticsReport({
      periodType: periodType.value,
      anchorDate: anchorDate.value || undefined,
      complexOrgId: selectedComplexOrgId.value,
    })
    selectedReport.value = res.data
  } catch (error) {
    selectedReport.value = null
    reportError.value = error instanceof Error ? error.message : '报告加载失败'
  } finally {
    reportLoading.value = false
  }
}

async function loadWordCloud() {
  if (!canViewWordCloud.value || !selectedComplexOrgId.value) {
    wordCloudData.value = null
    return
  }
  wordCloudLoading.value = true
  wordCloudError.value = ''
  try {
    const res = await getAnalyticsWordCloud({
      periodType: periodType.value,
      anchorDate: anchorDate.value || undefined,
      complexOrgId: selectedComplexOrgId.value,
    })
    wordCloudData.value = res.data
  } catch (error) {
    wordCloudData.value = null
    wordCloudError.value = error instanceof Error ? error.message : '热点洞察加载失败'
  } finally {
    wordCloudLoading.value = false
  }
}

async function loadReportPage() {
  if (!canViewReports.value) {
    table.records.value = []
    table.total.value = 0
    return
  }
  await table.load()
}

async function refreshSelectedScope() {
  await Promise.all([loadSelectedReport(), loadWordCloud(), loadReportPage()])
}

async function refreshAll() {
  await loadCoverage()
  await refreshSelectedScope()
}

async function handleGenerate(type: AnalyticsPeriodType, force = false) {
  if (!canGenerate.value) return
  if (!selectedComplexOrgId.value) {
    ElMessage.warning('请先选择小区')
    return
  }
  generatingType.value = type
  try {
    await generateAnalyticsReport({
      periodType: type,
      anchorDate: anchorDate.value || undefined,
      force,
      complexOrgId: selectedComplexOrgId.value,
    })
    periodType.value = type
    table.query.periodType = type
    ElMessage.success(`${type === 'DAILY' ? '日报' : '周报'}已生成`)
    await refreshAll()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '生成分析报告失败')
  } finally {
    generatingType.value = ''
  }
}

function handleCoverageSelect(item: AnalyticsReportCoverageItemVO) {
  selectedComplexOrgId.value = item.complexOrgId
  activeTab.value = 'reports'
}

async function handleGenerateMissingReports() {
  if (batchGenerateDisabled.value) return
  const missingItems = missingCoverageItems.value
  if (!missingItems.length) {
    ElMessage.success('当前周期所有小区报表均已生成')
    return
  }
  try {
    await ElMessageBox.confirm(
      `将为 ${missingItems.length} 个小区补齐 ${selectedPeriodLabel.value}，生成过程可能需要一些时间。`,
      '生成缺失报表',
      {
        confirmButtonText: '开始生成',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    ElMessage.error(error instanceof Error ? error.message : '确认生成失败')
    return
  }

  batchGenerating.value = true
  try {
    const res = await generateAnalyticsReportsBatch({
      periodType: periodType.value,
      anchorDate: anchorDate.value || undefined,
      force: false,
      complexOrgIds: missingItems.map((item) => item.complexOrgId),
    })
    const result = res.data
    if (result.failedCount > 0) {
      ElMessage.warning(`已生成 ${result.successCount} 份，失败 ${result.failedCount} 份`)
    } else {
      ElMessage.success(`已生成 ${result.successCount} 份${selectedPeriodLabel.value}`)
    }
    await refreshAll()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '批量生成报表失败')
  } finally {
    batchGenerating.value = false
  }
}

async function handleRegenerateAllReports() {
  if (!canGenerate.value || batchGenerating.value || coverageItems.value.length === 0) return
  try {
    await ElMessageBox.confirm(
      `将强制重新生成当前周期 ${coverageItems.value.length} 个小区的 ${selectedPeriodLabel.value}，已有报告会被覆盖。`,
      '重新生成全部报表',
      {
        confirmButtonText: '重新生成',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    ElMessage.error(error instanceof Error ? error.message : '确认生成失败')
    return
  }

  batchGenerating.value = true
  try {
    const res = await generateAnalyticsReportsBatch({
      periodType: periodType.value,
      anchorDate: anchorDate.value || undefined,
      force: true,
      complexOrgIds: coverageItems.value.map((item) => item.complexOrgId),
    })
    const result = res.data
    if (result.failedCount > 0) {
      ElMessage.warning(`已重新生成 ${result.successCount} 份，失败 ${result.failedCount} 份`)
    } else {
      ElMessage.success(`已重新生成 ${result.successCount} 份${selectedPeriodLabel.value}`)
    }
    await refreshAll()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '重新生成报表失败')
  } finally {
    batchGenerating.value = false
  }
}

function openReportDetail(report: AnalyticsReportVO) {
  detailReport.value = report
  detailVisible.value = true
}

function openEditReport(report: AnalyticsReportVO) {
  editForm.value = {
    id: report.id,
    summaryMarkdown: report.summaryMarkdown || '',
    residentSummaryMarkdown: report.residentSummaryMarkdown || '',
    status: report.status || 'SUCCESS',
  }
  editVisible.value = true
}

async function submitReportEdit() {
  if (!editForm.value.id) return
  editSubmitting.value = true
  try {
    await updateAnalyticsReport(editForm.value.id, {
      summaryMarkdown: editForm.value.summaryMarkdown,
      residentSummaryMarkdown: editForm.value.residentSummaryMarkdown,
      status: editForm.value.status,
    })
    ElMessage.success('报告已更新')
    editVisible.value = false
    await refreshAll()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '报告更新失败')
  } finally {
    editSubmitting.value = false
  }
}

async function removeReport(report: AnalyticsReportVO) {
  try {
    await ElMessageBox.confirm(`确认删除 ${report.reportDate} 的报告吗？`, '删除报告', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning',
    })
    await deleteAnalyticsReport(report.id)
    ElMessage.success('报告已删除')
    await refreshAll()
  } catch (error) {
    if (error === 'cancel') return
    ElMessage.error(error instanceof Error ? error.message : '删除报告失败')
  }
}

function resizeChart() {
  wordCloudChart?.resize()
}

onMounted(async () => {
  window.addEventListener('resize', resizeChart)
  await loadAiStatus()
  await loadComplexOptions()
  await refreshAll()
  await nextTick()
  await renderWordCloud()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resizeChart)
  if (wordCloudChart) {
    wordCloudChart.dispose()
    wordCloudChart = null
  }
})
</script>

<template>
  <AdminPageShell title="智能分析中心" description="每个小区独立生成日报和周报，周一至周六为日报，周日为周报。">
    <template #header-extra>
      <div class="flex flex-wrap items-center gap-2">
        <el-segmented
          v-model="periodType"
          :options="[
            { label: '日报', value: 'DAILY' },
            { label: '周报', value: 'WEEKLY' },
          ]"
        />
        <el-date-picker
          v-model="anchorDate"
          type="date"
          value-format="YYYY-MM-DD"
          placeholder="选择日期"
          style="width: 160px"
        />
        <el-select v-model="selectedComplexOrgId" filterable clearable style="width: 220px" :loading="loadingComplex" placeholder="选择小区">
          <el-option v-for="item in complexOptions" :key="item.id" :label="item.name" :value="item.id" />
        </el-select>
        <el-button v-if="canGenerate" type="primary" :loading="generatingType === 'DAILY'" @click="handleGenerate('DAILY')">
          生成日报
        </el-button>
        <el-button v-if="canGenerate" type="primary" plain :loading="generatingType === 'WEEKLY'" @click="handleGenerate('WEEKLY')">
          生成周报
        </el-button>
        <el-button
          v-if="canGenerate"
          :disabled="batchGenerateDisabled"
          :loading="batchGenerating"
          @click="handleGenerateMissingReports"
        >
          生成全部缺失
        </el-button>
        <el-button
          v-if="canGenerate"
          :disabled="batchGenerating || coverageItems.length === 0"
          :loading="batchGenerating"
          @click="handleRegenerateAllReports"
        >
          重新生成全部
        </el-button>
      </div>
    </template>

    <div class="space-y-4">
      <section class="grid grid-cols-1 gap-3 md:grid-cols-4">
        <div class="analytics-stat">
          <span>当前小区</span>
          <strong>{{ selectedComplexName }}</strong>
        </div>
        <div class="analytics-stat">
          <span>当前周期</span>
          <strong>{{ selectedPeriodLabel }}</strong>
        </div>
        <div class="analytics-stat">
          <span>生成覆盖</span>
          <strong>{{ coverageGeneratedCount }} / {{ coverageTotalCount }}</strong>
          <small>{{ currentReportStateLabel }}</small>
        </div>
        <div class="analytics-stat">
          <span>统计区间</span>
          <strong>{{ reportWindowLabel }}</strong>
          <small>{{ suggestedText }}</small>
        </div>
      </section>

      <section class="liquid-glass rounded-3xl p-4 md:p-5">
        <el-tabs v-model="activeTab">
          <el-tab-pane label="报告中心" name="reports">
            <div v-if="!canViewReports" class="rounded-2xl border border-white/20 bg-black/20 p-4 text-sm text-white/75">
              当前账号无报告查看权限。
            </div>
            <template v-else>
              <el-alert v-if="reportError" class="mb-4" type="error" :closable="false" :title="reportError" />
              <el-alert v-if="coverageError" class="mb-4" type="error" :closable="false" :title="coverageError" />

              <div class="coverage-actions">
                <div>
                  <h3>本周期生成状态</h3>
                  <p>{{ reportWindowLabel }} · {{ selectedPeriodLabel }} · 缺失 {{ missingCoverageItems.length }} 个小区</p>
                  <p v-if="aiStatus" class="ai-status-line">
                    <el-tag :type="aiStatusTagType" effect="dark" size="small">
                      {{ aiStatusLabel }}
                    </el-tag>
                    <span>{{ aiStatus.model }} · {{ aiStatus.message }}</span>
                  </p>
                </div>
                <div class="flex flex-wrap items-center gap-2">
                  <el-button :loading="aiStatusLoading" @click="loadAiStatus">刷新AI状态</el-button>
                  <el-button
                    v-if="canGenerate"
                    :disabled="batchGenerateDisabled"
                    :loading="batchGenerating"
                    @click="handleGenerateMissingReports"
                  >
                    生成全部缺失
                  </el-button>
                  <el-button
                    v-if="canGenerate"
                    :disabled="batchGenerating || coverageItems.length === 0"
                    :loading="batchGenerating"
                    @click="handleRegenerateAllReports"
                  >
                    重新生成全部
                  </el-button>
                  <el-button v-if="canGenerate && hasSelectedReport" :loading="generationLoading" @click="handleGenerate(periodType, true)">
                    重新生成当前
                  </el-button>
                </div>
              </div>

              <AnalyticsCoverageGrid
                class="mb-4"
                :items="coverageItems"
                :selected-complex-org-id="selectedComplexOrgId"
                :loading="coverageLoading"
                @select="handleCoverageSelect"
              />

              <div v-loading="reportLoading" class="space-y-4">
                <div v-if="hasSelectedReport" class="grid grid-cols-1 gap-4 xl:grid-cols-2">
                  <article class="report-panel">
                    <div class="report-panel__head">
                      <div>
                        <p>后台管理版</p>
                        <h3>{{ selectedPeriodLabel }}运营研判</h3>
                      </div>
                      <span>{{ formatAiMode(selectedReport) }}</span>
                    </div>
                    <div class="grid grid-cols-3 gap-2">
                      <div class="metric-chip">
                        <span>公告</span>
                        <strong>{{ metricValue('noticePublishedCount') }}</strong>
                      </div>
                      <div class="metric-chip">
                        <span>活动</span>
                        <strong>{{ metricValue('activityPublishedCount') }}</strong>
                      </div>
                      <div class="metric-chip">
                        <span>报修</span>
                        <strong>{{ metricValue('repairCreatedCount') }}</strong>
                      </div>
                    </div>
                    <div class="report-markdown mt-3 rounded-xl border border-white/10 bg-black/20 p-4 text-sm" v-html="selectedReportAdminHtml" />
                  </article>

                  <article class="report-panel">
                    <div class="report-panel__head">
                      <div>
                        <p>居民前台版</p>
                        <h3>{{ selectedPeriodLabel }}社区简报</h3>
                      </div>
                      <span>{{ selectedReport?.generatedAt }}</span>
                    </div>
                    <div class="report-markdown rounded-xl border border-white/10 bg-black/20 p-4 text-sm" v-html="selectedReportResidentHtml" />
                  </article>
                </div>

                <div v-else class="report-empty">
                  <h3>{{ selectedComplexName }} {{ reportWindowLabel }} 尚未生成{{ selectedPeriodLabel }}</h3>
                  <p>系统会按规则自动生成；如需提前查看，可直接点击生成日报或生成周报。</p>
                  <div v-if="canGenerate" class="mt-4 flex flex-wrap justify-center gap-2">
                    <el-button type="primary" :loading="generatingType === 'DAILY'" @click="handleGenerate('DAILY')">生成日报</el-button>
                    <el-button type="primary" plain :loading="generatingType === 'WEEKLY'" @click="handleGenerate('WEEKLY')">生成周报</el-button>
                  </div>
                </div>

                <div class="report-history">
                  <div class="mb-3 flex items-center justify-between gap-3">
                    <div>
                      <h3 class="text-sm font-body text-white/88">历史报告</h3>
                      <p class="mt-1 text-xs text-white/50">当前列表按小区和报告类型筛选。</p>
                    </div>
                  </div>
                  <el-alert v-if="table.error.value" class="mb-3" type="error" :closable="false" :title="table.error.value" />
                  <el-table :data="table.records.value" v-loading="table.loading.value" class="admin-table" row-key="id" border>
                    <el-table-column prop="reportDate" label="报告日期" width="130" />
                    <el-table-column prop="reportType" label="类型" width="100">
                      <template #default="scope">
                        {{ scope.row.reportType === 'DAILY' ? '日报' : '周报' }}
                      </template>
                    </el-table-column>
                    <el-table-column prop="complexOrgName" label="小区" min-width="180" />
                    <el-table-column prop="aiMode" label="生成模式" width="120" />
                    <el-table-column prop="generatedAt" label="生成时间" min-width="170" />
                    <el-table-column label="操作" width="220" fixed="right">
                      <template #default="scope">
                        <el-button size="small" @click="openReportDetail(scope.row)">查看</el-button>
                        <el-button v-if="canManageReports" size="small" @click="openEditReport(scope.row)">编辑</el-button>
                        <el-button v-if="canManageReports" size="small" type="danger" @click="removeReport(scope.row)">删除</el-button>
                      </template>
                    </el-table-column>
                  </el-table>
                  <AdminTablePager
                    :current="table.query.current"
                    :size="table.query.size"
                    :total="table.total.value"
                    @update:current="table.changePage"
                    @update:size="(size) => { table.query.size = size; table.search() }"
                  />
                </div>
              </div>
            </template>
          </el-tab-pane>

          <el-tab-pane label="热点洞察" name="wordcloud">
            <div v-if="!canViewWordCloud" class="rounded-2xl border border-white/20 bg-black/20 p-4 text-sm text-white/75">
              当前账号无热点洞察查看权限。
            </div>
            <template v-else>
              <el-alert v-if="wordCloudError" class="mb-4" type="error" :closable="false" :title="wordCloudError" />
              <div v-if="!wordCloudData?.generatedAt" class="report-empty">
                <h3>尚未生成报告，暂无热点洞察</h3>
                <p>热点洞察来自已生成的日报/周报数据，请先生成对应报告。</p>
              </div>
              <div v-else class="space-y-4">
                <div class="grid grid-cols-1 gap-4 lg:grid-cols-4">
                  <div class="hotspot-summary lg:col-span-2">
                    <div class="flex items-start justify-between gap-3">
                      <div>
                        <p>洞察概览</p>
                        <h3>{{ wordCloudData?.complexOrgName || '-' }}</h3>
                      </div>
                      <el-tag :type="overallRiskTagType" effect="dark">{{ riskLabel(wordCloudData?.overallRiskLevel) }}</el-tag>
                    </div>
                    <span>{{ wordCloudData?.insightSummary || '当前周期暂无明显社区热点。' }}</span>
                  </div>
                  <div class="hotspot-summary">
                    <p>热点主题</p>
                    <strong>{{ hotspotItems.length }}</strong>
                    <span>按公告、活动、报修多源数据识别</span>
                  </div>
                  <div class="hotspot-summary">
                    <p>最高热度</p>
                    <strong>{{ hotspotItems[0]?.topic || '-' }}</strong>
                    <span>{{ hotspotItems[0] ? `${hotspotItems[0].heat} 次提及` : '暂无数据' }}</span>
                  </div>
                </div>

                <div class="grid grid-cols-1 gap-4 xl:grid-cols-3">
                  <div class="liquid-glass rounded-2xl p-4 xl:col-span-2">
                    <div class="mb-3 flex items-center justify-between gap-3">
                      <div>
                        <h3 class="text-sm font-body text-white/88">热点主题榜</h3>
                        <p class="mt-1 text-xs text-white/50">综合热度、来源构成和风险词识别结果。</p>
                      </div>
                    </div>
                    <div v-if="hotspotItems.length === 0" class="report-empty py-8">
                      <h3>暂无明显热点</h3>
                      <p>当前周期数据量较少，暂未形成可跟踪主题。</p>
                    </div>
                    <div v-else class="space-y-3">
                      <article v-for="item in hotspotItems" :key="item.topic" class="hotspot-topic">
                        <div class="hotspot-topic__main">
                          <div>
                            <div class="flex flex-wrap items-center gap-2">
                              <strong>{{ item.topic }}</strong>
                              <el-tag size="small" :type="riskTagType(item.riskLevel)" effect="dark">
                                {{ riskLabel(item.riskLevel) }}
                              </el-tag>
                              <el-tag size="small" effect="plain">{{ item.sourceLabel }}</el-tag>
                            </div>
                            <p>{{ item.insight }}</p>
                          </div>
                          <div class="hotspot-topic__score">
                            <span>风险分</span>
                            <strong>{{ item.riskScore }}</strong>
                          </div>
                        </div>
                        <div class="hotspot-topic__metrics">
                          <span>公告 {{ item.noticeCount }}</span>
                          <span>活动 {{ item.activityCount }}</span>
                          <span>报修 {{ item.repairCount }}</span>
                          <span>热度 {{ item.heat }}</span>
                        </div>
                        <p class="hotspot-topic__suggestion">{{ item.suggestion }}</p>
                      </article>
                    </div>
                  </div>

                  <div class="space-y-4">
                    <div class="liquid-glass rounded-2xl p-4">
                      <h3 class="text-sm font-body text-white/80">来源构成</h3>
                      <div class="mt-3 space-y-3">
                        <div v-for="source in sourceStats" :key="source.source" class="source-row">
                          <div>
                            <span>{{ source.sourceName }}</span>
                            <em>{{ source.count }} 次</em>
                          </div>
                          <el-progress :percentage="source.ratio" :stroke-width="8" :show-text="false" />
                        </div>
                      </div>
                    </div>
                    <div class="liquid-glass rounded-2xl p-4">
                      <h3 class="text-sm font-body text-white/80">关键词云辅助</h3>
                      <div
                        ref="wordCloudRef"
                        v-loading="wordCloudLoading"
                        class="mt-3 h-[260px] w-full rounded-xl border border-white/10 bg-black/15"
                      />
                    </div>
                    <div class="liquid-glass rounded-2xl p-4">
                      <h3 class="text-sm font-body text-white/80">Top 热词</h3>
                      <ul class="mt-3 space-y-2 text-sm text-white/80">
                        <li v-for="(item, idx) in topWordItems" :key="item.word" class="flex items-center justify-between">
                          <span>{{ idx + 1 }}. {{ item.word }}</span>
                          <span class="text-white/60">{{ item.weight }}</span>
                        </li>
                      </ul>
                    </div>
                  </div>
                </div>
              </div>
            </template>
          </el-tab-pane>
        </el-tabs>
      </section>
    </div>

    <el-drawer v-model="detailVisible" title="报告详情" size="60%">
      <div v-if="detailReport" class="space-y-4">
        <div class="grid grid-cols-2 gap-3 text-sm">
          <p><strong>类型：</strong>{{ detailReport.reportType === 'DAILY' ? '日报' : '周报' }}</p>
          <p><strong>日期：</strong>{{ detailReport.reportDate }}</p>
          <p><strong>小区：</strong>{{ detailReport.complexOrgName || '-' }}</p>
          <p><strong>模式：</strong>{{ formatAiMode(detailReport) }}</p>
        </div>
        <el-tabs>
          <el-tab-pane label="后台管理版">
            <div class="report-markdown rounded-xl border border-white/10 bg-black/20 p-4 text-sm" v-html="renderReportSummary(detailReport)" />
          </el-tab-pane>
          <el-tab-pane label="居民前台版">
            <div class="report-markdown rounded-xl border border-white/10 bg-black/20 p-4 text-sm" v-html="renderReportSummary(detailReport, 'resident')" />
          </el-tab-pane>
        </el-tabs>
      </div>
    </el-drawer>

    <el-dialog v-model="editVisible" title="编辑报告" width="760px">
      <div class="space-y-4">
        <el-input v-model="editForm.status" placeholder="状态（可选）" />
        <div>
          <p class="mb-2 text-sm text-white/80">后台管理版 (Markdown)</p>
          <el-input
            v-model="editForm.summaryMarkdown"
            type="textarea"
            :rows="12"
            placeholder="请输入后台管理版报告 Markdown 内容"
          />
        </div>
        <div>
          <p class="mb-2 text-sm text-white/80">居民前台版 (Markdown)</p>
          <el-input
            v-model="editForm.residentSummaryMarkdown"
            type="textarea"
            :rows="10"
            placeholder="请输入居民前台版报告 Markdown 内容"
          />
        </div>
      </div>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="editSubmitting" @click="submitReportEdit">保存</el-button>
      </template>
    </el-dialog>
  </AdminPageShell>
</template>

<style scoped>
.analytics-stat {
  min-height: 92px;
  border: 1px solid rgba(255, 255, 255, 0.16);
  border-radius: 18px;
  background: rgba(7, 18, 32, 0.34);
  padding: 16px;
}

.analytics-stat span,
.analytics-stat small {
  display: block;
  color: rgba(255, 255, 255, 0.54);
  font-family: var(--font-body);
  font-size: 12px;
}

.analytics-stat strong {
  display: block;
  margin-top: 8px;
  color: rgba(255, 255, 255, 0.92);
  font-family: var(--font-body);
  font-size: 18px;
  font-weight: 600;
  overflow-wrap: anywhere;
}

.report-panel,
.report-history {
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: 18px;
  background: rgba(5, 16, 29, 0.32);
  padding: 16px;
}

.report-panel__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.report-panel__head p {
  margin: 0 0 4px;
  color: rgba(255, 255, 255, 0.5);
  font-size: 12px;
}

.report-panel__head h3 {
  margin: 0;
  color: rgba(255, 255, 255, 0.92);
  font-size: 16px;
  font-weight: 600;
}

.report-panel__head span {
  color: rgba(255, 255, 255, 0.46);
  font-size: 12px;
}

.metric-chip {
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.055);
  padding: 10px;
}

.metric-chip span {
  color: rgba(255, 255, 255, 0.5);
  font-size: 12px;
}

.metric-chip strong {
  display: block;
  margin-top: 4px;
  color: #d8f7ff;
  font-size: 20px;
}

.coverage-actions {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.coverage-actions h3 {
  margin: 0;
  color: rgba(255, 255, 255, 0.9);
  font-family: var(--font-body);
  font-size: 15px;
  font-weight: 600;
}

.coverage-actions p {
  margin: 4px 0 0;
  color: rgba(255, 255, 255, 0.52);
  font-size: 12px;
}

.ai-status-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.hotspot-summary {
  min-height: 132px;
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: 18px;
  background: rgba(5, 16, 29, 0.32);
  padding: 16px;
}

.hotspot-summary p {
  margin: 0 0 8px;
  color: rgba(255, 255, 255, 0.52);
  font-size: 12px;
}

.hotspot-summary h3,
.hotspot-summary strong {
  display: block;
  margin: 0;
  color: rgba(255, 255, 255, 0.92);
  font-size: 22px;
  font-weight: 650;
  overflow-wrap: anywhere;
}

.hotspot-summary span {
  display: block;
  margin-top: 10px;
  color: rgba(255, 255, 255, 0.66);
  font-size: 13px;
  line-height: 1.55;
}

.hotspot-topic {
  border: 1px solid rgba(255, 255, 255, 0.12);
  border-radius: 16px;
  background: rgba(255, 255, 255, 0.045);
  padding: 14px;
}

.hotspot-topic__main {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
}

.hotspot-topic__main strong {
  color: rgba(255, 255, 255, 0.94);
  font-size: 16px;
}

.hotspot-topic__main p,
.hotspot-topic__suggestion {
  margin: 8px 0 0;
  color: rgba(255, 255, 255, 0.62);
  font-size: 13px;
  line-height: 1.55;
}

.hotspot-topic__score {
  min-width: 62px;
  border-radius: 12px;
  background: rgba(0, 0, 0, 0.2);
  padding: 8px;
  text-align: center;
}

.hotspot-topic__score span {
  display: block;
  color: rgba(255, 255, 255, 0.5);
  font-size: 11px;
}

.hotspot-topic__score strong {
  display: block;
  margin-top: 2px;
  color: #d8f7ff;
  font-size: 20px;
}

.hotspot-topic__metrics {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
}

.hotspot-topic__metrics span {
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.07);
  padding: 4px 9px;
  color: rgba(255, 255, 255, 0.68);
  font-size: 12px;
}

.hotspot-topic__suggestion {
  color: rgba(216, 247, 255, 0.8);
}

.source-row div {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
  color: rgba(255, 255, 255, 0.76);
  font-size: 13px;
}

.source-row em {
  color: rgba(255, 255, 255, 0.52);
  font-style: normal;
}

.report-empty {
  border: 1px dashed rgba(255, 255, 255, 0.2);
  border-radius: 18px;
  background: rgba(255, 255, 255, 0.035);
  padding: 36px 20px;
  text-align: center;
}

.report-empty h3 {
  margin: 0;
  color: rgba(255, 255, 255, 0.9);
  font-size: 17px;
}

.report-empty p {
  margin: 8px auto 0;
  max-width: 520px;
  color: rgba(255, 255, 255, 0.58);
  font-size: 13px;
}

.report-markdown {
  max-height: 540px;
  overflow-y: auto;
}

.report-markdown :deep(h1),
.report-markdown :deep(h2),
.report-markdown :deep(h3) {
  margin: 0.6rem 0 0.4rem;
  font-family: var(--font-heading);
  font-style: italic;
  color: rgba(255, 255, 255, 0.94);
}

.report-markdown :deep(p) {
  margin: 0.4rem 0;
}

.report-markdown :deep(p),
.report-markdown :deep(li),
.report-markdown :deep(strong) {
  color: rgba(255, 255, 255, 0.86);
  font-family: var(--font-body);
}

.report-markdown :deep(ul) {
  margin: 0.4rem 0;
  padding-left: 1.25rem;
  list-style-type: disc;
}

.report-markdown :deep(ol) {
  margin: 0.4rem 0;
  padding-left: 1.25rem;
  list-style-type: decimal;
}

@media (max-width: 768px) {
  .coverage-actions {
    flex-direction: column;
  }
}
</style>
