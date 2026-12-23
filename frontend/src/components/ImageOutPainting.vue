<template>
  <a-modal class="image-out-painting" v-model:visible="visible" title="AI扩图" :footer="false" @cancel="closeModal">
    <!-- 左右布局  一行两列-->
    <a-row gutter="16">
      <a-col span="12">
        <h4>原始图片</h4>
        <img :src="picture?.url"  :alt="picture?.name" style="max-width:100%"/>
      </a-col>
      <a-col span="12">
        <h4>扩图结果</h4>
        <img v-if="resultImageUrl" :src="resultImageUrl"  :alt="picture?.name" style="max-width:100%"/>
      </a-col>
    </a-row>
    <div style="margin-bottom: 16px" />
    <a-flex justify="center" gap="16">
      <a-button type="primary" ghost :loading="!!taskId" @click="createTask">生成图片</a-button>
      <a-button v-if="resultImageUrl" type="primary" :loading="uploadLoading" @click="handleUpload">保存结果</a-button>
    </a-flex>
  </a-modal>
</template>

<script setup lang="ts">
import { onUnmounted, ref } from 'vue'
import { message } from 'ant-design-vue'

import {
  pictureControllerCreatePictureOutPaintingTask,
  pictureControllerGetPictureOutPaintingTask, pictureControllerUploadPictureByUrl
} from '@/service/api/pictureController.ts'

//父组件传递图片Url
interface Props {
  picture?: API.PictureVO
  spaceId?: string | number
  onSuccess?: (newPicture: API.PictureVO) => void
}

const props = defineProps<Props>()

const resultImageUrl=ref<string>('')

// 是否可见
const visible = ref(false)

// 打开弹窗
const openModal = () => {
  visible.value = true
}

// 关闭弹窗
const closeModal = () => {
  visible.value = false
}

// 暴露函数给父组件
defineExpose({
  openModal,
})

// 任务 id
const taskId = ref<string>()

/**
 * 创建扩图任务
 */
const createTask = async () => {
  if (!props.picture?.id) {
    return
  }
  const res = await pictureControllerCreatePictureOutPaintingTask({
    pictureId: props.picture.id,
    // 可以根据需要设置扩图参数
    parameters: {
      x_scale: 2,
      y_scale: 2,
    },
  })
  const createdTaskId = res.data.data?.output?.taskId
  if (res.data.code === 0 && createdTaskId) {
    message.success('创建任务成功，请耐心等待，不要退出界面')
    taskId.value = createdTaskId
    // 开启轮询
    startPolling()
  } else {
    message.error('创建任务失败，' + res.data.message)
  }
}
//轮询定时器
let pollingTimer: ReturnType<typeof setInterval> | null = null

//清理轮询定时器
const clearPolling=() =>{
  if(pollingTimer){
    clearInterval(pollingTimer)
    pollingTimer = null
  }
  taskId.value = undefined
}
//轮询
const startPolling = () => {
  const currentTaskId = taskId.value
  if(!currentTaskId){
    return
  }
  if (pollingTimer) {
    clearInterval(pollingTimer)
  }
  pollingTimer = setInterval( async () => {
    try {
      const res = await pictureControllerGetPictureOutPaintingTask({
        taskId: currentTaskId,
      })
      if (taskId.value !== currentTaskId) {
        return
      }
      if (res.data.code === 0 && res.data.data) {
        const taskResult = res.data.data.output
        if (taskResult?.taskStatus === 'SUCCEEDED') {
          if (taskResult.outputImageUrl) {
            message.success('扩图任务执行成功')
            resultImageUrl.value = taskResult.outputImageUrl
          } else {
            message.error('扩图结果缺少图片地址')
          }
          //清理轮询
          clearPolling()
        } else if (taskResult?.taskStatus === 'FAILED') {
          message.error('扩图任务执行失败')
          //清理轮询
          clearPolling()
        }
      }
    } catch (error) {
      console.error('扩图任务轮询失败', error)
      message.error('轮询失败，' + (error instanceof Error ? error.message : '未知错误'))
      //清理轮询
      clearPolling()
    }
  },3000)
}

//清除定时器，避免内存泄露
onUnmounted(()=>{
  clearPolling()
})

const uploadLoading = ref<boolean>(false)

const handleUpload = async () => {
  uploadLoading.value = true
  try {
    const params: API.PictureUploadRequest = {
      fileUrl: resultImageUrl.value,
      spaceId: props.spaceId as unknown as number,
    }
    if (props.picture) {
      params.id = props.picture.id
    }
    const res = await pictureControllerUploadPictureByUrl(params)
    if (res.data.code === 0 && res.data.data) {
      message.success('图片上传成功')
      // 将上传成功的图片信息传递给父组件
      props.onSuccess?.(res.data.data)
      // 关闭弹窗
      closeModal()
    } else {
      message.error('图片上传失败，' + res.data.message)
    }
  } catch (error) {
    message.error('图片上传失败')
  } finally {
    uploadLoading.value = false
  }
}
</script>

<style>
.image-cropper-actions {
  text-align: center;
}
</style>
