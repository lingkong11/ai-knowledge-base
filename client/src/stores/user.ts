/**
 * 用户状态管理
 * 
 * 管理内容：
 * - 当前用户信息（登录后从 /api/auth/me 获取）
 * - AccessToken / RefreshToken（存储在 localStorage）
 * - 登录状态
 * 
 * 注意：Token 存储在 localStorage，刷新页面不会丢失登录态
 */
import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { authApi } from '../api'

export interface UserInfo {
  id: string
  username: string
  email: string
  role: 'ADMIN' | 'USER'
}

export const useUserStore = defineStore('user', () => {
  // ─── State ───────────────────────────────────────────────────
  const user = ref<UserInfo | null>(null)
  const accessToken = ref<string | null>(null)
  const refreshToken = ref<string | null>(null)

  // ─── Getters ─────────────────────────────────────────────────
  const isAuthenticated = computed(() => !!accessToken.value && !!user.value)
  const isLoggedIn = computed(() => isAuthenticated.value) // alias
  const isAdmin = computed(() => user.value?.role === 'ADMIN')
  const username = computed(() => user.value?.username || '')
  const userId = computed(() => user.value?.id || '')

  // ─── Actions ─────────────────────────────────────────────────

  /**
   * 初始化（从 localStorage 恢复登录态）
   * 在 App.vue 挂载时调用
   */
  function init() {
    const savedToken = localStorage.getItem('accessToken')
    const savedRefresh = localStorage.getItem('refreshToken')
    const savedUser = localStorage.getItem('user')

    if (savedToken && savedUser) {
      accessToken.value = savedToken
      refreshToken.value = savedRefresh
      try {
        user.value = JSON.parse(savedUser)
      } catch {
        logout()
      }
    }
  }

  /**
   * 注册
   */
  async function register(data: { username: string; password: string; email: string }) {
    await authApi.register(data)
    // 注册成功后自动登录
    await login(data.username, data.password)
  }

  /**
   * 登录
   */
  async function login(username: string, password: string) {
    const result: any = await authApi.login({ username, password })
    // 响应数据由拦截器解包后直接返回 AuthResponse 对象
    setAuthData(result)
  }

  /**
   * 刷新 Token
   */
  async function refreshAccessToken() {
    if (!refreshToken.value) return false
    try {
      const result: any = await authApi.refresh(refreshToken.value)
      setAuthData(result)
      return true
    } catch {
      logout()
      return false
    }
  }

  /**
   * 获取当前用户信息（从服务端拉取最新）
   */
  async function fetchCurrentUser() {
    try {
      const userInfo: any = await authApi.me()
      user.value = userInfo
      localStorage.setItem('user', JSON.stringify(userInfo))
    } catch {
      // Token 可能已失效
      logout()
    }
  }

  /**
   * 登出
   */
  async function logout() {
    try {
      await authApi.logout()
    } catch {
      // 忽略错误
    }
    clearAuthData()
  }

  // ─── 内部方法 ─────────────────────────────────────────────────

  /**
   * 将认证数据写入 store 和 localStorage
   */
  function setAuthData(data: {
    accessToken: string
    refreshToken: string
    user: UserInfo
  }) {
    accessToken.value = data.accessToken
    refreshToken.value = data.refreshToken
    user.value = data.user

    localStorage.setItem('accessToken', data.accessToken)
    localStorage.setItem('refreshToken', data.refreshToken)
    localStorage.setItem('user', JSON.stringify(data.user))
  }

  /**
   * 清除认证数据
   */
  function clearAuthData() {
    accessToken.value = null
    refreshToken.value = null
    user.value = null
    localStorage.removeItem('accessToken')
    localStorage.removeItem('refreshToken')
    localStorage.removeItem('user')
  }

  return {
    // State
    user,
    accessToken,
    refreshToken,
    // Getters
    isAuthenticated,
    isLoggedIn,
    isAdmin,
    username,
    userId,
    // Actions
    init,
    register,
    login,
    logout,
    fetchCurrentUser,
    refreshAccessToken
  }
})
