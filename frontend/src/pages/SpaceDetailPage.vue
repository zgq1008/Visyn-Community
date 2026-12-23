<template>
  <div id="spaceDetailPage">
    <!-- 空间信息 -->
    <a-flex justify="space-between">
      <h2>
        {{ space.spaceName }}（{{
          SPACE_LEVEL_MAP[space.spaceLevel ?? SPACE_LEVEL_ENUM.COMMON] ?? '未知级别'
        }}）
      </h2>
      <a-space size="middle">
        <a-button v-if="canUploadPicture" type="primary" @click="createPicture">
          + 创建图片
        </a-button>
        <a-button
          v-if="isTeamSpace && canManageSpaceUser"
          type="primary"
          ghost
          :icon="h(TeamOutlined)"
          :href="`/spaceUserManage/${spaceId}`"
          target="_blank"
        >
          成员管理
        </a-button>
        <a-button
          v-if="canManageSpaceUser"
          type="primary"
          ghost
          :icon="h(BarChartOutlined)"
          :href="`/space_analyze?spaceId=${spaceId}`"
          target="_blank"
        >
          空间分析
        </a-button>
        <a-button v-if="canEditPicture" :icon="h(EditOutlined)" @click="doBatchEdit">
          批量编辑
        </a-button>
        <a-tooltip
          :title="`占用空间 ${formatSize(space.totalSize)} / ${formatSize(space.maxSize)}`"
        >
          <a-progress
            type="circle"
            :percent="(((space.totalSize ?? 0) * 100) / (space.maxSize || 1)).toFixed(1)"
            :size="42"
          />
        </a-tooltip>
      </a-space>
    </a-flex>
    <div style="margin-bottom: 16px" />
    <!-- 搜索表单 -->
    <PictureSearchForm :on-search="onSearch" />
    <div style="margin-bottom: 16px" />
    <!-- 按颜色搜索 -->
    <a-form-item label="按颜色搜索" style="margin-top: 16px">
      <color-picker format="hex" @pureColorChange="onColorChange" />
    </a-form-item>
    <div style="margin-bottom: 16px" />
    <!-- 图片列表 -->
    <PictureList
      v-if="loading || dataList.length > 0"
      :dataList="dataList"
      :loading="loading"
      show-op
      :on-reload="reloadSpaceData"
      :can-edit="canEditPicture"
      :can-delete="canDeletePicture"
    />
    <a-empty v-else description="No data" />
    <a-pagination
      v-if="!loading && total > 0"
      style="text-align: right"
      v-model:current="searchParams.current"
      v-model:pageSize="searchParams.pageSize"
      :total="total"
      :show-total="() => `图片总数 ${total} / ${space.maxCount}`"
      @change="onPageChange"
    />

    <BatchEditPictureModal
      ref="batchEditPictureModalRef"
      :spaceId="spaceId"
      :pictureList="dataList"
      :onSuccess="onBatchEditPictureSuccess"
    />
  </div>
</template>

<script setup lang="ts">
import { spaceControllerGetSpaceVoById } from '@/service/api/spaceController.ts'
import { computed, ref, onMounted, h } from 'vue'
import { message } from 'ant-design-vue'
import {
  pictureControllerListPictureVoByPage,
  pictureControllerSearchPictureByColor,
} from '@/service/api/pictureController.ts'
import { formatSize } from '@/utils'
import PictureList from '@/components/PictureList.vue'
import { useRouter } from 'vue-router'
import PictureSearchForm from '@/components/PictureSearchForm.vue'
import { ColorPicker } from 'vue3-colorpicker'
import 'vue3-colorpicker/style.css'
import BatchEditPictureModal from '@/components/BatchEditPictureModal.vue'
import { EditOutlined, BarChartOutlined, TeamOutlined } from '@ant-design/icons-vue'
import {
  SPACE_LEVEL_ENUM,
  SPACE_LEVEL_MAP,
  SPACE_PERMISSION_ENUM,
  SPACE_TYPE_ENUM,
} from '@/constants/space'
// 分享弹窗引用
const batchEditPictureModalRef = ref()

// 批量编辑成功后，刷新数据
const onBatchEditPictureSuccess = () => {
  fetchData()
}

const props = defineProps<{
  id: string | number
}>()

// 雪花 ID 可能超过 JavaScript 安全整数范围，仅做类型适配，不转换为 Number。
const spaceId = computed(() => props.id as unknown as number)

const router = useRouter()

// 使用站内路由复用当前标签页，避免从个人空间创建图片时打开新页面。
const createPicture = (): void => {
  void router.push({
    path: '/add_picture',
    query: { spaceId: String(spaceId.value) },
  })
}

const space = ref<API.SpaceVO>({})

// 通用权限检查函数
const createPermissionChecker = (permission: string) => {
  return computed(() => (space.value.permissionList ?? []).includes(permission))
}

const canManageSpaceUser = createPermissionChecker(SPACE_PERMISSION_ENUM.SPACE_USER_MANAGE)
const canUploadPicture = createPermissionChecker(SPACE_PERMISSION_ENUM.PICTURE_UPLOAD)
const canEditPicture = createPermissionChecker(SPACE_PERMISSION_ENUM.PICTURE_EDIT)
const canDeletePicture = createPermissionChecker(SPACE_PERMISSION_ENUM.PICTURE_DELETE)
const isTeamSpace = computed(() => space.value.spaceType === SPACE_TYPE_ENUM.TEAM)

// 获取空间详情
const fetchSpaceDetail = async () => {
  try {
    const res = await spaceControllerGetSpaceVoById({
      id: spaceId.value,
    })
    if (res.data.code === 0 && res.data.data) {
      space.value = res.data.data
    } else {
      message.error('获取空间详情失败，' + res.data.message)
    }
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error('获取空间详情失败：' + errorMessage)
  }
}

// 数据
const dataList = ref<API.PictureVO[]>([])
const total = ref(0)
const loading = ref(true)

// 搜索条件
const searchParams = ref<API.PictureQueryRequest>({
  current: 1,
  pageSize: 12,
  sortField: 'createTime',
  sortOrder: 'descend',
})

// 分页参数
const onPageChange = (page: number, pageSize: number): void => {
  searchParams.value.current = page
  searchParams.value.pageSize = pageSize
  fetchData()
}

// 获取图片列表
const fetchData = async (): Promise<void> => {
  loading.value = true
  try {
    const res = await pictureControllerListPictureVoByPage({
      spaceId: spaceId.value,
      ...searchParams.value,
    })

    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
      return
    }

    dataList.value = []
    total.value = 0
    message.error(`获取数据失败：${res.data.message ?? '未知错误'}`)
  } catch (error) {
    dataList.value = []
    total.value = 0
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error(`获取数据失败：${errorMessage}`)
  } finally {
    loading.value = false
  }
}

// 图片新增、编辑或删除后，同时刷新图片列表和空间容量统计。
const reloadSpaceData = async (): Promise<void> => {
  await Promise.all([fetchData(), fetchSpaceDetail()])
}

onMounted(() => {
  void reloadSpaceData()
})

const onSearch = (newSearchParams: API.PictureQueryRequest): void => {
  searchParams.value = {
    ...searchParams.value,
    ...newSearchParams,
    current: 1,
  }
  void fetchData()
}

//颜色搜索
const onColorChange = async (color: string) => {
  loading.value = true
  try {
    const res = await pictureControllerSearchPictureByColor({
      picColor: color,
      spaceId: spaceId.value,
    })
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data
      total.value = res.data.data.length
      return
    }

    dataList.value = []
    total.value = 0
    message.error(`获取数据失败：${res.data.message ?? '未知错误'}`)
  } catch (error) {
    dataList.value = []
    total.value = 0
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error(`获取数据失败：${errorMessage}`)
  } finally {
    loading.value = false
  }
}
// 打开批量编辑弹窗
const doBatchEdit = () => {
  if (batchEditPictureModalRef.value) {
    batchEditPictureModalRef.value.openModal()
  }
}
</script>

<style scoped></style>
