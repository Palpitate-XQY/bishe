<script setup lang="ts">
/**
 * 居民报修详情页：展示工单信息、阶段进度与居民可执行动作。
 */
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  AlertTriangle,
  ArrowLeft,
  BellRing,
  CheckCircle,
  Clock,
  MapPin,
  Phone,
  RotateCcw,
  Star,
} from 'lucide-vue-next'
import AttachmentList from '@/components/common/AttachmentList.vue'
import { confirmRepair, evaluateRepair, myRepairDetail, reopenRepair, urgeRepair } from '@/api/repair'
import { REPAIR_STATUS_MAP, type RepairStatus } from '@/types/repair'
import type { RepairOrderVO } from '@/types/repair'
import type { FileAttachmentVO } from '@/types/notice'

interface StepDetailRow {
  label: string
  value: string
}

interface TimelineStep {
  key: string
  label: string
  time: string | null
  active: boolean
  details: StepDetailRow[]
}

const route = useRoute()
const router = useRouter()

const loading = ref(true)
const actionLoading = ref(false)
const order = ref<RepairOrderVO | null>(null)

function formatDate(value: string | null) {
  if (!value) return '--'
  return new Date(value).toLocaleString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  })
}

function emergencyLabel(level?: string | null) {
  if (level === 'HIGH') return '高'
  if (level === 'MEDIUM') return '中'
  if (level === 'LOW') return '低'
  return level || '--'
}

function statusColor(status: RepairStatus) {
  const map: Record<string, string> = {
    PENDING_ACCEPT: 'bg-amber-500/20 text-amber-300',
    ACCEPTED: 'bg-sky-500/20 text-sky-300',
    ASSIGNED: 'bg-indigo-500/20 text-indigo-300',
    PROCESSING: 'bg-blue-500/20 text-blue-300',
    WAIT_CONFIRM: 'bg-violet-500/20 text-violet-300',
    DONE: 'bg-emerald-500/20 text-emerald-300',
    CLOSED: 'bg-white/10 text-white/50',
    REJECTED: 'bg-red-500/20 text-red-300',
    REOPENED: 'bg-orange-500/20 text-orange-300',
  }
  return map[status] || 'bg-white/10 text-white/60'
}

function slaLabel(value?: string | null) {
  const map: Record<string, string> = {
    NORMAL: 'SLA 正常',
    WARNING: '即将超时',
    OVERDUE: '已超时',
    DONE: 'SLA 完成',
  }
  return value ? map[value] || value : 'SLA 正常'
}

function activeDeadline(value: RepairOrderVO) {
  if (value.status === 'PENDING_ACCEPT' || value.status === 'REOPENED') return value.acceptDeadline
  if (value.status === 'ACCEPTED') return value.assignDeadline
  if (value.status === 'ASSIGNED' || value.status === 'PROCESSING') return value.finishDeadline
  return value.finishDeadline || value.assignDeadline || value.acceptDeadline || null
}

const slaCardClass = computed(() => {
  if (order.value?.slaStatus === 'OVERDUE') return 'border-red-300/25 bg-red-500/10 text-red-100'
  if (order.value?.slaStatus === 'WARNING') return 'border-amber-300/25 bg-amber-500/10 text-amber-100'
  return 'border-white/10 bg-white/[0.03] text-white/70'
})

const actionStates = computed(() => order.value?.actionStates ?? [])

function isActionEnabled(actionKey: string) {
  const action = actionStates.value.find((item) => item.key === actionKey)
  return Boolean(action?.enabled)
}

const canConfirm = computed(() => isActionEnabled('confirm'))
const canUrge = computed(() => isActionEnabled('urge'))
const canReopen = computed(() => isActionEnabled('reopen'))
const canEvaluate = computed(() => isActionEnabled('evaluate'))

const maintainerDisplayName = computed(() => {
  if (!order.value) return '--'
  if (order.value.maintainerName) return order.value.maintainerName
  if (order.value.maintainerUserId) return `用户#${order.value.maintainerUserId}`
  return '待分配'
})

const maintainerContact = computed(() => order.value?.maintainerPhone || '暂无联系方式')

const evaluateSummary = computed(() => {
  if (!order.value?.evaluateScore) return '未评价'
  if (!order.value.evaluateContent) return `${order.value.evaluateScore} 分`
  return `${order.value.evaluateScore} 分 / ${order.value.evaluateContent}`
})

const currentStageLabel = computed(() => {
  if (!order.value) return '--'
  return order.value.currentStageLabel || REPAIR_STATUS_MAP[order.value.status] || order.value.status
})

const detailAttachments = computed<FileAttachmentVO[]>(() => {
  if (!order.value?.attachments?.length) return []
  return order.value.attachments.map((item) => ({
    fileId: item.fileId,
    originFileName: item.originFileName || '',
    fileName: item.fileName || '',
    fileSize: item.fileSize || 0,
    contentType: item.contentType || '',
    storageType: item.storageType || '',
    accessUrl: item.accessUrl || undefined,
    previewUrl: item.previewUrl || undefined,
    downloadUrl: item.downloadUrl || undefined,
    fileKind: item.fileKind || undefined,
  }))
})

const timeline = computed<TimelineStep[]>(() => {
  if (!order.value) return []
  const o = order.value
  const steps: TimelineStep[] = [
    {
      key: 'PENDING_ACCEPT',
      label: '提交报修',
      time: o.createTime,
      active: true,
      details: [
        { label: '报修地址', value: o.repairAddress || '--' },
        { label: '联系电话', value: o.contactPhone || '--' },
      ],
    },
    {
      key: 'ACCEPTED',
      label: '物业受理',
      time: o.acceptedTime,
      active: Boolean(o.acceptedTime),
      details: [
        { label: '受理人', value: o.acceptUserName || '--' },
      ],
    },
    {
      key: 'ASSIGNED',
      label: '工单转派',
      time: o.assignedTime,
      active: Boolean(o.assignedTime),
      details: [
        { label: '维修人员', value: maintainerDisplayName.value },
        { label: '联系方式', value: maintainerContact.value },
      ],
    },
    {
      key: 'PROCESSING',
      label: '执行处理',
      time: o.processingTime,
      active: Boolean(o.processingTime),
      details: [
        { label: '处理反馈', value: o.processDesc || '暂无处理反馈' },
      ],
    },
    {
      key: 'WAIT_CONFIRM',
      label: '提交验收',
      time: o.finishTime,
      active: Boolean(o.finishTime),
      details: [
        { label: '完工反馈', value: o.finishDesc || '暂无完工反馈' },
      ],
    },
    {
      key: 'DONE',
      label: '居民确认',
      time: o.confirmTime,
      active: Boolean(o.confirmTime),
      details: [
        { label: '居民反馈', value: o.residentFeedback || '暂无居民反馈' },
        { label: '服务评价', value: evaluateSummary.value },
      ],
    },
  ]

  if (o.closedTime) {
    steps.push({
      key: 'CLOSED',
      label: '工单关闭',
      time: o.closedTime,
      active: true,
      details: [{ label: '状态', value: REPAIR_STATUS_MAP[o.status] || o.status }],
    })
  }

  return steps
})

async function loadData() {
  const id = Number(route.params.id)
  if (!id || Number.isNaN(id)) {
    loading.value = false
    order.value = null
    return
  }

  loading.value = true
  try {
    const res = await myRepairDetail(id)
    order.value = res.data
  } catch {
    order.value = null
  } finally {
    loading.value = false
  }
}

async function handleConfirm() {
  if (!order.value) return
  try {
    await ElMessageBox.confirm('确认该工单已经解决吗？确认后工单将进入已完成状态。', '确认解决', {
      confirmButtonText: '确认解决',
      cancelButtonText: '再看看',
      type: 'success',
    })
    actionLoading.value = true
    await confirmRepair(order.value.id)
    ElMessage.success('已确认处理完成')
    await loadData()
  } catch {
    // 用户取消或接口层已提示
  } finally {
    actionLoading.value = false
  }
}

async function handleUrge() {
  if (!order.value) return
  try {
    const { value } = await ElMessageBox.prompt('请填写催单内容', '催单', {
      confirmButtonText: '提交催单',
      cancelButtonText: '取消',
      inputType: 'textarea',
      inputPlaceholder: '例如：家中漏水影响正常生活，请尽快处理。',
      inputValidator: (v: string) => Boolean(v?.trim()) || '请填写催单内容',
    })
    actionLoading.value = true
    await urgeRepair(order.value.id, { content: value.trim() })
    ElMessage.success('催单成功')
    await loadData()
  } catch {
    // 用户取消或接口层已提示
  } finally {
    actionLoading.value = false
  }
}

async function handleReopen() {
  if (!order.value) return
  try {
    const { value } = await ElMessageBox.prompt('请描述未解决原因', '反馈未解决', {
      confirmButtonText: '提交',
      cancelButtonText: '取消',
      inputPlaceholder: '例如：问题复发、未彻底修复等',
    })
    if (!value?.trim()) return

    actionLoading.value = true
    await reopenRepair(order.value.id, { feedback: value.trim() })
    ElMessage.success('已提交重开申请')
    await loadData()
  } catch {
    // 用户取消时不提示
  } finally {
    actionLoading.value = false
  }
}

async function handleEvaluate() {
  if (!order.value) return
  try {
    const { value: scoreValue } = await ElMessageBox.prompt('请输入评分（1-5）', '服务评价', {
      confirmButtonText: '下一步',
      cancelButtonText: '取消',
      inputPlaceholder: '1-5',
      inputPattern: /^[1-5]$/,
      inputErrorMessage: '请输入 1-5 的整数评分',
    })
    const score = Number(scoreValue)
    if (!Number.isFinite(score)) return

    let content: string | undefined
    try {
      const result = await ElMessageBox.prompt('可选：填写评价内容', '服务评价', {
        confirmButtonText: '提交评价',
        cancelButtonText: '跳过内容',
        distinguishCancelAndClose: true,
        inputType: 'textarea',
        inputPlaceholder: '服务体验、建议等',
      })
      content = result.value?.trim() || undefined
    } catch (action) {
      if (action !== 'cancel') {
        return
      }
      content = undefined
    }

    actionLoading.value = true
    await evaluateRepair(order.value.id, { score, content })
    ElMessage.success('评价成功，感谢反馈')
    await loadData()
  } catch {
    // 用户取消时不提示
  } finally {
    actionLoading.value = false
  }
}

onMounted(loadData)
</script>

<template>
  <div class="min-h-screen px-4 pb-12 pt-24 md:px-8 lg:px-16">
    <div class="mx-auto max-w-4xl">
      <button
        class="mb-6 flex cursor-pointer items-center gap-2 text-sm font-body text-white/60 transition-colors hover:text-white"
        @click="router.push('/repair')"
      >
        <ArrowLeft :size="16" /> 返回我的报修
      </button>

      <div v-if="loading" class="flex justify-center py-20">
        <div class="h-8 w-8 animate-spin rounded-full border-2 border-white/20 border-t-white/70" />
      </div>

      <div v-else-if="!order" class="py-20 text-center">
        <p class="text-sm font-body text-white/50">工单不存在或无访问权限</p>
      </div>

      <div v-else class="space-y-4">
        <div class="liquid-glass rounded-3xl p-6 md:p-8">
          <div class="mb-4 flex items-start justify-between gap-4">
            <h1 class="text-xl font-heading italic tracking-tight text-white md:text-2xl">
              {{ order.title }}
            </h1>
            <span :class="['shrink-0 rounded-full px-3 py-1 text-xs font-body', statusColor(order.status)]">
              {{ REPAIR_STATUS_MAP[order.status] }}
            </span>
          </div>

          <p class="mb-5 text-xs font-body text-white/35">{{ order.orderNo }}</p>
          <p class="mb-6 text-sm font-body leading-relaxed text-white/85">{{ order.description || '暂无描述' }}</p>

          <div class="grid grid-cols-1 gap-3 text-sm font-body text-white/65 md:grid-cols-2">
            <div class="flex items-center gap-2">
              <MapPin :size="15" class="text-white/30" />
              报修地址：{{ order.repairAddress || '--' }}
            </div>
            <div class="flex items-center gap-2">
              <Phone :size="15" class="text-white/30" />
              联系电话：{{ order.contactPhone || '--' }}
            </div>
            <div class="flex items-center gap-2">
              <Clock :size="15" class="text-white/30" />
              提交时间：{{ formatDate(order.createTime) }}
            </div>
            <div class="flex items-center gap-2">
              <AlertTriangle :size="15" class="text-white/30" />
              紧急程度：{{ emergencyLabel(order.emergencyLevel) }}
            </div>
          </div>

          <div :class="['mt-5 rounded-2xl border p-4 text-sm font-body', slaCardClass]">
            <div class="flex flex-wrap items-center justify-between gap-3">
              <span>SLA 状态：{{ slaLabel(order.slaStatus) }}</span>
              <span v-if="activeDeadline(order)">当前截止：{{ formatDate(activeDeadline(order) || null) }}</span>
            </div>
          </div>
        </div>

        <div class="liquid-glass rounded-3xl p-6 md:p-8">
          <h3 class="mb-4 text-xs font-body uppercase tracking-wider text-white/70">工单附件</h3>
          <AttachmentList v-if="detailAttachments.length" :attachments="detailAttachments" />
          <p v-else class="text-sm font-body text-white/50">暂无附件</p>
        </div>

        <div class="liquid-glass rounded-3xl p-6 md:p-8">
          <div class="mb-5 flex items-center justify-between">
            <h3 class="text-xs font-body uppercase tracking-wider text-white/70">工单进度</h3>
            <span class="rounded-full border border-white/20 px-3 py-1 text-xs text-white/70">
              当前阶段：{{ currentStageLabel }}
            </span>
          </div>

          <div class="space-y-4">
            <div
              v-for="(step, idx) in timeline"
              :key="step.key + idx"
              class="rounded-2xl border border-white/10 bg-white/[0.02] p-4"
            >
              <div class="flex gap-4">
                <div class="flex flex-col items-center">
                  <div :class="['h-3 w-3 shrink-0 rounded-full', step.active ? 'bg-emerald-400' : 'bg-white/20']" />
                  <div
                    v-if="idx < timeline.length - 1"
                    :class="['mt-1 w-px flex-1 min-h-8', step.active ? 'bg-emerald-400/35' : 'bg-white/12']"
                  />
                </div>
                <div class="flex-1">
                  <div class="flex items-center justify-between gap-3">
                    <p :class="['text-sm font-medium', step.active ? 'text-white' : 'text-white/45']">{{ step.label }}</p>
                    <p class="text-xs text-white/45">{{ step.time ? formatDate(step.time) : '--' }}</p>
                  </div>

                  <div class="mt-3 grid grid-cols-1 gap-2 md:grid-cols-2">
                    <div
                      v-for="(item, detailIndex) in step.details"
                      :key="detailIndex"
                      class="rounded-xl border border-white/10 bg-white/[0.03] p-2.5"
                    >
                      <p class="text-[11px] text-white/55">{{ item.label }}</p>
                      <p class="mt-1 text-sm text-white/90">{{ item.value }}</p>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <div
            v-if="order.rejectReason"
            class="mt-4 rounded-2xl border border-red-300/20 bg-red-500/10 p-4"
          >
            <p class="text-xs text-red-200">驳回原因</p>
            <p class="mt-1 text-sm text-red-100">{{ order.rejectReason }}</p>
          </div>
        </div>

        <div
          v-if="canConfirm || canUrge || canReopen || canEvaluate"
          class="liquid-glass flex flex-wrap gap-3 rounded-3xl p-6"
        >
          <button
            v-if="canConfirm"
            :disabled="actionLoading"
            class="liquid-glass-strong flex cursor-pointer items-center gap-2 rounded-full px-5 py-2.5 text-sm font-medium text-white transition-all hover:scale-105 disabled:cursor-not-allowed disabled:opacity-50"
            @click="handleConfirm"
          >
            <CheckCircle :size="16" /> 确认解决
          </button>
          <button
            v-if="canReopen"
            :disabled="actionLoading"
            class="liquid-glass flex cursor-pointer items-center gap-2 rounded-full px-5 py-2.5 text-sm text-white/75 transition-all hover:bg-white/10 hover:text-white disabled:cursor-not-allowed disabled:opacity-50"
            @click="handleReopen"
          >
            <RotateCcw :size="16" /> 申请重开
          </button>
          <button
            v-if="canUrge"
            :disabled="actionLoading"
            class="liquid-glass flex cursor-pointer items-center gap-2 rounded-full px-5 py-2.5 text-sm text-amber-300 transition-all hover:bg-white/10 disabled:cursor-not-allowed disabled:opacity-50"
            @click="handleUrge"
          >
            <BellRing :size="16" /> 催单（{{ order.urgeCount || 0 }}）
          </button>
          <button
            v-if="canEvaluate"
            :disabled="actionLoading"
            class="liquid-glass flex cursor-pointer items-center gap-2 rounded-full px-5 py-2.5 text-sm text-amber-300 transition-all hover:bg-white/10 disabled:cursor-not-allowed disabled:opacity-50"
            @click="handleEvaluate"
          >
            <Star :size="16" /> 评价服务
          </button>
        </div>
      </div>
    </div>
  </div>
</template>
