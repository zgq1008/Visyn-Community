<template>
  <div id="spaceManagePage">
    <a-card :bordered="false">
      <a-flex justify="space-between" align="center" class="page-header">
        <div>
          <h2>空间管理</h2>
          <span class="page-subtitle">查看空间配额、所属用户与资源使用情况</span>
        </div>
        <a-space>
          <a-button
            type="primary"
            :href="`/add_space?spaceType=${SPACE_TYPE_ENUM.PRIVATE}`"
            target="_blank"
          >
            <template #icon><plus-outlined /></template>
            创建私有空间
          </a-button>
          <a-button
            type="primary"
            ghost
            :href="`/add_space?spaceType=${SPACE_TYPE_ENUM.TEAM}`"
            target="_blank"
          >
            <template #icon><team-outlined /></template>
            创建团队空间
          </a-button>
          <a-button type="primary" href="/space_analyze?queryPublic=1 " target="_blank" ghost>
            分析公共图库
          </a-button>
          <a-button type="primary" href="/space_analyze?queryAll=1" target="_blank" ghost>
            分析全空间
          </a-button>
        </a-space>
      </a-flex>

      <!-- 表单 -->
      <a-form class="search-form" layout="inline" :model="searchParams" @finish="doSearch">
        <a-form-item label="空间名称" name="spaceName">
          <a-input
            v-model:value="searchParams.spaceName"
            placeholder="请输入空间名称"
            allow-clear
          />
        </a-form-item>

        <a-form-item label="空间级别" name="spaceLevel">
          <a-select
            v-model:value="searchParams.spaceLevel"
            :options="SPACE_LEVEL_OPTIONS"
            placeholder="全部级别"
            allow-clear
            style="min-width: 150px"
          />
        </a-form-item>

        <a-form-item label="空间类别" name="spaceType">
          <a-select
            v-model:value="searchParams.spaceType"
            :options="SPACE_TYPE_OPTIONS"
            placeholder="全部类别"
            allow-clear
            style="min-width: 150px"
          />
        </a-form-item>

        <a-form-item label="用户 ID" name="userId">
          <a-input-number
            v-model:value="searchParams.userId"
            :min="1"
            :precision="0"
            placeholder="请输入用户 ID"
            class="user-id-input"
          />
        </a-form-item>

        <a-form-item>
          <a-space>
            <a-button type="primary" html-type="submit">搜索</a-button>
            <a-button @click="resetSearch">重置</a-button>
          </a-space>
        </a-form-item>
      </a-form>

      <!-- 个人空间列表数据展示 -->
      <a-table
        class="space-table"
        row-key="id"
        :columns="columns"
        :data-source="dataList"
        :pagination="pagination"
        :loading="loading"
        :scroll="{ x: 'max-content' }"
        @change="doTableChange"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.dataIndex === 'id'">
            <a-typography-text v-if="record.id" :copyable="{ text: String(record.id) }">
              {{ record.id }}
            </a-typography-text>
            <span v-else>-</span>
          </template>

          <template v-else-if="column.dataIndex === 'spaceLevel'">
            <a-tag :color="getSpaceLevelColor(record.spaceLevel)">
              {{ SPACE_LEVEL_MAP[record.spaceLevel ?? SPACE_LEVEL_ENUM.COMMON] ?? '未知级别' }}
            </a-tag>
          </template>

          <template v-else-if="column.dataIndex === 'spaceType'">
            <a-tag>{{ SPACE_TYPE_MAP[record.spaceType ?? SPACE_TYPE_ENUM.PRIVATE] }}</a-tag>
          </template>

          <template v-else-if="column.dataIndex === 'spaceUseInfo'">
            <div class="usage-info">
              <div class="usage-row">
                <span>存储</span>
                <strong
                  >{{ formatSize(record.totalSize) }} / {{ formatSize(record.maxSize) }}</strong
                >
              </div>
              <a-progress
                :percent="getUsagePercent(record.totalSize, record.maxSize)"
                :status="getUsageStatus(record.totalSize, record.maxSize)"
                size="small"
                :show-info="false"
              />
              <div class="usage-row count-row">
                <span>图片</span>
                <strong>{{ record.totalCount ?? 0 }} / {{ record.maxCount ?? 0 }} 张</strong>
              </div>
            </div>
          </template>

          <template v-else-if="column.dataIndex === 'userId'">
            <a-typography-text v-if="record.userId" :copyable="{ text: String(record.userId) }">
              {{ record.userId }}
            </a-typography-text>
            <span v-else>-</span>
          </template>

          <template v-else-if="column.dataIndex === 'createTime'">
            {{ formatTime(record.createTime) }}
          </template>

          <template v-else-if="column.dataIndex === 'editTime'">
            {{ formatTime(record.editTime) }}
          </template>

          <!-- 操作按钮 -->
          <template v-else-if="column.key === 'action'">
            <a-space wrap>
              <a-button
                type="primary"
                ghost
                :href="`/space_analyze?spaceId=${record.id}`"
                target="_blank"
              >
                空间分析
              </a-button>
              <a-button
                type="primary"
                ghost
                size="small"
                :href="`/add_space?id=${record.id}`"
                target="_blank"
              >
                编辑
              </a-button>
              <a-popconfirm
                title="确定要删除该空间吗？"
                description="删除操作不可恢复；如果空间中仍有图片，后端可能会拒绝删除。"
                ok-text="确定删除"
                cancel-text="取消"
                :ok-button-props="{ danger: true }"
                @confirm="doDelete(record.id)"
              >
                <a-button danger size="small">删除</a-button>
              </a-popconfirm>
            </a-space>
          </template>
        </template>
      </a-table>
    </a-card>
  </div>
</template>

<script setup lang="ts">
import dayjs from 'dayjs'
import { computed, onMounted, reactive, ref } from 'vue'
import { message, type TableProps } from 'ant-design-vue'
import { PlusOutlined, TeamOutlined } from '@ant-design/icons-vue'
import {
  spaceControllerDeleteSpace,
  spaceControllerListSpaceByPage,
} from '@/service/api/spaceController'
import {
  SPACE_LEVEL_ENUM,
  SPACE_LEVEL_MAP,
  SPACE_LEVEL_OPTIONS,
  SPACE_TYPE_ENUM,
  SPACE_TYPE_MAP,
  SPACE_TYPE_OPTIONS,
} from '@/constants/space'
import { formatSize } from '@/utils'

const columns: TableProps['columns'] = [
  { title: 'ID', dataIndex: 'id', width: 150 },
  { title: '空间名称', dataIndex: 'spaceName', width: 170, ellipsis: true },
  { title: '空间级别', dataIndex: 'spaceLevel', width: 110 },
  { title: '空间类别', dataIndex: 'spaceType', width: 110 },
  { title: '使用情况', dataIndex: 'spaceUseInfo', width: 250 },
  { title: '用户 ID', dataIndex: 'userId', width: 150 },
  { title: '创建时间', dataIndex: 'createTime', width: 180 },
  { title: '编辑时间', dataIndex: 'editTime', width: 180 },
  { title: '操作', key: 'action', width: 150, fixed: 'right' },
]

const dataList = ref<API.Space[]>([])
const total = ref(0)
const loading = ref(false)

//搜索条件
const searchParams = reactive<API.SpaceQueryRequest>({
  current: 1,
  pageSize: 10,
  sortField: 'createTime',
  sortOrder: 'descend',
})

//分页参数
const pagination = computed(() => ({
  current: searchParams.current ?? 1,
  pageSize: searchParams.pageSize ?? 10,
  total: total.value,
  showSizeChanger: true,
  showQuickJumper: true,
  showTotal: (count: number) => `共 ${count} 个空间`,
}))

//日期展示格式
const formatTime = (time?: string): string => {
  return time ? dayjs(time).format('YYYY-MM-DD HH:mm:ss') : '-'
}

const getUsagePercent = (used?: number, maximum?: number): number => {
  if (!maximum || maximum <= 0) {
    return 0
  }

  return Math.min(100, Math.round(((used ?? 0) / maximum) * 100))
}

const getUsageStatus = (
  used?: number,
  maximum?: number,
): 'normal' | 'exception' | 'active' | 'success' => {
  return getUsagePercent(used, maximum) >= 90 ? 'exception' : 'normal'
}

const getSpaceLevelColor = (spaceLevel?: number): string => {
  if (spaceLevel === SPACE_LEVEL_ENUM.FLAGSHIP) {
    return 'gold'
  }
  if (spaceLevel === SPACE_LEVEL_ENUM.PROFESSIONAL) {
    return 'blue'
  }
  return 'default'
}

//获取数据
const fetchData = async (): Promise<void> => {
  loading.value = true
  try {
    const res = await spaceControllerListSpaceByPage({
      ...searchParams,
      spaceName: searchParams.spaceName?.trim() || undefined,
    })

    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
      return
    }

    message.error(`获取空间列表失败：${res.data.message ?? '未知错误'}`)
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error(`获取空间列表失败：${errorMessage}`)
  } finally {
    loading.value = false
  }
}

const doSearch = (): void => {
  searchParams.current = 1
  void fetchData()
}

const resetSearch = (): void => {
  searchParams.spaceName = undefined
  searchParams.spaceLevel = undefined
  searchParams.spaceType = undefined
  searchParams.userId = undefined
  searchParams.current = 1
  void fetchData()
}

const doTableChange: TableProps['onChange'] = (page) => {
  searchParams.current = page.current
  searchParams.pageSize = page.pageSize
  void fetchData()
}

const doDelete = async (id?: number): Promise<void> => {
  if (id === undefined || id === null) {
    message.error('空间 ID 无效')
    return
  }

  try {
    const res = await spaceControllerDeleteSpace({ id })
    if (res.data.code === 0 && res.data.data) {
      message.success('空间删除成功')

      if (dataList.value.length === 1 && (searchParams.current ?? 1) > 1) {
        searchParams.current = (searchParams.current ?? 1) - 1
      }

      await fetchData()
      return
    }

    message.error(`删除空间失败：${res.data.message ?? '未知错误'}`)
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error(`删除空间失败：${errorMessage}`)
  }
}

onMounted(() => {
  void fetchData()
})
</script>

<style scoped>
#spaceManagePage {
  width: 100%;
}

.page-header {
  margin-bottom: 20px;
}

.page-header h2 {
  margin: 0;
}

.page-subtitle {
  display: block;
  margin-top: 4px;
  color: #8c8c8c;
  font-size: 13px;
}

.search-form {
  row-gap: 12px;
}

.user-id-input {
  width: 180px;
}

.space-table {
  margin-top: 20px;
}

.usage-info {
  width: 220px;
}

.usage-row {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  color: #595959;
  font-size: 12px;
}

.usage-row strong {
  color: #262626;
  font-weight: 500;
  white-space: nowrap;
}

.count-row {
  margin-top: 3px;
}

:deep(.ant-table-cell) {
  vertical-align: middle;
}

@media (max-width: 768px) {
  .page-header {
    align-items: flex-start;
    flex-direction: column;
    gap: 14px;
  }
}
</style>
