<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import AdminPageShell from '@/components/admin/AdminPageShell.vue'
import { getAnalyticsAiConfig, updateAnalyticsAiConfig } from '@/api/analytics'
import type { AnalyticsAiConfigVO, AnalyticsAiProvider } from '@/types/analytics'

const providerOptions: Array<{ label: string; value: AnalyticsAiProvider; description: string }> = [
  { label: 'DeepSeek', value: 'DEEPSEEK', description: 'OpenAI 兼容接口，默认使用 https://api.deepseek.com' },
  { label: 'OpenAI', value: 'OPENAI', description: 'OpenAI 官方接口，默认使用 https://api.openai.com/v1' },
  { label: 'Gemini', value: 'GEMINI', description: 'Google Gemini generateContent 接口' },
]

const defaultAdminPrompt = `生成面向物业/社区管理端的运营分析报告。
重点关注风险、异常趋势、服务短板、报修处置效率、公告/活动触达效果和下一步管理动作。
语气专业、克制，结构建议包含：整体概览、重点数据、风险提醒、处置建议。`

const defaultResidentPrompt = `生成面向小区居民前台查看的社区简报。
重点呈现居民关心的公告、活动、公共服务进展、报修改善情况和温馨提示。
语气亲切、清晰，避免内部管理术语和负面渲染，结构建议包含：社区动态、热门事项、服务进展、温馨提示。`

const loading = ref(false)
const saving = ref(false)
const formRef = ref<FormInstance>()
const currentConfig = ref<AnalyticsAiConfigVO | null>(null)

const form = reactive({
  enabled: true,
  provider: 'DEEPSEEK' as AnalyticsAiProvider,
  apiKey: '',
  baseUrl: 'https://api.deepseek.com',
  model: 'deepseek-v4-flash',
  responseFormatEnabled: true,
  maxTokens: 4096,
  geminiBaseUrl: 'https://generativelanguage.googleapis.com/v1beta',
  geminiModel: 'gemini-2.5-flash',
  timeoutMs: 10000,
  adminPrompt: defaultAdminPrompt,
  residentPrompt: defaultResidentPrompt,
  remark: '',
})

const isGemini = computed(() => form.provider === 'GEMINI')
const isOpenAiCompatible = computed(() => form.provider !== 'GEMINI')
const currentProvider = computed(() => providerOptions.find((item) => item.value === form.provider))
const apiKeySourceText = computed(() => {
  if (!currentConfig.value?.apiKeyConfigured) return '未配置'
  if (currentConfig.value.apiKeySource === 'DATABASE') return '后台配置'
  if (currentConfig.value.apiKeySource === 'ENV') return '环境变量'
  return currentConfig.value.apiKeySource || '已配置'
})
const statusType = computed(() => {
  if (!form.enabled) return 'info'
  return currentConfig.value?.apiKeyConfigured ? 'success' : 'danger'
})
const statusText = computed(() => {
  if (!form.enabled) return 'AI 生成已停用'
  return currentConfig.value?.apiKeyConfigured ? 'AI 生成已配置' : '缺少 API Key'
})

const knownOpenAiBases = new Set(['https://api.deepseek.com', 'https://api.openai.com/v1'])
const knownOpenAiModels = new Set(['deepseek-v4-flash', 'gpt-4o-mini'])

const formRules: FormRules = {
  provider: [{ required: true, message: '请选择模型供应商', trigger: 'change' }],
  apiKey: [
    {
      validator: (_rule, value, callback) => {
        if (!form.enabled || String(value || '').trim() || currentConfig.value?.apiKeyConfigured) return callback()
        callback(new Error('启用 AI 生成时需要填写 API Key'))
      },
      trigger: 'blur',
    },
  ],
  baseUrl: [
    {
      validator: (_rule, value, callback) => {
        if (!isOpenAiCompatible.value || String(value || '').trim()) return callback()
        callback(new Error('DeepSeek/OpenAI 模式下 Base URL 不能为空'))
      },
      trigger: 'blur',
    },
  ],
  model: [
    {
      validator: (_rule, value, callback) => {
        if (!isOpenAiCompatible.value || String(value || '').trim()) return callback()
        callback(new Error('DeepSeek/OpenAI 模式下模型名称不能为空'))
      },
      trigger: 'blur',
    },
  ],
  geminiBaseUrl: [
    {
      validator: (_rule, value, callback) => {
        if (!isGemini.value || String(value || '').trim()) return callback()
        callback(new Error('Gemini 模式下 Base URL 不能为空'))
      },
      trigger: 'blur',
    },
  ],
  geminiModel: [
    {
      validator: (_rule, value, callback) => {
        if (!isGemini.value || String(value || '').trim()) return callback()
        callback(new Error('Gemini 模式下模型名称不能为空'))
      },
      trigger: 'blur',
    },
  ],
  maxTokens: [
    { type: 'number', min: 512, max: 32768, message: '范围为 512 到 32768', trigger: 'change' },
  ],
  timeoutMs: [
    { type: 'number', min: 1000, max: 120000, message: '范围为 1000 到 120000 毫秒', trigger: 'change' },
  ],
}

watch(
  () => form.provider,
  (provider) => {
    if (provider === 'DEEPSEEK') {
      if (!form.baseUrl || knownOpenAiBases.has(form.baseUrl)) form.baseUrl = 'https://api.deepseek.com'
      if (!form.model || knownOpenAiModels.has(form.model)) form.model = 'deepseek-v4-flash'
      form.responseFormatEnabled = true
      return
    }
    if (provider === 'OPENAI') {
      if (!form.baseUrl || knownOpenAiBases.has(form.baseUrl)) form.baseUrl = 'https://api.openai.com/v1'
      if (!form.model || knownOpenAiModels.has(form.model)) form.model = 'gpt-4o-mini'
      return
    }
    if (!form.geminiBaseUrl) form.geminiBaseUrl = 'https://generativelanguage.googleapis.com/v1beta'
    if (!form.geminiModel) form.geminiModel = 'gemini-2.5-flash'
  },
)

async function fetchConfig() {
  loading.value = true
  try {
    const res = await getAnalyticsAiConfig()
    const data = res.data
    currentConfig.value = data
    form.enabled = data.enabled ?? true
    form.provider = normalizeProvider(data.provider)
    form.baseUrl = data.baseUrl || defaultBaseUrl(form.provider)
    form.model = data.model || defaultModel(form.provider)
    form.responseFormatEnabled = data.responseFormatEnabled ?? true
    form.maxTokens = data.maxTokens || 4096
  form.geminiBaseUrl = data.geminiBaseUrl || 'https://generativelanguage.googleapis.com/v1beta'
  form.geminiModel = data.geminiModel || 'gemini-2.5-flash'
  form.timeoutMs = data.timeoutMs || 10000
  form.adminPrompt = data.adminPrompt || defaultAdminPrompt
  form.residentPrompt = data.residentPrompt || defaultResidentPrompt
  form.remark = data.remark || ''
    form.apiKey = ''
  } finally {
    loading.value = false
  }
}

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  saving.value = true
  try {
    await updateAnalyticsAiConfig({
      enabled: form.enabled,
      provider: form.provider,
      apiKey: form.apiKey.trim() || undefined,
      baseUrl: form.baseUrl.trim() || undefined,
      model: form.model.trim() || undefined,
      responseFormatEnabled: form.responseFormatEnabled,
      maxTokens: form.maxTokens,
      geminiBaseUrl: form.geminiBaseUrl.trim() || undefined,
      geminiModel: form.geminiModel.trim() || undefined,
      timeoutMs: form.timeoutMs,
      adminPrompt: form.adminPrompt.trim() || defaultAdminPrompt,
      residentPrompt: form.residentPrompt.trim() || defaultResidentPrompt,
      remark: form.remark.trim() || undefined,
    })
    ElMessage.success('AI 配置更新成功')
    await fetchConfig()
  } finally {
    saving.value = false
  }
}

function normalizeProvider(value: string | undefined): AnalyticsAiProvider {
  if (value === 'OPENAI' || value === 'GEMINI') return value
  return 'DEEPSEEK'
}

function defaultBaseUrl(provider: AnalyticsAiProvider) {
  return provider === 'OPENAI' ? 'https://api.openai.com/v1' : 'https://api.deepseek.com'
}

function defaultModel(provider: AnalyticsAiProvider) {
  return provider === 'OPENAI' ? 'gpt-4o-mini' : 'deepseek-v4-flash'
}

onMounted(() => {
  void fetchConfig()
})
</script>

<template>
  <AdminPageShell title="AI 配置" description="超级管理员维护智能分析使用的模型供应商、API Key 与生成参数。">
    <div class="grid grid-cols-1 gap-4 xl:grid-cols-[320px_minmax(0,1fr)]">
      <section class="liquid-glass rounded-3xl p-5" v-loading="loading">
        <div class="ai-status-head">
          <el-tag :type="statusType" effect="dark">{{ statusText }}</el-tag>
          <strong>{{ currentProvider?.label || form.provider }}</strong>
          <span>{{ currentProvider?.description }}</span>
        </div>

        <dl class="ai-status-list">
          <div>
            <dt>API Key</dt>
            <dd>{{ currentConfig?.apiKeyMasked || '-' }}</dd>
          </div>
          <div>
            <dt>来源</dt>
            <dd>{{ apiKeySourceText }}</dd>
          </div>
          <div>
            <dt>当前端点</dt>
            <dd>{{ currentConfig?.endpoint || '-' }}</dd>
          </div>
          <div>
            <dt>最后更新</dt>
            <dd>{{ currentConfig?.updateTime || '-' }}</dd>
          </div>
        </dl>
      </section>

      <section class="liquid-glass rounded-3xl p-6 md:p-7" v-loading="loading">
        <el-form ref="formRef" :model="form" :rules="formRules" label-width="150px" class="max-w-4xl">
          <el-form-item label="启用 AI 生成">
            <el-switch v-model="form.enabled" />
          </el-form-item>

          <el-form-item label="模型供应商" prop="provider">
            <el-select v-model="form.provider" style="width: 260px">
              <el-option v-for="item in providerOptions" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
          </el-form-item>

          <el-form-item label="API Key" prop="apiKey">
            <div class="w-full">
              <el-input v-model="form.apiKey" type="password" show-password placeholder="留空则不更新" />
              <p class="mt-1 text-xs text-white/60">当前密钥：{{ currentConfig?.apiKeyMasked || '-' }}</p>
            </div>
          </el-form-item>

          <template v-if="isOpenAiCompatible">
            <el-form-item label="Base URL" prop="baseUrl">
              <el-input v-model="form.baseUrl" placeholder="https://api.deepseek.com" />
            </el-form-item>
            <el-form-item label="模型名称" prop="model">
              <el-input v-model="form.model" placeholder="deepseek-v4-flash" />
            </el-form-item>
            <el-form-item label="JSON 输出模式">
              <el-switch v-model="form.responseFormatEnabled" />
            </el-form-item>
          </template>

          <template v-else>
            <el-form-item label="Gemini Base URL" prop="geminiBaseUrl">
              <el-input v-model="form.geminiBaseUrl" />
            </el-form-item>
            <el-form-item label="Gemini 模型" prop="geminiModel">
              <el-input v-model="form.geminiModel" />
            </el-form-item>
          </template>

          <el-form-item label="最大 Tokens" prop="maxTokens">
            <el-input-number v-model="form.maxTokens" :min="512" :max="32768" :step="256" controls-position="right" />
          </el-form-item>
          <el-form-item label="请求超时" prop="timeoutMs">
            <el-input-number v-model="form.timeoutMs" :min="1000" :max="120000" :step="1000" controls-position="right" />
            <span class="ml-2 text-sm text-white/60">毫秒</span>
          </el-form-item>

          <el-divider content-position="left">提示词</el-divider>
          <el-form-item label="后台管理版">
            <el-input
              v-model="form.adminPrompt"
              type="textarea"
              :rows="6"
              maxlength="4000"
              show-word-limit
              placeholder="配置 adminReport 的写作要求"
            />
          </el-form-item>
          <el-form-item label="居民前台版">
            <el-input
              v-model="form.residentPrompt"
              type="textarea"
              :rows="6"
              maxlength="4000"
              show-word-limit
              placeholder="配置 residentReport 的写作要求"
            />
          </el-form-item>

          <el-form-item label="备注">
            <el-input v-model="form.remark" type="textarea" :rows="3" placeholder="记录模型用途、额度或维护说明" />
          </el-form-item>

          <el-form-item>
            <el-button type="primary" :loading="saving" @click="submit">保存配置</el-button>
            <el-button :loading="loading" @click="fetchConfig">重新加载</el-button>
          </el-form-item>
        </el-form>
      </section>
    </div>
  </AdminPageShell>
</template>

<style scoped>
.ai-status-head {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.ai-status-head strong {
  color: rgba(255, 255, 255, 0.94);
  font-size: 24px;
  font-weight: 700;
}

.ai-status-head span {
  color: rgba(255, 255, 255, 0.62);
  font-size: 13px;
  line-height: 1.6;
}

.ai-status-list {
  display: grid;
  gap: 12px;
  margin: 22px 0 0;
}

.ai-status-list div {
  min-width: 0;
  border-top: 1px solid rgba(255, 255, 255, 0.1);
  padding-top: 12px;
}

.ai-status-list dt {
  color: rgba(255, 255, 255, 0.52);
  font-size: 12px;
}

.ai-status-list dd {
  margin: 5px 0 0;
  color: rgba(255, 255, 255, 0.86);
  font-size: 13px;
  overflow-wrap: anywhere;
}
</style>
