// @ts-ignore
/* eslint-disable */
import request from '@/request'

/** 此处后端没有提供注释 POST /image-search/google */
export async function imageSearchControllerSearch(
  body: API.ImageSearchRequest,
  options?: { [key: string]: any }
) {
  return request<API.BaseResponseWebDetectionResult>('/image-search/google', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    data: body,
    ...(options || {}),
  })
}
