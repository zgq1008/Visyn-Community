<template>
  <div class="settings-page">
    <a-card title="个人设置" :bordered="false">
      <a-row :gutter="32">
        <a-col :xs="24" :md="8" class="avatar-panel">
          <a-avatar :size="112" :src="displayedAvatar">
            {{ avatarText }}
          </a-avatar>
          <div class="account">{{ loginUserStore.loginUser.userAccount }}</div>
          <a-tag
            :color="loginUserStore.loginUser.userRole === ACCESS_ENUM.ADMIN ? 'green' : 'blue'"
          >
            {{ loginUserStore.loginUser.userRole === ACCESS_ENUM.ADMIN ? '管理员' : '普通用户' }}
          </a-tag>
        </a-col>

        <a-col :xs="24" :md="16">
          <a-form
            layout="vertical"
            :model="formState"
            :disabled="submitting"
            autocomplete="off"
            @finish="handleSubmit"
          >
            <a-form-item
              label="用户名"
              name="userName"
              :rules="[{ required: true, whitespace: true, message: '请输入用户名' }]"
            >
              <a-input v-model:value="formState.userName" :maxlength="30" show-count />
            </a-form-item>

            <a-form-item label="头像" name="userAvatar">
              <a-space>
                <a-upload
                  accept="image/jpeg,image/png"
                  :multiple="false"
                  :file-list="[]"
                  :show-upload-list="false"
                  :before-upload="handleSelectAvatar"
                  :disabled="submitting"
                >
                  <a-button>选择本地图片</a-button>
                </a-upload>
                <a-button v-if="selectedAvatarFile" type="link" @click="clearAvatarSelection">
                  取消更换
                </a-button>
              </a-space>
              <div v-if="selectedAvatarFile" class="avatar-file" :title="selectedAvatarFile.name">
                已选择：{{ selectedAvatarFile.name }}
              </div>
              <div class="avatar-hint">支持 JPG、PNG，大小不超过 2MB，点击保存后生效</div>
            </a-form-item>

            <a-form-item label="个人简介" name="userProfile">
              <a-textarea
                v-model:value="formState.userProfile"
                placeholder="介绍一下自己"
                :rows="4"
                :maxlength="200"
                show-count
              />
            </a-form-item>

            <a-form-item>
              <a-button type="primary" html-type="submit" :loading="submitting">
                {{ submitText }}
              </a-button>
            </a-form-item>
          </a-form>
        </a-col>
      </a-row>
    </a-card>
  </div>
</template>

<script setup lang="ts">
import { computed, onUnmounted, reactive, ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import type { UploadProps } from 'ant-design-vue'
import ACCESS_ENUM from '@/access/accessEnum'
import {
  userControllerGetLoginUser,
  userControllerUpdateMyInfo,
  userControllerUploadAvatar,
} from '@/service/api/userController'
import { useLoginUserStore } from '@/stores/useLoginUserStore'

const loginUserStore = useLoginUserStore()
const submitting = ref(false)
const uploadingAvatar = ref(false)
const formState = reactive<API.UserUpdateMyRequest>({})
const selectedAvatarFile = ref<File | null>(null)
const avatarPreviewUrl = ref('')
// 资料保存失败时复用已上传的地址，避免重试产生重复文件。
const uploadedAvatarUrl = ref('')

const clearAvatarSelection = () => {
  if (avatarPreviewUrl.value) {
    URL.revokeObjectURL(avatarPreviewUrl.value)
  }
  avatarPreviewUrl.value = ''
  selectedAvatarFile.value = null
  uploadedAvatarUrl.value = ''
}

const fillForm = () => {
  const user = loginUserStore.loginUser
  formState.userName = user.userName ?? ''
  formState.userAvatar = user.userAvatar ?? ''
  formState.userProfile = user.userProfile ?? ''
  clearAvatarSelection()
}

// 同一用户的后台信息刷新不覆盖正在编辑的表单。
watch(() => loginUserStore.loginUser.id, fillForm, { immediate: true })
onUnmounted(clearAvatarSelection)

const avatarText = computed(() => loginUserStore.loginUser.userName?.slice(0, 1) ?? '用')
const displayedAvatar = computed(() => avatarPreviewUrl.value || formState.userAvatar)
const submitText = computed(() => {
  if (!submitting.value) return '保存修改'
  return uploadingAvatar.value ? '正在上传头像' : '正在保存'
})

const handleSelectAvatar: UploadProps['beforeUpload'] = (file) => {
  if (submitting.value) return false

  if (file.type !== 'image/jpeg' && file.type !== 'image/png') {
    message.error('请选择 JPG 或 PNG 格式的图片')
    return false
  }
  if (file.size === 0 || file.size > 2 * 1024 * 1024) {
    message.error(file.size === 0 ? '不能选择空文件' : '头像大小不能超过 2MB')
    return false
  }

  const previewUrl = URL.createObjectURL(file)
  clearAvatarSelection()
  selectedAvatarFile.value = file
  avatarPreviewUrl.value = previewUrl
  // 只选择和预览；文件在点击保存时上传。
  return false
}

const handleSubmit = async () => {
  if (submitting.value) return
  if (!loginUserStore.loginUser.id) {
    message.error('登录信息无效，请重新登录')
    return
  }

  submitting.value = true
  try {
    if (selectedAvatarFile.value && !uploadedAvatarUrl.value) {
      uploadingAvatar.value = true
      const uploadRes = await userControllerUploadAvatar({}, selectedAvatarFile.value)
      const url = typeof uploadRes.data.data === 'string' ? uploadRes.data.data.trim() : ''
      if (uploadRes.data.code !== 0 || !url) {
        message.error(`头像上传失败：${uploadRes.data.message ?? '未获取到头像地址'}`)
        return
      }
      uploadedAvatarUrl.value = url
      uploadingAvatar.value = false
    }

    const savedInfo: API.UserUpdateMyRequest = {
      userName: formState.userName?.trim(),
      userAvatar: uploadedAvatarUrl.value || formState.userAvatar?.trim(),
      userProfile: formState.userProfile?.trim(),
    }
    const res = await userControllerUpdateMyInfo(savedInfo)

    if (res.data.code === 0 && res.data.data) {
      // 立即同步页头；获取最新资料失败时仍保留已保存的信息。
      loginUserStore.setLoginUser({ ...loginUserStore.loginUser, ...savedInfo })
      fillForm()
      message.success('个人信息已更新')

      try {
        const loginRes = await userControllerGetLoginUser()
        if (loginRes.data.code === 0 && loginRes.data.data) {
          loginUserStore.setLoginUser(loginRes.data.data)
          fillForm()
        } else {
          message.warning('资料已保存，最新信息刷新失败，请稍后刷新页面')
        }
      } catch {
        message.warning('资料已保存，最新信息刷新失败，请稍后刷新页面')
      }
      return
    }

    message.error(`更新失败：${res.data.message ?? '未知错误'}`)
  } catch {
    message.error(uploadingAvatar.value ? '头像上传失败，请稍后重试' : '更新失败，请稍后重试')
  } finally {
    uploadingAvatar.value = false
    submitting.value = false
  }
}
</script>

<style scoped>
.settings-page {
  max-width: 900px;
  margin: 0 auto;
}

.avatar-panel {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  padding: 24px 0 40px;
}

.account {
  color: #8c8c8c;
}

.avatar-file {
  margin-top: 8px;
  overflow-wrap: anywhere;
}

.avatar-hint {
  margin-top: 8px;
  color: #8c8c8c;
  font-size: 13px;
}
</style>
