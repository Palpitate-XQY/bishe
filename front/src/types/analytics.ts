export type AnalyticsPeriodType = 'DAILY' | 'WEEKLY'

export interface WordCloudItemVO {
  word: string
  weight: number
}

export type AnalyticsHotspotRiskLevel = 'LOW' | 'MEDIUM' | 'HIGH'

export interface AnalyticsHotspotSourceVO {
  source: 'NOTICE' | 'ACTIVITY' | 'REPAIR' | string
  sourceName: string
  count: number
  ratio: number
}

export interface AnalyticsHotspotTopicVO {
  topic: string
  heat: number
  riskLevel: AnalyticsHotspotRiskLevel | string
  riskScore: number
  noticeCount: number
  activityCount: number
  repairCount: number
  sourceType: string
  sourceLabel: string
  insight: string
  suggestion: string
}

export interface AnalyticsWordCloudVO {
  reportType: AnalyticsPeriodType
  reportDate: string
  scopeKind: string
  scopeKey?: string
  complexOrgId?: number
  complexOrgName?: string
  generatedAt?: string | null
  insightSummary?: string | null
  overallRiskLevel?: AnalyticsHotspotRiskLevel | string | null
  hotspots: AnalyticsHotspotTopicVO[]
  sourceStats: AnalyticsHotspotSourceVO[]
  items: WordCloudItemVO[]
}

export interface AnalyticsAiStatusVO {
  enabled: boolean
  provider: 'DEEPSEEK' | 'OPENAI' | 'GEMINI' | string
  configured: boolean
  endpoint: string
  model: string
  responseFormatEnabled: boolean
  message: string
}

export type AnalyticsAiProvider = 'DEEPSEEK' | 'OPENAI' | 'GEMINI'

export interface AnalyticsAiConfigVO {
  enabled: boolean
  provider: AnalyticsAiProvider | string
  apiKeyMasked?: string | null
  apiKeyConfigured: boolean
  apiKeySource: 'DATABASE' | 'ENV' | 'NONE' | string
  baseUrl?: string | null
  model?: string | null
  responseFormatEnabled: boolean
  maxTokens: number
  geminiBaseUrl?: string | null
  geminiModel?: string | null
  timeoutMs: number
  endpoint?: string | null
  adminPrompt?: string | null
  residentPrompt?: string | null
  remark?: string | null
  updateTime?: string | null
}

export interface AnalyticsAiConfigUpdateRequest {
  enabled?: boolean
  provider: AnalyticsAiProvider | string
  apiKey?: string
  baseUrl?: string
  model?: string
  responseFormatEnabled?: boolean
  maxTokens?: number
  geminiBaseUrl?: string
  geminiModel?: string
  timeoutMs?: number
  adminPrompt?: string
  residentPrompt?: string
  remark?: string
}

export interface AnalyticsReportVO {
  id: number
  reportType: AnalyticsPeriodType
  reportDate: string
  scopeKind: string
  scopeKey: string
  complexOrgId?: number
  complexOrgName?: string
  periodStart: string
  periodEnd: string
  metrics: Record<string, unknown>
  summaryMarkdown: string
  residentSummaryMarkdown: string
  summaryHtml: string
  residentSummaryHtml: string
  aiMode: string
  modelName?: string | null
  status: string
  generatedAt: string
}

export interface AnalyticsReportCoverageItemVO {
  complexOrgId: number
  complexOrgName?: string
  reportType: AnalyticsPeriodType
  reportDate: string
  periodStart: string
  periodEnd: string
  generated: boolean
  reportId?: number | null
  generatedAt?: string | null
  aiMode?: string | null
  status: string
}

export interface AnalyticsReportPageQuery {
  current?: number
  size?: number
  periodType?: AnalyticsPeriodType
  complexOrgId?: number
}

export interface AnalyticsReportLookupQuery {
  periodType?: AnalyticsPeriodType
  anchorDate?: string
  complexOrgId?: number
}

export interface AnalyticsGenerateRequest {
  periodType: AnalyticsPeriodType
  anchorDate?: string
  force?: boolean
  complexOrgId?: number
}

export interface AnalyticsBatchGenerateRequest {
  periodType: AnalyticsPeriodType
  anchorDate?: string
  force?: boolean
  complexOrgIds?: number[]
}

export interface AnalyticsBatchGenerateFailureVO {
  complexOrgId?: number | null
  complexOrgName?: string | null
  message: string
}

export interface AnalyticsBatchGenerateResultVO {
  reportType: AnalyticsPeriodType
  reportDate: string
  periodStart: string
  periodEnd: string
  requestedCount: number
  successCount: number
  failedCount: number
  reports: AnalyticsReportVO[]
  failures: AnalyticsBatchGenerateFailureVO[]
}

export interface AnalyticsReportUpdateRequest {
  summaryMarkdown: string
  residentSummaryMarkdown: string
  status?: string
}
