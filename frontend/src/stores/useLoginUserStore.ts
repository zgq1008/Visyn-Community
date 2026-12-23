import { ref } from 'vue'
import { defineStore } from 'pinia'
import axios from 'axios'
import { userControllerGetLoginUser } from '@/service/api/userController'

export const useLoginUserStore = defineStore('loginUser', () => {
  const loginUser = ref<API.LoginUserVO>({
    userName: '未登录',
    userRole: 'notLogin',
  })
  const initialized = ref(false)
  let fetchPromise: Promise<void> | undefined

  /**
   * 获取当前登录用户
   */
  async function fetchLoginUser(): Promise<void> {
    try {
      const res = await userControllerGetLoginUser()

      if (res.data.code === 0 && res.data.data) {
        loginUser.value = res.data.data
      } else {
        loginUser.value = {
          userName: '未登录',
          userRole: 'notLogin',
        }
      }
    } catch (error) {
      if (!axios.isAxiosError(error) || error.response?.status !== 401) {
        console.error('获取登录用户失败：', error)
      }

      loginUser.value = {
        userName: '未登录',
        userRole: 'notLogin',
      }
    } finally {
      initialized.value = true
    }
  }

  /** 首次进入应用时只请求一次，避免多个导航并发获取登录用户。 */
  async function ensureLoginUser(): Promise<void> {
    if (initialized.value) {
      return
    }

    if (!fetchPromise) {
      fetchPromise = fetchLoginUser().finally(() => {
        fetchPromise = undefined
      })
    }

    await fetchPromise
  }

  /**
   * 设置当前登录用户
   */
  function setLoginUser(user: API.LoginUserVO): void {
    loginUser.value = user
    initialized.value = true
  }

  return {
    loginUser,
    initialized,
    fetchLoginUser,
    ensureLoginUser,
    setLoginUser,
  }
})
