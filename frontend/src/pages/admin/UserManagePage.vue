<template>
  <div id="userManagePage">
    <a-card title="用户管理" :bordered="false">
      <a-form layout="inline" :model="searchParams" @finish="doSearch">
        <a-form-item label="账号">
          <a-input v-model:value="searchParams.userAccount" placeholder="输入账号" allow-clear />
        </a-form-item>
        <a-form-item label="用户名">
          <a-input v-model:value="searchParams.userName" placeholder="输入用户名" allow-clear />
        </a-form-item>
        <a-form-item label="角色">
          <a-select
            v-model:value="searchParams.userRole"
            placeholder="全部角色"
            allow-clear
            style="width: 120px"
          >
            <a-select-option value="user">普通用户</a-select-option>
            <a-select-option value="admin">管理员</a-select-option>
          </a-select>
        </a-form-item>
        <a-form-item>
          <a-space>
            <a-button type="primary" html-type="submit">搜索</a-button>
            <a-button @click="resetSearch">重置</a-button>
          </a-space>
        </a-form-item>
      </a-form>

      <a-table
        class="user-table"
        row-key="id"
        :columns="columns"
        :data-source="dataList"
        :pagination="pagination"
        :loading="loading"
        :scroll="{ x: 1050 }"
        @change="doTableChange"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.dataIndex === 'userAvatar'">
            <a-avatar :size="48" :src="record.userAvatar">
              {{ record.userName?.slice(0, 1) ?? '用' }}
            </a-avatar>
          </template>
          <template v-else-if="column.dataIndex === 'userRole'">
            <a-tag :color="record.userRole === 'admin' ? 'green' : 'blue'">
              {{ record.userRole === 'admin' ? '管理员' : '普通用户' }}
            </a-tag>
          </template>
          <template v-else-if="column.dataIndex === 'createTime'">
            {{ record.createTime ? dayjs(record.createTime).format('YYYY-MM-DD HH:mm:ss') : '-' }}
          </template>
          <template v-else-if="column.key === 'action'">
            <a-space>
              <a-button type="link" @click="openEditModal(record)">编辑</a-button>
              <a-popconfirm
                title="确定要删除该用户吗？"
                ok-text="确定"
                cancel-text="取消"
                @confirm="doDelete(record.id)"
              >
                <a-button type="link" danger>删除</a-button>
              </a-popconfirm>
            </a-space>
          </template>
        </template>
      </a-table>
    </a-card>

    <a-modal
      v-model:open="editModalOpen"
      title="编辑用户信息"
      ok-text="保存"
      cancel-text="取消"
      :confirm-loading="submitting"
      @ok="submitEdit"
      @cancel="resetEditForm"
    >
      <a-form ref="editFormRef" :model="editForm" :rules="editRules" layout="vertical">
        <a-form-item label="账号">
          <a-input :value="editingAccount" disabled />
        </a-form-item>
        <a-form-item label="用户名" name="userName">
          <a-input v-model:value="editForm.userName" :maxlength="30" show-count />
        </a-form-item>
        <a-form-item label="头像地址" name="userAvatar">
          <a-input
            v-model:value="editForm.userAvatar"
            placeholder="请输入头像图片 URL"
            allow-clear
          />
        </a-form-item>
        <a-form-item label="个人简介" name="userProfile">
          <a-textarea v-model:value="editForm.userProfile" :rows="3" :maxlength="200" show-count />
        </a-form-item>
        <a-form-item label="用户角色" name="userRole">
          <a-radio-group v-model:value="editForm.userRole">
            <a-radio value="user">普通用户</a-radio>
            <a-radio value="admin">管理员</a-radio>
          </a-radio-group>
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<script lang="ts" setup>
import dayjs from 'dayjs'
import { computed, reactive, ref } from 'vue'
import { message, type FormInstance, type TableProps } from 'ant-design-vue'
import {
  userControllerDeleteUser,
  userControllerListUserVoByPage,
  userControllerUpdateUser,
} from '@/service/api/userController'

const columns: TableProps['columns'] = [
  { title: 'ID', dataIndex: 'id', width: 90 },
  { title: '账号', dataIndex: 'userAccount', width: 150 },
  { title: '用户名', dataIndex: 'userName', width: 150 },
  { title: '头像', dataIndex: 'userAvatar', width: 90 },
  { title: '简介', dataIndex: 'userProfile', ellipsis: true },
  { title: '用户角色', dataIndex: 'userRole', width: 110 },
  { title: '创建时间', dataIndex: 'createTime', width: 180 },
  { title: '操作', key: 'action', width: 150, fixed: 'right' },
]

const dataList = ref<API.UserVO[]>([])
const total = ref(0)
const loading = ref(false)
const editModalOpen = ref(false)
const submitting = ref(false)
const editFormRef = ref<FormInstance>()
const editingAccount = ref('')

const searchParams = reactive<API.UserQueryRequest>({
  current: 1,
  pageSize: 10,
  sortField: 'createTime',
  sortOrder: 'descend',
})

const editForm = reactive<API.UserUpdateRequest>({})
const editRules = {
  userName: [{ required: true, whitespace: true, message: '请输入用户名' }],
  userRole: [{ required: true, message: '请选择用户角色' }],
}

const fetchData = async () => {
  loading.value = true
  try {
    const res = await userControllerListUserVoByPage({ ...searchParams })
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
      return
    }
    message.error(`获取数据失败：${res.data.message ?? '未知错误'}`)
  } catch {
    message.error('获取数据失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

const pagination = computed(() => ({
  current: searchParams.current,
  pageSize: searchParams.pageSize,
  total: total.value,
  showSizeChanger: true,
  showTotal: (count: number) => `共 ${count} 条`,
}))

const doTableChange: TableProps['onChange'] = (page) => {
  searchParams.current = page.current
  searchParams.pageSize = page.pageSize
  fetchData()
}

const doSearch = () => {
  searchParams.current = 1
  fetchData()
}

const resetSearch = () => {
  searchParams.userAccount = undefined
  searchParams.userName = undefined
  searchParams.userRole = undefined
  searchParams.current = 1
  fetchData()
}

const openEditModal = (record: API.UserVO) => {
  editForm.id = record.id
  editForm.userName = record.userName ?? ''
  editForm.userAvatar = record.userAvatar ?? ''
  editForm.userProfile = record.userProfile ?? ''
  editForm.userRole = record.userRole ?? 'user'
  editingAccount.value = record.userAccount ?? ''
  editModalOpen.value = true
}

const resetEditForm = () => {
  editFormRef.value?.clearValidate()
  Object.assign(editForm, {
    id: undefined,
    userName: undefined,
    userAvatar: undefined,
    userProfile: undefined,
    userRole: undefined,
  })
  editingAccount.value = ''
}

const submitEdit = async () => {
  try {
    await editFormRef.value?.validate()
  } catch {
    return
  }

  if (!editForm.id) {
    message.error('用户 ID 无效')
    return
  }

  submitting.value = true
  try {
    const res = await userControllerUpdateUser({
      ...editForm,
      userName: editForm.userName?.trim(),
      userAvatar: editForm.userAvatar?.trim(),
      userProfile: editForm.userProfile?.trim(),
    })

    if (res.data.code === 0 && res.data.data) {
      message.success('用户信息已更新')
      editModalOpen.value = false
      resetEditForm()
      await fetchData()
      return
    }
    message.error(`更新失败：${res.data.message ?? '未知错误'}`)
  } catch {
    message.error('更新失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}

const doDelete = async (id?: number) => {
  if (!id) {
    message.error('用户 ID 无效')
    return
  }

  try {
    const res = await userControllerDeleteUser({ id })
    if (res.data.code === 0 && res.data.data) {
      message.success('删除成功')
      if (dataList.value.length === 1 && (searchParams.current ?? 1) > 1) {
        searchParams.current = (searchParams.current ?? 1) - 1
      }
      await fetchData()
      return
    }
    message.error(`删除失败：${res.data.message ?? '未知错误'}`)
  } catch {
    message.error('删除失败，请稍后重试')
  }
}

fetchData()
</script>

<style scoped>
.user-table {
  margin-top: 20px;
}
</style>
