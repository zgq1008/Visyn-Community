<template>
  <a-result status="403" title="403" sub-title="抱歉，你没有权限访问这个页面。">
    <template #extra>
      <a-space>
        <a-button type="primary" @click="router.push('/')">返回首页</a-button>
        <a-button @click="router.back()">返回上一页</a-button>
      </a-space>
    </template>
  </a-result>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'

const router = useRouter()
</script>
