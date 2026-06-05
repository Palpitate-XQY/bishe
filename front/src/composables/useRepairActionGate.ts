import { computed, type ComputedRef } from 'vue'
import {
  REPAIR_STATUS_MAP,
  type RepairActionReasonType,
  type RepairActionStateVO,
  type RepairOrderVO,
  type RepairStatus,
} from '@/types/repair'

export type RepairActionKey =
  | 'accept'
  | 'reject'
  | 'assign'
  | 'take'
  | 'process'
  | 'submit'
  | 'confirm'
  | 'reopen'
  | 'evaluate'
  | 'urge'
  | 'close'

type RepairActorRule = 'any' | 'maintainer' | 'resident'

interface RepairActionDefinition {
  key: RepairActionKey
  label: string
  permissionCode: string
  statuses: RepairStatus[]
  actorRule: RepairActorRule
}

export interface RepairActionState extends RepairActionDefinition {
  enabled: boolean
  reasonType: RepairActionReasonType | null
  reasonText: string
}

const ACTION_DEFINITIONS: RepairActionDefinition[] = [
  { key: 'accept', label: '受理', permissionCode: 'repair:accept', statuses: ['PENDING_ACCEPT'], actorRule: 'any' },
  { key: 'reject', label: '驳回', permissionCode: 'repair:reject', statuses: ['PENDING_ACCEPT'], actorRule: 'any' },
  { key: 'assign', label: '转派', permissionCode: 'repair:assign', statuses: ['ACCEPTED'], actorRule: 'any' },
  { key: 'take', label: '接单', permissionCode: 'repair:take', statuses: ['ASSIGNED'], actorRule: 'maintainer' },
  { key: 'process', label: '处理', permissionCode: 'repair:process', statuses: ['PROCESSING'], actorRule: 'maintainer' },
  { key: 'submit', label: '提交验收', permissionCode: 'repair:submit', statuses: ['PROCESSING'], actorRule: 'maintainer' },
  { key: 'confirm', label: '确认完成', permissionCode: 'repair:confirm', statuses: ['WAIT_CONFIRM'], actorRule: 'resident' },
  {
    key: 'reopen',
    label: '重开工单',
    permissionCode: 'repair:reopen',
    statuses: ['WAIT_CONFIRM', 'DONE', 'CLOSED'],
    actorRule: 'resident',
  },
  {
    key: 'evaluate',
    label: '评价服务',
    permissionCode: 'repair:evaluate',
    statuses: ['DONE'],
    actorRule: 'resident',
  },
  {
    key: 'urge',
    label: '催单',
    permissionCode: 'repair:urge',
    statuses: ['PENDING_ACCEPT', 'ACCEPTED', 'ASSIGNED', 'PROCESSING', 'WAIT_CONFIRM'],
    actorRule: 'resident',
  },
  { key: 'close', label: '关闭工单', permissionCode: 'repair:close', statuses: ['DONE'], actorRule: 'any' },
]

function statusText(statuses: RepairStatus[]) {
  return statuses.map((status) => REPAIR_STATUS_MAP[status] || status).join(' / ')
}

export function useRepairActionGate(params: {
  order: ComputedRef<RepairOrderVO | null>
  currentUserId: ComputedRef<number | null>
  hasPermission: (permissionCode: string) => boolean
}) {
  function mapServerActionStates(actionStates: RepairActionStateVO[]) {
    return actionStates
      .map((item) => {
        const key = item.key as RepairActionKey
        const definition = ACTION_DEFINITIONS.find((candidate) => candidate.key === key)
        if (!definition) return null
        return {
          ...definition,
          enabled: Boolean(item.enabled),
          reasonType: (item.reasonType ?? null) as RepairActionReasonType | null,
          reasonText: item.reasonText ?? '',
        } satisfies RepairActionState
      })
      .filter(Boolean) as RepairActionState[]
  }

  function canOperateNow(status: RepairStatus, allowedStatuses: RepairStatus[]) {
    return allowedStatuses.includes(status)
  }

  function isActorMatched(order: RepairOrderVO, actorRule: RepairActorRule) {
    const currentUserId = params.currentUserId.value
    if (!currentUserId) return false
    if (actorRule === 'any') return true
    if (actorRule === 'maintainer') {
      return order.maintainerUserId != null && order.maintainerUserId === currentUserId
    }
    if (actorRule === 'resident') {
      return order.residentUserId === currentUserId
    }
    return false
  }

  const actionStates = computed<RepairActionState[]>(() => {
    const order = params.order.value
    if (!order) return []

    const serverActionStates = Array.isArray(order.actionStates) ? mapServerActionStates(order.actionStates) : []
    if (serverActionStates.length > 0) {
      return serverActionStates
    }

    return ACTION_DEFINITIONS.map((definition) => {
      const hasPermission = params.hasPermission(definition.permissionCode)
      if (!hasPermission) {
        return {
          ...definition,
          enabled: false,
          reasonType: 'permission',
          reasonText: '缺少权限',
        }
      }

      const statusMatched = canOperateNow(order.status, definition.statuses)
      if (!statusMatched) {
        return {
          ...definition,
          enabled: false,
          reasonType: 'status',
          reasonText: `仅限状态: ${statusText(definition.statuses)}`,
        }
      }

      const actorMatched = isActorMatched(order, definition.actorRule)
      if (!actorMatched) {
        return {
          ...definition,
          enabled: false,
          reasonType: 'actor',
          reasonText: definition.actorRule === 'maintainer' ? '仅当前执行人可操作' : '仅工单居民本人可操作',
        }
      }

      if (definition.key === 'evaluate' && order.evaluateScore != null) {
        return {
          ...definition,
          enabled: false,
          reasonType: 'business',
          reasonText: '当前工单已评价',
        }
      }

      return {
        ...definition,
        enabled: true,
        reasonType: null,
        reasonText: '',
      }
    })
  })

  return {
    actionStates,
    canOperateNow,
    isActorMatched,
  }
}
