import type { PageQuery } from '@/types/common'

export type NotificationBizType =
  | 'NOTICE'
  | 'ACTIVITY'
  | 'ACTIVITY_SIGNUP'
  | 'REPAIR'
  | 'REPAIR_SLA'
  | string

export interface NotificationVO {
  id: number
  title: string
  content?: string | null
  bizType: NotificationBizType
  bizId?: number | null
  actionUrl?: string | null
  readFlag: number
  readTime?: string | null
  createTime: string
}

export interface NotificationPageQuery extends PageQuery {
  bizType?: string
  readFlag?: number
}
