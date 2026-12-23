<template>
  <div class="notification-page">
    <a-card :bordered="false" class="notification-card">
      <template #title>
        <div class="page-title">
          <span>消息中心</span>
          <span class="page-subtitle">及时了解与你有关的最新动态</span>
        </div>
      </template>
      <template #extra>
        <a-button
          type="link"
          :disabled="notificationStore.unreadCount === 0"
          :loading="markingAll"
          @click="handleMarkAllAsRead"
        >
          <CheckOutlined />
          全部已读
        </a-button>
      </template>

      <a-tabs v-model:active-key="activeTab" @change="handleTabChange">
        <a-tab-pane key="all" tab="全部消息" />
        <a-tab-pane key="unread">
          <template #tab>
            <a-badge :count="notificationStore.unreadCount" :overflow-count="99" :offset="[8, -2]">
              <span>未读消息</span>
            </a-badge>
          </template>
        </a-tab-pane>
      </a-tabs>

      <a-spin :spinning="loading">
        <a-list
          v-if="notifications.length > 0"
          class="notification-list"
          item-layout="horizontal"
          :data-source="notifications"
        >
          <template #renderItem="{ item }">
            <a-list-item
              class="notification-item"
              :class="{
                unread: !item.isRead,
                clickable: !item.isRead || Boolean(getNotificationTarget(item)),
              }"
              @click="handleNotificationClick(item)"
            >
              <a-list-item-meta>
                <template #avatar>
                  <a-badge dot :status="item.isRead ? 'default' : 'processing'">
                    <a-avatar
                      v-if="item.actor?.userAvatar"
                      :src="item.actor.userAvatar"
                      :alt="item.actor.userName || '消息发起人'"
                    />
                    <a-avatar v-else :class="['type-avatar', getNotificationTone(item.type)]">
                      <component :is="getNotificationIcon(item.type)" />
                    </a-avatar>
                  </a-badge>
                </template>

                <template #title>
                  <div class="notification-title-row">
                    <div class="notification-title">
                      <span>{{ item.title || item.typeText || '系统消息' }}</span>
                      <a-tag :color="getNotificationTagColor(item.type)">
                        {{ item.typeText || '通知' }}
                      </a-tag>
                    </div>
                    <time class="notification-time" :datetime="item.createTime">
                      {{ formatTime(item.createTime) }}
                    </time>
                  </div>
                </template>

                <template #description>
                  <div class="notification-body">
                    <div class="notification-copy">
                      <p class="notification-content">{{ item.content || '暂无消息内容' }}</p>
                      <span v-if="item.actor?.userName" class="notification-actor">
                        来自 {{ item.actor.userName }}
                      </span>
                      <span v-if="!item.isRead" class="unread-label">未读</span>
                    </div>
                    <img
                      v-if="item.data?.thumbnailUrl"
                      class="notification-thumbnail"
                      :src="item.data.thumbnailUrl"
                      :alt="item.data.pictureName || '消息图片'"
                    />
                    <RightOutlined v-if="getNotificationTarget(item)" class="detail-arrow" />
                  </div>
                </template>
              </a-list-item-meta>
            </a-list-item>
          </template>
        </a-list>

        <a-empty v-else class="empty-state" :description="emptyDescription">
          <template #image>
            <InboxOutlined class="empty-icon" />
          </template>
        </a-empty>
      </a-spin>

      <div v-if="total > pageSize" class="pagination-wrap">
        <a-pagination
          v-model:current="current"
          :page-size="pageSize"
          :total="total"
          :show-size-changer="false"
          show-less-items
          @change="handlePageChange"
        />
      </div>
    </a-card>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  BellOutlined,
  CheckOutlined,
  ExclamationCircleOutlined,
  InboxOutlined,
  PictureOutlined,
  RightOutlined,
  TeamOutlined,
} from '@ant-design/icons-vue'
import { message } from 'ant-design-vue'
import { useRouter } from 'vue-router'
import {
  userNotificationControllerListMyNotifications,
  userNotificationControllerMarkAllAsRead,
  userNotificationControllerMarkAsRead,
} from '@/service/api/userNotificationController'
import { useNotificationStore } from '@/stores/useNotificationStore'

type NotificationTab = 'all' | 'unread'

const router = useRouter()
const notificationStore = useNotificationStore()
const activeTab = ref<NotificationTab>('all')
const notifications = ref<API.UserNotificationVO[]>([])
const current = ref(1)
const pageSize = 10
const total = ref(0)
const loading = ref(false)
const markingAll = ref(false)

const emptyDescription = computed(() =>
  activeTab.value === 'unread' ? '所有消息都已读' : '暂时没有消息',
)

const loadNotifications = async () => {
  loading.value = true
  try {
    const res = await userNotificationControllerListMyNotifications({
      current: current.value,
      pageSize,
      isRead: activeTab.value === 'unread' ? 0 : undefined,
    })

    if (res.data.code === 0) {
      notifications.value = res.data.data?.records ?? []
      total.value = Number(res.data.data?.total ?? 0)
      return
    }

    message.error(`获取消息失败：${res.data.message ?? '未知错误'}`)
  } catch {
    message.error('获取消息失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

const handleTabChange = () => {
  current.value = 1
  void loadNotifications()
}

const handlePageChange = (page: number) => {
  current.value = page
  void loadNotifications()
}

const markAsRead = async (item: API.UserNotificationVO) => {
  if (item.isRead || item.id == null) {
    return true
  }

  try {
    const res = await userNotificationControllerMarkAsRead({ id: item.id })
    if (res.data.code === 0 && res.data.data) {
      item.isRead = true
      notificationStore.decreaseUnreadCount()
      return true
    }

    message.error(`标记已读失败：${res.data.message ?? '未知错误'}`)
  } catch {
    message.error('标记已读失败，请稍后重试')
  }

  return false
}

const handleMarkAllAsRead = async () => {
  markingAll.value = true
  try {
    const res = await userNotificationControllerMarkAllAsRead()
    if (res.data.code === 0) {
      notificationStore.clearUnreadCount()
      message.success('全部消息已标记为已读')
      await loadNotifications()
      return
    }

    message.error(`操作失败：${res.data.message ?? '未知错误'}`)
  } catch {
    message.error('操作失败，请稍后重试')
  } finally {
    markingAll.value = false
  }
}

const getNotificationTarget = (item: API.UserNotificationVO) => {
  if (item.bizId == null) {
    return undefined
  }

  const bizType = item.bizType?.toLowerCase() ?? ''
  if (bizType.includes('picture')) {
    return `/picture/${item.bizId}`
  }

  if (bizType.includes('space')) {
    return `/space/${item.bizId}`
  }

  return undefined
}

const handleNotificationClick = async (item: API.UserNotificationVO) => {
  const marked = await markAsRead(item)
  if (!marked) {
    return
  }

  if (activeTab.value === 'unread') {
    const onlyItemOnPage = notifications.value.length === 1
    if (onlyItemOnPage && current.value > 1) {
      current.value -= 1
    }
    await loadNotifications()
  }

  const target = getNotificationTarget(item)
  if (target) {
    await router.push(target)
  }
}

const formatTime = (date?: string) => {
  if (!date) {
    return ''
  }

  const parsed = new Date(date)
  if (Number.isNaN(parsed.getTime())) {
    return date
  }

  return new Intl.DateTimeFormat('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  }).format(parsed)
}

const getNotificationIcon = (type?: string) => {
  const normalized = type?.toLowerCase() ?? ''
  if (normalized.includes('picture') || normalized.includes('review')) {
    return PictureOutlined
  }
  if (normalized.includes('space') || normalized.includes('team')) {
    return TeamOutlined
  }
  if (normalized.includes('warning') || normalized.includes('reject')) {
    return ExclamationCircleOutlined
  }
  return BellOutlined
}

const getNotificationTone = (type?: string) => {
  const normalized = type?.toLowerCase() ?? ''
  if (normalized.includes('picture') || normalized.includes('review')) return 'blue'
  if (normalized.includes('space') || normalized.includes('team')) return 'purple'
  if (normalized.includes('warning') || normalized.includes('reject')) return 'orange'
  return 'cyan'
}

const getNotificationTagColor = (type?: string) => {
  const tone = getNotificationTone(type)
  return tone === 'orange' ? 'warning' : tone
}

onMounted(async () => {
  await Promise.all([loadNotifications(), notificationStore.fetchUnreadCount()])
})
</script>

<style scoped>
.notification-page {
  width: 100%;
  max-width: 1040px;
  margin: 0 auto;
}

.notification-card {
  overflow: hidden;
  border-radius: 16px;
  box-shadow: 0 8px 30px rgb(15 23 42 / 6%);
}

.page-title {
  display: flex;
  align-items: baseline;
  gap: 14px;
  font-size: 20px;
}

.page-subtitle {
  color: #8c8c8c;
  font-size: 13px;
  font-weight: 400;
}

.notification-list {
  min-height: 260px;
}

.notification-item {
  position: relative;
  margin: 4px 0;
  padding: 18px 16px !important;
  border-radius: 12px;
  transition: background 0.2s ease, transform 0.2s ease;
}

.notification-item.unread {
  background: #f5f9ff;
}

.notification-item.clickable {
  cursor: pointer;
}

.notification-item.clickable:hover {
  background: #eef6ff;
  transform: translateY(-1px);
}

.type-avatar {
  color: #1677ff;
  background: #e6f4ff;
}

.type-avatar.purple {
  color: #722ed1;
  background: #f9f0ff;
}

.type-avatar.orange {
  color: #d46b08;
  background: #fff7e6;
}

.type-avatar.cyan {
  color: #08979c;
  background: #e6fffb;
}

.notification-title-row,
.notification-title,
.notification-body,
.notification-copy {
  display: flex;
  align-items: center;
}

.notification-title-row {
  justify-content: space-between;
  gap: 18px;
}

.notification-title {
  min-width: 0;
  gap: 10px;
  color: #1f2937;
  font-weight: 600;
}

.notification-title :deep(.ant-tag) {
  flex: none;
  margin-inline-end: 0;
  font-weight: 400;
}

.notification-time {
  flex: none;
  color: #98a2b3;
  font-size: 12px;
  font-weight: 400;
}

.notification-body {
  min-height: 40px;
  gap: 14px;
}

.notification-copy {
  min-width: 0;
  flex: 1;
  align-items: flex-start;
  flex-direction: column;
  gap: 7px;
}

.notification-content {
  margin: 0;
  color: #667085;
  line-height: 1.65;
}

.notification-actor,
.unread-label {
  color: #98a2b3;
  font-size: 12px;
}

.unread-label {
  color: #1677ff;
}

.notification-thumbnail {
  width: 64px;
  height: 48px;
  flex: none;
  object-fit: cover;
  border-radius: 8px;
}

.detail-arrow {
  flex: none;
  color: #bfbfbf;
  font-size: 12px;
}

.empty-state {
  padding: 72px 0 88px;
}

.empty-icon {
  color: #b9c3d0;
  font-size: 58px;
}

.pagination-wrap {
  display: flex;
  padding-top: 24px;
  justify-content: flex-end;
}

@media (max-width: 640px) {
  .page-subtitle {
    display: none;
  }

  .notification-item {
    padding-inline: 8px !important;
  }

  .notification-title-row {
    align-items: flex-start;
    flex-direction: column;
    gap: 4px;
  }

  .notification-thumbnail {
    display: none;
  }
}
</style>
