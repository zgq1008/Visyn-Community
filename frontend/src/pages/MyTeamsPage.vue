<template>
  <div id="myTeamsPage">
    <a-card :bordered="false" class="team-list-card">
      <template #title>
        <div class="page-heading">
          <h2>我的团队</h2>
          <span>查看并进入你已加入的团队空间</span>
        </div>
      </template>

      <template #extra>
        <a-space>
          <a-button :loading="loading" @click="fetchTeamList">刷新</a-button>
          <a-button type="primary" @click="createTeam">
            <template #icon><plus-outlined /></template>
            创建团队
          </a-button>
        </a-space>
      </template>

      <a-list
        :loading="loading"
        :data-source="teamList"
        :grid="{ gutter: 16, xs: 1, sm: 1, md: 2, xl: 3 }"
      >
        <template #renderItem="{ item }">
          <a-list-item>
            <a-card
              class="team-card"
              hoverable
              :title="item.space?.spaceName || `团队空间 ${item.space?.id ?? ''}`"
              @click="openTeam(item.space?.id)"
            >
              <template #extra>
                <a-tag :color="getRoleColor(item.spaceRole)">
                  {{ getRoleText(item.spaceRole) }}
                </a-tag>
              </template>

              <div class="team-meta">
                <div>
                  <span>图片数量</span>
                  <strong>{{ item.space?.totalCount ?? 0 }} 张</strong>
                </div>
                <div>
                  <span>存储使用</span>
                  <strong>{{ formatSize(item.space?.totalSize) }}</strong>
                </div>
              </div>

              <a-button type="link" class="enter-button" @click.stop="openTeam(item.space?.id)">
                进入团队空间
              </a-button>
            </a-card>
          </a-list-item>
        </template>

        <template #empty>
          <a-empty description="你还没有加入任何团队空间">
            <a-button type="primary" @click="createTeam">创建团队</a-button>
          </a-empty>
        </template>
      </a-list>
    </a-card>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { message } from 'ant-design-vue'
import { PlusOutlined } from '@ant-design/icons-vue'
import { useRouter } from 'vue-router'
import { spaceUserControllerListMyTeamSpace } from '@/service/api/spaceUserController'
import { SPACE_ROLE_MAP, SPACE_TYPE_ENUM } from '@/constants/space'
import { formatSize } from '@/utils'

const router = useRouter()
const loading = ref(false)
const teamList = ref<API.SpaceUserVO[]>([])

const fetchTeamList = async (): Promise<void> => {
  loading.value = true
  try {
    const res = await spaceUserControllerListMyTeamSpace()
    if (res.data.code === 0) {
      teamList.value = (res.data.data ?? []).filter((item) => Boolean(item.space?.id))
      return
    }

    message.error(`加载我的团队失败：${res.data.message ?? '未知错误'}`)
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error(`加载我的团队失败：${errorMessage}`)
  } finally {
    loading.value = false
  }
}

const getRoleText = (role?: string): string => {
  return SPACE_ROLE_MAP[role ?? ''] ?? '团队成员'
}

const getRoleColor = (role?: string): string => {
  if (role === 'admin') {
    return 'gold'
  }
  if (role === 'editor') {
    return 'blue'
  }
  return 'default'
}

const createTeam = (): void => {
  void router.push({
    path: '/add_space',
    query: { spaceType: String(SPACE_TYPE_ENUM.TEAM) },
  })
}

const openTeam = (spaceId?: number): void => {
  if (!spaceId) {
    message.error('团队空间 ID 无效')
    return
  }

  void router.push({
    path: `/space/${spaceId}`,
    query: { spaceType: String(SPACE_TYPE_ENUM.TEAM) },
  })
}

onMounted(() => {
  void fetchTeamList()
})
</script>

<style scoped>
#myTeamsPage {
  width: 100%;
}

.team-list-card {
  min-height: 420px;
  border-radius: 14px;
}

.page-heading h2 {
  margin: 0;
}

.page-heading span {
  display: block;
  margin-top: 4px;
  color: #8c8c8c;
  font-size: 13px;
  font-weight: 400;
}

.team-card {
  height: 100%;
  border-radius: 12px;
}

.team-meta {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.team-meta div {
  display: flex;
  min-width: 0;
  padding: 12px;
  flex-direction: column;
  gap: 4px;
  background: #f7f9fc;
  border-radius: 9px;
}

.team-meta span {
  color: #8c8c8c;
  font-size: 12px;
}

.team-meta strong {
  overflow: hidden;
  color: #262626;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.enter-button {
  padding: 0;
  margin-top: 18px;
}

@media (max-width: 576px) {
  .team-list-card :deep(.ant-card-head-wrapper) {
    align-items: flex-start;
    flex-direction: column;
    gap: 12px;
  }

  .team-list-card :deep(.ant-card-extra) {
    margin-left: 0;
  }
}
</style>
