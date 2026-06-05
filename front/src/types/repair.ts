/**
 * Repair types.
 */
export type RepairStatus =
  | 'PENDING_ACCEPT'
  | 'ACCEPTED'
  | 'ASSIGNED'
  | 'PROCESSING'
  | 'WAIT_CONFIRM'
  | 'DONE'
  | 'CLOSED'
  | 'REJECTED'
  | 'REOPENED'

export type RepairSlaStatus = 'NORMAL' | 'WARNING' | 'OVERDUE' | 'DONE' | string

export const REPAIR_STATUS_MAP: Record<RepairStatus, string> = {
  PENDING_ACCEPT: '待受理',
  ACCEPTED: '已受理',
  ASSIGNED: '已转派',
  PROCESSING: '处理中',
  WAIT_CONFIRM: '待确认',
  DONE: '已完成',
  CLOSED: '已关闭',
  REJECTED: '已驳回',
  REOPENED: '已重开',
}

export interface RepairAttachmentVO {
  id: number
  fileId: number
  attachmentType: string
  originFileName?: string | null
  fileName?: string | null
  fileSize?: number | null
  contentType?: string | null
  storageType?: string | null
  accessUrl?: string | null
  previewUrl?: string | null
  downloadUrl?: string | null
  fileKind?: 'IMAGE' | 'VIDEO' | 'FILE' | string | null
  createTime: string
}

export type RepairActionReasonType = 'permission' | 'status' | 'actor' | 'business'

export interface RepairActionStateVO {
  key: string
  label: string
  permissionCode: string
  enabled: boolean
  reasonType?: RepairActionReasonType | null
  reasonText?: string | null
}

export interface RepairOrderVO {
  id: number
  orderNo: string
  title: string
  description: string
  contactPhone: string
  repairAddress: string
  emergencyLevel: string
  expectHandleTime: string | null
  status: RepairStatus
  acceptDeadline?: string | null
  assignDeadline?: string | null
  finishDeadline?: string | null
  slaStatus?: RepairSlaStatus | null
  slaOverdueFlag?: number | null
  slaWarningTime?: string | null
  communityOrgId: number
  communityOrgName?: string | null
  complexOrgId: number
  propertyCompanyOrgId: number | null
  residentUserId: number
  residentName?: string | null
  acceptUserId: number | null
  acceptUserName?: string | null
  assignUserId: number | null
  assignUserName?: string | null
  maintainerUserId: number | null
  maintainerName?: string | null
  maintainerPhone?: string | null
  complexOrgName?: string | null
  propertyCompanyOrgName?: string | null
  processDesc: string | null
  finishDesc: string | null
  rejectReason: string | null
  residentFeedback: string | null
  evaluateScore: number | null
  evaluateContent: string | null
  urgeCount: number
  acceptedTime: string | null
  assignedTime: string | null
  processingTime: string | null
  finishTime: string | null
  confirmTime: string | null
  closedTime: string | null
  lastUrgeTime: string | null
  createTime: string
  currentStageCode?: string | null
  currentStageLabel?: string | null
  actionStates?: RepairActionStateVO[]
  attachments: RepairAttachmentVO[]
}

export interface RepairOrderLogVO {
  id: number
  repairOrderId: number
  fromStatus?: string | null
  toStatus?: string | null
  operationType: string
  operatorUserId?: number | null
  operatorName?: string | null
  operatorRoleNames?: string[] | null
  operatorDisplayName?: string | null
  operationRemark?: string | null
  operationTime: string
}

export interface RepairAssignRoleVO {
  id: number
  roleCode: string
  roleName: string
  status: number
  parentRoleId?: number | null
  sort: number
  depth?: number
  pathText?: string
}

export interface RepairAssignUserVO {
  id: number
  username: string
  nickname?: string | null
  status: number
  orgId: number
  roleIds: number[]
  displayName?: string | null
  orgName?: string | null
  roleNames?: string[]
  rolePathText?: string | null
}

export interface RepairAssignCandidatesVO {
  roles: RepairAssignRoleVO[]
  users: RepairAssignUserVO[]
}

export interface RepairPageQuery {
  current?: number
  size?: number
  keyword?: string
  status?: string
  complexOrgId?: number
  propertyCompanyOrgId?: number
  maintainerUserId?: number
  residentUserId?: number
  createStartTime?: string
  createEndTime?: string
}

export interface RepairCreateRequest {
  title: string
  description: string
  contactPhone: string
  repairAddress: string
  emergencyLevel: string
  expectHandleTime?: string
  complexOrgId: number
  propertyCompanyOrgId?: number
  attachmentFileIds?: number[]
}

export interface RepairAcceptRequest {
  remark?: string
}

export interface RepairRejectRequest {
  reason: string
}

export interface RepairAssignRequest {
  maintainerUserId: number
  remark?: string
}

export interface RepairTakeRequest {
  remark?: string
}

export interface RepairProcessRequest {
  processDesc: string
  attachmentFileIds?: number[]
}

export interface RepairSubmitRequest {
  finishDesc: string
  attachmentFileIds?: number[]
}

export interface RepairConfirmRequest {
  remark?: string
}

export interface RepairCloseRequest {
  remark?: string
}

export interface RepairReopenRequest {
  feedback: string
  attachmentFileIds?: number[]
}

export interface RepairEvaluateRequest {
  score: number
  content?: string
}

export interface RepairUrgeRequest {
  content?: string
}
