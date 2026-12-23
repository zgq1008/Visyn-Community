<template>
  <div id="spaceUserManagePage">
    <a-card :bordered="false">
      <a-flex justify="space-between" align="center" class="page-header">
        <div>
          <h2>空间成员管理</h2>
          <span class="page-subtitle">添加成员，并管理成员在团队空间中的角色</span>
        </div>
        <a-button :href="`/space/${id}`">返回空间</a-button>
      </a-flex>

      <!-- 添加成员表单，默认角色为浏览者 -->
      <a-form layout="inline" :model="formData" class="add-form" @finish="handleSubmit">
        <a-form-item
          label="用户 ID"
          name="userId"
          :rules="[
            { required: true, message: '请输入用户 ID' },
            { pattern: /^[1-9]\d*$/, message: '用户 ID 必须为正整数' },
          ]"
        >
          <a-input
            v-model:value="formData.userId"
            placeholder="请输入用户 ID"
            inputmode="numeric"
            :maxlength="20"
            allow-clear
            class="user-id-input"
          />
        </a-form-item>
        <a-form-item>
          <a-button type="primary" html-type="submit" :loading="submitting">添加用户</a-button>
        </a-form-item>
      </a-form>

      <a-table
        row-key="id"
        :columns="columns"
        :data-source="dataList"
        :loading="loading"
        :pagination="false"
        :scroll="{ x: 720 }"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.dataIndex === 'userInfo'">
            <a-space>
              <a-avatar :src="record.user?.userAvatar">
                {{ record.user?.userName?.slice(0, 1) || '用' }}
              </a-avatar>
              <div class="user-info">
                <span>{{ record.user?.userName || '未知用户' }}</span>
                <small>ID：{{ record.userId ?? '-' }}</small>
              </div>
            </a-space>
          </template>

          <template v-else-if="column.dataIndex === 'spaceRole'">
            <a-select
              v-model:value="record.spaceRole"
              :options="SPACE_ROLE_OPTIONS"
              :loading="editingId === record.id"
              :disabled="editingId === record.id"
              style="width: 120px"
              @change="editSpaceRole($event as string, record)"
            />
          </template>

          <template v-else-if="column.dataIndex === 'createTime'">
            {{ formatTime(record.createTime) }}
          </template>

          <template v-else-if="column.key === 'action'">
            <a-popconfirm
              title="确定要移除该成员吗？"
              ok-text="确定"
              cancel-text="取消"
              @confirm="doDelete(record.id)"
            >
              <a-button type="link" danger :loading="deletingId === record.id">删除</a-button>
            </a-popconfirm>
          </template>
        </template>
      </a-table>
    </a-card>
  </div>
</template>

<script setup lang="ts">
import dayjs from 'dayjs'
import axios from 'axios'
import { onMounted, reactive, ref, watch } from 'vue'
import { message, type TableProps } from 'ant-design-vue'
import {
  spaceUserControllerAddSpaceUser,
  spaceUserControllerDeleteSpaceUser,
  spaceUserControllerEditSpaceUser,
  spaceUserControllerListSpaceUser,
} from '@/service/api/spaceUserController'
import { SPACE_ROLE_ENUM, SPACE_ROLE_OPTIONS } from '@/constants/space'

interface Props {
  id: string | number
}

interface AddMemberForm {
  userId?: string
  spaceRole: string
}

type IdValue = string | number

const props = defineProps<Props>()

const columns: TableProps['columns'] = [
  { title: '用户', dataIndex: 'userInfo', width: 260 },
  { title: '角色', dataIndex: 'spaceRole', width: 160 },
  { title: '创建时间', dataIndex: 'createTime', width: 200 },
  { title: '操作', key: 'action', width: 100 },
]

const dataList = ref<API.SpaceUserVO[]>([])
const loading = ref(false)
const submitting = ref(false)
const editingId = ref<IdValue>()
const deletingId = ref<IdValue>()

const formData = reactive<AddMemberForm>({
  spaceRole: SPACE_ROLE_ENUM.VIEWER,
})

const normalizeId = (value?: IdValue): string | undefined => {
  const id = String(value ?? '').trim()
  return /^[1-9]\d*$/.test(id) ? id : undefined
}

const getSpaceId = (): string | undefined => {
  return normalizeId(props.id)
}

const getErrorMessage = (error: unknown): string => {
  if (axios.isAxiosError(error)) {
    return error.response?.data?.message ?? error.message
  }
  return error instanceof Error ? error.message : String(error)
}

const formatTime = (time?: string): string => {
  return time ? dayjs(time).format('YYYY-MM-DD HH:mm:ss') : '-'
}

// 获取空间成员
const fetchData = async (): Promise<void> => {
  const spaceId = getSpaceId()
  if (!spaceId) {
    dataList.value = []
    message.error('空间 ID 无效')
    return
  }

  loading.value = true
  try {
    const res = await spaceUserControllerListSpaceUser({
      spaceId,
    } as unknown as API.SpaceUserQueryRequest)
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data
      return
    }

    dataList.value = []
    message.error(`获取成员列表失败：${res.data.message ?? '未知错误'}`)
  } catch (error) {
    dataList.value = []
    message.error(`获取成员列表失败：${getErrorMessage(error)}`)
  } finally {
    loading.value = false
  }
}

// 编辑空间角色
const editSpaceRole = async (value: string, record: API.SpaceUserVO): Promise<void> => {
  const id = normalizeId(record.id)
  if (!id) {
    message.error('成员记录 ID 无效')
    await fetchData()
    return
  }

  editingId.value = record.id
  try {
    const res = await spaceUserControllerEditSpaceUser({
      id,
      spaceRole: value,
    } as unknown as API.SpaceUserEditRequest)
    if (res.data.code === 0 && res.data.data) {
      message.success('修改成功')
      return
    }

    message.error(`修改失败：${res.data.message ?? '未知错误'}`)
    await fetchData()
  } catch (error) {
    message.error(`修改失败：${getErrorMessage(error)}`)
    await fetchData()
  } finally {
    editingId.value = undefined
  }
}

// 删除成员
const doDelete = async (recordId?: IdValue): Promise<void> => {
  const id = normalizeId(recordId)
  if (!id) {
    message.error('成员记录 ID 无效')
    return
  }

  deletingId.value = recordId
  try {
    const res = await spaceUserControllerDeleteSpaceUser({
      id,
    } as unknown as API.DeleteRequest)
    if (res.data.code === 0 && res.data.data) {
      message.success('删除成功')
      await fetchData()
      return
    }

    message.error(`删除失败：${res.data.message ?? '未知错误'}`)
  } catch (error) {
    message.error(`删除失败：${getErrorMessage(error)}`)
  } finally {
    deletingId.value = undefined
  }
}

// 添加成员
const handleSubmit = async (): Promise<void> => {
  const spaceId = getSpaceId()
  const userId = normalizeId(formData.userId)
  if (!spaceId) {
    message.error('空间 ID 无效')
    return
  }
  if (!userId) {
    message.error('请输入正确的用户 ID')
    return
  }

  submitting.value = true
  try {
    const res = await spaceUserControllerAddSpaceUser({
      spaceId,
      userId,
      spaceRole: formData.spaceRole ?? SPACE_ROLE_ENUM.VIEWER,
    } as unknown as API.SpaceUserAddRequest)
    if (res.data.code === 0 && res.data.data) {
      message.success('添加成功')
      formData.userId = undefined
      await fetchData()
      return
    }

    message.error(`添加失败：${res.data.message ?? '未知错误'}`)
  } catch (error) {
    message.error(`添加失败：${getErrorMessage(error)}`)
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  void fetchData()
})

watch(
  () => props.id,
  () => {
    void fetchData()
  },
)
</script>

<style scoped>
#spaceUserManagePage {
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

.add-form {
  margin-bottom: 20px;
}

.user-id-input {
  width: 220px;
}

.user-info {
  display: flex;
  flex-direction: column;
}

.user-info small {
  color: #8c8c8c;
}

@media (max-width: 576px) {
  .page-header {
    align-items: flex-start;
    flex-direction: column;
    gap: 12px;
  }
}
</style>
