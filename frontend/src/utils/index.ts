import { saveAs } from 'file-saver'

/** 格式化文件大小。 */
export const formatSize = (size?: number): string => {
  if (size === undefined || size === null || Number.isNaN(size)) {
    return '未知'
  }

  if (size < 1024) {
    return `${size} B`
  }

  if (size < 1024 * 1024) {
    return `${(size / 1024).toFixed(2)} KB`
  }

  if (size < 1024 * 1024 * 1024) {
    return `${(size / 1024 / 1024).toFixed(2)} MB`
  }

  return `${(size / 1024 / 1024 / 1024).toFixed(2)} GB`
}

/** 下载指定 URL 的图片。 */
export const downloadImage = (url?: string, fileName?: string): void => {
  if (!url) {
    return
  }

  saveAs(url, fileName)
}

/** 根据图片名称和 URL 生成安全的下载文件名。 */
export const getPictureFileName = (name?: string, url?: string): string => {
  const safeName = (name?.trim() || 'picture').replace(/[\\/:*?"<>|]/g, '_')
  const extension = url?.split('?')[0]?.match(/\.([a-zA-Z0-9]+)$/)?.[1]

  return extension ? `${safeName}.${extension}` : safeName
}
/**
 *将颜色转换为标准RGB格式
 */
export function toHexColor(input: string) {
  // 去掉 0x 前缀
  const colorValue = input.startsWith('0x') ? input.slice(2) : input

  // 将剩余部分解析为十六进制数，再转成 6 位十六进制字符串
  const hexColor = parseInt(colorValue, 16).toString(16).padStart(6, '0')

  // 返回标准 #RRGGBB 格式
  return `#${hexColor}`
}

