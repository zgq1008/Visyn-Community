import ACCESS_ENUM, { type AccessType } from './accessEnum'

type AccessUser = Pick<API.LoginUserVO, 'userRole'> | null | undefined

/**
 * 判断当前用户是否拥有指定页面权限。
 * 管理员同时拥有普通登录用户权限。
 */
const checkAccess = (
  loginUser: AccessUser,
  needAccess: AccessType = ACCESS_ENUM.NOT_LOGIN,
): boolean => {
  if (needAccess === ACCESS_ENUM.NOT_LOGIN) {
    return true
  }

  const loginUserAccess = loginUser?.userRole ?? ACCESS_ENUM.NOT_LOGIN

  if (needAccess === ACCESS_ENUM.USER) {
    return loginUserAccess === ACCESS_ENUM.USER || loginUserAccess === ACCESS_ENUM.ADMIN
  }

  if (needAccess === ACCESS_ENUM.ADMIN) {
    return loginUserAccess === ACCESS_ENUM.ADMIN
  }

  return false
}

export default checkAccess
