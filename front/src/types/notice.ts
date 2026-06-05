/**
 * Notice types.
 */
export type NoticeType = 'STREET_COMMUNITY' | 'PROPERTY'
export type NoticeStatus = 'DRAFT' | 'PUBLISHED' | 'RECALLED' | string

export interface NoticeScopeItem {
  scopeType: string
  scopeRefId: number
}

export interface FileAttachmentVO {
  fileId: number
  originFileName: string
  fileName: string
  fileSize: number
  contentType: string
  storageType: string
  accessUrl?: string
  previewUrl?: string
  downloadUrl?: string
  fileKind?: 'IMAGE' | 'VIDEO' | 'FILE' | string
}

export interface NoticeVO {
  id: number
  noticeType: NoticeType | string
  title: string
  content: string
  contentHtml: string
  coverFileId: number | null
  attachmentJson: string | null
  attachments: FileAttachmentVO[]
  status: NoticeStatus
  topFlag: number
  publisherOrgId: number
  publisherOrgName?: string | null
  publisherUserId?: number | null
  publisherUserName?: string | null
  updateBy?: number | null
  updateByName?: string | null
  publishTime: string | null
  createTime: string
  scopeItems: NoticeScopeItem[]
  readFlag?: boolean
  readTime?: string | null
  readCount?: number | null
  visibleUserCount?: number | null
  unreadCount?: number | null
}

export interface NoticeReadStatsVO {
  noticeId: number
  readCount: number
  visibleUserCount: number
  unreadCount: number
}

export interface NoticePageQuery {
  current?: number
  size?: number
  keyword?: string
  noticeType?: string
  status?: string
}

export interface NoticeCreateRequest {
  noticeType: NoticeType | string
  title: string
  content: string
  coverFileId?: number | null
  attachmentJson?: string | null
  topFlag: number
  scopeItems: NoticeScopeItem[]
}

export interface NoticeUpdateRequest extends NoticeCreateRequest {
  id: number
}
