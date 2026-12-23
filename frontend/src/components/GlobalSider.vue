<template>
  <a-layout-sider
    v-if="isLoggedIn"
    id="globalSider"
    v-model:collapsed="collapsed"
    class="global-sider"
    :width="208"
    :collapsed-width="0"
    breakpoint="lg"
    theme="light"
  >
    <div class="sider-heading" aria-label="空间导航">
      <i class="heading-mark" aria-hidden="true"></i>
      <div class="sider-heading-label">空间导航</div>
    </div>

    <a-menu
      class="sider-menu"
      mode="inline"
      :items="menuItems"
      :selected-keys="selectedKeys"
      @click="doMenuClick"
    />
  </a-layout-sider>
</template>

<script setup lang="ts">
import { computed, h, ref } from 'vue'
import {
  PictureOutlined,
  PlusCircleOutlined,
  TeamOutlined,
  UserOutlined,
} from '@ant-design/icons-vue'
import type { MenuProps } from 'ant-design-vue'
import { useRoute, useRouter } from 'vue-router'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import { SPACE_TYPE_ENUM } from '@/constants/space'

const route = useRoute()
const router = useRouter()
const loginUserStore = useLoginUserStore()
const collapsed = ref(false)

const MY_SPACE_PATH = '/my_space'
const CREATE_TEAM_PATH = `/add_space?spaceType=${SPACE_TYPE_ENUM.TEAM}`
const MY_TEAM_PATH = '/my_teams'

const isLoggedIn = computed(() => Boolean(loginUserStore.loginUser.id))

const menuItems: MenuProps['items'] = [
  {
    key: '/',
    label: '公共图库',
    title: '公共图库',
    icon: () => h(PictureOutlined),
  },
  {
    key: MY_SPACE_PATH,
    label: '我的空间',
    title: '我的空间',
    icon: () => h(UserOutlined),
  },
  {
    key: CREATE_TEAM_PATH,
    label: '创建团队',
    title: '创建团队',
    icon: () => h(PlusCircleOutlined),
  },
  {
    key: MY_TEAM_PATH,
    label: '我的团队',
    title: '我的团队',
    icon: () => h(TeamOutlined),
  },
]

/** 根据空间类型分别高亮私有空间、创建团队或团队列表入口。 */
const selectedKeys = computed<string[]>(() => {
  const isSpacePicture = route.path.startsWith('/picture/') && Boolean(route.query.spaceId)
  const isTeamSpace = Number(route.query.spaceType) === SPACE_TYPE_ENUM.TEAM

  if (route.path === '/' || (route.path.startsWith('/picture/') && !isSpacePicture)) {
    return ['/']
  }

  if (
    route.path === '/my_space' ||
    (route.path === '/add_space' && !isTeamSpace) ||
    (route.path.startsWith('/space/') && !isTeamSpace) ||
    (isSpacePicture && !isTeamSpace)
  ) {
    return [MY_SPACE_PATH]
  }

  if (route.path === '/add_space' && isTeamSpace) {
    return [CREATE_TEAM_PATH]
  }

  if (
    route.path === MY_TEAM_PATH ||
    (route.path.startsWith('/space/') && isTeamSpace) ||
    (isSpacePicture && isTeamSpace)
  ) {
    return [MY_TEAM_PATH]
  }

  return []
})

const doMenuClick: NonNullable<MenuProps['onClick']> = ({ key }) => {
  if (typeof key === 'string' && key !== route.fullPath) {
    void router.push(key)
  }
}
</script>

<style scoped>
.global-sider {
  min-height: calc(100vh - 65px);
  background: #fff;
  border-right: 1px solid #f0f0f0;
  box-shadow: 4px 0 18px rgb(15 23 42 / 3%);
}

.sider-heading {
  display: flex !important;
  width: 100%;
  padding: 22px 20px 10px;
  align-items: center;
  gap: 9px;
  box-sizing: border-box;
}

.sider-heading-label {
  display: block;
  color: #667085;
  font-size: 12px;
  font-weight: 600;
  line-height: 20px;
  letter-spacing: 0.08em;
  white-space: nowrap;
}

.heading-mark {
  display: block;
  width: 3px;
  height: 14px;
  flex: none;
  background: #1677ff;
  border-radius: 999px;
}

.sider-menu {
  padding: 4px 10px;
  background: transparent;
  border-inline-end: 0 !important;
}

.sider-menu :deep(.ant-menu-item) {
  height: 44px;
  margin: 5px 0;
  line-height: 44px;
  border-radius: 10px;
}

.sider-menu :deep(.ant-menu-item .anticon) {
  font-size: 17px;
}

.sider-menu :deep(.ant-menu-item-selected) {
  color: #1677ff;
  font-weight: 600;
  background: linear-gradient(90deg, #eaf3ff, #f3f8ff);
}

.sider-menu :deep(.ant-menu-item-selected::after) {
  display: none;
}

@media (max-width: 991px) {
  .global-sider {
    position: relative;
    z-index: 10;
    min-height: 0;
  }
}
</style>
