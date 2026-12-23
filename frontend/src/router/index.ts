import { createRouter, createWebHistory } from 'vue-router'
import HomePage from '../pages/HomePage.vue'
import UserLoginPage from '../pages/user/UserLoginPage.vue'
import UserRegisterPage from '../pages/user/UserRegisterPage.vue'
import UserManagePage from '../pages/admin/UserManagePage.vue'
import ACCESS_ENUM from '@/access/accessEnum'
import PictureManagePage from '@/pages/admin/PictureManagePage.vue'
import SpaceManagePage from '@/pages/admin/SpaceManagePage.vue'
import SearchPicturePage from '@/pages/SearchPicturePage.vue'
import SpaceAnalyzePage from '@/pages/SpaceAnalyzePage.vue'
import SpaceUserManagePage from '@/pages/admin/SpaceUserManagePage.vue'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: '/',
      name: 'home',
      component: HomePage,
      meta: {
        access: ACCESS_ENUM.NOT_LOGIN,
      },
    },
    {
      path: '/user/login',
      name: '用户登录',
      component: UserLoginPage,
      meta: {
        access: ACCESS_ENUM.NOT_LOGIN,
        hideInMenu: true,
      },
    },
    {
      path: '/user/register',
      name: '用户注册',
      component: UserRegisterPage,
      meta: {
        access: ACCESS_ENUM.NOT_LOGIN,
        hideInMenu: true,
      },
    },
    {
      path: '/user/settings',
      name: '个人设置',
      component: () => import('../pages/user/UserSettingsPage.vue'),
      meta: {
        access: ACCESS_ENUM.USER,
        hideInMenu: true,
      },
    },
    {
      path: '/notifications',
      name: '消息中心',
      component: () => import('../pages/NotificationPage.vue'),
      meta: {
        access: ACCESS_ENUM.USER,
        hideInMenu: true,
      },
    },
    {
      path: '/admin/userManage',
      name: '用户管理',
      component: UserManagePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
      },
    },
    {
      path: '/noAuth',
      name: '无权限',
      component: () => import('../pages/user/NoAuthPage.vue'),
      meta: {
        access: ACCESS_ENUM.NOT_LOGIN,
        hideInMenu: true,
      },
    },
    {
      path: '/add_picture',
      name: '创建图片',
      component: () => import('../pages/AddPicturePage.vue'),
      meta: {
        title: '创建图片',
        access: ACCESS_ENUM.USER,
      },
    },
    {
      path: '/add_picture/batch',
      name: '批量创建图片',
      component: () => import('../pages/admin/AddPictureBatchPage.vue'),
      meta: {
        title: '批量创建图片',
        access: ACCESS_ENUM.ADMIN,
        hideInMenu: true,
      },
    },
    {
      path: '/picture/:id',
      name: '图片详情',
      component: () => import('../pages/PictureDetailPage.vue'),
      props: true,
      meta: {
        title: '图片详情',
        access: ACCESS_ENUM.NOT_LOGIN,
        hideInMenu: true,
      },
    },
    {
      path: '/my_space',
      name: '我的空间',
      component: () => import('../pages/MySpacePage.vue'),
      meta: {
        access: ACCESS_ENUM.USER,
        hideInMenu: true,
      },
    },
    {
      path: '/my_teams',
      name: '我的团队',
      component: () => import('../pages/MyTeamsPage.vue'),
      meta: {
        access: ACCESS_ENUM.USER,
        hideInMenu: true,
      },
    },
    {
      path: '/space/:id',
      name: '空间详情',
      component: () => import('../pages/SpaceDetailPage.vue'),
      props: true,
      meta: {
        access: ACCESS_ENUM.USER,
        hideInMenu: true,
      },
    },
    {
      path: '/admin/pictureManage',
      name: '图片管理',
      component: PictureManagePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
      },
    },
    {
      path: '/admin/spaceManage',
      name: '空间管理',
      component: SpaceManagePage,
      meta: {
        access: ACCESS_ENUM.ADMIN,
      },
    },
    {
      path: '/spaceUserManage/:id',
      name: '空间成员管理',
      component: SpaceUserManagePage,
      props: true,
      meta: {
        access: ACCESS_ENUM.USER,
        hideInMenu: true,
      },
    },
    {
      path: '/search_picture',
      name: '图片搜索',
      component: SearchPicturePage,
      meta: {
        access: ACCESS_ENUM.USER,
        hideInMenu: true,
      },
    },
    {
      path: '/add_space',
      name: '创建或编辑空间',
      component: () => import('../pages/admin/AddSpacePage.vue'),
      meta: {
        access: ACCESS_ENUM.USER,
        hideInMenu: true,
      },
    },
    {
      path: '/space_analyze',
      name: '空间分析',
      component: SpaceAnalyzePage,
    },
    {
      path: '/about',
      name: 'about',
      //懒加载 访问该页面时才加载该页面的组件
      component: () => import('../views/AboutView.vue'),
      meta: {
        access: ACCESS_ENUM.NOT_LOGIN,
        hideInMenu: true,
      },
    },
  ],
})

export default router
