<template>
  <div id="addPictureBatchPage">
    <a-card class="batch-card" :bordered="false">
      <template #title>
        <a-space>
          <picture-outlined />
          <span>批量创建图片</span>
        </a-space>
      </template>

      <a-alert
        type="info"
        show-icon
        message="根据关键词从图片源批量抓取并创建图片"
        description="系统会自动过滤重复和不符合质量要求的图片。任务执行期间请勿重复提交，单次最多创建 30 张图片。"
        class="batch-tip"
      />

      <a-form layout="vertical" :model="formData" :rules="formRules" @finish="handleSubmit">
        <a-divider orientation="left">抓取设置</a-divider>

        <a-form-item label="关键词" name="searchText">
          <a-input
            v-model:value="formData.searchText"
            placeholder="请输入要抓取的图片关键词"
            :maxlength="50"
            allow-clear
            show-count
          />
        </a-form-item>

        <a-row :gutter="16">
          <a-col :xs="24" :sm="12">
            <a-form-item label="抓取数量" name="count">
              <a-input-number
                v-model:value="formData.count"
                :min="1"
                :max="30"
                :precision="0"
                placeholder="请输入数量"
                class="full-width"
              />
            </a-form-item>
          </a-col>
          <a-col :xs="24" :sm="12">
            <a-form-item label="结果偏移量" name="offset">
              <a-input-number
                v-model:value="formData.offset"
                :min="0"
                :precision="0"
                placeholder="从第几条搜索结果开始"
                class="full-width"
              />
            </a-form-item>
          </a-col>
        </a-row>

        <a-form-item label="名称前缀" name="namePrefix">
          <a-input
            v-model:value="formData.namePrefix"
            placeholder="选填，创建后将自动补充序号"
            :maxlength="30"
            allow-clear
            show-count
          />
        </a-form-item>

        <a-divider orientation="left">图片信息</a-divider>

        <a-row :gutter="16">
          <a-col :xs="24" :sm="12">
            <a-form-item label="统一分类" name="category">
              <a-select
                v-model:value="formData.category"
                :options="categoryOptions"
                :loading="metadataLoading"
                placeholder="请选择分类（选填）"
                show-search
                allow-clear
              />
            </a-form-item>
          </a-col>
          <a-col :xs="24" :sm="12">
            <a-form-item label="统一标签" name="tags">
              <a-select
                v-model:value="formData.tags"
                :options="tagOptions"
                :loading="metadataLoading"
                mode="tags"
                placeholder="请选择或输入标签（选填）"
                allow-clear
                :max-tag-count="3"
              />
            </a-form-item>
          </a-col>
        </a-row>

        <a-divider orientation="left">质量要求</a-divider>

        <a-row :gutter="16">
          <a-col :xs="24" :sm="12">
            <a-form-item label="最小宽度" name="minWidth">
              <a-input-number
                v-model:value="formData.minWidth"
                :min="1"
                :precision="0"
                placeholder="不填写则不限制"
                addon-after="px"
                class="full-width"
              />
            </a-form-item>
          </a-col>
          <a-col :xs="24" :sm="12">
            <a-form-item label="最小高度" name="minHeight">
              <a-input-number
                v-model:value="formData.minHeight"
                :min="1"
                :precision="0"
                placeholder="不填写则不限制"
                addon-after="px"
                class="full-width"
              />
            </a-form-item>
          </a-col>
        </a-row>

        <a-form-item class="submit-item">
          <a-space>
            <a-button type="primary" html-type="submit" :loading="loading">
              {{ loading ? '任务执行中' : '执行批量创建' }}
            </a-button>
            <a-button :disabled="loading" @click="resetForm">重置</a-button>
            <a-button :disabled="loading" @click="router.back()">返回</a-button>
          </a-space>
        </a-form-item>
      </a-form>
    </a-card>

    <a-card v-if="batchResult" class="result-card" title="任务执行结果" :bordered="false">
      <a-row :gutter="[16, 16]">
        <a-col :xs="12" :sm="6">
          <a-statistic
            title="成功创建"
            :value="batchResult.createdCount ?? 0"
            suffix="张"
            :value-style="{ color: '#3f8600' }"
          />
        </a-col>
        <a-col :xs="12" :sm="6">
          <a-statistic title="重复跳过" :value="batchResult.duplicateCount ?? 0" suffix="张" />
        </a-col>
        <a-col :xs="12" :sm="6">
          <a-statistic
            title="质量过滤"
            :value="batchResult.qualityRejectedCount ?? 0"
            suffix="张"
            :value-style="{ color: '#d48806' }"
          />
        </a-col>
        <a-col :xs="12" :sm="6">
          <a-statistic
            title="处理失败"
            :value="batchResult.failedCount ?? 0"
            suffix="张"
            :value-style="{ color: '#cf1322' }"
          />
        </a-col>
      </a-row>

      <a-divider />
      <a-space>
        <a-button type="primary" @click="router.push('/admin/pictureManage')">
          查看图片管理
        </a-button>
        <a-button @click="prepareNextBatch">继续创建下一批</a-button>
      </a-space>
    </a-card>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { PictureOutlined } from '@ant-design/icons-vue'
import { message, type FormProps, type SelectProps } from 'ant-design-vue'
import {
  pictureControllerListPictureTagCategory,
  pictureControllerUploadPictureByBatch,
} from '@/service/api/pictureController'

const router = useRouter()
const loading = ref(false)
const metadataLoading = ref(false)
const batchResult = ref<API.PictureUploadBatchResult>()
const categoryOptions = ref<SelectProps['options']>([])
const tagOptions = ref<SelectProps['options']>([])

const formData = reactive<API.PictureUploadByBatchRequest>({
  searchText: '',
  count: 10,
  offset: 0,
  namePrefix: '',
  category: undefined,
  tags: [],
  minWidth: undefined,
  minHeight: undefined,
})

const formRules: FormProps['rules'] = {
  searchText: [{ required: true, whitespace: true, message: '请输入图片关键词', trigger: 'blur' }],
  count: [
    { required: true, message: '请输入抓取数量', trigger: 'change' },
    { type: 'number', min: 1, max: 30, message: '抓取数量应为 1 至 30', trigger: 'change' },
  ],
  offset: [{ type: 'number', min: 0, message: '偏移量不能小于 0', trigger: 'change' }],
  minWidth: [{ type: 'number', min: 1, message: '最小宽度必须大于 0', trigger: 'change' }],
  minHeight: [{ type: 'number', min: 1, message: '最小高度必须大于 0', trigger: 'change' }],
}

const loadPictureMetadata = async (): Promise<void> => {
  metadataLoading.value = true
  try {
    const res = await pictureControllerListPictureTagCategory()
    if (res.data.code === 0 && res.data.data) {
      categoryOptions.value = (res.data.data.categoryList ?? []).map((category) => ({
        label: category,
        value: category,
      }))
      tagOptions.value = (res.data.data.tagList ?? []).map((tag) => ({
        label: tag,
        value: tag,
      }))
      return
    }

    message.warning(`分类和标签加载失败：${res.data.message ?? '未知错误'}`)
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.warning(`分类和标签加载失败：${errorMessage}`)
  } finally {
    metadataLoading.value = false
  }
}

const resetForm = (): void => {
  Object.assign(formData, {
    searchText: '',
    count: 10,
    offset: 0,
    namePrefix: '',
    category: undefined,
    tags: [],
    minWidth: undefined,
    minHeight: undefined,
  })
  batchResult.value = undefined
}

const prepareNextBatch = (): void => {
  formData.offset = (formData.offset ?? 0) + (formData.count ?? 10)
  batchResult.value = undefined
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

const handleSubmit = async (): Promise<void> => {
  if (loading.value) {
    return
  }

  loading.value = true
  batchResult.value = undefined
  try {
    const res = await pictureControllerUploadPictureByBatch({
      searchText: formData.searchText.trim(),
      count: formData.count,
      offset: formData.offset,
      namePrefix: formData.namePrefix?.trim() || undefined,
      category: formData.category?.trim() || undefined,
      tags: formData.tags?.map((tag) => tag.trim()).filter(Boolean),
      minWidth: formData.minWidth,
      minHeight: formData.minHeight,
    })

    if (res.data.code === 0 && res.data.data) {
      batchResult.value = res.data.data
      message.success(`批量任务完成，成功创建 ${res.data.data.createdCount ?? 0} 张图片`)
      return
    }

    message.error(`创建失败：${res.data.message ?? '未知错误'}`)
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error(`创建失败：${errorMessage}`)
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void loadPictureMetadata()
})
</script>

<style scoped>
#addPictureBatchPage {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  width: 100%;
  padding: 24px 16px;
}

.batch-card {
  width: min(100%, 760px);
  border-radius: 12px;
  box-shadow: 0 8px 28px rgb(0 0 0 / 6%);
}

.batch-tip {
  margin-bottom: 24px;
}

.full-width {
  width: 100%;
}

.submit-item {
  margin-bottom: 0;
  padding-top: 8px;
}

.result-card {
  width: min(100%, 760px);
  margin-top: 20px;
  border-radius: 12px;
  box-shadow: 0 8px 28px rgb(0 0 0 / 6%);
}

@media (max-width: 576px) {
  #addPictureBatchPage {
    padding: 8px 0;
  }
}
</style>
