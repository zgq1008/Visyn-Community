/**
 * 页面访问权限。
 * 权限由低到高依次为：游客、登录用户、管理员。
 */
export const ACCESS_ENUM = {
  NOT_LOGIN: 'notLogin',
  USER: 'user',
  ADMIN: 'admin',
} as const

export type AccessType = (typeof ACCESS_ENUM)[keyof typeof ACCESS_ENUM]

export default ACCESS_ENUM
