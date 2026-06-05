import request from '@/utils/request'
import type { ApiResponse, PageResult } from '@/types/common'
import type {
  AnalyticsAiConfigUpdateRequest,
  AnalyticsAiConfigVO,
  AnalyticsAiStatusVO,
  AnalyticsBatchGenerateRequest,
  AnalyticsBatchGenerateResultVO,
  AnalyticsGenerateRequest,
  AnalyticsPeriodType,
  AnalyticsReportCoverageItemVO,
  AnalyticsReportLookupQuery,
  AnalyticsReportPageQuery,
  AnalyticsReportUpdateRequest,
  AnalyticsReportVO,
  AnalyticsWordCloudVO,
} from '@/types/analytics'

const ANALYTICS_GENERATE_TIMEOUT_MS = 120000
const ANALYTICS_BATCH_GENERATE_TIMEOUT_MS = 300000

export const getAnalyticsAiStatus = () =>
  request.get<any, ApiResponse<AnalyticsAiStatusVO>>('/api/system/analytics/ai/status')

export const getAnalyticsAiConfig = () =>
  request.get<any, ApiResponse<AnalyticsAiConfigVO>>('/api/system/analytics/ai/config')

export const updateAnalyticsAiConfig = (data: AnalyticsAiConfigUpdateRequest) =>
  request.put<any, ApiResponse<void>>('/api/system/analytics/ai/config', data)

export const getAnalyticsWordCloud = (params: {
  periodType?: AnalyticsPeriodType
  anchorDate?: string
  complexOrgId?: number
}) =>
  request.get<any, ApiResponse<AnalyticsWordCloudVO>>('/api/system/analytics/wordcloud', { params })

export const getLatestAnalyticsReport = (periodType: AnalyticsPeriodType = 'DAILY', complexOrgId?: number) =>
  request.get<any, ApiResponse<AnalyticsReportVO | null>>('/api/system/analytics/reports/latest', {
    params: { periodType, complexOrgId },
  })

export const getAnalyticsReport = (params: AnalyticsReportLookupQuery) =>
  request.get<any, ApiResponse<AnalyticsReportVO | null>>('/api/system/analytics/reports/current', {
    params,
  })

export const analyticsReportCoverage = (params: AnalyticsReportLookupQuery) =>
  request.get<any, ApiResponse<AnalyticsReportCoverageItemVO[]>>('/api/system/analytics/reports/coverage', {
    params,
  })

export const analyticsReportPage = (params: AnalyticsReportPageQuery) =>
  request.get<any, ApiResponse<PageResult<AnalyticsReportVO>>>('/api/system/analytics/reports/page', {
    params,
  })

export const generateAnalyticsReport = (data: AnalyticsGenerateRequest) =>
  request.post<any, ApiResponse<AnalyticsReportVO>>('/api/system/analytics/reports/generate', data, {
    timeout: ANALYTICS_GENERATE_TIMEOUT_MS,
  })

export const generateAnalyticsReportsBatch = (data: AnalyticsBatchGenerateRequest) =>
  request.post<any, ApiResponse<AnalyticsBatchGenerateResultVO>>('/api/system/analytics/reports/generate/batch', data, {
    timeout: ANALYTICS_BATCH_GENERATE_TIMEOUT_MS,
  })

export const updateAnalyticsReport = (id: number, data: AnalyticsReportUpdateRequest) =>
  request.put<any, ApiResponse<AnalyticsReportVO>>(`/api/system/analytics/reports/${id}`, data)

export const deleteAnalyticsReport = (id: number) =>
  request.delete<any, ApiResponse<void>>(`/api/system/analytics/reports/${id}`)
