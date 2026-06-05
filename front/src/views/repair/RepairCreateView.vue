<script setup lang="ts">
/**
 * RepairCreateView - 发起报修
 * 与后端 RepairCreateRequest 保持一致，自动注入 complexOrgId。
 */
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { UploadRequestOptions } from 'element-plus'
import { ArrowLeft, FileImage, Film, Home, Phone, Send, Trash2, Upload } from 'lucide-vue-next'
import { uploadFile } from '@/api/file'
import { createRepair } from '@/api/repair'
import { getMyProfile } from '@/api/profile'
import type { RepairCreateRequest } from '@/types/repair'
import type { ResidentProfileVO } from '@/types/resident'
import { buildFilePreviewUrl } from '@/utils/file-url'

const router = useRouter()
const loading = ref(false)
const uploadLoading = ref(false)
const profileLoading = ref(false)
const profile = ref<ResidentProfileVO | null>(null)
const profileError = ref('')
const draftSavedAt = ref('')

const REPAIR_DRAFT_KEY = 'smart-community:repair-create-draft'
const MAX_UPLOAD_SIZE = 20 * 1024 * 1024

interface UploadAttachmentItem {
  id: number
  name: string
  contentType: string
  fileSize: number
  previewUrl?: string
}

interface RepairCreateDraft {
  savedAt: string
  form: Pick<
    RepairCreateRequest,
    'title' | 'description' | 'contactPhone' | 'repairAddress' | 'emergencyLevel' | 'expectHandleTime' | 'complexOrgId'
  >
  attachments: Array<Omit<UploadAttachmentItem, 'previewUrl'>>
}

const form = reactive<RepairCreateRequest>({
  title: '',
  description: '',
  contactPhone: '',
  repairAddress: '',
  emergencyLevel: 'LOW',
  expectHandleTime: undefined,
  complexOrgId: 0,
})

const emergencyOptions = [
  { label: '低', value: 'LOW' },
  { label: '中', value: 'MEDIUM' },
  { label: '高（紧急）', value: 'HIGH' },
]

const attachments = ref<UploadAttachmentItem[]>([])
const minExpectHandleTime = toDateTimeLocalValue(new Date())
const profileAddressSuggestion = computed(() => {
  const parts = [profile.value?.complexOrgName, profile.value?.roomNo]
    .map((item) => item?.trim())
    .filter(Boolean)
  return parts.join(' ')
})
const profilePhoneSuggestion = computed(() => profile.value?.emergencyPhone?.trim() || '')
const hasDraftContent = computed(
  () =>
    Boolean(form.title.trim()) ||
    Boolean(form.description.trim()) ||
    Boolean(form.contactPhone.trim()) ||
    Boolean(form.repairAddress.trim()) ||
    Boolean(form.expectHandleTime) ||
    attachments.value.length > 0,
)
const draftStatusText = computed(() => {
  if (draftSavedAt.value) {
    return `草稿已自动保存 ${formatDraftTime(draftSavedAt.value)}`
  }
  return '填写内容会自动保存为本机草稿'
})

function isImage(type?: string) {
  return Boolean(type?.startsWith('image/'))
}

function isVideo(type?: string) {
  return Boolean(type?.startsWith('video/'))
}

function isAllowedFileType(file: File) {
  return isImage(file.type) || isVideo(file.type)
}

function formatFileSize(fileSize: number) {
  if (!fileSize) return '-'
  if (fileSize < 1024) return `${fileSize} B`
  if (fileSize < 1024 * 1024) return `${(fileSize / 1024).toFixed(1)} KB`
  return `${(fileSize / (1024 * 1024)).toFixed(2)} MB`
}

function formatDraftTime(value: string) {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return ''
  return date.toLocaleString('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  })
}

function toDateTimeLocalValue(date: Date) {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  const hour = String(date.getHours()).padStart(2, '0')
  const minute = String(date.getMinutes()).padStart(2, '0')
  return `${year}-${month}-${day}T${hour}:${minute}`
}

function normalizeLocalDateTime(value?: string) {
  const text = value?.trim()
  if (!text) return undefined
  return text.length === 16 ? `${text}:00` : text
}

function revokePreviewUrl(url?: string) {
  if (url?.startsWith('blob:')) {
    URL.revokeObjectURL(url)
  }
}

function beforeUpload(rawFile: File) {
  if (!isAllowedFileType(rawFile)) {
    ElMessage.warning('仅支持上传图片和视频文件')
    return false
  }
  if (rawFile.size > MAX_UPLOAD_SIZE) {
    ElMessage.warning('单个附件不能超过 20MB')
    return false
  }
  return true
}

function isValidPhone(value: string) {
  return /^[0-9+\-()\s]{6,20}$/.test(value)
}

async function handleUpload(options: UploadRequestOptions) {
  const rawFile = options.file as File
  if (!beforeUpload(rawFile)) {
    options.onError?.(new Error('invalid file type') as any)
    return
  }

  const localPreviewUrl = isImage(rawFile.type) ? URL.createObjectURL(rawFile) : undefined
  uploadLoading.value = true
  try {
    const res = await uploadFile({
      file: rawFile,
      // 报修在创建前未绑定 bizId，按 UNBOUND 上传后通过 attachmentFileIds 进行引用。
      bizType: 'UNBOUND',
    })
    const file = res.data
    attachments.value.push({
      id: file.id,
      name: file.originFileName || file.fileName || `file-${file.id}`,
      contentType: file.contentType || rawFile.type,
      fileSize: file.fileSize || rawFile.size,
      previewUrl: localPreviewUrl,
    })
    form.attachmentFileIds = attachments.value.map((item) => item.id)
    ElMessage.success('附件上传成功')
    options.onSuccess?.(res)
  } catch (error) {
    revokePreviewUrl(localPreviewUrl)
    options.onError?.(error as any)
  } finally {
    uploadLoading.value = false
  }
}

function removeAttachment(index: number) {
  const [removed] = attachments.value.splice(index, 1)
  revokePreviewUrl(removed?.previewUrl)
  form.attachmentFileIds = attachments.value.length
    ? attachments.value.map((item) => item.id)
    : undefined
}

function persistDraft() {
  if (!hasDraftContent.value) {
    localStorage.removeItem(REPAIR_DRAFT_KEY)
    draftSavedAt.value = ''
    return
  }

  const savedAt = new Date().toISOString()
  const draft: RepairCreateDraft = {
    savedAt,
    form: {
      title: form.title,
      description: form.description,
      contactPhone: form.contactPhone,
      repairAddress: form.repairAddress,
      emergencyLevel: form.emergencyLevel,
      expectHandleTime: form.expectHandleTime,
      complexOrgId: form.complexOrgId,
    },
    attachments: attachments.value.map(({ id, name, contentType, fileSize }) => ({
      id,
      name,
      contentType,
      fileSize,
    })),
  }
  localStorage.setItem(REPAIR_DRAFT_KEY, JSON.stringify(draft))
  draftSavedAt.value = savedAt
}

function restoreDraft() {
  const raw = localStorage.getItem(REPAIR_DRAFT_KEY)
  if (!raw) return

  try {
    const draft = JSON.parse(raw) as RepairCreateDraft
    form.title = draft.form.title || ''
    form.description = draft.form.description || ''
    form.contactPhone = draft.form.contactPhone || ''
    form.repairAddress = draft.form.repairAddress || ''
    form.emergencyLevel = draft.form.emergencyLevel || 'LOW'
    form.expectHandleTime = draft.form.expectHandleTime || undefined
    form.complexOrgId = Number(draft.form.complexOrgId || 0)
    attachments.value = (draft.attachments || []).map((item) => ({
      ...item,
      previewUrl: isImage(item.contentType) ? buildFilePreviewUrl(item.id) : undefined,
    }))
    form.attachmentFileIds = attachments.value.length
      ? attachments.value.map((item) => item.id)
      : undefined
    draftSavedAt.value = draft.savedAt || ''
  } catch {
    localStorage.removeItem(REPAIR_DRAFT_KEY)
  }
}

function clearDraftStorage() {
  localStorage.removeItem(REPAIR_DRAFT_KEY)
  draftSavedAt.value = ''
}

async function discardDraft() {
  try {
    await ElMessageBox.confirm('确定清空当前报修草稿吗？已上传但未提交的附件引用也会从本次草稿移除。', '清空草稿', {
      confirmButtonText: '清空',
      cancelButtonText: '取消',
      type: 'warning',
    })
    attachments.value.forEach((item) => revokePreviewUrl(item.previewUrl))
    attachments.value = []
    form.title = ''
    form.description = ''
    form.contactPhone = ''
    form.repairAddress = ''
    form.emergencyLevel = 'LOW'
    form.expectHandleTime = undefined
    form.attachmentFileIds = undefined
    form.complexOrgId = profile.value?.complexOrgId || 0
    clearDraftStorage()
    ElMessage.success('草稿已清空')
  } catch {
    // 用户取消。
  }
}

function applyProfileAddress() {
  if (!profileAddressSuggestion.value) return
  form.repairAddress = profileAddressSuggestion.value
  ElMessage.success('已填入档案地址')
}

function applyProfilePhone() {
  if (!profilePhoneSuggestion.value) return
  form.contactPhone = profilePhoneSuggestion.value
  ElMessage.success('已填入档案电话')
}

async function loadProfileDefaults() {
  profileLoading.value = true
  profileError.value = ''
  try {
    const res = await getMyProfile()
    profile.value = res.data
    form.complexOrgId = res.data.complexOrgId
    if (!form.repairAddress.trim() && profileAddressSuggestion.value) {
      form.repairAddress = profileAddressSuggestion.value
    }
  } catch (error) {
    profile.value = null
    profileError.value = error instanceof Error ? error.message : '居民档案加载失败'
  } finally {
    profileLoading.value = false
  }
}

function buildSubmitPayload(): RepairCreateRequest {
  return {
    title: form.title.trim(),
    description: form.description.trim(),
    contactPhone: form.contactPhone.trim(),
    repairAddress: form.repairAddress.trim(),
    emergencyLevel: form.emergencyLevel,
    expectHandleTime: normalizeLocalDateTime(form.expectHandleTime),
    complexOrgId: form.complexOrgId,
    propertyCompanyOrgId: form.propertyCompanyOrgId,
    attachmentFileIds: attachments.value.length ? attachments.value.map((item) => item.id) : undefined,
  }
}

async function handleSubmit() {
  if (!form.title.trim()) {
    ElMessage.warning('请填写报修标题')
    return
  }
  if (form.title.trim().length > 200) {
    ElMessage.warning('报修标题长度不能超过 200 个字符')
    return
  }
  if (!form.description.trim()) {
    ElMessage.warning('请描述报修内容')
    return
  }
  if (!form.contactPhone.trim()) {
    ElMessage.warning('请填写联系电话')
    return
  }
  if (form.contactPhone.trim().length > 20) {
    ElMessage.warning('联系电话长度不能超过20')
    return
  }
  if (!isValidPhone(form.contactPhone.trim())) {
    ElMessage.warning('联系电话格式不正确')
    return
  }
  if (!form.repairAddress.trim()) {
    ElMessage.warning('请填写报修地址')
    return
  }
  if (form.repairAddress.trim().length > 255) {
    ElMessage.warning('报修地址长度不能超过 255 个字符')
    return
  }
  if (form.expectHandleTime) {
    const expectTime = new Date(form.expectHandleTime).getTime()
    if (!Number.isNaN(expectTime) && expectTime < Date.now() - 60 * 1000) {
      ElMessage.warning('期望上门时间不能早于当前时间')
      return
    }
  }
  if (!form.complexOrgId) {
    ElMessage.warning('未获取到居民所在小区，请先完善档案信息')
    return
  }

  const payload = buildSubmitPayload()

  loading.value = true
  try {
    await createRepair(payload)
    clearDraftStorage()
    ElMessage.success('报修提交成功')
    router.push('/repair')
  } finally {
    loading.value = false
  }
}

watch(
  [
    () => form.title,
    () => form.description,
    () => form.contactPhone,
    () => form.repairAddress,
    () => form.emergencyLevel,
    () => form.expectHandleTime,
    () => form.complexOrgId,
    () => attachments.value.map((item) => `${item.id}:${item.name}`).join('|'),
  ],
  persistDraft,
)

onMounted(async () => {
  restoreDraft()
  await loadProfileDefaults()
})

onBeforeUnmount(() => {
  attachments.value.forEach((item) => {
    revokePreviewUrl(item.previewUrl)
  })
})
</script>

<template>
  <div class="min-h-screen pt-24 pb-12 px-4 md:px-8 lg:px-16">
    <div class="max-w-2xl mx-auto">
      <button
        class="flex items-center gap-2 text-white/50 text-sm font-body mb-6 hover:text-white transition-colors cursor-pointer"
        @click="router.push('/repair')"
      >
        <ArrowLeft :size="16" />
        返回我的报修
      </button>

      <div class="liquid-glass rounded-3xl p-6 md:p-10">
        <div class="mb-8 flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
          <div>
            <h1 class="text-2xl md:text-3xl font-heading italic text-white tracking-tight">发起报修</h1>
            <p class="mt-2 text-xs font-body text-white/45">{{ draftStatusText }}</p>
          </div>
          <button
            v-if="hasDraftContent"
            type="button"
            class="inline-flex w-fit cursor-pointer items-center gap-2 rounded-full border border-white/14 px-3 py-1.5 text-xs font-body text-white/60 transition hover:border-rose-200/30 hover:bg-rose-500/10 hover:text-rose-100"
            @click="discardDraft"
          >
            <Trash2 :size="13" />
            清空草稿
          </button>
        </div>

        <div class="mb-6 border-b border-white/10 pb-5">
          <div v-if="profileLoading" class="text-sm font-body text-white/45">正在读取居民档案...</div>
          <div v-else-if="profile" class="flex flex-col gap-3 text-sm font-body text-white/62">
            <div class="flex flex-wrap items-center gap-x-4 gap-y-2">
              <span class="inline-flex items-center gap-2">
                <Home :size="15" class="text-white/35" />
                {{ profile.complexOrgName || '未绑定小区' }}{{ profile.roomNo ? ` · ${profile.roomNo}` : '' }}
              </span>
              <span v-if="profile.emergencyPhone" class="inline-flex items-center gap-2">
                <Phone :size="15" class="text-white/35" />
                档案电话 {{ profile.emergencyPhone }}
              </span>
            </div>
            <div class="flex flex-wrap gap-2">
              <button
                v-if="profileAddressSuggestion"
                type="button"
                class="rounded-full bg-white/8 px-3 py-1.5 text-xs text-white/75 transition hover:bg-white/14 hover:text-white"
                @click="applyProfileAddress"
              >
                使用档案地址
              </button>
              <button
                v-if="profilePhoneSuggestion"
                type="button"
                class="rounded-full bg-white/8 px-3 py-1.5 text-xs text-white/75 transition hover:bg-white/14 hover:text-white"
                @click="applyProfilePhone"
              >
                使用档案电话
              </button>
            </div>
          </div>
          <div v-else class="text-sm font-body text-amber-100/75">
            {{ profileError || '未读取到居民档案，提交前需要先完善档案信息。' }}
          </div>
        </div>

        <form class="space-y-6" @submit.prevent="handleSubmit">
          <div>
            <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">报修标题</label>
            <input
              v-model="form.title"
              maxlength="200"
              placeholder="如：客厅水管漏水"
              class="w-full px-4 py-3 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
            />
          </div>

          <div>
            <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">详细描述</label>
            <textarea
              v-model="form.description"
              rows="4"
              placeholder="请详细描述问题情况..."
              class="w-full px-4 py-3 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 resize-none focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
            />
          </div>

          <div>
            <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">联系电话</label>
            <input
              v-model="form.contactPhone"
              type="tel"
              maxlength="20"
              placeholder="请输入联系电话"
              class="w-full px-4 py-3 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
            />
          </div>

          <div>
            <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">报修地址</label>
            <input
              v-model="form.repairAddress"
              maxlength="255"
              placeholder="如：3号楼 2单元 501室"
              class="w-full px-4 py-3 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
            />
          </div>

          <div>
            <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">期望上门时间</label>
            <input
              v-model="form.expectHandleTime"
              type="datetime-local"
              :min="minExpectHandleTime"
              class="w-full px-4 py-3 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
            />
            <p class="mt-2 text-xs font-body text-white/40">可不填；填写后物业处理时能看到你的期望时间。</p>
          </div>

          <div>
            <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">紧急程度</label>
            <div class="flex gap-3">
              <button
                v-for="opt in emergencyOptions"
                :key="opt.value"
                type="button"
                :class="[
                  'px-4 py-2.5 rounded-full text-sm font-body transition-all cursor-pointer',
                  form.emergencyLevel === opt.value
                    ? 'liquid-glass-strong text-white font-medium'
                    : 'bg-white/5 text-white/50 hover:bg-white/10',
                ]"
                @click="form.emergencyLevel = opt.value"
              >
                {{ opt.label }}
              </button>
            </div>
          </div>

          <div>
            <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">现场图片 / 视频</label>
            <div class="rounded-2xl border border-white/10 bg-white/[0.03] p-4">
              <el-upload
                :show-file-list="false"
                :http-request="handleUpload"
                :multiple="true"
                accept="image/*,video/*"
              >
                <button
                  type="button"
                  :disabled="uploadLoading"
                  class="liquid-glass inline-flex cursor-pointer items-center gap-2 rounded-full px-4 py-2 text-sm font-body text-white/85 disabled:cursor-not-allowed disabled:opacity-55"
                >
                  <Upload :size="15" />
                  {{ uploadLoading ? '上传中...' : '上传图片或视频' }}
                </button>
              </el-upload>
              <p class="mt-2 text-xs font-body text-white/45">
                支持 JPG/PNG/WebP/GIF、MP4/MOV 等常见格式，单个附件不超过 20MB。
              </p>

              <div v-if="attachments.length" class="mt-3 space-y-2">
                <div
                  v-for="(item, index) in attachments"
                  :key="item.id"
                  class="flex items-center justify-between gap-3 rounded-xl border border-white/12 bg-white/[0.02] px-3 py-2"
                >
                  <div class="flex min-w-0 items-center gap-3">
                    <img
                      v-if="isImage(item.contentType) && item.previewUrl"
                      :src="item.previewUrl"
                      :alt="item.name"
                      class="h-10 w-10 shrink-0 rounded-lg object-cover"
                    >
                    <div
                      v-else
                      class="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-white/8 text-white/70"
                    >
                      <Film v-if="isVideo(item.contentType)" :size="16" />
                      <FileImage v-else :size="16" />
                    </div>

                    <div class="min-w-0">
                      <p class="truncate text-sm font-body text-white/85">{{ item.name }}</p>
                      <p class="text-xs font-body text-white/45">
                        {{ isImage(item.contentType) ? '图片' : '视频' }} · {{ formatFileSize(item.fileSize) }}
                      </p>
                    </div>
                  </div>

                  <button
                    type="button"
                    class="cursor-pointer text-xs font-body text-rose-200/90 transition-colors hover:text-rose-100"
                    @click="removeAttachment(index)"
                  >
                    删除
                  </button>
                </div>
              </div>
            </div>
          </div>

          <button
            type="submit"
            :disabled="loading || uploadLoading"
            class="w-full py-3 rounded-full liquid-glass-strong text-white text-sm font-body font-medium flex items-center justify-center gap-2 hover:scale-[1.02] hover:shadow-lg transition-all cursor-pointer disabled:opacity-50"
          >
            <Send :size="18" />
            {{ loading ? '提交中...' : '提交报修' }}
          </button>
        </form>
      </div>
    </div>
  </div>
</template>
