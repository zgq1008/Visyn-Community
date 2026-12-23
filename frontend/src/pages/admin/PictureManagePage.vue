<template>
  <div id="pictureManagePage">
    <a-card :bordered="false">
      <a-flex justify="space-between" align="center" class="page-header">
        <div>
          <h2>图片管理</h2>
          <span class="page-subtitle">审核图片、维护资源与管理列表缓存</span>
        </div>
        <a-space wrap>
          <a-button type="primary" href="/add_picture" target="_blank">+ 创建图片</a-button>
          <a-button type="primary" ghost href="/add_picture/batch" target="_blank">
            + 批量创建图片
          </a-button>
          <a-divider type="vertical" class="header-divider" />
          <div class="cache-maintenance">
            <span class="maintenance-label">缓存维护</span>
            <a-popconfirm
              title="确认清理图片列表缓存吗？"
              description="只会清除列表缓存，不会删除任何图片。后续访问会自动重建缓存。"
              ok-text="确认清理"
              cancel-text="取消"
              @confirm="clearPictureListCache"
            >
              <a-button :loading="cacheClearing" class="cache-clear-button">
                <template #icon><clear-outlined /></template>
                清理列表缓存
              </a-button>
            </a-popconfirm>
          </div>
        </a-space>
      </a-flex>

      <a-form class="search-form" layout="inline" :model="searchParams" @finish="doSearch">
        <a-form-item label="关键词" name="searchText">
          <a-input
            v-model:value="searchParams.searchText"
            placeholder="从名称和简介搜索"
            allow-clear
          />
        </a-form-item>

        <a-form-item label="类型" name="category">
          <a-input v-model:value="searchParams.category" placeholder="请输入类型" allow-clear />
        </a-form-item>

        <a-form-item label="标签" name="tags">
          <a-select
            v-model:value="searchParams.tags"
            mode="tags"
            placeholder="请输入标签"
            allow-clear
            style="min-width: 180px"
          />
        </a-form-item>

        <a-form-item label="审核状态" name="reviewStatus">
          <a-select
            v-model:value="searchParams.reviewStatus"
            :options="PIC_REVIEW_STATUS_OPTIONS"
            placeholder="全部状态"
            allow-clear
            style="min-width: 140px"
          />
        </a-form-item>

        <a-form-item>
          <a-space>
            <a-button type="primary" html-type="submit">搜索</a-button>
            <a-button @click="resetSearch">重置</a-button>
          </a-space>
        </a-form-item>
      </a-form>

      <a-table
        class="picture-table"
        row-key="id"
        :columns="columns"
        :data-source="dataList"
        :pagination="pagination"
        :loading="loading"
        :scroll="{ x: 'max-content' }"
        @change="doTableChange"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.dataIndex === 'url'">
            <a-image
              v-if="record.url"
              class="picture-image"
              :src="record.url"
              :width="120"
              :height="80"
              :preview="true"
            />
            <span v-else>-</span>
          </template>

          <template v-else-if="column.dataIndex === 'tags'">
            <a-space v-if="parseTags(record.tags).length" wrap>
              <a-tag v-for="tag in parseTags(record.tags)" :key="tag">
                {{ tag }}
              </a-tag>
            </a-space>
            <span v-else>-</span>
          </template>

          <template v-else-if="column.dataIndex === 'picInfo'">
            <div class="picture-info">
              <div>格式：{{ record.picFormat?.toUpperCase() || '-' }}</div>
              <div>宽度：{{ record.picWidth ?? '-' }}</div>
              <div>高度：{{ record.picHeight ?? '-' }}</div>
              <div>宽高比：{{ record.picScale ?? '-' }}</div>
              <div>大小：{{ formatSize(record.picSize) }}</div>
            </div>
          </template>

          <template v-else-if="column.dataIndex === 'sourceUrl'">
            <div v-if="record.sourceUrl" class="source-info">
              <a-tooltip :title="record.sourceUrl">
                <a
                  :href="record.sourceUrl"
                  target="_blank"
                  rel="noopener noreferrer"
                  class="source-link"
                >
                  {{ getSourceHost(record.sourceUrl) }}
                </a>
              </a-tooltip>
              <a-typography-text
                v-if="record.sourceUrlHash"
                type="secondary"
                :copyable="{ text: record.sourceUrlHash, tooltips: ['复制摘要', '已复制'] }"
                class="source-hash"
              >
                {{ abbreviateHash(record.sourceUrlHash) }}
              </a-typography-text>
            </div>
            <span v-else>-</span>
          </template>

          <template v-else-if="column.dataIndex === 'reviewMessage'">
            <div class="review-info">
              <div>
                <span class="info-label">状态：</span>
                <a-tag :color="getReviewStatusColor(record.reviewStatus)">
                  {{
                    PIC_REVIEW_STATUS_MAP[record.reviewStatus ?? PIC_REVIEW_STATUS_ENUM.REVIEWING]
                  }}
                </a-tag>
              </div>
              <div>
                <span class="info-label">信息：</span>
                <a-tooltip v-if="record.reviewMessage" :title="record.reviewMessage">
                  <span class="review-message">{{ record.reviewMessage }}</span>
                </a-tooltip>
                <span v-else>-</span>
              </div>
              <div><span class="info-label">审核人：</span>{{ record.reviewerId ?? '-' }}</div>
              <div><span class="info-label">时间：</span>{{ formatTime(record.reviewTime) }}</div>
            </div>
          </template>

          <template v-else-if="column.dataIndex === 'createTime'">
            {{ formatTime(record.createTime) }}
          </template>

          <template v-else-if="column.dataIndex === 'editTime'">
            {{ formatTime(record.editTime) }}
          </template>

          <template v-else-if="column.key === 'reviewAction'">
            <div class="action-group review-action-group">
              <span class="action-group-label">审核决策</span>
              <a-space :size="6" wrap>
                <a-button
                  v-if="record.reviewStatus !== PIC_REVIEW_STATUS_ENUM.PASS"
                  size="small"
                  class="pass-action"
                  @click="openReviewModal(record, PIC_REVIEW_STATUS_ENUM.PASS)"
                >
                  通过
                </a-button>
                <a-button
                  v-if="record.reviewStatus !== PIC_REVIEW_STATUS_ENUM.REJECT"
                  size="small"
                  danger
                  class="reject-action"
                  @click="openReviewModal(record, PIC_REVIEW_STATUS_ENUM.REJECT)"
                >
                  拒绝
                </a-button>
              </a-space>
            </div>
          </template>

          <template v-else-if="column.key === 'manageAction'">
            <div class="action-group manage-action-group">
              <span class="action-group-label">资源维护</span>
              <a-space :size="6" wrap>
                <a-button
                  size="small"
                  type="primary"
                  ghost
                  :href="`/add_picture?id=${record.id}`"
                  target="_blank"
                >
                  编辑
                </a-button>
                <a-popconfirm
                  title="确定要删除该图片吗？"
                  description="删除后将无法恢复，请谨慎操作。"
                  ok-text="确定删除"
                  cancel-text="取消"
                  :ok-button-props="{ danger: true }"
                  @confirm="doDelete(record.id)"
                >
                  <a-button size="small" danger>删除</a-button>
                </a-popconfirm>
              </a-space>
            </div>
          </template>
        </template>
      </a-table>
    </a-card>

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
        :message="`图片：${reviewingPicture?.name || reviewingPicture?.id || '-'}`"
        show-icon
        class="review-alert"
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
import dayjs from 'dayjs'
import { computed, onMounted, reactive, ref } from 'vue'
import { message, type TableProps } from 'ant-design-vue'
import { ClearOutlined } from '@ant-design/icons-vue'
import {
  pictureControllerClearPictureListCache,
  pictureControllerDeletePicture,
  pictureControllerDoPictureReview,
  pictureControllerListPictureByPage,
} from '@/service/api/pictureController'
import { formatSize } from '@/utils'
import {
  PIC_REVIEW_STATUS_ENUM,
  PIC_REVIEW_STATUS_MAP,
  PIC_REVIEW_STATUS_OPTIONS,
} from '@/constants/picture'

const columns: TableProps['columns'] = [
  { title: 'ID', dataIndex: 'id', width: 100 },
  { title: '图片', dataIndex: 'url', width: 150 },
  { title: '名称', dataIndex: 'name', width: 150, ellipsis: true },
  { title: '简介', dataIndex: 'introduction', width: 180, ellipsis: true },
  { title: '类型', dataIndex: 'category', width: 100 },
  { title: '标签', dataIndex: 'tags', width: 180 },
  { title: '图片信息', dataIndex: 'picInfo', width: 150 },
  { title: '来源追溯', dataIndex: 'sourceUrl', width: 180 },
  { title: '用户 ID', dataIndex: 'userId', width: 110 },
  { title: '审核信息', dataIndex: 'reviewMessage', width: 230 },
  { title: '创建时间', dataIndex: 'createTime', width: 180 },
  { title: '编辑时间', dataIndex: 'editTime', width: 180 },
  {
    title: '审核操作',
    key: 'reviewAction',
    width: 170,
    fixed: 'right',
    className: 'review-action-column',
  },
  {
    title: '管理操作',
    key: 'manageAction',
    width: 160,
    fixed: 'right',
    className: 'manage-action-column',
  },
]

const dataList = ref<API.Picture[]>([])
const total = ref(0)
const loading = ref(false)
const cacheClearing = ref(false)
const reviewModalOpen = ref(false)
const reviewSubmitting = ref(false)
const reviewingPicture = ref<API.Picture>()

const reviewForm = reactive<API.PictureReviewRequest>({
  reviewStatus: PIC_REVIEW_STATUS_ENUM.PASS,
  reviewMessage: '',
})

const reviewModalTitle = computed(() =>
  reviewForm.reviewStatus === PIC_REVIEW_STATUS_ENUM.PASS ? '审核通过' : '审核拒绝',
)

const reviewMessagePlaceholder = computed(() =>
  reviewForm.reviewStatus === PIC_REVIEW_STATUS_ENUM.PASS
    ? '可填写通过说明（选填）'
    : '请填写拒绝原因',
)

const searchParams = reactive<API.PictureQueryRequest>({
  current: 1,
  pageSize: 10,
  sortField: 'createTime',
  sortOrder: 'descend',
  tags: [],
})

const pagination = computed(() => ({
  current: searchParams.current ?? 1,
  pageSize: searchParams.pageSize ?? 10,
  total: total.value,
  showSizeChanger: true,
  showTotal: (count: number) => `共 ${count} 条`,
}))

const parseTags = (tags?: string): string[] => {
  if (!tags) {
    return []
  }

  try {
    const result: unknown = JSON.parse(tags)
    return Array.isArray(result) ? result.map(String) : []
  } catch {
    return tags
      .split(',')
      .map((tag) => tag.trim())
      .filter(Boolean)
  }
}

const formatTime = (time?: string): string => {
  return time ? dayjs(time).format('YYYY-MM-DD HH:mm:ss') : '-'
}

const getSourceHost = (sourceUrl: string): string => {
  try {
    return new URL(sourceUrl).hostname || '查看原始来源'
  } catch {
    return '查看原始来源'
  }
}

const abbreviateHash = (hash: string): string => {
  return hash.length > 16 ? `${hash.slice(0, 8)}…${hash.slice(-8)}` : hash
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

const fetchData = async (): Promise<void> => {
  loading.value = true

  try {
    const res = await pictureControllerListPictureByPage({
      ...searchParams,
      nullSpaceId:true,
      tags: searchParams.tags?.filter(Boolean),
    })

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

const doSearch = (): void => {
  searchParams.current = 1
  void fetchData()
}

const resetSearch = (): void => {
  searchParams.searchText = undefined
  searchParams.category = undefined
  searchParams.tags = []
  searchParams.reviewStatus = undefined
  searchParams.current = 1
  void fetchData()
}

const doTableChange: TableProps['onChange'] = (page) => {
  searchParams.current = page.current
  searchParams.pageSize = page.pageSize
  void fetchData()
}

const clearPictureListCache = async (): Promise<void> => {
  if (cacheClearing.value) {
    return
  }

  cacheClearing.value = true
  try {
    const res = await pictureControllerClearPictureListCache()
    if (res.data.code === 0 && res.data.data) {
      message.success('图片列表缓存已清理，后续访问将自动重建缓存')
      return
    }

    message.error(`清理缓存失败：${res.data.message ?? '未知错误'}`)
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error(`清理缓存失败：${errorMessage}`)
  } finally {
    cacheClearing.value = false
  }
}

const openReviewModal = (record: API.Picture, reviewStatus: number): void => {
  if (!record.id) {
    message.error('图片 ID 无效')
    return
  }

  reviewingPicture.value = record
  reviewForm.id = record.id
  reviewForm.reviewStatus = reviewStatus
  reviewForm.reviewMessage = reviewStatus === PIC_REVIEW_STATUS_ENUM.PASS ? '管理员审核通过' : ''
  reviewModalOpen.value = true
}

const resetReviewModal = (): void => {
  reviewModalOpen.value = false
  reviewingPicture.value = undefined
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
      await fetchData()
      return
    }

    message.error(`审核操作失败：${res.data.message ?? '未知错误'}`)
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error(`审核操作失败：${errorMessage}`)
  } finally {
    reviewSubmitting.value = false
  }
}

const doDelete = async (id?: number): Promise<void> => {
  if (id === undefined || id === null) {
    message.error('图片 ID 无效')
    return
  }

  try {
    const res = await pictureControllerDeletePicture({ id })

    if (res.data.code === 0 && res.data.data) {
      message.success('删除成功')

      if (dataList.value.length === 1 && (searchParams.current ?? 1) > 1) {
        searchParams.current = (searchParams.current ?? 1) - 1
      }

      await fetchData()
      return
    }

    message.error(`删除失败：${res.data.message ?? '未知错误'}`)
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error(`删除失败：${errorMessage}`)
  }
}

onMounted(() => {
  void fetchData()
})
</script>

<style scoped>
#pictureManagePage {
  width: 100%;
}

.page-header {
  margin-bottom: 20px;
}

.page-header h2 {
  margin: 0;
}

.page-subtitle {
  display: block;
  margin-top: 4px;
  color: #8c8c8c;
  font-size: 13px;
}

.header-divider {
  height: 34px;
  margin-inline: 4px;
}

.cache-maintenance {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.maintenance-label {
  color: #8c8c8c;
  font-size: 12px;
}

.cache-clear-button {
  color: #d46b08;
  background: #fff7e6;
  border-color: #ffd591;
}

.cache-clear-button:hover,
.cache-clear-button:focus {
  color: #fa8c16;
  background: #fff7e6;
  border-color: #fa8c16;
}

.search-form {
  row-gap: 12px;
}

.picture-table {
  margin-top: 20px;
}

.picture-image {
  overflow: hidden;
  border-radius: 6px;
  object-fit: cover;
}

.picture-info {
  line-height: 1.7;
  white-space: nowrap;
}

.source-info {
  display: flex;
  max-width: 160px;
  flex-direction: column;
  gap: 6px;
}

.source-link {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.source-hash {
  font-size: 12px;
}

.review-info {
  max-width: 210px;
  color: #595959;
  line-height: 1.8;
}

.info-label {
  color: #8c8c8c;
}

.review-message {
  display: inline-block;
  overflow: hidden;
  max-width: 145px;
  vertical-align: bottom;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.action-group {
  display: flex;
  min-height: 58px;
  flex-direction: column;
  gap: 8px;
}

.action-group-label {
  color: #8c8c8c;
  font-size: 12px;
  line-height: 1;
}

.pass-action {
  color: #389e0d;
  background: #f6ffed;
  border-color: #b7eb8f;
}

.pass-action:hover,
.pass-action:focus {
  color: #52c41a;
  background: #f6ffed;
  border-color: #52c41a;
}

.reject-action {
  background: #fff2f0;
}

.review-action-group {
  padding-left: 8px;
  border-left: 3px solid #95de64;
}

.manage-action-group {
  padding-left: 10px;
  border-left: 1px solid #d9d9d9;
}

.review-alert {
  margin-bottom: 18px;
}

:deep(.ant-table-cell) {
  vertical-align: top;
}

:deep(.review-action-column) {
  background: #fcfff8;
}

:deep(.manage-action-column) {
  background: #fafafa;
}

@media (max-width: 768px) {
  .page-header {
    align-items: flex-start;
    flex-direction: column;
    gap: 14px;
  }

  .header-divider {
    display: none;
  }
}
</style>
