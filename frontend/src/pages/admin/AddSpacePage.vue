<template>
  <div id="addSpacePage">
    <div class="space-page-grid">
      <a-card class="space-card space-form-card" :bordered="false" :loading="pageLoading">
        <template #title>
          <div class="card-heading">
            <span class="card-heading-title">{{ pageTitle }}</span>
            <span class="card-heading-subtitle">{{ pageSubtitle }}</span>
          </div>
        </template>

        <a-alert
          v-if="existingSpace && !isEditMode && !isTeamSpace"
          type="warning"
          show-icon
          message="你已经拥有一个私有空间"
          class="form-tip"
        >
          <template #description>
            每个用户只能创建一个私有空间。当前空间：
            <strong>{{ existingSpace.spaceName || `空间 ${existingSpace.id}` }}</strong>
            ，无需重复创建。
          </template>
        </a-alert>

        <a-alert
          v-else-if="isTeamSpace && existingTeamCount > 0"
          type="info"
          show-icon
          :message="`你已加入 ${existingTeamCount} 个团队空间`"
          class="form-tip"
        >
          <template #description>
            <span>你仍然可以继续创建新的团队空间，创建后将自动成为该空间的管理员。</span>
            <a-button type="link" class="team-link" @click="router.push('/my_teams')">
              查看我的团队
            </a-button>
          </template>
        </a-alert>

        <a-alert v-else :type="isTeamSpace ? 'info' : 'success'" show-icon class="form-tip">
          <template #message>
            {{
              isEditMode
                ? '修改空间基础信息与空间级别'
                : isTeamSpace
                  ? '创建团队空间，与团队成员共同管理图片'
                  : '创建你的专属私有空间'
            }}
          </template>
          <template v-if="!isEditMode" #description>
            {{ createSpaceDescription }}
          </template>
        </a-alert>

        <a-form
          v-if="!existingSpace || isEditMode || isTeamSpace"
          layout="vertical"
          :model="formData"
          :rules="formRules"
          @finish="handleSubmit"
        >
          <a-form-item label="空间名称" name="spaceName">
            <a-input
              v-model:value="formData.spaceName"
              placeholder="请输入空间名称"
              :maxlength="30"
              show-count
              allow-clear
              size="large"
            />
          </a-form-item>

          <a-form-item label="空间级别" name="spaceLevel">
            <a-select
              v-model:value="formData.spaceLevel"
              :options="availableSpaceLevelOptions"
              placeholder="请选择空间级别"
              :disabled="!isAdmin"
              size="large"
            />
            <div v-if="!isAdmin" class="field-help">普通用户目前仅支持普通版空间</div>
          </a-form-item>

          <a-form-item class="form-actions">
            <a-space>
              <a-button type="primary" html-type="submit" :loading="submitting" size="large">
                {{ isEditMode ? '保存修改' : createSpaceText }}
              </a-button>
              <a-button :disabled="submitting" size="large" @click="goBack">
                {{ backButtonText }}
              </a-button>
            </a-space>
          </a-form-item>
        </a-form>

        <div v-else class="existing-space-actions">
          <a-button type="primary" size="large" @click="router.push('/my_space')">
            进入我的空间
          </a-button>
        </div>
      </a-card>

      <a-card class="space-card level-guide-card" :bordered="false">
        <template #title>
          <div class="card-heading">
            <span class="card-heading-title">空间级别介绍</span>
            <span class="card-heading-subtitle">不同级别对应不同的资源配额</span>
          </div>
        </template>

        <div class="level-notice">
          <span class="notice-dot"></span>
          普通用户目前仅支持开通普通版
        </div>

        <a-skeleton :loading="spaceLevelLoading" active :paragraph="{ rows: 5 }">
          <div v-if="spaceLevelList.length" class="level-list">
            <div
              v-for="spaceLevel in spaceLevelList"
              :key="spaceLevel.value ?? spaceLevel.text"
              class="level-item"
              :class="{ 'level-item-selected': formData.spaceLevel === spaceLevel.value }"
            >
              <div class="level-item-header">
                <strong>{{ spaceLevel.text || '未命名级别' }}</strong>
                <a-tag v-if="formData.spaceLevel === spaceLevel.value" color="blue">
                  当前选择
                </a-tag>
              </div>
              <div class="quota-grid">
                <div class="quota-item">
                  <span>存储容量</span>
                  <strong>{{ formatSize(spaceLevel.maxSize) }}</strong>
                </div>
                <div class="quota-item">
                  <span>图片数量</span>
                  <strong>{{ spaceLevel.maxCount ?? 0 }} 张</strong>
                </div>
              </div>
            </div>
          </div>
          <a-empty v-else description="暂无空间级别信息" :image="simpleImage" />
        </a-skeleton>
      </a-card>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Empty, message, type FormProps } from 'ant-design-vue'
import {
  spaceControllerAddSpace,
  spaceControllerGetSpaceById,
  spaceControllerListSpaceLevel,
  spaceControllerListSpaceVoByPage,
  spaceControllerUpdateSpace,
} from '@/service/api/spaceController'
import { spaceUserControllerListMyTeamSpace } from '@/service/api/spaceUserController'
import { SPACE_LEVEL_ENUM, SPACE_LEVEL_OPTIONS, SPACE_TYPE_ENUM } from '@/constants/space'
import ACCESS_ENUM from '@/access/accessEnum'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import { formatSize } from '@/utils'

const route = useRoute()
const router = useRouter()
const loginUserStore = useLoginUserStore()
const pageLoading = ref(false)
const submitting = ref(false)
const existingSpace = ref<API.SpaceVO>()
const existingTeamCount = ref(0)
const spaceLevelList = ref<API.SpaceLevel[]>([])
const spaceLevelLoading = ref(false)
const simpleImage = Empty.PRESENTED_IMAGE_SIMPLE

// 仅接受已知空间类型；参数缺失或非法时默认创建私有空间。
const spaceType = computed(() => {
  const querySpaceType = Array.isArray(route.query.spaceType)
    ? route.query.spaceType[0]
    : route.query.spaceType

  return Number(querySpaceType) === SPACE_TYPE_ENUM.TEAM
    ? SPACE_TYPE_ENUM.TEAM
    : SPACE_TYPE_ENUM.PRIVATE
})
const isTeamSpace = computed(() => spaceType.value === SPACE_TYPE_ENUM.TEAM)

// 获取空间级别
const fetchSpaceLevelList = async (): Promise<void> => {
  spaceLevelLoading.value = true
  try {
    const res = await spaceControllerListSpaceLevel()
    if (res.data.code === 0 && res.data.data) {
      spaceLevelList.value = res.data.data
    } else {
      message.error(`加载空间级别失败：${res.data.message ?? '未知错误'}`)
    }
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error(`加载空间级别失败：${errorMessage}`)
  } finally {
    spaceLevelLoading.value = false
  }
}

onMounted(() => {
  void fetchSpaceLevelList()
})

const spaceId = computed(() => {
  const id = Array.isArray(route.query.id) ? route.query.id[0] : route.query.id
  return id && /^\d+$/.test(id) ? id : undefined
})
const isEditMode = computed(() => spaceId.value !== undefined)
const isAdmin = computed(() => loginUserStore.loginUser.userRole === ACCESS_ENUM.ADMIN)
const createSpaceText = computed(() => (isTeamSpace.value ? '创建团队空间' : '创建私有空间'))
const pageTitle = computed(() => {
  if (isEditMode.value) {
    return '编辑空间'
  }
  return createSpaceText.value
})
const pageSubtitle = computed(() => {
  if (isEditMode.value) {
    return '修改空间名称与使用规格'
  }
  return isTeamSpace.value ? '设置团队空间名称与使用规格' : '设置私有空间名称与使用规格'
})
const createSpaceDescription = computed(() => {
  if (isTeamSpace.value) {
    return '创建后你将成为团队空间管理员，并可邀请成员加入协作。'
  }
  return isAdmin.value
    ? '管理员可以选择不同的空间级别。私有空间将归属于当前账号。'
    : '每个普通用户只能创建一个私有空间，当前仅支持普通版。空间将自动归属于当前账号。'
})
const backButtonText = computed(() => {
  if (isAdmin.value) {
    return '返回空间管理'
  }
  return isTeamSpace.value ? '返回我的团队' : '返回首页'
})
const availableSpaceLevelOptions = computed(() => {
  return isAdmin.value
    ? SPACE_LEVEL_OPTIONS
    : SPACE_LEVEL_OPTIONS.filter((option) => option.value === SPACE_LEVEL_ENUM.COMMON)
})

const formData = reactive<API.SpaceUpdateRequest>({
  spaceName: '',
  spaceLevel: SPACE_LEVEL_ENUM.COMMON,
})

const formRules: FormProps['rules'] = {
  spaceName: [
    { required: true, whitespace: true, message: '请输入空间名称', trigger: 'blur' },
    { max: 30, message: '空间名称不能超过 30 个字符', trigger: 'blur' },
  ],
  spaceLevel: [{ required: true, message: '请选择空间级别', trigger: 'change' }],
}

const loadSpace = async (): Promise<void> => {
  if (!spaceId.value) {
    return
  }

  pageLoading.value = true
  try {
    const res = await spaceControllerGetSpaceById({
      id: spaceId.value as unknown as number,
    })
    if (res.data.code === 0 && res.data.data) {
      formData.id = res.data.data.id
      formData.spaceName = res.data.data.spaceName
      formData.spaceLevel = res.data.data.spaceLevel
      return
    }

    message.error(`获取空间信息失败：${res.data.message ?? '未知错误'}`)
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error(`获取空间信息失败：${errorMessage}`)
  } finally {
    pageLoading.value = false
  }
}

/** 普通用户创建前检查自己的唯一私有空间，最终唯一性仍由后端保证。 */
const checkExistingPrivateSpace = async (): Promise<void> => {
  if (isEditMode.value || isTeamSpace.value || !loginUserStore.loginUser.id) {
    return
  }

  try {
    const res = await spaceControllerListSpaceVoByPage({
      current: 1,
      pageSize: 1,
      userId: loginUserStore.loginUser.id,
      spaceType: SPACE_TYPE_ENUM.PRIVATE,
    })

    if (res.data.code === 0 && res.data.data) {
      existingSpace.value = res.data.data.records?.[0]
    }
  } catch (error) {
    // 预检查失败时仍允许提交，由后端的唯一空间校验返回最终结果。
    console.warn('检查私有空间失败：', error)
  }
}

/** 团队空间允许创建多个；进入创建页时提示用户当前已有的团队数量。 */
const fetchExistingTeamCount = async (): Promise<void> => {
  existingTeamCount.value = 0
  if (isEditMode.value || !isTeamSpace.value || !loginUserStore.loginUser.id) {
    return
  }

  try {
    const res = await spaceUserControllerListMyTeamSpace()
    if (res.data.code === 0) {
      existingTeamCount.value = (res.data.data ?? []).filter((item) => item.space?.id).length
    }
  } catch (error) {
    console.warn('检查已有团队空间失败：', error)
  }
}

const goBack = (): void => {
  if (isAdmin.value) {
    void router.push('/admin/spaceManage')
    return
  }

  void router.push(isTeamSpace.value ? '/my_teams' : '/')
}

const handleSubmit = async (): Promise<void> => {
  if (submitting.value || (!isEditMode.value && !isTeamSpace.value && existingSpace.value)) {
    return
  }

  submitting.value = true
  try {
    const spaceName = formData.spaceName?.trim()
    const spaceLevel = isAdmin.value ? formData.spaceLevel : SPACE_LEVEL_ENUM.COMMON
    const res = isEditMode.value
      ? await spaceControllerUpdateSpace({
          id: spaceId.value as unknown as number,
          spaceName,
          spaceLevel,
        })
      : await spaceControllerAddSpace({
          spaceName,
          spaceLevel,
          spaceType: spaceType.value,
        })

    if (res.data.code === 0 && res.data.data) {
      message.success(isEditMode.value ? '空间修改成功' : `${createSpaceText.value}成功`)
      await router.push(
        isEditMode.value
          ? '/admin/spaceManage'
          : {
              path: `/space/${res.data.data}`,
              query: isTeamSpace.value ? { spaceType: String(SPACE_TYPE_ENUM.TEAM) } : undefined,
            },
      )
      return
    }

    message.error(
      `${isEditMode.value ? '修改空间' : createSpaceText.value}失败：${res.data.message ?? '未知错误'}`,
    )
  } catch (error) {
    const errorMessage = error instanceof Error ? error.message : String(error)
    message.error(`${isEditMode.value ? '修改空间' : createSpaceText.value}失败：${errorMessage}`)
  } finally {
    submitting.value = false
  }
}

const initializePage = async (): Promise<void> => {
  await loginUserStore.ensureLoginUser()

  if (isEditMode.value && !isAdmin.value) {
    await router.replace({ path: '/noAuth', query: { from: route.fullPath } })
    return
  }

  existingSpace.value = undefined
  formData.id = undefined
  formData.spaceName = ''
  formData.spaceLevel = SPACE_LEVEL_ENUM.COMMON

  pageLoading.value = true
  try {
    await Promise.all([loadSpace(), checkExistingPrivateSpace(), fetchExistingTeamCount()])
  } finally {
    pageLoading.value = false
  }
}

onMounted(() => {
  void initializePage()
})

// 同一路由组件在私人空间、团队空间和编辑模式间复用时，重新初始化页面。
watch(
  () => route.fullPath,
  () => {
    void initializePage()
  },
)
</script>

<style scoped>
#addSpacePage {
  width: 100%;
  max-width: 1080px;
  margin: 0 auto;
  padding: 24px 16px;
  background:
    radial-gradient(circle at 6% 8%, rgb(22 119 255 / 7%), transparent 30%),
    radial-gradient(circle at 95% 92%, rgb(82 196 26 / 6%), transparent 28%);
  border-radius: 20px;
}

.space-page-grid {
  display: grid;
  grid-template-columns: minmax(0, 620px) minmax(300px, 360px);
  gap: 24px;
  align-items: start;
  justify-content: center;
}

.space-card {
  overflow: hidden;
  border: 1px solid rgb(5 5 5 / 6%);
  border-radius: 16px;
  box-shadow: 0 12px 36px rgb(15 23 42 / 7%);
}

.space-card :deep(.ant-card-head) {
  min-height: 76px;
  padding: 0 26px;
  background: linear-gradient(135deg, #fff 0%, #f7faff 100%);
  border-bottom-color: #edf2f7;
}

.space-card :deep(.ant-card-body) {
  padding: 26px;
}

.card-heading {
  display: flex;
  padding: 15px 0;
  flex-direction: column;
  gap: 2px;
}

.card-heading-title {
  color: #172033;
  font-size: 18px;
  font-weight: 650;
  line-height: 1.5;
}

.card-heading-subtitle {
  color: #8b95a7;
  font-size: 12px;
  font-weight: 400;
}

.form-tip {
  margin-bottom: 24px;
  border-radius: 10px;
}

.team-link {
  height: auto;
  padding: 0 4px;
}

.space-form-card :deep(.ant-form-item-label > label) {
  color: #344054;
  font-weight: 600;
}

.space-form-card :deep(.ant-input-affix-wrapper),
.space-form-card :deep(.ant-select-selector) {
  border-radius: 9px;
}

.form-actions {
  margin-bottom: 0;
  padding-top: 8px;
}

.field-help {
  margin-top: 6px;
  color: #8c8c8c;
  font-size: 12px;
}

.level-guide-card {
  position: sticky;
  top: 20px;
}

.level-notice {
  display: flex;
  align-items: center;
  padding: 10px 12px;
  margin-bottom: 18px;
  color: #8a5a00;
  font-size: 13px;
  background: #fffbe6;
  border: 1px solid #ffe58f;
  border-radius: 9px;
}

.notice-dot {
  width: 7px;
  height: 7px;
  margin-right: 8px;
  background: #faad14;
  border-radius: 50%;
  box-shadow: 0 0 0 4px rgb(250 173 20 / 14%);
}

.level-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.level-item {
  padding: 16px;
  background: linear-gradient(145deg, #fff, #fafcff);
  border: 1px solid #e8edf4;
  border-radius: 12px;
  transition:
    border-color 0.2s ease,
    box-shadow 0.2s ease,
    transform 0.2s ease;
}

.level-item:hover {
  border-color: #adc6ff;
  box-shadow: 0 8px 20px rgb(22 119 255 / 8%);
  transform: translateY(-2px);
}

.level-item-selected {
  background: linear-gradient(145deg, #f0f7ff, #fff);
  border-color: #69b1ff;
  box-shadow: 0 8px 24px rgb(22 119 255 / 10%);
}

.level-item-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: 24px;
  margin-bottom: 13px;
}

.level-item-header strong {
  color: #1d2939;
  font-size: 15px;
}

.quota-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.quota-item {
  display: flex;
  min-width: 0;
  padding: 10px;
  flex-direction: column;
  gap: 4px;
  background: rgb(255 255 255 / 75%);
  border: 1px solid #f0f2f5;
  border-radius: 9px;
}

.quota-item span {
  color: #98a2b3;
  font-size: 11px;
}

.quota-item strong {
  overflow: hidden;
  color: #344054;
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.existing-space-actions {
  display: flex;
  justify-content: flex-end;
}

@media (max-width: 576px) {
  #addSpacePage {
    padding: 8px 0;
    background: none;
  }

  .space-card {
    border-radius: 12px;
  }

  .space-card :deep(.ant-card-head),
  .space-card :deep(.ant-card-body) {
    padding-right: 18px;
    padding-left: 18px;
  }

  .form-actions :deep(.ant-space) {
    display: flex;
    width: 100%;
  }

  .form-actions :deep(.ant-space-item),
  .form-actions :deep(.ant-btn) {
    flex: 1;
  }
}

@media (max-width: 960px) {
  .space-page-grid {
    max-width: 680px;
    margin: 0 auto;
    grid-template-columns: minmax(0, 1fr);
  }

  .level-guide-card {
    position: static;
  }
}
</style>
