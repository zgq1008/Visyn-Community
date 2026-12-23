<template>
  <div class="space-user-analyze">
    <a-card title="空间图片用户上传行为分析">
      <v-chart :option="options" style="height:320px;max-width: 100%" :loading="loading" />
      <template #extra>
        <a-space>
          <a-segmented v-model:value="timeDimension" :options="timeDimensionOptions" />
          <a-input-search placeholder="请输出用户id" enter-button="搜索用户" @search="doSearch"></a-input-search>
        </a-space>
      </template>
    </a-card>
  </div>
</template>

<script setup lang="ts">
import VChart from "vue-echarts"
import "echarts"
import { computed, ref, watchEffect } from 'vue'
import { spaceAnalyzeControllerGetSpaceUserAnalyze } from '@/service/api/spaceAnalyzeController.ts'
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
//时间维度
const timeDimension=ref<'day' | 'week' | 'month'>('day')
const userId=ref<string>()
const timeDimensionOptions=[
  {
    label:'日',
    value:'day',
  },
  {
    label:'周',
    value:'week',
  },
  {
    label:'月',
    value:'month',
  },
]

//图标选项 使用computed 动态计算
const options = computed(() => {
  const periods = dataList.value.map((item) => item.period) // 时间区间
  const counts = dataList.value.map((item) => item.count) // 上传数量

  return {
    tooltip: { trigger: 'axis' },
    xAxis: { type: 'category', data: periods, name: '时间区间' },
    yAxis: { type: 'value', name: '上传数量' },
    series: [
      {
        name: '上传数量',
        type: 'line',
        data: counts,
        smooth: true, // 平滑折线
        emphasis: {
          focus: 'series',
        },
      },
    ],
  }
})


//加载状态
const loading=ref<boolean>(false)
//图表数据
const dataList=ref<API.SpaceUserAnalyzeResponse[]>([])

/**
 * 加载数据
 */
const fetchData = async () => {
  loading.value = true

  try {
    const res = await spaceAnalyzeControllerGetSpaceUserAnalyze({
      queryAll: props.queryAll,
      queryPublic: props.queryPublic,
      spaceId: props.spaceId,
      timeDimension: timeDimension.value,
      userId: userId.value,
    })

    if (res.data.code === 0) {
      dataList.value = res.data.data ?? []
    } else {
      message.error('获取数据失败，' + res.data.message)
    }
  } catch {
    message.error('获取用户上传数据失败')
  } finally {
    loading.value = false
  }
}


/**
 * 监听变量，改变时触发数据的重新加载
 */
watchEffect(() => {
  fetchData()
})

const doSearch = (value: string) => {
  userId.value = value;
}
</script>

<style scoped>

</style>
