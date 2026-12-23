<template>
  <div id="homePage">
    <div class="search-bar">
      <a-input-search
        v-model:value="searchParams.searchText"
        placeholder="从海量图片中搜索"
        enter-button="搜索"
        size="large"
        @search="doSearch"
      />
    </div>

    <a-tabs v-model:active-key="selectedCategory" @change="doSearch">
      <a-tab-pane key="all" tab="全部" />
      <a-tab-pane v-for="category in categoryList" :key="category" :tab="category" />
    </a-tabs>

    <div class="tag-bar">
      <span class="tag-label">标签：</span>
      <a-space :size="[0, 8]" wrap>
        <a-checkable-tag
          v-for="tag in tagList"
          :key="tag"
          :checked="selectedTags.includes(tag)"
          @change="doTagChange(tag, $event)"
        >
          {{ tag }}
        </a-checkable-tag>
      </a-space>
    </div>

    <PictureList :data-list="dataList" :loading="loading" />

    <div v-if="total > 0" class="pagination-area">
      <a-pagination
        :current="searchParams.current ?? 1"
        :page-size="searchParams.pageSize ?? 12"
        :total="total"
        :show-size-changer="true"
        :show-total="(count: number) => `共 ${count} 张图片`"
        @change="handlePageChange"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import { useRoute, useRouter, type LocationQueryValue } from 'vue-router'
import PictureList from '@/components/PictureList.vue'
import {
  pictureControllerListPictureTagCategory,
  pictureControllerListPictureVoByPageWithCache,
} from '@/service/api/pictureController'

const route = useRoute()
const router = useRouter()

const getQueryValue = (value: LocationQueryValue | LocationQueryValue[]): string => {
  if (Array.isArray(value)) {
    return value[0] ?? ''
  }

  return value ?? ''
}

const getPositiveNumber = (value: LocationQueryValue | LocationQueryValue[], fallback: number) => {
  const numberValue = Number(getQueryValue(value))
  return Number.isFinite(numberValue) && numberValue > 0 ? numberValue : fallback
}

const getQueryTags = (): string[] => {
  const value = route.query.tags
  const values = Array.isArray(value) ? value : value ? [value] : []

  return values
    .flatMap((tag) => tag?.split(',') ?? [])
    .map((tag) => tag.trim())
    .filter(Boolean)
}

const dataList = ref<API.PictureVO[]>([])
const total = ref(0)
const loading = ref(false)
const categoryList = ref<string[]>([])
const tagList = ref<string[]>([])
const selectedCategory = ref(getQueryValue(route.query.category) || 'all')
const selectedTags = ref<string[]>(getQueryTags())

const searchParams = reactive<API.PictureQueryRequest>({
  current: getPositiveNumber(route.query.current, 1),
  pageSize: getPositiveNumber(route.query.pageSize, 12),
  sortField: 'createTime',
  sortOrder: 'descend',
  nullSpaceId: true,
  searchText: getQueryValue(route.query.searchText) || undefined,
})

const syncSearchParamsToUrl = async (): Promise<void> => {
  const current = searchParams.current ?? 1
  const pageSize = searchParams.pageSize ?? 12
  const searchText = searchParams.searchText?.trim()

  await router.replace({
    query: {
      searchText: searchText || undefined,
      category: selectedCategory.value === 'all' ? undefined : selectedCategory.value,
      tags: selectedTags.value.length ? selectedTags.value : undefined,
      current: current > 1 ? String(current) : undefined,
      pageSize: pageSize !== 12 ? String(pageSize) : undefined,
    },
  })
}

const fetchData = async (): Promise<void> => {
  loading.value = true

  try {
    const params: API.PictureQueryRequest = {
      ...searchParams,
      searchText: searchParams.searchText?.trim() || undefined,
      tags: selectedTags.value,
      category:
        selectedCategory.value && selectedCategory.value !== 'all'
          ? selectedCategory.value
          : undefined,
    }
    const res = await pictureControllerListPictureVoByPageWithCache(params)

    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
      return
    }

    message.error(`获取数据失败：${res.data.message ?? '未知错误'}`)
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error(`获取数据失败：${errorMessage}`)
  } finally {
    loading.value = false
  }
}

const runSearch = async (resetPage = true): Promise<void> => {
  if (resetPage) {
    searchParams.current = 1
  }

  await syncSearchParamsToUrl()
  await fetchData()
}

const doSearch = (): void => {
  void runSearch()
}

const doTagChange = (tag: string, checked: boolean): void => {
  selectedTags.value = checked
    ? Array.from(new Set([...selectedTags.value, tag]))
    : selectedTags.value.filter((item) => item !== tag)
  void runSearch()
}

const handlePageChange = (page: number, pageSize: number): void => {
  searchParams.current = page
  searchParams.pageSize = pageSize
  void runSearch(false)
}

const getTagCategoryOptions = async (): Promise<void> => {
  try {
    const res = await pictureControllerListPictureTagCategory()
    if (res.data.code === 0 && res.data.data) {
      tagList.value = res.data.data.tagList ?? []
      categoryList.value = res.data.data.categoryList ?? []
      return
    }

    message.error(`获取标签分类列表失败：${res.data.message ?? '未知错误'}`)
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error(`获取标签分类列表失败：${errorMessage}`)
  }
}

onMounted(() => {
  void Promise.all([fetchData(), getTagCategoryOptions()])
})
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
