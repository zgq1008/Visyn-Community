<template>
  <div id="pictureDetailPage">
    <a-skeleton v-if="loading" active :paragraph="{ rows: 10 }" />

    <a-result v-else-if="loadError" status="error" title="图片加载失败" :sub-title="loadError">
      <template #extra>
        <a-button type="primary" @click="fetchPictureDetail">重新加载</a-button>
        <a-button @click="router.push('/')">返回首页</a-button>
      </template>
    </a-result>

    <a-row v-else :gutter="[20, 20]">
      <a-col :span="24">
        <a-button class="return-button" @click="returnToGallery">
          <template #icon><ArrowLeftOutlined /></template>
          {{ returnButtonText }}
        </a-button>
      </a-col>

      <a-col :xs="24" :lg="17">
        <a-card title="图片预览" :bordered="false" class="preview-card">
          <a-empty v-if="!picture.url" description="暂无图片" />
          <a-image
            v-else
            class="picture-preview"
            :src="picture.url"
            :alt="picture.name || '图片预览'"
          />
        </a-card>
      </a-col>

      <a-col :xs="24" :lg="7">
        <a-card title="图片信息" :bordered="false">
          <a-descriptions :column="1" size="small">
            <a-descriptions-item label="作者">
              <a-space>
                <a-avatar :size="24" :src="picture.user?.userAvatar">
                  {{ picture.user?.userName?.slice(0, 1) || '用' }}
                </a-avatar>
                <span>{{ picture.user?.userName || '未知用户' }}</span>
              </a-space>
            </a-descriptions-item>
            <a-descriptions-item label="名称">
              {{ picture.name || '未命名' }}
            </a-descriptions-item>
            <a-descriptions-item label="简介">
              {{ picture.introduction || '-' }}
            </a-descriptions-item>
            <a-descriptions-item label="分类">
              <a-tag color="green">{{ picture.category || '默认' }}</a-tag>
            </a-descriptions-item>
            <a-descriptions-item label="标签">
              <a-space v-if="picture.tags?.length" :size="[4, 4]" wrap>
                <a-tag v-for="tag in picture.tags" :key="tag">{{ tag }}</a-tag>
              </a-space>
              <span v-else>-</span>
            </a-descriptions-item>
            <a-descriptions-item label="格式">
              {{ picture.picFormat?.toUpperCase() || '-' }}
            </a-descriptions-item>
            <a-descriptions-item label="宽度">
              {{ picture.picWidth ?? '-' }}
            </a-descriptions-item>
            <a-descriptions-item label="高度">
              {{ picture.picHeight ?? '-' }}
            </a-descriptions-item>
            <a-descriptions-item label="宽高比">
              {{ picture.picScale ?? '-' }}
            </a-descriptions-item>
            <a-descriptions-item label="大小">
              {{ formatSize(picture.picSize) }}
            </a-descriptions-item>
            <a-descriptions-item label="主色调">
              <a-space>
                {{ picture.picColor ?? '-' }}
                <div
                  v-if="picture.picColor"
                  :style="{
                    width: '16px',
                    height: '16px',
                    backgroundColor: toHexColor(picture.picColor),
                  }"
                />
              </a-space>
            </a-descriptions-item>
          </a-descriptions>

          <a-divider />

          <div class="resource-actions">
            <div class="section-label">资源操作</div>
            <a-space :size="[8, 8]" wrap>
              <a-button type="primary" :disabled="!picture.url" @click="doDownload">
                <template #icon><DownloadOutlined /></template>
                免费下载
              </a-button>

              <a-button type="primary" ghost @click="doShare">
                <template #icon><share-alt-outlined /></template>
                分享
              </a-button>

              <a-button v-if="canEdit" @click="doEdit">
                <template #icon><EditOutlined /></template>
                编辑
              </a-button>

              <a-popconfirm
                v-if="canDelete"
                title="确定要删除这张图片吗？"
                description="删除后将无法恢复，请谨慎操作。"
                ok-text="确定删除"
                cancel-text="取消"
                :ok-button-props="{ danger: true, loading: deleting }"
                @confirm="doDelete"
              >
                <a-button danger>
                  <template #icon><DeleteOutlined /></template>
                  删除
                </a-button>
              </a-popconfirm>
            </a-space>
          </div>
        </a-card>
        <share-modal ref="shareModalRef" :link="shareLink" />

        <a-card v-if="isAdmin" :bordered="false" class="review-card">
          <template #title>
            <a-space>
              <SafetyCertificateOutlined class="review-title-icon" />
              图片审核
            </a-space>
          </template>
          <template #extra>
            <a-tag :color="getReviewStatusColor(reviewPicture.reviewStatus)">
              {{ currentReviewStatusText }}
            </a-tag>
          </template>

          <a-spin :spinning="reviewLoading">
            <a-alert
              v-if="reviewLoadError"
              type="error"
              :message="reviewLoadError"
              show-icon
              class="review-load-error"
            />

            <a-descriptions v-else :column="1" size="small" class="review-descriptions">
              <a-descriptions-item label="审核意见">
                {{ reviewPicture.reviewMessage || '-' }}
              </a-descriptions-item>
              <a-descriptions-item label="审核人">
                {{ reviewPicture.reviewerId ?? '-' }}
              </a-descriptions-item>
              <a-descriptions-item label="审核时间">
                {{ formatTime(reviewPicture.reviewTime) }}
              </a-descriptions-item>
            </a-descriptions>

            <div class="review-decision-zone">
              <div class="section-label">审核决策</div>
              <a-space :size="8" wrap>
                <a-button
                  v-if="reviewPicture.reviewStatus !== PIC_REVIEW_STATUS_ENUM.PASS"
                  class="pass-review-button"
                  :disabled="reviewLoading || Boolean(reviewLoadError)"
                  @click="openReviewModal(PIC_REVIEW_STATUS_ENUM.PASS)"
                >
                  <template #icon><CheckCircleOutlined /></template>
                  通过审核
                </a-button>
                <a-button
                  v-if="reviewPicture.reviewStatus !== PIC_REVIEW_STATUS_ENUM.REJECT"
                  danger
                  class="reject-review-button"
                  :disabled="reviewLoading || Boolean(reviewLoadError)"
                  @click="openReviewModal(PIC_REVIEW_STATUS_ENUM.REJECT)"
                >
                  <template #icon><CloseCircleOutlined /></template>
                  拒绝通过
                </a-button>
              </a-space>
            </div>
          </a-spin>
        </a-card>
      </a-col>
    </a-row>

    <a-modal
      v-model:open="reviewModalOpen"
      :title="reviewModalTitle"
      ok-text="确认提交"
      cancel-text="取消"
      :confirm-loading="reviewSubmitting"
      :ok-button-props="{ danger: reviewForm.reviewStatus === PIC_REVIEW_STATUS_ENUM.REJECT }"
      @ok="submitReview"
      @cancel="resetReviewModal"
    >
      <a-alert
        :type="reviewForm.reviewStatus === PIC_REVIEW_STATUS_ENUM.PASS ? 'success' : 'warning'"
        :message="`图片：${picture.name || picture.id || '-'}`"
        show-icon
        class="review-modal-alert"
      />
      <a-form layout="vertical" :model="reviewForm">
        <a-form-item
          label="审核意见"
          :required="reviewForm.reviewStatus === PIC_REVIEW_STATUS_ENUM.REJECT"
        >
          <a-textarea
            v-model:value="reviewForm.reviewMessage"
            :placeholder="reviewMessagePlaceholder"
            :rows="4"
            :maxlength="200"
            show-count
          />
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ArrowLeftOutlined,
  CheckCircleOutlined,
  CloseCircleOutlined,
  DeleteOutlined,
  DownloadOutlined,
  EditOutlined,
  SafetyCertificateOutlined,
  ShareAltOutlined,
} from '@ant-design/icons-vue'
import { message } from 'ant-design-vue'
import dayjs from 'dayjs'
import ACCESS_ENUM from '@/access/accessEnum'
import {
  pictureControllerDeletePicture,
  pictureControllerDoPictureReview,
  pictureControllerGetPictureById,
  pictureControllerGetPictureVoById,
} from '@/service/api/pictureController'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import { downloadImage, formatSize, getPictureFileName, toHexColor } from '@/utils'
import { PIC_REVIEW_STATUS_ENUM, PIC_REVIEW_STATUS_MAP } from '@/constants/picture'
import ShareModal from '@/components/ShareModal.vue'
import { SPACE_PERMISSION_ENUM } from '@/constants/space'

const props = defineProps<{
  id: string
}>()

const router = useRouter()
const route = useRoute()
const loginUserStore = useLoginUserStore()
const picture = ref<API.PictureVO>({})
const loading = ref(true)
const deleting = ref(false)
const loadError = ref('')
const reviewPicture = ref<API.Picture>({})
const reviewLoading = ref(false)
const reviewLoadError = ref('')
const reviewModalOpen = ref(false)
const reviewSubmitting = ref(false)
const reviewForm = reactive<API.PictureReviewRequest>({
  reviewStatus: PIC_REVIEW_STATUS_ENUM.PASS,
  reviewMessage: '',
})

const isAdmin = computed(() => loginUserStore.loginUser.userRole === ACCESS_ENUM.ADMIN)

const pictureSpaceId = computed(() => {
  if (picture.value.spaceId !== undefined && picture.value.spaceId !== null) {
    return picture.value.spaceId
  }

  return Array.isArray(route.query.spaceId) ? route.query.spaceId[0] : route.query.spaceId
})

const isSpacePicture = computed(
  () => pictureSpaceId.value !== undefined && pictureSpaceId.value !== null,
)

const returnButtonText = computed(() => (isSpacePicture.value ? '返回我的空间' : '返回公共图库'))

const returnToGallery = (): void => {
  void router.push(isSpacePicture.value ? `/space/${pictureSpaceId.value}` : '/')
}

const currentReviewStatusText = computed(
  () => PIC_REVIEW_STATUS_MAP[reviewPicture.value.reviewStatus ?? PIC_REVIEW_STATUS_ENUM.REVIEWING],
)

const reviewModalTitle = computed(() =>
  reviewForm.reviewStatus === PIC_REVIEW_STATUS_ENUM.PASS ? '通过图片审核' : '拒绝图片审核',
)

const reviewMessagePlaceholder = computed(() =>
  reviewForm.reviewStatus === PIC_REVIEW_STATUS_ENUM.PASS
    ? '可填写通过说明（选填）'
    : '请填写拒绝原因',
)

// 通用权限检查函数
const createPermissionChecker = (permission: string) => {
  return computed(() => (picture.value.permissionList ?? []).includes(permission))
}

const canEdit = createPermissionChecker(SPACE_PERMISSION_ENUM.PICTURE_EDIT)
const canDelete = createPermissionChecker(SPACE_PERMISSION_ENUM.PICTURE_DELETE)

const formatTime = (time?: string): string => {
  return time ? dayjs(time).format('YYYY-MM-DD HH:mm:ss') : '-'
}

const getReviewStatusColor = (reviewStatus?: number): string => {
  if (reviewStatus === PIC_REVIEW_STATUS_ENUM.PASS) {
    return 'success'
  }
  if (reviewStatus === PIC_REVIEW_STATUS_ENUM.REJECT) {
    return 'error'
  }
  return 'processing'
}

const fetchReviewDetail = async (): Promise<void> => {
  if (!isAdmin.value || !props.id) {
    return
  }

  reviewLoading.value = true
  reviewLoadError.value = ''
  try {
    const params = { id: props.id } as unknown as API.PictureControllerGetPictureByIdParams
    const res = await pictureControllerGetPictureById(params)
    if (res.data.code === 0 && res.data.data) {
      reviewPicture.value = res.data.data
      return
    }

    reviewLoadError.value = res.data.message || '获取审核信息失败'
  } catch (error) {
    reviewLoadError.value = error instanceof Error ? error.message : '获取审核信息失败'
  } finally {
    reviewLoading.value = false
  }
}

const fetchPictureDetail = async (): Promise<void> => {
  if (!props.id) {
    loadError.value = '图片 ID 无效'
    loading.value = false
    return
  }

  loading.value = true
  loadError.value = ''

  try {
    const params = { id: props.id } as unknown as API.PictureControllerGetPictureVOByIdParams
    const res = await pictureControllerGetPictureVoById(params)

    if (res.data.code === 0 && res.data.data) {
      picture.value = res.data.data
      await fetchReviewDetail()
      return
    }

    loadError.value = res.data.message || '未找到图片'
  } catch (error) {
    loadError.value = error instanceof Error ? error.message : '网络异常，请稍后重试'
  } finally {
    loading.value = false
  }
}

const openReviewModal = (reviewStatus: number): void => {
  const pictureId = reviewPicture.value.id ?? picture.value.id
  if (!pictureId) {
    message.error('图片 ID 无效')
    return
  }

  reviewForm.id = pictureId
  reviewForm.reviewStatus = reviewStatus
  reviewForm.reviewMessage = reviewStatus === PIC_REVIEW_STATUS_ENUM.PASS ? '管理员审核通过' : ''
  reviewModalOpen.value = true
}

const resetReviewModal = (): void => {
  reviewModalOpen.value = false
  reviewForm.id = undefined
  reviewForm.reviewStatus = PIC_REVIEW_STATUS_ENUM.PASS
  reviewForm.reviewMessage = ''
}

const submitReview = async (): Promise<void> => {
  if (!reviewForm.id || reviewForm.reviewStatus === undefined) {
    message.error('审核参数不完整')
    return
  }

  const reviewMessage = reviewForm.reviewMessage?.trim()
  if (reviewForm.reviewStatus === PIC_REVIEW_STATUS_ENUM.REJECT && !reviewMessage) {
    message.warning('请填写拒绝原因')
    return
  }

  reviewSubmitting.value = true
  try {
    const res = await pictureControllerDoPictureReview({
      id: reviewForm.id,
      reviewStatus: reviewForm.reviewStatus,
      reviewMessage:
        reviewMessage ||
        (reviewForm.reviewStatus === PIC_REVIEW_STATUS_ENUM.PASS ? '管理员审核通过' : ''),
    })

    if (res.data.code === 0 && res.data.data) {
      message.success('审核操作成功')
      resetReviewModal()
      await fetchReviewDetail()
      return
    }

    message.error(`审核操作失败：${res.data.message || '未知错误'}`)
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error(`审核操作失败：${errorMessage}`)
  } finally {
    reviewSubmitting.value = false
  }
}

const doDownload = (): void => {
  if (!picture.value.url) {
    message.warning('图片地址不存在')
    return
  }

  downloadImage(picture.value.url, getPictureFileName(picture.value.name, picture.value.url))
}

const doEdit = (): void => {
  if (!picture.value.id) {
    return
  }

  void router.push({
    path: '/add_picture',
    query: {
      id: String(picture.value.id),
      spaceId:
        picture.value.spaceId !== undefined && picture.value.spaceId !== null
          ? String(picture.value.spaceId)
          : undefined,
    },
  })
}

const doDelete = async (): Promise<void> => {
  if (!picture.value.id) {
    message.error('图片 ID 无效')
    return
  }

  deleting.value = true
  try {
    const res = await pictureControllerDeletePicture({ id: picture.value.id })
    if (res.data.code === 0 && res.data.data) {
      message.success('删除成功')
      await router.replace(isSpacePicture.value ? `/space/${pictureSpaceId.value}` : '/')
      return
    }

    message.error(`删除失败：${res.data.message || '未知错误'}`)
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error(`删除失败：${errorMessage}`)
  } finally {
    deleting.value = false
  }
}

watch(() => props.id, fetchPictureDetail, { immediate: true })

// 分享弹窗引用
const shareModalRef = ref()
// 分享链接
const shareLink = ref('')

// 分享
const doShare = () => {
  const id = picture.value.id

  if (id === undefined || id === null) {
    message.error('图片 ID 无效')
    return
  }

  shareLink.value = `${window.location.origin}/picture/${id}`
  shareModalRef.value?.openModal()
}
</script>

<style scoped>
#pictureDetailPage {
  width: 100%;
  max-width: 1440px;
  margin: 0 auto;
}

.return-button {
  margin-bottom: 4px;
}

.preview-card {
  height: 100%;
}

.picture-preview {
  display: block;
  max-width: 100%;
  max-height: 680px;
  margin: 0 auto;
  object-fit: contain;
}

.resource-actions {
  padding: 12px;
  background: #f5f8ff;
  border: 1px solid #d6e4ff;
  border-radius: 8px;
}

.section-label {
  margin-bottom: 10px;
  color: #8c8c8c;
  font-size: 12px;
  font-weight: 500;
  letter-spacing: 0.08em;
}

.review-card {
  margin-top: 20px;
  overflow: hidden;
  border-top: 3px solid #faad14;
}

.review-title-icon {
  color: #faad14;
}

.review-descriptions {
  margin-bottom: 12px;
}

.review-decision-zone {
  padding: 14px;
  margin-top: 10px;
  background: #fffbe6;
  border: 1px solid #ffe58f;
  border-radius: 8px;
}

.pass-review-button {
  color: #389e0d;
  background: #f6ffed;
  border-color: #b7eb8f;
}

.pass-review-button:hover,
.pass-review-button:focus {
  color: #52c41a;
  background: #f6ffed;
  border-color: #52c41a;
}

.reject-review-button {
  background: #fff2f0;
}

.review-load-error,
.review-modal-alert {
  margin-bottom: 18px;
}

:deep(.preview-card .ant-card-body) {
  display: flex;
  min-height: 360px;
  align-items: center;
  justify-content: center;
  background: #f5f5f5;
}

:deep(.picture-preview .ant-image-img) {
  max-height: 680px;
  object-fit: contain;
}
</style>
