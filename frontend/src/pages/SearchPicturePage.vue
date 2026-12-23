<template>
  <div id="searchPicturePage">
    <!-- 页面标题 -->
    <div class="page-header">
      <a-space>
        <a-button type="text" @click="router.back()">
          <template #icon>
            <ArrowLeftOutlined />
          </template>
          返回
        </a-button>

        <h2 class="page-title">相似图片</h2>

        <a-tag v-if="!loading" color="blue">
          {{ dataList.length }} 张
        </a-tag>
      </a-space>

      <a-button
        type="primary"
        :loading="loading"
        @click="searchPicture"
      >
        <template #icon>
          <ReloadOutlined />
        </template>
        重新搜索
      </a-button>
    </div>

    <!-- 相似图片列表 -->
    <a-list
      v-if="loading || dataList.length > 0"
      :grid="{
        gutter: 16,
        xs: 1,
        sm: 2,
        md: 3,
        lg: 4,
        xl: 5,
        xxl: 6,
      }"
      :data-source="dataList"
      :loading="loading"
    >
      <template #renderItem="{ item: imageUrl, index }">
        <a-list-item class="picture-list-item">
          <a-card
            class="picture-card"
            hoverable
            @click="openPicture(imageUrl)"
          >
            <template #cover>
              <img
                class="picture-image"
                :src="imageUrl"
                :alt="`相似图片 ${index + 1}`"
                loading="lazy"
              />
            </template>

            <a-card-meta :title="`相似图片 ${index + 1}`">
              <template #description>
                <div class="picture-source">
                  {{ getUrlHost(imageUrl) }}
                </div>
              </template>
            </a-card-meta>
          </a-card>
        </a-list-item>
      </template>
    </a-list>

    <!-- 空状态 -->
    <a-empty
      v-else
      class="empty-result"
      description="暂未找到相似图片"
    >
      <a-button type="primary" @click="searchPicture">
        重新搜索
      </a-button>
    </a-empty>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import {
  ArrowLeftOutlined,
  ReloadOutlined,
} from '@ant-design/icons-vue'
import { imageSearchControllerSearch } from '@/service/api/imageSearchController'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const dataList = ref<string[]>([])

/**
 * 获取路由中的图片 ID。
 * 雪花 ID 必须保留为字符串，不能使用 Number() 转换。
 */
const pictureId = computed<string>(() => {
  const value = route.query.pictureId

  if (Array.isArray(value)) {
    return value[0] ?? ''
  }

  return value ?? ''
})

/**
 * 搜索视觉相似图片。
 */
const searchPicture = async () => {
  if (!pictureId.value) {
    message.error('缺少图片 ID')
    return
  }

  loading.value = true
  dataList.value = []

  try {
    const res = await imageSearchControllerSearch({
      pictureId: pictureId.value,
    })

    if (res.data.code !== 0 || !res.data.data) {
      message.error(res.data.message ?? '搜索相似图片失败')
      return
    }

    const imageUrls =
      res.data.data.visuallySimilarImages ?? []

    // 过滤无效地址并去重
    dataList.value = Array.from(
      new Set(
        imageUrls.filter(
          (url): url is string =>
            typeof url === 'string' &&
            /^https?:\/\//i.test(url),
        ),
      ),
    )
  } catch (error) {
    console.error('搜索相似图片失败：', error)
    message.error('搜索相似图片失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

/**
 * 在新标签页打开相似图片来源。
 */
const openPicture = (imageUrl: string) => {
  const newWindow = window.open(
    imageUrl,
    '_blank',
    'noopener,noreferrer',
  )

  if (newWindow) {
    newWindow.opener = null
  }
}

/**
 * 获取图片地址对应的网站域名。
 */
const getUrlHost = (imageUrl: string) => {
  try {
    return new URL(imageUrl).hostname.replace(/^www\./, '')
  } catch {
    return '未知来源'
  }
}

/**
 * 路由图片 ID 改变时重新搜索。
 */
watch(
  pictureId,
  (id) => {
    if (id) {
      searchPicture()
    } else {
      dataList.value = []
      message.error('缺少图片 ID')
    }
  },
  {
    immediate: true,
  },
)
</script>

<style scoped>
#searchPicturePage {
  max-width: 1400px;
  min-height: 500px;
  margin: 0 auto;
  padding: 24px;
}

.page-header {
  margin-bottom: 24px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.page-title {
  margin: 0;
}

.picture-list-item {
  padding: 0;
}

.picture-card {
  overflow: hidden;
  border-radius: 10px;
}

.picture-image {
  width: 100%;
  height: 180px;
  display: block;
  object-fit: cover;
  background: #f5f5f5;
}

.picture-source {
  overflow: hidden;
  color: #8c8c8c;
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.empty-result {
  padding: 80px 0;
}

@media (max-width: 576px) {
  #searchPicturePage {
    padding: 16px;
  }

  .page-header {
    align-items: flex-start;
  }
}
</style>
