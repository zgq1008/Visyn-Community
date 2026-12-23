<template>
  <div id="addPicturePage">
    <div class="page-heading">
      <h2>{{ route.query.id ? '修改图片' : '创建图片' }}</h2>
      <p>{{ route.query.id ? '重新上传或修改图片信息' : '上传图片并完善图片信息' }}</p>
    </div>
    <a-alert v-if="spaceId" type="info" show-icon class="space-tip">
      <template #message>图片属于{{ isTeamSpace ? '团队空间' : '私有空间' }}</template>
      <template #description>
        保存空间：
        <router-link :to="`/space/${spaceId}`">
          {{ spaceName || '加载中...' }}
        </router-link>
      </template>
    </a-alert>
    <a-alert
      v-if="spaceLoadError"
      type="error"
      :message="spaceLoadError"
      show-icon
      class="space-tip"
    >
      <template #action>
        <a-button size="small" @click="fetchSpace">重试</a-button>
      </template>
    </a-alert>
    <!-- 选择图片上传方式 -->
    <a-tabs v-model:active-key="uploadType" class="upload-tabs">
      <a-tab-pane key="file" tab="文件上传">
        <PictureUpload :picture="picture" :space-id="spaceId" :on-success="handleUploadSuccess" />
      </a-tab-pane>
      <a-tab-pane key="url" tab="URL 上传" force-render>
        <UrlPictureUpload
          :picture="picture"
          :space-id="spaceId"
          :on-success="handleUploadSuccess"
        />
      </a-tab-pane>
    </a-tabs>
    <!-- 图片裁剪编辑 -->
    <div v-if="picture" class="edit-bar">
      <a-button
        :icon="h(EditOutlined)"
        :loading="spaceLoading"
        :disabled="Boolean(spaceId) && (!space || Boolean(spaceLoadError))"
        @click="doEditPicture"
      >
        编辑图片
      </a-button>
      <a-button type="primary" :icon="h(FullscreenOutlined)" @click="doImagePainting"
        >AI扩图</a-button
      >
      <!-- 图片裁切组件 -->
      <ImageCropper
        ref="imageCropperRef"
        :image-url="picture?.url"
        :picture="picture"
        :space="space"
        :space-id="spaceId"
        :onSuccess="onCropSuccess"
      />
      <ImageOutPainting
        ref="imageOutPaintingRef"
        :picture="picture"
        :space-id="spaceId"
        :onSuccess="onImageOutPaintingSuccess"
      />
    </div>

    <!-- 图片信息表单 -->
    <a-form
      v-if="picture"
      class="picture-form"
      name="pictureForm"
      layout="vertical"
      :model="pictureForm"
      @finish="handleSubmit"
    >
      <a-form-item name="name" label="名称">
        <a-input v-model:value="pictureForm.name" placeholder="输入名称" allow-clear />
      </a-form-item>
      <a-form-item name="introduction" label="简介">
        <a-textarea
          v-model:value="pictureForm.introduction"
          placeholder="输入简介"
          :auto-size="{ minRows: 2, maxRows: 5 }"
          allow-clear
        />
      </a-form-item>
      <a-form-item name="category" label="分类">
        <a-auto-complete
          v-model:value="pictureForm.category"
          placeholder="输入分类"
          :options="categoryOptions"
          allow-clear
        />
      </a-form-item>
      <a-form-item name="tags" label="标签">
        <a-select
          v-model:value="pictureForm.tags"
          mode="tags"
          placeholder="输入标签"
          :options="tagOptions"
          allow-clear
        />
      </a-form-item>
      <a-form-item>
        <a-button type="primary" html-type="submit" block>
          {{ route.query.id ? '保存修改' : '创建' }}
        </a-button>
      </a-form-item>
    </a-form>
  </div>
</template>

<script setup lang="ts">
import { computed, h, onMounted, reactive, ref, watch } from 'vue'
import PictureUpload from '@/components/PictureUpload.vue'
import UrlPictureUpload from '@/components/UrlPictureUpload.vue'
import {
  pictureControllerEditPicture,
  pictureControllerGetPictureVoById,
  pictureControllerListPictureTagCategory,
} from '@/service/api/pictureController'
import { message } from 'ant-design-vue'
import { useRoute, useRouter } from 'vue-router'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import ACCESS_ENUM from '@/access/accessEnum'
import { spaceControllerGetSpaceVoById } from '@/service/api/spaceController.ts'
import ImageCropper from '@/components/ImageCropper.vue'
import { EditOutlined, FullscreenOutlined } from '@ant-design/icons-vue'
import ImageOutPainting from '@/components/ImageOutPainting.vue'
import { SPACE_PERMISSION_ENUM, SPACE_TYPE_ENUM } from '@/constants/space'

const picture = ref<API.PictureVO>()
const pictureForm = reactive<API.PictureEditRequest>({})
const uploadType = ref<'file' | 'url'>('file')
/**
 * 页面跳转
 */
const router = useRouter()
const route = useRoute()
const loginUserStore = useLoginUserStore()

const spaceId = computed<string | number | undefined>(() => {
  const querySpaceId = Array.isArray(route.query.spaceId)
    ? route.query.spaceId[0]
    : route.query.spaceId

  return querySpaceId || picture.value?.spaceId
})

const space = ref<API.SpaceVO>()
const spaceLoading = ref(false)
const spaceLoadError = ref('')
const spaceName = computed(() => space.value?.spaceName || '')
const isTeamSpace = computed(() => Number(space.value?.spaceType) === SPACE_TYPE_ENUM.TEAM)
let spaceRequestSequence = 0

const fetchSpace = async () => {
  const currentSpaceId = spaceId.value
  const requestSequence = ++spaceRequestSequence
  space.value = undefined
  spaceLoadError.value = ''

  if (!currentSpaceId) {
    spaceLoading.value = false
    return
  }

  spaceLoading.value = true
  try {
    const res = await spaceControllerGetSpaceVoById({
      id: currentSpaceId as unknown as number,
    })
    if (requestSequence !== spaceRequestSequence) return

    if (res.data.code === 0 && res.data.data) {
      space.value = res.data.data
    } else {
      spaceLoadError.value = `空间信息加载失败：${res.data.message ?? '未知错误'}`
    }
  } catch (error) {
    if (requestSequence !== spaceRequestSequence) return
    const errorMessage = error instanceof Error ? error.message : String(error)
    spaceLoadError.value = `空间信息加载失败：${errorMessage}`
  } finally {
    if (requestSequence === spaceRequestSequence) {
      spaceLoading.value = false
    }
  }
}

watch(spaceId, () => void fetchSpace(), { immediate: true })

/**
 * 从子组件获取图片信息
 */
const handleUploadSuccess = (newPicture: API.PictureVO) => {
  picture.value = newPicture
  pictureForm.name = newPicture.name
}

/**
 * 提交表单
 */
const handleSubmit = async (values: API.PictureEditRequest) => {
  const pictureId = picture.value?.id
  if (!pictureId) {
    return
  }
  const res = await pictureControllerEditPicture({
    id: pictureId,
    ...values,
  })
  if (res.data.code === 0 && res.data.data) {
    message.success(route.query.id ? '修改成功' : '创建成功')
    router.push({
      path: `/picture/${pictureId}`,
      query: {
        spaceId:
          spaceId.value !== undefined && spaceId.value !== null ? String(spaceId.value) : undefined,
      },
    })
  } else {
    message.error(`${route.query.id ? '修改' : '创建'}失败：${res.data.message ?? '未知错误'}`)
  }
}
interface SelectOption {
  value: string
  label: string
}

const categoryOptions = ref<SelectOption[]>([])
const tagOptions = ref<SelectOption[]>([])

const getTagCategoryOptions = async () => {
  const res = await pictureControllerListPictureTagCategory()
  if (res.data.code === 0 && res.data.data) {
    tagOptions.value = (res.data.data.tagList ?? []).map((data) => ({
      value: data,
      label: data,
    }))
    categoryOptions.value = (res.data.data.categoryList ?? []).map((data) => ({
      value: data,
      label: data,
    }))
  } else {
    message.error('获取标签分类列表失败' + res.data.message)
  }
}

onMounted(() => {
  getTagCategoryOptions()
})

/**
 * 获取旧图片数据
 */
const getOldPicture = async (): Promise<void> => {
  const queryId = Array.isArray(route.query.id) ? route.query.id[0] : route.query.id

  if (!queryId) {
    return
  }

  try {
    // 雪花 ID 超出 JavaScript 安全整数范围，应保留字符串，
    // 不要使用 Number(queryId)
    const params = {
      id: queryId,
    } as unknown as API.PictureControllerGetPictureVOByIdParams

    const res = await pictureControllerGetPictureVoById(params)

    if (res.data.code === 0 && res.data.data) {
      const data = res.data.data

      const ownerId = data.userId ?? data.user?.id
      const isOwner =
        ownerId !== undefined && String(ownerId) === String(loginUserStore.loginUser.id)
      const isAdmin = loginUserStore.loginUser.userRole === ACCESS_ENUM.ADMIN
      const hasEditPermission = (data.permissionList ?? []).includes(
        SPACE_PERMISSION_ENUM.PICTURE_EDIT,
      )

      // 团队编辑者由后端返回的空间权限授权；作者和系统管理员作为兼容回退。
      if (!hasEditPermission && !isOwner && !isAdmin) {
        message.error('你没有权限编辑这张图片')
        await router.replace({ path: '/noAuth', query: { from: route.fullPath } })
        return
      }

      picture.value = data

      Object.assign(pictureForm, {
        name: data.name,
        introduction: data.introduction,
        tags: data.tags ?? [],
        category: data.category,
      })
    } else {
      message.error(`获取图片失败：${res.data.message ?? '未知错误'}`)
    }
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)

    message.error(`获取图片失败：${errorMessage}`)
  }
}

onMounted(() => {
  getOldPicture()
})

// 图片编辑弹窗引用
const imageCropperRef = ref()

// 编辑图片
const doEditPicture = () => {
  if (spaceId.value && spaceLoading.value) {
    message.info('正在加载空间信息，请稍后')
    return
  }
  if (spaceId.value && (!space.value || spaceLoadError.value)) {
    message.error(spaceLoadError.value || '无法确认空间类型，请重新加载')
    return
  }
  if (imageCropperRef.value) {
    imageCropperRef.value.openModal()
  }
}

// 编辑成功事件
const onCropSuccess = (newPicture: API.PictureVO) => {
  picture.value = newPicture
}

// AI 扩图弹窗引用
const imageOutPaintingRef = ref()

// AI 扩图
const doImagePainting = () => {
  if (imageOutPaintingRef.value) {
    imageOutPaintingRef.value.openModal()
  }
}

// 编辑成功事件
const onImageOutPaintingSuccess = (newPicture: API.PictureVO) => {
  picture.value = newPicture
}
</script>

<style scoped>
#addPicturePage {
  width: 100%;
  max-width: 720px;
  margin: 0 auto;
  padding: 8px 0 32px;
  box-sizing: border-box;
}

.page-heading {
  width: 100%;
  max-width: 560px;
  margin: 0 auto 20px;
}

.page-heading h2 {
  margin: 0 0 6px;
  font-size: 26px;
  line-height: 1.4;
}

.page-heading p {
  margin: 0;
  color: #8c8c8c;
  font-size: 14px;
}

.upload-tabs {
  width: 100%;
  max-width: 560px;
  margin: 0 auto 12px;
}

.space-tip {
  width: 100%;
  max-width: 560px;
  margin: 0 auto 18px;
  border-radius: 10px;
}

.picture-form {
  width: 100%;
  max-width: 560px;
  margin: 0 auto;
}

@media (max-width: 768px) {
  #addPicturePage {
    max-width: 100%;
    padding: 0 4px 24px;
  }
}
#addPicturePage .edit-bar {
  text-align: center;
  margin: 16px 0;
}
</style>
