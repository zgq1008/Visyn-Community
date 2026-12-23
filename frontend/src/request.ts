import axios, { type AxiosInstance } from 'axios'
import { message } from 'ant-design-vue'
import JSONBig from 'json-bigint'

const jsonParser = JSONBig({ storeAsString: true })

// 创建axios实例
const myAxios: AxiosInstance = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:18081/api',
  timeout: 60000, // 请求超时时间60秒
  withCredentials: true, // 跨域请求时是否需要使用凭证cookie
  // 雪花 ID 超过 JavaScript 安全整数范围，解析为字符串以避免请求时 ID 被舍入。
  transformResponse: [
    (data) => {
      if (typeof data !== 'string' || !data) {
        return data
      }

      try {
        return jsonParser.parse(data)
      } catch {
        return data
      }
    },
  ],
})

// 全局请求拦截器
myAxios.interceptors.request.use(
  function (config) {
    // 在发送请求之前做些什么
    return config
  },
  function (error) {
    // 对请求错误做些什么
    return Promise.reject(error)
  },
)

// 全局响应拦截器
myAxios.interceptors.response.use(
  function (response) {
    // 2xx 范围内的状态码都会触发该函数。
    // 对响应数据做点什么
    const { data } = response
    //未登录
    if (data.code === 40100) {
      //不是获取用户信息的请求，并且用户目前不是已经在用户登录界面，则跳转页面
      if (
        !response.request.responseURL.includes('user/get/login') &&
        !window.location.pathname.includes('user/login')
      ) {
        message.warning('请先登录')
        const redirect = `${window.location.pathname}${window.location.search}${window.location.hash}`
        window.location.href = `/user/login?redirect=${encodeURIComponent(redirect)}`
      }
    }
    return response
  },
  function (error) {
    // 超出 2xx 范围的状态码都会触发该函数。
    // 对响应错误做点什么
    return Promise.reject(error)
  },
)

//导出实例
export default myAxios
