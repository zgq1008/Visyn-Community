import request from '@/request'

/**
 * 上传本地图片。
 *
 * OpenAPI 暂时将 multipart 文件参数生成为 JSON body，因此在非生成目录中保留适配层，
 * 避免重新生成接口代码后破坏文件上传。
 */
export const uploadPictureFile = (params: API.PictureUploadRequest, file: File) => {
  const formData = new FormData()
  formData.append('file', file)

  return request<API.BaseResponsePictureVO>('/picture/upload', {
    method: 'POST',
    params,
    data: formData,
  })
}
