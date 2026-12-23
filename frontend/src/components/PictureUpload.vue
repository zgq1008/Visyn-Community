<template>
  <div class="picture-upload">
    <a-upload
      list-type="picture-card"
      :show-upload-list="false"
      :custom-request="handleUpload"
      :before-upload="beforeUpload"
    >
      <img v-if="picture?.url" :src="picture?.url" alt="avatar" />
      <div v-else>
        <loading-outlined v-if="loading"></loading-outlined>
        <plus-outlined v-else></plus-outlined>
        <div class="ant-upload-text">点击或拖拽上传图片</div>
      </div>
    </a-upload>
  </div>
</template>
<script lang="ts" setup>
import { ref } from 'vue'
import { PlusOutlined, LoadingOutlined } from '@ant-design/icons-vue'
import { message } from 'ant-design-vue'
import type { UploadProps } from 'ant-design-vue'
import { uploadPictureFile } from '@/service/pictureUpload'

// 该组件为受控组件 由父组件来管理
interface Props {
  picture?: API.PictureVO
  spaceId?: string | number
  onSuccess?: (newPicture: API.PictureVO) => void
}
const props = defineProps<Props>()

/**
 * 上传图片
 * @param file
 */
const handleUpload: UploadProps['customRequest'] = async ({ file, onSuccess, onError }) => {
  loading.value = true
  try {
    if (!(file instanceof Blob)) {
      throw new Error('没有获取到有效的图片文件')
    }

    const params: API.PictureUploadRequest = {}
    if (props.picture?.id) {
      params.id = props.picture.id
    }
    if (props.spaceId !== undefined && props.spaceId !== null) {
      params.spaceId = props.spaceId as unknown as number
    }

    const res = await uploadPictureFile(params, file as File)
    if (res.data.code === 0 && res.data.data) {
      message.success('图片上传成功')
      //将上传成功的信息传递父组件
      props.onSuccess?.(res.data.data)
      onSuccess?.(res.data)
    } else {
      const errorMessage = res.data.message ?? '未知错误'
      message.error('图片上传失败' + errorMessage)
      onError?.(new Error(errorMessage))
    }
  } catch (error) {
    console.error(error)
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error('图片上传失败' + errorMessage)
    onError?.(new Error(errorMessage))
  } finally {
    loading.value = false
  }
}

const loading = ref<boolean>(false)

/**
 * 上传的校验
 * @param file
 */
const beforeUpload: UploadProps['beforeUpload'] = (file) => {
  //校验图片格式
  const isJpgOrPng = file.type === 'image/jpeg' || file.type === 'image/png'
  if (!isJpgOrPng) {
    message.error('不支持上传该格式的图片，推荐jpeg或png')
  }
  //校验图片大小
  const isLt2M = file.size / 1024 / 1024 < 2
  if (!isLt2M) {
    message.error('不能上传超过2MB的图片')
  }
  return isJpgOrPng && isLt2M
}
</script>
<style scoped>
.picture-upload {
  width: 100%;
  max-width: 560px;
  margin: 0 auto 24px;
}

.picture-upload :deep(.ant-upload-wrapper) {
  display: block;
  width: 100%;
}

.picture-upload :deep(.ant-upload-select) {
  width: 100% !important;
  height: auto !important;
  min-width: 0;
  min-height: 180px;
  aspect-ratio: 16 / 9;
  margin: 0 !important;
  overflow: hidden;
}

.picture-upload img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.ant-upload-select-picture-card i {
  font-size: 32px;
  color: #999;
}

.ant-upload-select-picture-card .ant-upload-text {
  margin-top: 8px;
  color: #666;
}
</style>
