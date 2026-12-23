import { ref } from 'vue'
import { defineStore } from 'pinia'
import { userNotificationControllerCountUnread } from '@/service/api/userNotificationController'

export const useNotificationStore = defineStore('notification', () => {
  const unreadCount = ref(0)
  const loading = ref(false)

  const fetchUnreadCount = async () => {
    loading.value = true
    try {
      const res = await userNotificationControllerCountUnread()
      if (res.data.code === 0) {
        unreadCount.value = Number(res.data.data ?? 0)
      }
    } catch (error) {
      console.error('获取未读消息数量失败：', error)
    } finally {
      loading.value = false
    }
  }

  const decreaseUnreadCount = () => {
    unreadCount.value = Math.max(0, unreadCount.value - 1)
  }

  const clearUnreadCount = () => {
    unreadCount.value = 0
  }

  return {
    unreadCount,
    loading,
    fetchUnreadCount,
    decreaseUnreadCount,
    clearUnreadCount,
  }
})
