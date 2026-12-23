<template>
  <div id="globalHeader">
    <a-row :wrap="false" align="middle">
      <!-- Logo 和标题 -->
      <a-col flex="200px">
        <router-link to="/">
          <div class="title-bar">
            <img class="logo" src="@/assets/logo.png" alt="Visyn Logo" />
            <div class="title">Visyn</div>
          </div>
        </router-link>
      </a-col>

      <!-- 导航菜单 -->
      <a-col flex="auto">
        <a-menu :selected-keys="current" mode="horizontal" :items="items" @click="doMenuClick" />
      </a-col>

      <!-- 登录状态  展示用户信息-->
      <a-col flex="220px">
        <div class="user-login-status">
          <div v-if="loginUserStore.loginUser.id">
            <a-space :size="16">
              <a-tooltip title="消息中心">
                <a-badge
                  :count="notificationStore.unreadCount"
                  :overflow-count="99"
                  :offset="[-1, 3]"
                >
                  <a-button
                    class="notification-button"
                    type="text"
                    shape="circle"
                    aria-label="打开消息中心"
                    @click="router.push('/notifications')"
                  >
                    <template #icon><BellOutlined /></template>
                  </a-button>
                </a-badge>
              </a-tooltip>

              <a-dropdown>
                <a-space class="user-trigger">
                  <a-avatar :src="loginUserStore.loginUser.userAvatar" />
                  {{ loginUserStore.loginUser.userName ?? '无名' }}
                </a-space>
                <template #overlay>
                  <a-menu>
                    <a-menu-item @click="router.push('/my_space')">
                      <CloudOutlined />
                      我的空间
                    </a-menu-item>
                    <a-menu-item @click="router.push('/notifications')">
                      <BellOutlined />
                      消息中心
                    </a-menu-item>
                    <a-menu-item @click="router.push('/user/settings')">
                      <SettingOutlined />
                      个人设置
                    </a-menu-item>
                    <a-menu-divider />
                    <a-menu-item @click="doLogout">
                      <LogoutOutlined />
                      退出登录
                    </a-menu-item>
                  </a-menu>
                </template>
              </a-dropdown>
            </a-space>
          </div>

          <div v-else>
            <router-link to="/user/login">
              <a-button type="primary"> 登录 </a-button>
            </router-link>
          </div>
        </div>
      </a-col>
    </a-row>
  </div>
</template>

<script setup lang="ts">
import { computed, h, watch } from 'vue'
import {
  BellOutlined,
  CloudOutlined,
  HomeOutlined,
  LogoutOutlined,
  SettingOutlined,
} from '@ant-design/icons-vue'
import { type MenuProps, message } from 'ant-design-vue'
import { useRoute, useRouter } from 'vue-router'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import { userControllerLogout } from '@/service/api/userController.ts'
import checkAccess from '@/access/checkAccess'
import ACCESS_ENUM, { type AccessType } from '@/access/accessEnum'
import { useNotificationStore } from '@/stores/useNotificationStore'

const router = useRouter()
const route = useRoute()
const loginUserStore = useLoginUserStore()
const notificationStore = useNotificationStore()

watch(
  () => loginUserStore.loginUser.id,
  (userId) => {
    if (userId) {
      void notificationStore.fetchUnreadCount()
    } else {
      notificationStore.clearUnreadCount()
    }
  },
  { immediate: true },
)

//未经过滤的菜单项
const originItems = [
  {
    key: '/',
    icon: () => h(HomeOutlined),
    label: '主页',
    title: '主页',
  },
  {
    key: '/admin/userManage',
    label: '用户管理',
    title: '用户管理',
  },
  {
    key: '/add_picture',
    label: '创建图片',
    title: '创建图片',
  },
  {
    key: '/admin/pictureManage',
    label: '图片管理',
    title: '图片管理',
  },
  {
    key: '/admin/spaceManage',
    label: '空间管理',
    title: '空间管理',
  },
  {
    key: 'others',
    label: h(
      'a',
      {
        href: 'https://github.com/zgq1008/Visyn-Community',
        target: '_blank',
        rel: 'noopener noreferrer',
      },
      'Telus',
    ),
    title: 'Telus',
  },
]

// 当前路由对应的菜单自动高亮
const current = computed<string[]>(() => {
  return [route.path]
})

// 菜单点击事件
const doMenuClick: NonNullable<MenuProps['onClick']> = ({ key }) => {
  // 只处理站内路由，避免 GitHub 菜单跳转到 /others
  if (typeof key === 'string' && key.startsWith('/')) {
    router.push(key)
  }
}

// 根据路由 meta 中的统一配置过滤菜单。
const filterMenus = (menus: MenuProps['items'] = []): MenuProps['items'] => {
  return (menus ?? []).filter((menu) => {
    if (!menu) {
      return false
    }

    const key = 'key' in menu ? menu.key : undefined

    if (typeof key === 'string' && key.startsWith('/')) {
      const resolvedRoute = router.resolve(key)
      const routeMeta = resolvedRoute.matched[resolvedRoute.matched.length - 1]?.meta

      if (routeMeta?.hideInMenu) {
        return false
      }

      return checkAccess(
        loginUserStore.loginUser,
        (routeMeta?.access as AccessType | undefined) ?? ACCESS_ENUM.NOT_LOGIN,
      )
    }

    return true
  })
}

const items = computed(() => {
  return filterMenus(originItems)
})

// 用户注销
const doLogout = async () => {
  const res = await userControllerLogout()
  if (res.data.code === 0) {
    loginUserStore.setLoginUser({
      userName: '未登录',
      userRole: ACCESS_ENUM.NOT_LOGIN,
    })
    message.success('退出登录成功')
    await router.push('/user/login')
  } else {
    message.error('退出登录失败' + res.data.message)
  }
}
</script>

<style scoped>
#globalHeader {
  width: 100%;
}

#globalHeader .title-bar {
  display: flex;
  align-items: center;
}

.title {
  margin-left: 16px;
  color: #000;
  font-size: 18px;
  font-weight: 600;
}

.logo {
  width: 48px;
  height: 48px;
  object-fit: contain;
}

.user-login-status {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  height: 46px;
  white-space: nowrap;
}

.user-trigger {
  cursor: pointer;
}

.notification-button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #475467;
  font-size: 19px;
}

.notification-button:hover {
  color: #1677ff;
  background: #f0f6ff;
}
</style>
