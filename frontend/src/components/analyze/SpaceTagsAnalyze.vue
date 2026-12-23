<template>
  <div class="space-tag-analyze">
    <a-card title="空间图片标签分析">
      <v-chart :option="options" style="height:320px;max-width: 100%" :loading="loading" />
    </a-card>
  </div>
</template>

<script setup lang="ts">
import VChart from "vue-echarts"
import "echarts"
import "echarts-wordcloud"
import { computed, ref, watchEffect } from 'vue'
import {
  spaceAnalyzeControllerGetSpaceTagAnalyze
} from '@/service/api/spaceAnalyzeController.ts'
import { message } from 'ant-design-vue'
// 父组件传递参数
interface Props {
  queryAll?: boolean
  queryPublic?:boolean
  spaceId?: string | number
}
const props=withDefaults(defineProps<Props>(),{
  queryAll:false,
  queryPublic:false,
})
//图标选项 使用computed 动态计算
const options = computed(() => {
  const tagData = dataList.value.map((item) => ({
    name: item.tag,
    value: item.count,
  }))

  return {
    tooltip: {
      trigger: 'item',
      formatter: (params: { name: string; value: number }) =>
        `${params.name}: ${params.value} 次`,
    },
    series: [
      {
        type: 'wordCloud',
        gridSize: 10,
        sizeRange: [12, 50], // 字体大小范围
        rotationRange: [-90, 90],
        shape: 'circle',
        textStyle: {
          color: () =>
            `rgb(${Math.round(Math.random() * 255)}, ${Math.round(
              Math.random() * 255
            )}, ${Math.round(Math.random() * 255)})`, // 随机颜色
        },
        data: tagData,
      },
    ],
  }
})


//加载状态
const loading=ref<boolean>(false)
//图表数据
const dataList=ref<API.SpaceTagAnalyzeResponse[]>([])

/**
 * 加载数据
 */
const fetchData = async () => {
  loading.value = true
  const res = await spaceAnalyzeControllerGetSpaceTagAnalyze({
    queryAll: props.queryAll,
    queryPublic: props.queryPublic,
    spaceId: props.spaceId,
  })

  if (res.data.code === 0 && res.data.data) {
    dataList.value = res.data.data?? []
  } else {
    message.error('获取数据失败，' + res.data.message)
  }
  loading.value = false
}

/**
 * 监听变量，改变时触发数据的重新加载
 */
watchEffect(() => {
  fetchData()
})
</script>

<style scoped>

</style>
