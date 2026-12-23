<template>
  <a-modal
    class="image-cropper"
    v-model:visible="visible"
    title="编辑图片"
    :footer="false"
    @cancel="closeModal"
  >
    <!-- 图片裁切操作  具体组件作用见yue-cropper -->
    <vue-cropper
      ref="cropperRef"
      :img="imageUrl"
      :autoCrop="true"
      :fixedBox="!canEdit"
      :centerBox="true"
      :canMoveBox="canEdit"
      :canMove="canEdit"
      :canScale="canEdit"
      :info="true"
      outputType="png"
    />
    <div style="margin-bottom: 16px" />

    <div style="margin-bottom: 16px" />
    <!-- 图片协同编辑操作 -->
    <div class="image-edit-actions" v-if="isTeamSpace">
      <a-space>
        <strong>协作编辑</strong>
        <a-tag
          :color="
            connectionStatus === 'connected'
              ? 'success'
              : connectionStatus === 'connecting'
                ? 'processing'
                : 'error'
          "
        >
          {{ connectionStatusText }}
        </a-tag>
        <a-button v-if="editingUser" disabled>{{ editingUser?.userName }} 正在编辑</a-button>
        <a-button
          type="primary"
          ghost
          :disabled="!canEnterEdit"
          :loading="enteringEdit"
          @click="enterEdit"
        >
          进入编辑
        </a-button>
        <a-button
          v-if="canExitEdit"
          :loading="exitingEdit"
          :disabled="exitingEdit || loading"
          @click="exitEdit"
          danger
          ghost
          >退出编辑</a-button
        >
      </a-space>
    </div>
    <!-- 图片操作 -->
    <div class="image-cropper-actions">
      <a-space>
        <a-button @click="rotateLeft" :disabled="!canEdit">向左旋转</a-button>
        <a-button @click="rotateRight" :disabled="!canEdit">向右旋转</a-button>
        <a-button @click="changeScale(1)" :disabled="!canEdit">放大</a-button>
        <a-button @click="changeScale(-1)" :disabled="!canEdit">缩小</a-button>
        <a-button type="primary" :loading="loading" @click="handleConfirm" :disabled="!canEdit"
          >确认</a-button
        >
      </a-space>
    </div>
  </a-modal>
</template>

<script setup lang="ts">
import { computed, onUnmounted, ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import { uploadPictureFile } from '@/service/pictureUpload.ts'
import { useLoginUserStore } from '@/stores/useLoginUserStore.ts'
import PictureEditWebSocket from '@/utils/pictureEditWebSocket.ts'
import { PICTURE_EDIT_ACTION_ENUM, PICTURE_EDIT_MESSAGE_TYPE_ENUM } from '@/constants/picture.ts'
import { SPACE_TYPE_ENUM } from '@/constants/space.ts'

//父组件传递图片Url
interface Props {
  imageUrl?: string
  picture?: API.PictureVO
  spaceId?: string | number
  space?: API.SpaceVO
  onSuccess?: (newPicture: API.PictureVO) => void
}

const props = defineProps<Props>()

//是否为团队空间
const isTeamSpace = computed(() => {
  return Number(props.space?.spaceType) === SPACE_TYPE_ENUM.TEAM
})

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

// 编辑器组件的引用
const cropperRef = ref()

// 向左旋转
const rotateLeft = () => {
  if (!canEdit.value) return
  cropperRef.value?.rotateLeft()
  editAction(PICTURE_EDIT_ACTION_ENUM.ROTATE_LEFT)
}

// 向右旋转
const rotateRight = () => {
  if (!canEdit.value) return
  cropperRef.value?.rotateRight()
  editAction(PICTURE_EDIT_ACTION_ENUM.ROTATE_RIGHT)
}

// 缩放
const changeScale = (num: number) => {
  if (!canEdit.value) return
  cropperRef.value?.changeScale(num)
  if (num > 0) {
    editAction(PICTURE_EDIT_ACTION_ENUM.ZOOM_IN)
  } else {
    editAction(PICTURE_EDIT_ACTION_ENUM.ZOOM_OUT)
  }
}

const loading = ref(false)

// 确认裁剪
const handleConfirm = () => {
  if (!canEdit.value || loading.value) return
  cropperRef.value?.getCropBlob((blob: Blob) => {
    // blob 为已裁切的文件
    const fileName = (props.picture?.name || 'image') + '.png'
    const file = new File([blob], fileName, { type: blob.type })
    //上传图片
    void handleUpload(file)
  })
}
const handleUpload = async (file: File) => {
  if (!canEdit.value || loading.value) return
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
      closeModal()
    } else {
      const errorMessage = res.data.message ?? '未知错误'
      message.error('图片上传失败' + errorMessage)
    }
  } catch (error) {
    console.error(error)
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error('图片上传失败' + errorMessage)
  } finally {
    loading.value = false
  }
}

interface PictureEditMessage {
  message?: string
  user?: API.UserVO
  editAction?: string
}

type ConnectionStatus = 'connecting' | 'connected' | 'disconnected'

// 实时编辑
const loginUserStore = useLoginUserStore()
const editingUser = ref<API.UserVO>()
const enteringEdit = ref(false)
const exitingEdit = ref(false)
const editStateReady = ref(false)
const connectionStatus = ref<ConnectionStatus>('disconnected')
const isCurrentEditingUser = computed(() => {
  const editingUserId = editingUser.value?.id
  const loginUserId = loginUserStore.loginUser.id
  return (
    editingUserId !== undefined &&
    loginUserId !== undefined &&
    String(editingUserId) === String(loginUserId)
  )
})
const connectionStatusText = computed(() => {
  if (connectionStatus.value === 'connected')
    return editStateReady.value ? '协作已连接' : '正在同步编辑状态'
  if (connectionStatus.value === 'connecting') return '协作连接中'
  return '协作未连接'
})
const canEnterEdit = computed(
  () =>
    connectionStatus.value === 'connected' &&
    editStateReady.value &&
    !editingUser.value &&
    !enteringEdit.value,
)
const canExitEdit = computed(
  () => connectionStatus.value === 'connected' && isCurrentEditingUser.value,
)
const canEdit = computed(() => !isTeamSpace.value || (canExitEdit.value && !exitingEdit.value))

let websocket: PictureEditWebSocket | null = null

const disconnectWebsocket = () => {
  const currentWebsocket = websocket
  websocket = null
  currentWebsocket?.disconnect()
  connectionStatus.value = 'disconnected'
  editingUser.value = undefined
  enteringEdit.value = false
  exitingEdit.value = false
  editStateReady.value = false
}

// 远端操作只更新本地画布，不能再次广播，否则多个客户端之间会形成消息回环。
const applyRemoteEditAction = (action?: string) => {
  switch (action) {
    case PICTURE_EDIT_ACTION_ENUM.ROTATE_LEFT:
      cropperRef.value?.rotateLeft()
      break
    case PICTURE_EDIT_ACTION_ENUM.ROTATE_RIGHT:
      cropperRef.value?.rotateRight()
      break
    case PICTURE_EDIT_ACTION_ENUM.ZOOM_IN:
      cropperRef.value?.changeScale(1)
      break
    case PICTURE_EDIT_ACTION_ENUM.ZOOM_OUT:
      cropperRef.value?.changeScale(-1)
      break
  }
}

const initWebsocket = () => {
  const pictureId = props.picture?.id
  if (!pictureId || !visible.value || !isTeamSpace.value) return

  disconnectWebsocket()
  if (loginUserStore.loginUser.id == null) {
    message.warning('请先登录后使用协作编辑')
    return
  }
  const currentWebsocket = new PictureEditWebSocket(pictureId)
  websocket = currentWebsocket
  connectionStatus.value = 'connecting'

  currentWebsocket.on('open', () => {
    if (websocket !== currentWebsocket) return
    connectionStatus.value = 'connected'
  })
  currentWebsocket.on('close', () => {
    if (websocket !== currentWebsocket) return
    connectionStatus.value = 'disconnected'
    editingUser.value = undefined
    enteringEdit.value = false
    exitingEdit.value = false
    editStateReady.value = false
  })
  currentWebsocket.on('error', () => {
    if (websocket !== currentWebsocket) return
    connectionStatus.value = 'disconnected'
    enteringEdit.value = false
    exitingEdit.value = false
    editingUser.value = undefined
    editStateReady.value = false
    message.error('协作编辑连接失败，请稍后重试')
  })
  currentWebsocket.on(PICTURE_EDIT_MESSAGE_TYPE_ENUM.EDIT_STATE, (data) => {
    if (websocket !== currentWebsocket) return
    const msg = data as PictureEditMessage
    editingUser.value = msg.user ?? undefined
    enteringEdit.value = false
    exitingEdit.value = false
    editStateReady.value = true
  })
  currentWebsocket.on(PICTURE_EDIT_MESSAGE_TYPE_ENUM.INFO, (data) => {
    if (websocket !== currentWebsocket) return
    const msg = data as PictureEditMessage
    // INFO.user 是通知涉及的用户（例如刚连接的成员），不是编辑锁的持有者。
    // 普通通知不能授予、抢占或恢复编辑权。
    if (msg.message) message.info(msg.message)
  })
  currentWebsocket.on(PICTURE_EDIT_MESSAGE_TYPE_ENUM.ERROR, (data) => {
    if (websocket !== currentWebsocket) return
    const msg = data as PictureEditMessage
    enteringEdit.value = false
    exitingEdit.value = false
    message.error(msg.message || '协作编辑操作失败')
  })
  currentWebsocket.on(PICTURE_EDIT_MESSAGE_TYPE_ENUM.ENTER_EDIT, (data) => {
    if (websocket !== currentWebsocket) return
    const msg = data as PictureEditMessage
    enteringEdit.value = false
    exitingEdit.value = false
    editingUser.value = msg.user
    if (msg.message) message.info(msg.message)
  })
  currentWebsocket.on(PICTURE_EDIT_MESSAGE_TYPE_ENUM.EDIT_ACTION, (data) => {
    if (websocket !== currentWebsocket) return
    const msg = data as PictureEditMessage
    // 本地已应用的操作若由服务器回送，不重复执行。
    if (msg.user?.id != null && String(msg.user.id) === String(loginUserStore.loginUser.id)) return
    applyRemoteEditAction(msg.editAction)
  })
  currentWebsocket.on(PICTURE_EDIT_MESSAGE_TYPE_ENUM.EXIT_EDIT, (data) => {
    if (websocket !== currentWebsocket) return
    const msg = data as PictureEditMessage
    enteringEdit.value = false
    exitingEdit.value = false
    editingUser.value = undefined
    if (msg.message) message.info(msg.message)
  })

  currentWebsocket.connect()
}

watch(
  [isTeamSpace, visible, () => props.picture?.id],
  ([teamSpace, modalVisible, pictureId]) => {
    if (teamSpace && modalVisible && pictureId) {
      initWebsocket()
    } else {
      disconnectWebsocket()
    }
  },
  { immediate: true },
)

onUnmounted(disconnectWebsocket)

const enterEdit = () => {
  if (!canEnterEdit.value) return
  enteringEdit.value = true
  const sent = websocket?.sendMessage({
    type: PICTURE_EDIT_MESSAGE_TYPE_ENUM.ENTER_EDIT,
  })
  if (!sent) {
    enteringEdit.value = false
    message.warning('协作连接尚未建立，请稍后重试')
    return
  }
}

const exitEdit = () => {
  if (!canExitEdit.value || exitingEdit.value || loading.value) return
  exitingEdit.value = true
  if (
    !websocket?.sendMessage({
      type: PICTURE_EDIT_MESSAGE_TYPE_ENUM.EXIT_EDIT,
    })
  ) {
    exitingEdit.value = false
    message.warning('协作连接已断开')
  }
}

const editAction = (action: string) => {
  if (isTeamSpace.value && canEdit.value) {
    websocket?.sendMessage({
      type: PICTURE_EDIT_MESSAGE_TYPE_ENUM.EDIT_ACTION,
      editAction: action,
    })
  }
}
</script>

<style>
.image-cropper {
  text-align: center;
}

.image-cropper .vue-cropper {
  height: 400px;
}
</style>
