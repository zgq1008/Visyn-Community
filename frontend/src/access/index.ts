import router from '@/router'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import ACCESS_ENUM, { type AccessType } from './accessEnum'
import checkAccess from './checkAccess'

/**
 * 全局路由权限守卫。
 * 页面只声明 meta.access，不需要在组件内重复编写权限校验。
 */
router.beforeEach(async (to) => {
  const loginUserStore = useLoginUserStore()
  await loginUserStore.ensureLoginUser()

  const needAccess = (to.meta.access as AccessType | undefined) ?? ACCESS_ENUM.NOT_LOGIN

  if (checkAccess(loginUserStore.loginUser, needAccess)) {
    return true
  }

  const isLoggedIn = Boolean(loginUserStore.loginUser.id)

  if (!isLoggedIn) {
    return {
      path: '/user/login',
      query: { redirect: to.fullPath },
    }
  }

  return {
    path: '/noAuth',
    query: { from: to.fullPath },
  }
})
