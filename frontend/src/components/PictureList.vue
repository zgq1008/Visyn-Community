<template>
  <div class="picture-list">
    <!-- 图片列表 -->
    <a-list
      :grid="{ gutter: 16, xs: 1, sm: 2, md: 3, lg: 4, xl: 5, xxl: 6 }"
      :data-source="dataList"
      :loading="loading"
    >
      <template #renderItem="{ item: picture }">
        <a-list-item style="padding: 0">
          <!-- 单张图片 -->
          <a-card hoverable @click="doClickPicture(picture)">
            <template #cover>
              <img
                style="height: 180px; object-fit: cover"
                :alt="picture.name"
                :src="picture.thumbnailUrl ?? picture.url"
                loading="lazy"
              />
            </template>

            <a-card-meta :title="picture.name">
              <template #description>
                <a-flex>
                  <a-tag color="green">
                    {{ picture.category ?? '默认' }}
                  </a-tag>
                  <a-tag v-for="tag in picture.tags" :key="tag">
                    {{ tag }}
                  </a-tag>
                </a-flex>
              </template>
            </a-card-meta>

            <template v-if="showOp" #actions>
              <share-alt-outlined @click="doShare(picture, $event)" />
              <search-outlined @click="doSearch(picture, $event)" />
              <edit-outlined v-if="canEdit" @click="doEdit(picture, $event)" />
              <delete-outlined v-if="canDelete" @click="doDelete(picture, $event)" />
            </template>
          </a-card>
        </a-list-item>
      </template>
    </a-list>
  </div>
  <share-modal ref="shareModalRef" :link="shareLink" />
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'
import { pictureControllerDeletePicture } from '@/service/api/pictureController.ts'
import { message } from 'ant-design-vue'
import {
  SearchOutlined,
  EditOutlined,
  DeleteOutlined,
  ShareAltOutlined,
} from '@ant-design/icons-vue'
import ShareModal from '@/components/ShareModal.vue'
import { ref } from 'vue'

interface Props {
  dataList?: API.PictureVO[]
  loading?: boolean
  showOp?: boolean
  onReload?: () => void | Promise<void>
  canEdit?: boolean
  canDelete?: boolean
}

const props = withDefaults(defineProps<Props>(), {
  dataList: () => [],
  loading: false,
  showOp: false,
  canEdit: false,
  canDelete: false,
})

const router = useRouter()

const doClickPicture = (picture: API.PictureVO) => {
  router.push({
    path: `/picture/${picture.id}`,
    query: {
      spaceId:
        picture.spaceId !== undefined && picture.spaceId !== null
          ? String(picture.spaceId)
          : undefined,
    },
  })
}

// 编辑
const doEdit = (picture: API.PictureVO, e: MouseEvent) => {
  e.stopPropagation()
  router.push({
    path: '/add_picture',
    query: {
      id: picture.id,
      spaceId: picture.spaceId,
    },
  })
}
//搜索
const doSearch = (picture: API.PictureVO, e: MouseEvent) => {
  e.stopPropagation()

  if (!picture.id) {
    message.error('图片 ID 无效')
    return
  }

  router.push({
    path: '/search_picture',
    query: {
      pictureId: String(picture.id),
    },
  })
}

// 删除
const doDelete = async (picture: API.PictureVO, e: MouseEvent): Promise<void> => {
  e.stopPropagation()
  const id = picture.id
  if (id === undefined || id === null) {
    message.error('图片 ID 无效')
    return
  }

  try {
    // 与管理员图片管理使用同一个删除接口；对象存储清理由后端在该接口内完成。
    const res = await pictureControllerDeletePicture({ id })
    if (res.data.code === 0 && res.data.data) {
      message.success('删除成功')
      await props.onReload?.()
      return
    }

    message.error(`删除失败：${res.data.message ?? '未知错误'}`)
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error(`删除失败：${errorMessage}`)
  }
}

// 分享弹窗引用
const shareModalRef = ref()
// 分享链接
const shareLink = ref('')

// 分享
const doShare = (picture: API.PictureVO, e: Event) => {
  //防止冒泡
  e.stopPropagation()
  shareLink.value = `${window.location.protocol}//${window.location.host}/picture/${picture.id}`
  if (shareModalRef.value) {
    shareModalRef.value.openModal()
  }
}
</script>

<style scoped>
#homePage {
  margin-top: 16px;
}

.search-bar {
  max-width: 520px;
  margin: 0 auto 16px;
}

.tag-bar {
  display: flex;
  align-items: flex-start;
  margin-bottom: 20px;
}

.tag-label {
  flex: none;
  margin-right: 8px;
  line-height: 24px;
}

.pagination-area {
  display: flex;
  justify-content: center;
  margin-top: 8px;
  padding: 22px 16px 6px;
  border-top: 1px solid #f0f0f0;
}

.pagination-area :deep(.ant-pagination) {
  display: flex;
  align-items: center;
  padding: 10px 14px;
  margin: 0;
  background: #fff;
  border: 1px solid #f0f0f0;
  border-radius: 12px;
  box-shadow: 0 4px 16px rgb(0 0 0 / 5%);
}

@media (max-width: 576px) {
  .pagination-area {
    padding-inline: 0;
  }

  .pagination-area :deep(.ant-pagination) {
    flex-wrap: wrap;
    justify-content: center;
    padding: 8px;
  }

  .pagination-area :deep(.ant-pagination-total-text) {
    width: 100%;
    margin-bottom: 8px;
    text-align: center;
  }
}
</style>
