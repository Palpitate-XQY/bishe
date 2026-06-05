<script setup lang="ts">
/**
 * Login/Register view.
 */
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Eye, EyeOff, KeyRound, LogIn, UserPlus } from 'lucide-vue-next'
import { login, registerResident, resetPasswordByCode, residentRegisterOptions, sendResetCode } from '@/api/auth'
import { useAppStore } from '@/stores/app'
import { useUserStore } from '@/stores/user'
import type { ResidentRegisterComplexOptionVO } from '@/types/auth'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const appStore = useAppStore()

type AuthMode = 'login' | 'register'

function resolveAuthMode(value: unknown): AuthMode {
  return value === 'register' ? 'register' : 'login'
}

const mode = ref<AuthMode>(resolveAuthMode(route.query.mode))

const loginForm = reactive({
  username: '',
  password: '',
})

const registerForm = reactive({
  username: '',
  password: '',
  confirmPassword: '',
  nickname: '',
  phone: '',
  email: '',
  complexOrgId: undefined as number | undefined,
  roomNo: '',
  emergencyContact: '',
  emergencyPhone: '',
})

const resetForm = reactive({
  username: '',
  phone: '',
  code: '',
  newPassword: '',
  confirmPassword: '',
})

const showLoginPassword = ref(false)
const showRegisterPassword = ref(false)
const showResetPassword = ref(false)
const loginLoading = ref(false)
const registerLoading = ref(false)
const resetCodeLoading = ref(false)
const resetSubmitting = ref(false)
const resetDebugCode = ref('')
const resetExpireSeconds = ref(0)

const complexOptions = ref<ResidentRegisterComplexOptionVO[]>([])
const optionsLoading = ref(false)
const optionsLoaded = ref(false)

const phoneRegex = /^1\d{10}$/
const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

const shouldManualComplexInput = computed(() => complexOptions.value.length === 0)

function switchMode(next: AuthMode) {
  mode.value = next
  const nextQuery = { ...route.query }
  if (next === 'register') {
    nextQuery.mode = 'register'
  } else {
    delete nextQuery.mode
  }
  router.replace({ path: '/login', query: nextQuery })
}

function buildComplexLabel(item: ResidentRegisterComplexOptionVO) {
  if (item.communityOrgName) {
    return `${item.communityOrgName} / ${item.complexOrgName}`
  }
  return item.complexOrgName
}

function validateResetBase(): string | null {
  const username = resetForm.username.trim()
  const phone = resetForm.phone.trim()
  if (!username) return '请输入用户名'
  if (!phoneRegex.test(phone)) return '请输入正确的手机号'
  return null
}

function validateResetSubmit(): string | null {
  const baseMessage = validateResetBase()
  if (baseMessage) return baseMessage
  if (!/^\d{6}$/.test(resetForm.code.trim())) return '请输入 6 位验证码'
  if (resetForm.newPassword.length < 8 || resetForm.newPassword.length > 64) {
    return '新密码长度需在 8-64 位'
  }
  if (resetForm.confirmPassword !== resetForm.newPassword) {
    return '两次输入的新密码不一致'
  }
  return null
}

async function loadRegisterOptions(force = false) {
  if (optionsLoading.value) return
  if (optionsLoaded.value && !force) return
  optionsLoading.value = true
  try {
    const res = await residentRegisterOptions()
    complexOptions.value = res.data || []
    optionsLoaded.value = true
  } catch {
    complexOptions.value = []
    optionsLoaded.value = false
    ElMessage.warning('小区选项加载失败，可手动输入小区ID完成注册')
  } finally {
    optionsLoading.value = false
  }
}

async function handleSendResetCode() {
  const validationMessage = validateResetBase()
  if (validationMessage) {
    ElMessage.warning(validationMessage)
    return
  }

  resetCodeLoading.value = true
  try {
    const res = await sendResetCode({
      username: resetForm.username.trim(),
      phone: resetForm.phone.trim(),
    })
    resetDebugCode.value = res.data?.debugCode || ''
    resetExpireSeconds.value = res.data?.expireSeconds || 0
    if (resetDebugCode.value) {
      resetForm.code = resetDebugCode.value
      ElMessage.success(`验证码已生成：${resetDebugCode.value}`)
    } else {
      ElMessage.success('验证码已发送')
    }
  } finally {
    resetCodeLoading.value = false
  }
}

async function handleResetPassword() {
  const validationMessage = validateResetSubmit()
  if (validationMessage) {
    ElMessage.warning(validationMessage)
    return
  }

  resetSubmitting.value = true
  try {
    await resetPasswordByCode({
      username: resetForm.username.trim(),
      phone: resetForm.phone.trim(),
      code: resetForm.code.trim(),
      newPassword: resetForm.newPassword,
    })
    ElMessage.success('密码已重置，请使用新密码登录')
    loginForm.username = resetForm.username.trim()
    loginForm.password = ''
    resetForm.code = ''
    resetForm.newPassword = ''
    resetForm.confirmPassword = ''
    resetDebugCode.value = ''
    resetExpireSeconds.value = 0
    switchMode('login')
  } finally {
    resetSubmitting.value = false
  }
}

function validateRegisterForm(): string | null {
  const username = registerForm.username.trim()
  const password = registerForm.password
  const nickname = registerForm.nickname.trim()
  const phone = registerForm.phone.trim()
  const email = registerForm.email.trim()
  const roomNo = registerForm.roomNo.trim()
  const emergencyPhone = registerForm.emergencyPhone.trim()

  if (username.length < 4 || username.length > 32) {
    return '用户名长度需在 4-32 位'
  }
  if (password.length < 8 || password.length > 64) {
    return '密码长度需在 8-64 位'
  }
  if (registerForm.confirmPassword !== password) {
    return '两次输入的密码不一致'
  }
  if (!nickname) {
    return '请输入昵称'
  }
  if (!phoneRegex.test(phone)) {
    return '请输入正确的手机号'
  }
  if (email && !emailRegex.test(email)) {
    return '请输入正确的邮箱格式'
  }
  if (!registerForm.complexOrgId || registerForm.complexOrgId <= 0) {
    return '请选择或输入正确的小区ID'
  }
  if (!roomNo) {
    return '请输入房号'
  }
  if (emergencyPhone && !phoneRegex.test(emergencyPhone)) {
    return '紧急联系电话格式不正确'
  }
  return null
}

async function handleLogin() {
  const username = loginForm.username.trim()
  const password = loginForm.password.trim()
  if (!username || !password) {
    ElMessage.warning('请输入用户名和密码')
    return
  }

  loginLoading.value = true
  try {
    const res = await login({ username, password })
    userStore.setToken(res.data.accessToken)
    await userStore.fetchUserInfo(true)

    const redirect = (route.query.redirect as string) || ''
    if (redirect) {
      let redirectPath = redirect
      try {
        redirectPath = decodeURIComponent(redirect)
      } catch {
        redirectPath = redirect
      }
      if (redirectPath.startsWith('/')) {
        await router.push(redirectPath)
      } else {
        await router.push('/')
      }
      ElMessage.success('登录成功')
      return
    }

    if (userStore.canAccessDashboard) {
      await appStore.fetchDashboardOverview(true)
      if (appStore.operationalDashboard) {
        await router.push(appStore.defaultHomeRoute)
      } else {
        await router.push('/')
      }
    } else {
      await router.push('/')
    }

    ElMessage.success('登录成功')
  } finally {
    loginLoading.value = false
  }
}

async function handleRegister() {
  const validationMessage = validateRegisterForm()
  if (validationMessage) {
    ElMessage.warning(validationMessage)
    return
  }

  registerLoading.value = true
  try {
    await registerResident({
      username: registerForm.username.trim(),
      password: registerForm.password,
      nickname: registerForm.nickname.trim(),
      phone: registerForm.phone.trim(),
      email: registerForm.email.trim() || undefined,
      complexOrgId: registerForm.complexOrgId as number,
      roomNo: registerForm.roomNo.trim(),
      emergencyContact: registerForm.emergencyContact.trim() || undefined,
      emergencyPhone: registerForm.emergencyPhone.trim() || undefined,
    })

    ElMessage.success('注册成功，请使用新账号登录')

    loginForm.username = registerForm.username.trim()
    loginForm.password = ''

    registerForm.password = ''
    registerForm.confirmPassword = ''

    switchMode('login')
  } finally {
    registerLoading.value = false
  }
}

watch(
  () => route.query.mode,
  (value) => {
    mode.value = resolveAuthMode(value)
    if (value != null && value !== 'register') {
      const nextQuery = { ...route.query }
      delete nextQuery.mode
      router.replace({ path: '/login', query: nextQuery })
    }
  },
  { immediate: true },
)

watch(mode, (value) => {
  if (value === 'register') {
    loadRegisterOptions()
  }
})

onMounted(() => {
  if (mode.value === 'register') {
    loadRegisterOptions()
  }
})
</script>

<template>
  <div class="min-h-screen flex items-center justify-center relative overflow-hidden px-4 py-10">
    <div class="absolute inset-0 z-0" />

    <div class="relative z-10 w-full max-w-xl">
      <div class="auth-card liquid-glass-strong rounded-3xl p-7 md:p-9">
        <div class="text-center mb-6">
          <div class="inline-flex items-center justify-center w-14 h-14 rounded-full bg-white/10 mb-4">
            <span class="text-white font-heading text-2xl italic font-semibold">S</span>
          </div>
          <h1 class="text-2xl font-heading italic text-white tracking-tight">SmartCommunity</h1>
          <p class="text-white/60 text-sm font-body mt-1">智慧社区服务平台</p>
        </div>

        <div class="mb-6 p-1 rounded-full bg-white/5 border border-white/10 grid grid-cols-2 gap-1">
          <button
            type="button"
            class="rounded-full py-2 text-sm font-body transition-all"
            :class="mode === 'login' ? 'liquid-glass text-white' : 'text-white/70 hover:text-white'"
            @click="switchMode('login')"
          >
            登录
          </button>
          <button
            type="button"
            class="rounded-full py-2 text-sm font-body transition-all"
            :class="mode === 'register' ? 'liquid-glass text-white' : 'text-white/70 hover:text-white'"
            @click="switchMode('register')"
          >
            注册
          </button>
        </div>

        <form v-if="mode === 'login'" class="space-y-5" @submit.prevent="handleLogin">
          <div>
            <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">用户名</label>
            <input
              v-model="loginForm.username"
              type="text"
              placeholder="请输入用户名"
              class="w-full px-4 py-3 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
            />
          </div>

          <div>
            <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">密码</label>
            <div class="relative">
              <input
                v-model="loginForm.password"
                :type="showLoginPassword ? 'text' : 'password'"
                placeholder="请输入密码"
                class="w-full px-4 py-3 pr-11 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
              />
              <button
                type="button"
                class="absolute right-3 top-1/2 -translate-y-1/2 text-white/45 hover:text-white/75 transition-colors"
                @click="showLoginPassword = !showLoginPassword"
              >
                <Eye v-if="!showLoginPassword" :size="18" />
                <EyeOff v-else :size="18" />
              </button>
            </div>
          </div>

          <button
            type="submit"
            :disabled="loginLoading"
            class="w-full py-3 rounded-full liquid-glass-strong text-white text-sm font-body font-medium flex items-center justify-center gap-2 hover:scale-[1.01] transition-all cursor-pointer disabled:opacity-50"
          >
            <LogIn :size="18" />
            {{ loginLoading ? '登录中...' : '登录' }}
          </button>
        </form>

        <form v-else-if="mode === 'register'" class="space-y-4" @submit.prevent="handleRegister">
          <div class="grid grid-cols-1 md:grid-cols-2 gap-4">
            <div>
              <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">用户名</label>
              <input
                v-model="registerForm.username"
                type="text"
                placeholder="4-32 位"
                class="w-full px-4 py-2.5 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
              />
            </div>

            <div>
              <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">昵称</label>
              <input
                v-model="registerForm.nickname"
                type="text"
                placeholder="请输入昵称"
                class="w-full px-4 py-2.5 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
              />
            </div>

            <div>
              <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">密码</label>
              <div class="relative">
                <input
                  v-model="registerForm.password"
                  :type="showRegisterPassword ? 'text' : 'password'"
                  placeholder="8-64 位"
                  class="w-full px-4 py-2.5 pr-11 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
                />
                <button
                  type="button"
                  class="absolute right-3 top-1/2 -translate-y-1/2 text-white/45 hover:text-white/75 transition-colors"
                  @click="showRegisterPassword = !showRegisterPassword"
                >
                  <Eye v-if="!showRegisterPassword" :size="18" />
                  <EyeOff v-else :size="18" />
                </button>
              </div>
            </div>

            <div>
              <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">确认密码</label>
              <input
                v-model="registerForm.confirmPassword"
                :type="showRegisterPassword ? 'text' : 'password'"
                placeholder="再次输入密码"
                class="w-full px-4 py-2.5 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
              />
            </div>

            <div>
              <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">手机号</label>
              <input
                v-model="registerForm.phone"
                type="text"
                placeholder="11 位手机号"
                class="w-full px-4 py-2.5 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
              />
            </div>

            <div>
              <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">邮箱（可选）</label>
              <input
                v-model="registerForm.email"
                type="email"
                placeholder="name@example.com"
                class="w-full px-4 py-2.5 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
              />
            </div>

            <div>
              <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">所属小区</label>
              <el-select
                v-if="!shouldManualComplexInput"
                v-model="registerForm.complexOrgId"
                :loading="optionsLoading"
                filterable
                placeholder="请选择小区"
                class="w-full"
              >
                <el-option
                  v-for="item in complexOptions"
                  :key="item.complexOrgId"
                  :label="buildComplexLabel(item)"
                  :value="item.complexOrgId"
                />
              </el-select>
              <input
                v-else
                v-model.number="registerForm.complexOrgId"
                type="number"
                placeholder="请输入小区ID"
                class="w-full px-4 py-2.5 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
              />
            </div>

            <div>
              <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">房号</label>
              <input
                v-model="registerForm.roomNo"
                type="text"
                placeholder="如 3栋-1单元-1201"
                class="w-full px-4 py-2.5 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
              />
            </div>

            <div>
              <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">紧急联系人（可选）</label>
              <input
                v-model="registerForm.emergencyContact"
                type="text"
                placeholder="请输入联系人"
                class="w-full px-4 py-2.5 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
              />
            </div>

            <div>
              <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">紧急联系电话（可选）</label>
              <input
                v-model="registerForm.emergencyPhone"
                type="text"
                placeholder="11 位手机号"
                class="w-full px-4 py-2.5 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
              />
            </div>
          </div>

          <button
            type="submit"
            :disabled="registerLoading"
            class="w-full py-3 rounded-full liquid-glass-strong text-white text-sm font-body font-medium flex items-center justify-center gap-2 hover:scale-[1.01] transition-all cursor-pointer disabled:opacity-50"
          >
            <UserPlus :size="18" />
            {{ registerLoading ? '注册中...' : '立即注册' }}
          </button>
        </form>

        <form v-else class="space-y-4" @submit.prevent="handleResetPassword">
          <div class="grid grid-cols-1 md:grid-cols-2 gap-4">
            <div>
              <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">用户名</label>
              <input
                v-model="resetForm.username"
                type="text"
                placeholder="请输入用户名"
                class="w-full px-4 py-2.5 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
              />
            </div>

            <div>
              <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">手机号</label>
              <input
                v-model="resetForm.phone"
                type="text"
                placeholder="绑定的 11 位手机号"
                class="w-full px-4 py-2.5 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
              />
            </div>

            <div class="md:col-span-2">
              <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">验证码</label>
              <div class="flex gap-3">
                <input
                  v-model="resetForm.code"
                  type="text"
                  maxlength="6"
                  placeholder="6 位验证码"
                  class="min-w-0 flex-1 px-4 py-2.5 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
                />
                <button
                  type="button"
                  :disabled="resetCodeLoading"
                  class="px-4 rounded-xl liquid-glass text-white text-sm font-body disabled:opacity-50"
                  @click="handleSendResetCode"
                >
                  {{ resetCodeLoading ? '生成中...' : '获取验证码' }}
                </button>
              </div>
              <p v-if="resetDebugCode" class="mt-2 text-xs text-emerald-200/90">
                联调验证码：{{ resetDebugCode }}
                <span v-if="resetExpireSeconds">，{{ resetExpireSeconds }} 秒内有效</span>
              </p>
            </div>

            <div>
              <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">新密码</label>
              <div class="relative">
                <input
                  v-model="resetForm.newPassword"
                  :type="showResetPassword ? 'text' : 'password'"
                  placeholder="8-64 位"
                  class="w-full px-4 py-2.5 pr-11 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
                />
                <button
                  type="button"
                  class="absolute right-3 top-1/2 -translate-y-1/2 text-white/45 hover:text-white/75 transition-colors"
                  @click="showResetPassword = !showResetPassword"
                >
                  <Eye v-if="!showResetPassword" :size="18" />
                  <EyeOff v-else :size="18" />
                </button>
              </div>
            </div>

            <div>
              <label class="block text-white/70 text-xs font-body mb-2 uppercase tracking-wider">确认新密码</label>
              <input
                v-model="resetForm.confirmPassword"
                :type="showResetPassword ? 'text' : 'password'"
                placeholder="再次输入新密码"
                class="w-full px-4 py-2.5 rounded-xl bg-white/5 border border-white/10 text-white text-sm font-body placeholder-white/30 focus:outline-none focus:border-white/30 focus:bg-white/10 transition-all"
              />
            </div>
          </div>

          <button
            type="submit"
            :disabled="resetSubmitting"
            class="w-full py-3 rounded-full liquid-glass-strong text-white text-sm font-body font-medium flex items-center justify-center gap-2 hover:scale-[1.01] transition-all cursor-pointer disabled:opacity-50"
          >
            <KeyRound :size="18" />
            {{ resetSubmitting ? '重置中...' : '重置密码' }}
          </button>
        </form>

        <div class="mt-6 text-center flex items-center justify-center gap-4 text-xs font-body">
          <router-link to="/" class="text-white/55 hover:text-white/80 transition-colors">返回门户首页</router-link>
          <button
            type="button"
            class="text-white/55 hover:text-white/80 transition-colors"
            @click="switchMode(mode === 'login' ? 'register' : 'login')"
          >
            {{ mode === 'login' ? '没有账号？去注册' : '已有账号？去登录' }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.auth-card {
  background:
    linear-gradient(135deg, rgba(16, 38, 48, 0.3), rgba(20, 54, 58, 0.2)),
    rgba(7, 18, 24, 0.22);
  background-blend-mode: normal;
  border: 1px solid rgba(255, 255, 255, 0.28);
  box-shadow:
    0 22px 60px rgba(10, 28, 34, 0.2),
    inset 0 1px 1px rgba(255, 255, 255, 0.18);
  -webkit-backdrop-filter: blur(30px);
  backdrop-filter: blur(30px);
}
</style>
