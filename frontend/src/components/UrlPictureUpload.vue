<template>
  <div class="url-picture-upload">
    <a-input-group compact class="url-input-group">
      <a-input
        v-model:value="fileUrl"
        class="url-input"
        placeholder="请输入图片 URL，例如：https://example.com/image.jpg"
        allow-clear
        :disabled="loading"
        @press-enter="handleUpload"
      />
      <a-button type="primary" class="submit-button" :loading="loading" @click="handleUpload">
        提交
      </a-button>
    </a-input-group>

    <div v-if="picture?.url" class="preview-wrapper">
      <a-image :src="picture.url" :alt="picture.name ?? '图片预览'" />
    </div>
    <a-empty v-else class="empty-preview" description="提交图片 URL 后可在这里预览" />
  </div>
</template>

<script lang="ts" setup>
import { ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import { pictureControllerUploadPictureByUrl } from '@/service/api/pictureController'

interface Props {
  picture?: API.PictureVO
  spaceId?: string | number
  onSuccess?: (newPicture: API.PictureVO) => void
}

const props = defineProps<Props>()
const loading = ref(false)
const fileUrl = ref('')

watch(
  () => props.picture?.url,
  (url) => {
    if (url && !fileUrl.value) {
      fileUrl.value = url
    }
  },
  { immediate: true },
)

const isHttpUrl = (value: string): boolean => {
  try {
    const url = new URL(value)
    return url.protocol === 'http:' || url.protocol === 'https:'
  } catch {
    return false
  }
}

/**
 * 将用户填写的图片 URL 交给后端下载和保存。
 */
const handleUpload = async (): Promise<void> => {
  const url = fileUrl.value.trim()

  if (!url) {
    message.warning('请输入图片 URL')
    return
  }
  if (!isHttpUrl(url)) {
    message.warning('请输入有效的 http 或 https 图片 URL')
    return
  }

  loading.value = true
  try {
    const params: API.PictureUploadRequest = {
      fileUrl: url,
    }

    if (props.picture?.id) {
      params.id = props.picture.id
    }
    if (props.spaceId !== undefined && props.spaceId !== null) {
      params.spaceId = props.spaceId as unknown as number
    }

    const res = await pictureControllerUploadPictureByUrl(params)
    if (res.data.code === 0 && res.data.data) {
      message.success('图片上传成功')
      props.onSuccess?.(res.data.data)
      return
    }

    message.error(`图片上传失败：${res.data.message ?? '未知错误'}`)
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error(`图片上传失败：${errorMessage}`)
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.url-picture-upload {
  width: 100%;
}

.url-input-group {
  display: flex;
  width: 100%;
  margin-bottom: 20px;
}

.url-input {
  width: calc(100% - 120px);
}

.submit-button {
  width: 120px;
}

.preview-wrapper {
  display: flex;
  min-height: 240px;
  padding: 16px;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  border: 1px solid #f0f0f0;
  border-radius: 8px;
  background: #fafafa;
}

.preview-wrapper :deep(.ant-image-img) {
  display: block;
  max-width: 100%;
  max-height: 420px;
  object-fit: contain;
}

.empty-preview {
  margin: 48px 0;
}

@media (max-width: 576px) {
  .url-input {
    width: calc(100% - 88px);
  }

  .submit-button {
    width: 88px;
  }
}
</style>
