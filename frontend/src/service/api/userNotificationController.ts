// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 POST /notification/list/page */
export async function userNotificationControllerListMyNotifications(
  body: API.UserNotificationQueryRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponsePageUserNotificationVO>('/notification/list/page', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /notification/read */
export async function userNotificationControllerMarkAsRead(
  body: API.NotificationReadRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseBoolean>('/notification/read', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 POST /notification/read/all */
export async function userNotificationControllerMarkAllAsRead(options?: { [key: string]: any }) {
  return request<API.BaseResponseInteger>('/notification/read/all', {
    method: 'POST',
    ...(options || {}),
  })
}

/** 此处后端没有提供注释 GET /notification/unread/count */
export async function userNotificationControllerCountUnread(options?: { [key: string]: any }) {
  return request<API.BaseResponseLong>('/notification/unread/count', {
    method: 'GET',
    ...(options || {}),
  })
}
