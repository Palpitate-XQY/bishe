/**
 * 用户状态管理
 */
import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { getMe, logout as apiLogout } from '@/api/auth'
import type { CurrentUserVO } from '@/types/auth'

const OPERATIONAL_PERMISSION_CODES = new Set([
  'repair:manage:list',
  'repair:assign',
  'repair:take',
  'repair:process',
  'repair:submit',
  'notice:list',
  'activity:list',
  'sys:user:list',
  'sys:role:list',
  'sys:permission:list',
  'org:tree:view',
  'org:complex-property:list',
  'log:login:list',
  'log:operation:list',
  'sys:storage:view',
  'analytics:ai-config:view',
  'analytics:report:view',
  'analytics:wordcloud:view',
])

const PROPERTY_ADMIN_POLICY_PERMISSIONS = [
  'sys:user:create',
  'sys:user:assign-role',
]

export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem('access_token') || '')
  const userInfo = ref<CurrentUserVO | null>(null)
  const userLoaded = ref(false)

  const isLoggedIn = computed(() => Boolean(token.value))
  const nickname = computed(() => userInfo.value?.nickname ?? '')
  const roleCodes = computed(() => userInfo.value?.roleCodes ?? [])
  const permissionCodes = computed(() => {
    const codes = new Set(userInfo.value?.permissionCodes ?? [])
    if ((userInfo.value?.roleCodes ?? []).includes('PROPERTY_ADMIN')) {
      PROPERTY_ADMIN_POLICY_PERMISSIONS.forEach((code) => codes.add(code))
    }
    return Array.from(codes)
  })
  const isResidentOnly = computed(() => {
    const roles = roleCodes.value
    return roles.length === 1 && roles[0] === 'RESIDENT'
  })
  const hasOperationalCapability = computed(() =>
    permissionCodes.value.some((code) => OPERATIONAL_PERMISSION_CODES.has(code)),
  )
  const canAccessDashboard = computed(
    () => permissionCodes.value.includes('dashboard:view') && hasOperationalCapability.value && !isResidentOnly.value,
  )

  function hasPermission(code: string) {
    return permissionCodes.value.includes(code)
  }

  function hasAnyPermission(codes: string[]) {
    if (!codes.length) return true
    return codes.some((code) => permissionCodes.value.includes(code))
  }

  function setToken(value: string) {
    token.value = value
    localStorage.setItem('access_token', value)
  }

  function clearAuth() {
    token.value = ''
    userInfo.value = null
    userLoaded.value = false
    localStorage.removeItem('access_token')
  }

  async function fetchUserInfo(force = false) {
    if (userLoaded.value && userInfo.value && !force) {
      return userInfo.value
    }
    const res = await getMe()
    userInfo.value = res.data
    userLoaded.value = true
    return userInfo.value
  }

  async function ensureUserInfo() {
    if (!token.value) return null
    try {
      return await fetchUserInfo()
    } catch {
      clearAuth()
      throw new Error('用户登录已失效')
    }
  }

  async function doLogout() {
    try {
      await apiLogout()
    } finally {
      clearAuth()
    }
  }

  return {
    token,
    userInfo,
    userLoaded,
    isLoggedIn,
    nickname,
    roleCodes,
    permissionCodes,
    isResidentOnly,
    hasOperationalCapability,
    canAccessDashboard,
    hasPermission,
    hasAnyPermission,
    setToken,
    clearAuth,
    fetchUserInfo,
    ensureUserInfo,
    doLogout,
  }
})
