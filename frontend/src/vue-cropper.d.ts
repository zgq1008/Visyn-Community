// 仅补齐 vue-cropper 依赖内部单文件组件的声明。
declare module '*vue-cropper.vue' {
  import type { DefineComponent } from 'vue'

  const component: DefineComponent
  export default component
}
