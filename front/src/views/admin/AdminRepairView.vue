<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import AdminPageShell from '@/components/admin/AdminPageShell.vue'
import AdminTablePager from '@/components/admin/AdminTablePager.vue'
import AdminFilePicker from '@/components/admin/AdminFilePicker.vue'
import AttachmentList from '@/components/common/AttachmentList.vue'
import { useAdminTable } from '@/composables/useAdminTable'
import { useActionPermission } from '@/composables/useActionPermission'
import { useOrgOptions } from '@/composables/useOrgOptions'
import { useRepairActionGate, type RepairActionKey } from '@/composables/useRepairActionGate'
import { useUserStore } from '@/stores/user'
import { REPAIR_STATUS_OPTIONS } from '@/constants/domain'
import {
  acceptRepair,
  assignRepair,
  closeRepair,
  confirmRepair,
  evaluateRepair,
  manageRepairDetail,
  manageRepairPage,
  processRepair,
  repairAssignCandidates,
  repairLogs,
  rejectRepair,
  reopenRepair,
  submitRepair,
  takeRepair,
  urgeRepair,
} from '@/api/repair'
import type { RepairAssignRoleVO, RepairAssignUserVO, RepairOrderLogVO, RepairOrderVO } from '@/types/repair'
import type { FileAttachmentVO } from '@/types/notice'
import { toBackendQueryDateTime } from '@/utils/datetime'

interface RepairTableQuery {
  current: number
  size: number
  keyword: string
  status: string
  complexOrgId?: number
  propertyCompanyOrgId?: number
}

interface RoleOption {
  role: RepairAssignRoleVO
  depth: number
}

type ActionDialogMode = 'reject' | 'process' | 'submit' | 'reopen' | 'evaluate' | 'urge' | 'close'

const statusLabelMap = REPAIR_STATUS_OPTIONS.reduce<Record<string, string>>((acc, item) => {
  acc[item.value] = item.label
  return acc
}, {})

const stageFlow = [
  { code: 'PENDING_ACCEPT', label: '待受理' },
  { code: 'ACCEPTED', label: '已受理' },
  { code: 'ASSIGNED', label: '已转派' },
  { code: 'PROCESSING', label: '处理中' },
  { code: 'WAIT_CONFIRM', label: '待确认' },
  { code: 'DONE', label: '已完成' },
  { code: 'CLOSED', label: '已关闭' },
] as const

const { can } = useActionPermission()
const userStore = useUserStore()
const { byType: orgByType, loadOrgOptions } = useOrgOptions()

const createTimeRange = ref<[string, string] | []>([])
const table = useAdminTable<RepairOrderVO, RepairTableQuery>(
  {
    current: 1,
    size: 10,
    keyword: '',
    status: '',
    complexOrgId: undefined,
    propertyCompanyOrgId: undefined,
  },
  (query) => {
    const rangeStart = Array.isArray(createTimeRange.value) && createTimeRange.value.length === 2
      ? createTimeRange.value[0]
      : undefined
    const rangeEnd = Array.isArray(createTimeRange.value) && createTimeRange.value.length === 2
      ? createTimeRange.value[1]
      : undefined
    return manageRepairPage({
      ...query,
      createStartTime: toBackendQueryDateTime(rangeStart),
      createEndTime: toBackendQueryDateTime(rangeEnd),
    })
  },
)

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<RepairOrderVO | null>(null)
const logs = ref<RepairOrderLogVO[]>([])
const actionLoading = ref(false)

const assignVisible = ref(false)
const assignRolePool = ref<RepairAssignRoleVO[]>([])
const assignUserPool = ref<RepairAssignUserVO[]>([])
const assignError = ref('')
const assignForm = reactive({
  roleId: undefined as number | undefined,
  maintainerUserId: undefined as number | undefined,
  remark: '',
})

const actionDialogVisible = ref(false)
const actionDialogMode = ref<ActionDialogMode>('reject')
const actionDialogSubmitting = ref(false)
const actionForm = reactive({
  reason: '',
  processDesc: '',
  finishDesc: '',
  feedback: '',
  score: 5,
  content: '',
  urgeContent: '',
  closeRemark: '',
  attachmentFileIds: [] as number[],
})

const currentUserId = computed(() => userStore.userInfo?.userId ?? null)
const { actionStates } = useRepairActionGate({
  order: computed(() => detail.value),
  currentUserId,
  hasPermission: (permissionCode) => can(permissionCode),
})

const currentExecutableActions = computed(() => actionStates.value.filter((item) => item.enabled))
const nextStageActions = computed(() => actionStates.value.filter((item) => !item.enabled && item.reasonType === 'status'))
const blockedActions = computed(() => actionStates.value.filter((item) => !item.enabled && item.reasonType !== 'status'))

const stageActiveIndex = computed(() => {
  if (!detail.value) return 0
  const currentCode = detail.value.currentStageCode || detail.value.status
  const idx = stageFlow.findIndex((item) => item.code === currentCode)
  return idx < 0 ? 0 : idx
})

const isRejectedStatus = computed(() => detail.value?.status === 'REJECTED')
const isReopenedStatus = computed(() => detail.value?.status === 'REOPENED')

const actionDialogTitle = computed(() => {
  const map: Record<ActionDialogMode, string> = {
    reject: '驳回工单',
    process: '处理记录',
    submit: '提交验收',
    reopen: '重开工单',
    evaluate: '居民评价',
    urge: '催单备注',
    close: '关闭工单',
  }
  return map[actionDialogMode.value]
})

const actionDialogRequiresAttachment = computed(() =>
  ['process', 'submit', 'reopen'].includes(actionDialogMode.value),
)

const detailAttachments = computed<FileAttachmentVO[]>(() => {
  if (!detail.value?.attachments?.length) return []
  return detail.value.attachments.map((item) => ({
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

const groupedRoles = computed<RoleOption[]>(() => {
  const childrenMap = new Map<number, RepairAssignRoleVO[]>()
  for (const role of assignRolePool.value) {
    if (role.parentRoleId == null) continue
    if (!childrenMap.has(role.parentRoleId)) {
      childrenMap.set(role.parentRoleId, [])
    }
    childrenMap.get(role.parentRoleId)!.push(role)
  }

  const seedRoleCodes = new Set(userStore.roleCodes || [])
  const seedRoles = assignRolePool.value.filter((role) => seedRoleCodes.has(role.roleCode))
  const result: RoleOption[] = []
  const visited = new Set<number>()

  const walk = (role: RepairAssignRoleVO, depth: number) => {
    if (visited.has(role.id)) return
    visited.add(role.id)
    result.push({ role, depth })
    for (const child of childrenMap.get(role.id) || []) {
      walk(child, depth + 1)
    }
  }

  for (const seed of seedRoles) {
    for (const child of childrenMap.get(seed.id) || []) {
      walk(child, 1)
    }
  }

  if (!result.length) {
    for (const role of assignRolePool.value) {
      result.push({ role, depth: Math.max(1, role.depth || 1) })
    }
  }
  return result
})

const assignableUsers = computed(() => {
  if (!assignForm.roleId) return []
  return assignUserPool.value.filter(
    (user) => Array.isArray(user.roleIds) && user.roleIds.includes(assignForm.roleId as number),
  )
})

watch(
  () => assignForm.roleId,
  () => {
    assignForm.maintainerUserId = undefined
  },
)

function statusLabel(status?: string | null) {
  if (!status) return '-'
  return statusLabelMap[status] || status
}

function statusTagType(status?: string | null) {
  switch (status) {
    case 'DONE':
    case 'CLOSED':
      return 'success'
    case 'REJECTED':
      return 'danger'
    case 'PROCESSING':
    case 'ASSIGNED':
      return 'warning'
    default:
      return 'info'
  }
}

function slaLabel(value?: string | null) {
  const map: Record<string, string> = {
    NORMAL: '正常',
    WARNING: '预警',
    OVERDUE: '超时',
    DONE: '完成',
  }
  return value ? map[value] || value : '正常'
}

function slaTagType(value?: string | null) {
  if (value === 'OVERDUE') return 'danger'
  if (value === 'WARNING') return 'warning'
  if (value === 'DONE') return 'success'
  return 'info'
}

function activeSlaDeadline(row: RepairOrderVO) {
  if (row.status === 'PENDING_ACCEPT' || row.status === 'REOPENED') return row.acceptDeadline
  if (row.status === 'ACCEPTED') return row.assignDeadline
  if (row.status === 'ASSIGNED' || row.status === 'PROCESSING') return row.finishDeadline
  return row.finishDeadline || row.assignDeadline || row.acceptDeadline || null
}

function displayName(name?: string | null, id?: number | null) {
  if (name) return name
  if (id == null) return '-'
  return `用户#${id}`
}

function displayOrg(name?: string | null, id?: number | null) {
  if (name) return name
  if (id == null) return '-'
  return `组织#${id}`
}

function displayLogOperator(log: RepairOrderLogVO) {
  if (log.operatorDisplayName) return log.operatorDisplayName
  if (log.operatorName) return log.operatorName
  if (log.operatorUserId == null) return '-'
  return `用户#${log.operatorUserId}`
}

function roleOptionLabel(option: RoleOption) {
  const indent = option.depth > 1 ? `${'· '.repeat(option.depth - 1)}` : ''
  const path = option.role.pathText ? ` (${option.role.pathText})` : ''
  return `${indent}${option.role.roleName}${path}`
}

function userOptionLabel(user: RepairAssignUserVO) {
  const display = user.displayName || user.nickname || user.username || `用户#${user.id}`
  const orgName = user.orgName || `组织#${user.orgId}`
  const rolePath = user.rolePathText ? ` · ${user.rolePathText}` : ''
  return `${display} · ${orgName}${rolePath}`
}

function resetActionForm() {
  actionForm.reason = ''
  actionForm.processDesc = ''
  actionForm.finishDesc = ''
  actionForm.feedback = ''
  actionForm.score = 5
  actionForm.content = ''
  actionForm.urgeContent = ''
  actionForm.closeRemark = ''
  actionForm.attachmentFileIds = []
}

function openActionDialog(mode: ActionDialogMode) {
  actionDialogMode.value = mode
  resetActionForm()
  actionDialogVisible.value = true
}

async function openDetail(id: number) {
  detailVisible.value = true
  detailLoading.value = true
  try {
    const [detailRes, logsRes] = await Promise.all([manageRepairDetail(id), repairLogs(id)])
    detail.value = detailRes.data
    const rawLogs = Array.isArray(logsRes.data) ? logsRes.data : []
    logs.value = [...rawLogs].sort((a, b) => new Date(b.operationTime).getTime() - new Date(a.operationTime).getTime())
  } finally {
    detailLoading.value = false
  }
}

async function refreshDetail() {
  if (!detail.value) return
  await openDetail(detail.value.id)
  await table.load()
}

async function runAction(label: string, executor: () => Promise<unknown>) {
  actionLoading.value = true
  try {
    await executor()
    ElMessage.success(`${label}成功`)
    await refreshDetail()
  } finally {
    actionLoading.value = false
  }
}

async function openAssignDialog() {
  if (!detail.value) return
  assignForm.roleId = undefined
  assignForm.maintainerUserId = undefined
  assignForm.remark = ''
  assignError.value = ''
  assignVisible.value = true
  try {
    const { data } = await repairAssignCandidates(detail.value.id)
    assignRolePool.value = Array.isArray(data?.roles) ? data.roles : []
    assignUserPool.value = Array.isArray(data?.users) ? data.users : []
    if (!assignRolePool.value.length) {
      assignError.value = '当前工单没有可转派角色，请检查子角色与数据范围配置。'
    }
  } catch {
    assignError.value = '转派候选加载失败，请稍后重试。'
  }
}

async function submitAssign() {
  if (!detail.value) return
  if (!assignForm.maintainerUserId) {
    ElMessage.warning('请选择转派人员')
    return
  }
  await runAction('转派', () =>
    assignRepair(detail.value!.id, {
      maintainerUserId: assignForm.maintainerUserId!,
      remark: assignForm.remark.trim() || undefined,
    }),
  )
  assignVisible.value = false
}

function validateActionForm() {
  if (actionDialogMode.value === 'reject' && !actionForm.reason.trim()) {
    ElMessage.warning('请填写驳回原因')
    return false
  }
  if (actionDialogMode.value === 'process' && !actionForm.processDesc.trim()) {
    ElMessage.warning('请填写处理说明')
    return false
  }
  if (actionDialogMode.value === 'submit' && !actionForm.finishDesc.trim()) {
    ElMessage.warning('请填写完工说明')
    return false
  }
  if (actionDialogMode.value === 'reopen' && !actionForm.feedback.trim()) {
    ElMessage.warning('请填写重开反馈')
    return false
  }
  if (actionDialogMode.value === 'evaluate') {
    const score = Number(actionForm.score)
    if (!Number.isFinite(score) || score < 1 || score > 5) {
      ElMessage.warning('评分必须在 1 到 5 之间')
      return false
    }
  }
  return true
}

async function submitActionDialog() {
  if (!detail.value) return
  if (!validateActionForm()) return
  const orderId = detail.value.id
  actionDialogSubmitting.value = true
  try {
    if (actionDialogMode.value === 'reject') {
      await runAction('驳回', () => rejectRepair(orderId, { reason: actionForm.reason.trim() }))
    } else if (actionDialogMode.value === 'process') {
      await runAction('处理', () =>
        processRepair(orderId, {
          processDesc: actionForm.processDesc.trim(),
          attachmentFileIds: actionForm.attachmentFileIds,
        }),
      )
    } else if (actionDialogMode.value === 'submit') {
      await runAction('提交验收', () =>
        submitRepair(orderId, {
          finishDesc: actionForm.finishDesc.trim(),
          attachmentFileIds: actionForm.attachmentFileIds,
        }),
      )
    } else if (actionDialogMode.value === 'reopen') {
      await runAction('重开', () =>
        reopenRepair(orderId, {
          feedback: actionForm.feedback.trim(),
          attachmentFileIds: actionForm.attachmentFileIds,
        }),
      )
    } else if (actionDialogMode.value === 'evaluate') {
      await runAction('评价', () =>
        evaluateRepair(orderId, {
          score: Number(actionForm.score),
          content: actionForm.content.trim() || undefined,
        }),
      )
    } else if (actionDialogMode.value === 'urge') {
      await runAction('催单', () =>
        urgeRepair(orderId, {
          content: actionForm.urgeContent.trim() || undefined,
        }),
      )
    } else if (actionDialogMode.value === 'close') {
      await runAction('关闭', () =>
        closeRepair(orderId, {
          remark: actionForm.closeRemark.trim() || undefined,
        }),
      )
    }
    actionDialogVisible.value = false
  } finally {
    actionDialogSubmitting.value = false
  }
}

async function handleActionClick(actionKey: RepairActionKey) {
  if (!detail.value) return
  if (actionKey === 'accept') {
    await runAction('受理', () => acceptRepair(detail.value!.id, {}))
    return
  }
  if (actionKey === 'assign') {
    await openAssignDialog()
    return
  }
  if (actionKey === 'take') {
    await runAction('接单', () => takeRepair(detail.value!.id, {}))
    return
  }
  if (actionKey === 'confirm') {
    await runAction('确认完成', () => confirmRepair(detail.value!.id, {}))
    return
  }
  if (['reject', 'process', 'submit', 'reopen', 'evaluate', 'urge', 'close'].includes(actionKey)) {
    openActionDialog(actionKey as ActionDialogMode)
  }
}

async function onSearch() {
  await table.search()
}

function onReset() {
  table.resetQuery()
  createTimeRange.value = []
  table.search()
}

onMounted(async () => {
  await userStore.ensureUserInfo().catch(() => null)
  await Promise.all([table.load(), loadOrgOptions()])
})
</script>

<template>
  <AdminPageShell title="报修工单" description="严格转派链路：受理 → 转派 → 处理 → 验收 → 关闭。动作显隐由服务端状态矩阵驱动。">
    <div class="space-y-4">
      <div class="liquid-glass rounded-3xl p-4 md:p-5">
        <el-form inline>
          <el-form-item>
            <el-input v-model="table.query.keyword" placeholder="工单号/标题/描述关键词" clearable />
          </el-form-item>
          <el-form-item>
            <el-select v-model="table.query.status" placeholder="状态" clearable style="width: 180px">
              <el-option
                v-for="item in REPAIR_STATUS_OPTIONS"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select v-model="table.query.complexOrgId" placeholder="小区" clearable filterable style="width: 220px">
              <el-option
                v-for="item in orgByType.COMPLEX || []"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-select
              v-model="table.query.propertyCompanyOrgId"
              placeholder="物业公司"
              clearable
              filterable
              style="width: 220px"
            >
              <el-option
                v-for="item in orgByType.PROPERTY_COMPANY || []"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-date-picker
              v-model="createTimeRange"
              type="datetimerange"
              start-placeholder="创建开始"
              end-placeholder="创建结束"
              value-format="YYYY-MM-DD HH:mm:ss"
            />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="onSearch">查询</el-button>
            <el-button @click="onReset">重置</el-button>
          </el-form-item>
        </el-form>
      </div>

      <div class="liquid-glass rounded-3xl p-4 md:p-5 space-y-4">
        <el-alert v-if="table.error.value" type="error" :closable="false" :title="table.error.value" />

        <el-table :data="table.records.value" v-loading="table.loading.value" row-key="id" border class="admin-table">
          <el-table-column prop="orderNo" label="工单号" min-width="170" />
          <el-table-column prop="title" label="标题" min-width="220" show-overflow-tooltip />
          <el-table-column prop="status" label="状态" width="120">
            <template #default="scope">
              <el-tag :type="statusTagType(scope.row.status)" effect="light">{{ statusLabel(scope.row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="SLA" min-width="170">
            <template #default="scope">
              <div class="space-y-1">
                <el-tag :type="slaTagType(scope.row.slaStatus)" effect="light">{{ slaLabel(scope.row.slaStatus) }}</el-tag>
                <p v-if="activeSlaDeadline(scope.row)" class="text-xs text-white/45">
                  {{ activeSlaDeadline(scope.row) }}
                </p>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="居民" min-width="130">
            <template #default="scope">
              {{ displayName(scope.row.residentName, scope.row.residentUserId) }}
            </template>
          </el-table-column>
          <el-table-column label="小区/物业" min-width="220" show-overflow-tooltip>
            <template #default="scope">
              {{ displayOrg(scope.row.complexOrgName, scope.row.complexOrgId) }} / {{ displayOrg(scope.row.propertyCompanyOrgName, scope.row.propertyCompanyOrgId) }}
            </template>
          </el-table-column>
          <el-table-column label="当前执行人" min-width="140" show-overflow-tooltip>
            <template #default="scope">
              {{ displayName(scope.row.maintainerName, scope.row.maintainerUserId) }}
            </template>
          </el-table-column>
          <el-table-column prop="createTime" label="创建时间" min-width="170" />
          <el-table-column label="操作" width="130" fixed="right">
            <template #default="scope">
              <el-button size="small" @click="openDetail(scope.row.id)">详情</el-button>
            </template>
          </el-table-column>
        </el-table>

        <AdminTablePager
          :current="table.query.current"
          :size="table.query.size"
          :total="table.total.value"
          @update:current="table.changePage"
          @update:size="(s) => { table.query.size = s; table.search() }"
        />
      </div>
    </div>

    <el-drawer v-model="detailVisible" title="工单详情" size="70%">
      <div v-loading="detailLoading" class="space-y-4">
        <template v-if="detail">
          <div class="liquid-glass rounded-2xl p-4">
            <div class="flex items-center justify-between gap-3 flex-wrap">
              <div>
                <p class="text-sm text-white/70">工单号</p>
                <p class="font-medium text-white">{{ detail.orderNo }}</p>
              </div>
              <el-space>
                <el-tag :type="statusTagType(detail.status)">{{ statusLabel(detail.status) }}</el-tag>
                <el-tag :type="slaTagType(detail.slaStatus)" effect="light">SLA {{ slaLabel(detail.slaStatus) }}</el-tag>
                <el-tag v-if="isRejectedStatus" type="danger" effect="dark">已驳回终止</el-tag>
                <el-tag v-if="isReopenedStatus" type="warning" effect="dark">重开后回到待受理</el-tag>
              </el-space>
            </div>
            <el-steps class="mt-4" :active="stageActiveIndex" finish-status="success" align-center>
              <el-step v-for="step in stageFlow" :key="step.code" :title="step.label" />
            </el-steps>

            <div class="mt-5 border-t border-white/10 pt-4">
              <h3 class="text-sm font-semibold mb-3">工单进度详情</h3>
              <div class="grid grid-cols-1 md:grid-cols-2 gap-3 text-sm">
                <div class="rounded-xl border border-white/10 bg-white/[0.03] p-3">
                  <p><span class="text-white/60">维修人员：</span>{{ displayName(detail.maintainerName, detail.maintainerUserId) }}</p>
                  <p class="mt-1">
                    <span class="text-white/60">联系方式：</span>{{ detail.maintainerPhone || '-' }}
                  </p>
                </div>
                <div class="rounded-xl border border-white/10 bg-white/[0.03] p-3">
                  <p><span class="text-white/60">受理人：</span>{{ displayName(detail.acceptUserName, detail.acceptUserId) }}</p>
                  <p class="mt-1"><span class="text-white/60">转派人：</span>{{ displayName(detail.assignUserName, detail.assignUserId) }}</p>
                </div>
                <div class="rounded-xl border border-white/10 bg-white/[0.03] p-3 md:col-span-2">
                  <p><span class="text-white/60">SLA 状态：</span>{{ slaLabel(detail.slaStatus) }}</p>
                  <p class="mt-1"><span class="text-white/60">受理截止：</span>{{ detail.acceptDeadline || '-' }}</p>
                  <p class="mt-1"><span class="text-white/60">转派截止：</span>{{ detail.assignDeadline || '-' }}</p>
                  <p class="mt-1"><span class="text-white/60">处理截止：</span>{{ detail.finishDeadline || '-' }}</p>
                </div>
                <div class="rounded-xl border border-white/10 bg-white/[0.03] p-3 md:col-span-2">
                  <p><span class="text-white/60">处理反馈：</span>{{ detail.processDesc || '-' }}</p>
                </div>
                <div class="rounded-xl border border-white/10 bg-white/[0.03] p-3 md:col-span-2">
                  <p><span class="text-white/60">完工反馈：</span>{{ detail.finishDesc || '-' }}</p>
                </div>
                <div class="rounded-xl border border-white/10 bg-white/[0.03] p-3 md:col-span-2">
                  <p><span class="text-white/60">居民反馈：</span>{{ detail.residentFeedback || '-' }}</p>
                </div>
                <div
                  v-if="detail.rejectReason"
                  class="rounded-xl border border-red-300/20 bg-red-500/10 p-3 md:col-span-2"
                >
                  <p><span class="text-red-200">驳回原因：</span>{{ detail.rejectReason }}</p>
                </div>
              </div>
            </div>
          </div>

          <div class="grid grid-cols-1 xl:grid-cols-1 gap-4">
            <div class="liquid-glass rounded-2xl p-4 space-y-3">
              <h3 class="text-base font-semibold">基础信息</h3>
              <div class="grid grid-cols-2 gap-x-3 gap-y-2 text-sm">
                <p><span class="text-white/60">标题：</span>{{ detail.title }}</p>
                <p><span class="text-white/60">紧急程度：</span>{{ detail.emergencyLevel }}</p>
                <p><span class="text-white/60">居民：</span>{{ displayName(detail.residentName, detail.residentUserId) }}</p>
                <p><span class="text-white/60">联系方式：</span>{{ detail.contactPhone }}</p>
                <p><span class="text-white/60">催单次数：</span>{{ detail.urgeCount || 0 }}</p>
                <p class="col-span-2"><span class="text-white/60">报修描述：</span>{{ detail.description || '-' }}</p>
                <p>
                  <span class="text-white/60">评价：</span>
                  {{ detail.evaluateScore ? `${detail.evaluateScore} 分` : '-' }}
                  <span v-if="detail.evaluateContent"> / {{ detail.evaluateContent }}</span>
                </p>
                <p class="col-span-2">
                  <span class="text-white/60">地址：</span>{{ detail.repairAddress }}
                </p>
                <p class="col-span-2">
                  <span class="text-white/60">小区/物业：</span>
                  {{ displayOrg(detail.complexOrgName, detail.complexOrgId) }} / {{ displayOrg(detail.propertyCompanyOrgName, detail.propertyCompanyOrgId) }}
                </p>
              </div>
            </div>
          </div>

          <div class="liquid-glass rounded-2xl p-4 space-y-3">
            <h3 class="text-base font-semibold">工单附件</h3>
            <AttachmentList v-if="detailAttachments.length" :attachments="detailAttachments" />
            <el-empty v-else description="暂无附件" />
          </div>

          <div class="grid grid-cols-1 xl:grid-cols-3 gap-4">
            <div class="liquid-glass rounded-2xl p-4 space-y-3">
              <h3 class="text-base font-semibold">当前可执行</h3>
              <el-alert
                v-if="!currentExecutableActions.length"
                type="info"
                :closable="false"
                title="当前没有可执行动作"
              />
              <div class="flex flex-wrap gap-2">
                <el-button
                  v-for="action in currentExecutableActions"
                  :key="action.key"
                  type="primary"
                  size="small"
                  :loading="actionLoading"
                  @click="handleActionClick(action.key as RepairActionKey)"
                >
                  {{ action.label }}
                </el-button>
              </div>
            </div>

            <div class="liquid-glass rounded-2xl p-4 space-y-3">
              <h3 class="text-base font-semibold">下一阶段动作</h3>
              <el-space wrap>
                <el-tag v-for="action in nextStageActions" :key="action.key" type="warning" effect="plain">
                  {{ action.label }} · {{ action.reasonText || '等待状态流转' }}
                </el-tag>
              </el-space>
            </div>

            <div class="liquid-glass rounded-2xl p-4 space-y-3">
              <h3 class="text-base font-semibold">不可执行原因</h3>
              <el-space wrap>
                <el-tag v-for="action in blockedActions" :key="action.key" type="info" effect="plain">
                  {{ action.label }} · {{ action.reasonText || '权限或角色不匹配' }}
                </el-tag>
              </el-space>
            </div>
          </div>

          <div class="liquid-glass rounded-2xl p-4">
            <h3 class="text-base font-semibold mb-3">操作日志</h3>
            <el-timeline>
              <el-timeline-item
                v-for="item in logs"
                :key="item.id"
                :timestamp="item.operationTime"
                placement="top"
              >
                <p class="text-sm">
                  <span class="font-medium">{{ item.operationType }}</span>
                  <span class="text-white/70"> {{ item.fromStatus || '-' }} -> {{ item.toStatus || '-' }}</span>
                </p>
                <p class="text-xs text-white/70 mt-1">
                  操作人：{{ displayLogOperator(item) }} · {{ item.operationRemark || '-' }}
                </p>
              </el-timeline-item>
            </el-timeline>
          </div>
        </template>
      </div>
    </el-drawer>

    <el-dialog v-model="assignVisible" title="转派工单" width="760px" destroy-on-close>
      <div class="space-y-3">
        <el-alert v-if="assignError" :title="assignError" type="warning" :closable="false" />
        <el-form label-width="110px">
          <el-form-item label="角色路径">
            <el-select v-model="assignForm.roleId" clearable filterable placeholder="选择子角色（支持子角色的子角色）" style="width: 100%">
              <el-option
                v-for="option in groupedRoles"
                :key="option.role.id"
                :label="roleOptionLabel(option)"
                :value="option.role.id"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="转派人员">
            <el-select
              v-model="assignForm.maintainerUserId"
              clearable
              filterable
              placeholder="选择人员（显示姓名 / 组织 / 角色路径）"
              style="width: 100%"
            >
              <el-option
                v-for="user in assignableUsers"
                :key="user.id"
                :label="userOptionLabel(user)"
                :value="user.id"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="转派备注">
            <el-input v-model="assignForm.remark" type="textarea" :rows="3" placeholder="可选，记录转派说明" />
          </el-form-item>
        </el-form>
      </div>
      <template #footer>
        <el-button @click="assignVisible = false">取消</el-button>
        <el-button type="primary" :loading="actionLoading" @click="submitAssign">确认转派</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="actionDialogVisible" :title="actionDialogTitle" width="680px" destroy-on-close>
      <el-form label-width="105px">
        <el-form-item v-if="actionDialogMode === 'reject'" label="驳回原因" required>
          <el-input v-model="actionForm.reason" type="textarea" :rows="4" maxlength="500" show-word-limit />
        </el-form-item>

        <el-form-item v-if="actionDialogMode === 'process'" label="处理说明" required>
          <el-input v-model="actionForm.processDesc" type="textarea" :rows="4" maxlength="1000" show-word-limit />
        </el-form-item>

        <el-form-item v-if="actionDialogMode === 'submit'" label="完工说明" required>
          <el-input v-model="actionForm.finishDesc" type="textarea" :rows="4" maxlength="1000" show-word-limit />
        </el-form-item>

        <el-form-item v-if="actionDialogMode === 'reopen'" label="重开反馈" required>
          <el-input v-model="actionForm.feedback" type="textarea" :rows="4" maxlength="1000" show-word-limit />
        </el-form-item>

        <el-form-item v-if="actionDialogMode === 'evaluate'" label="服务评分" required>
          <el-input-number v-model="actionForm.score" :min="1" :max="5" />
        </el-form-item>
        <el-form-item v-if="actionDialogMode === 'evaluate'" label="评价内容">
          <el-input v-model="actionForm.content" type="textarea" :rows="3" maxlength="300" show-word-limit />
        </el-form-item>

        <el-form-item v-if="actionDialogMode === 'urge'" label="催单备注">
          <el-input v-model="actionForm.urgeContent" type="textarea" :rows="3" maxlength="300" show-word-limit />
        </el-form-item>

        <el-form-item v-if="actionDialogMode === 'close'" label="关闭备注">
          <el-input v-model="actionForm.closeRemark" type="textarea" :rows="3" maxlength="300" show-word-limit />
        </el-form-item>

        <el-form-item v-if="actionDialogRequiresAttachment" label="附件">
          <AdminFilePicker v-model="actionForm.attachmentFileIds" :multiple="true" biz-type="REPAIR" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="actionDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="actionDialogSubmitting" @click="submitActionDialog">确认</el-button>
      </template>
    </el-dialog>
  </AdminPageShell>
</template>

<style scoped>
:deep(.admin-table .el-table__cell) {
  background: rgba(8, 18, 32, 0.46);
  color: #f5f7fa;
}

:deep(.admin-table .el-table__header .el-table__cell) {
  background: rgba(8, 18, 32, 0.72);
  color: rgba(255, 255, 255, 0.8);
}
</style>
