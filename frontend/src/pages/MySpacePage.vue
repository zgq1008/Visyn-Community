<template>
  <div id="mySpacePage">
    <p>正在跳转，请稍后...</p>
  </div>
</template>

<script setup lang="ts">
import { onMounted } from 'vue'
import { message } from 'ant-design-vue'
import { useRouter } from 'vue-router'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import { spaceControllerListSpaceVoByPage } from '@/service/api/spaceController'
import { SPACE_TYPE_ENUM } from '@/constants/space'

const router = useRouter()
const loginUserStore = useLoginUserStore()

const goToCreatePrivateSpace = async (): Promise<void> => {
  await router.replace({
    path: '/add_space',
    query: { spaceType: String(SPACE_TYPE_ENUM.PRIVATE) },
  })
  message.warn('请先创建私有空间')
}

const checkUserSpace = async (): Promise<void> => {
  const loginUser = loginUserStore.loginUser
  if (!loginUser?.id) {
    await router.replace('/user/login')
    return
  }

  const res = await spaceControllerListSpaceVoByPage({
    userId: loginUser.id,
    current: 1,
    pageSize: 1,
    spaceType: SPACE_TYPE_ENUM.PRIVATE,
  })

  if (res.data.code === 0) {
    const space = res.data.data?.records?.[0]
    if (space?.id) {
      await router.replace(`/space/${space.id}`)
    } else {
      await goToCreatePrivateSpace()
    }
  } else {
    message.error(`加载我的空间失败：${res.data.message ?? '未知错误'}`)
  }
}

onMounted(() => {
  void checkUserSpace()
})
</script>

<style scoped></style>
