<template>
  <div id="app">
    <Basiclayout />
  </div>
</template>

<script setup lang="ts">
import Basiclayout from './layouts/BasicLayout.vue';

// 已修改为在权限校验文件中获取
// //引入登录用户状态管理
// import { useLoginUserStore } from './stores/useLoginUserStore';
// const loginUserStore = useLoginUserStore();
// loginUserStore.fetchLoginUser()

</script>
<style scoped>

</style>
