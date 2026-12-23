import JSONBig from 'json-bigint'

type PictureId = string | number
type EventHandler = (data?: unknown) => void

const jsonParser = JSONBig({ storeAsString: true })

const getPictureEditWebSocketUrl = (pictureId: PictureId): string => {
  const apiBaseUrl = import.meta.env.VITE_API_BASE_URL || 'http://localhost:18081/api'
  const url = new URL(apiBaseUrl, window.location.origin)

  url.protocol = url.protocol === 'https:' ? 'wss:' : 'ws:'
  url.pathname = `${url.pathname.replace(/\/$/, '')}/ws/picture/edit`
  url.search = ''
  url.searchParams.set('pictureId', String(pictureId))

  return url.toString()
}

export default class PictureEditWebSocket {
  private readonly pictureId: PictureId
  private socket: WebSocket | null = null
  private readonly eventHandlers = new Map<string, Set<EventHandler>>()

  constructor(pictureId: PictureId) {
    this.pictureId = pictureId
  }

  connect(): void {
    this.disconnect()
    this.socket = new WebSocket(getPictureEditWebSocketUrl(this.pictureId))

    this.socket.onopen = () => {
      this.triggerEvent('open')
    }

    this.socket.onmessage = (event) => {
      if (typeof event.data !== 'string') {
        this.triggerEvent('error', new Error('收到无法解析的协作消息'))
        return
      }

      try {
        const message = jsonParser.parse(event.data) as { type?: string }
        if (!message.type) {
          throw new Error('协作消息缺少类型')
        }
        this.triggerEvent(message.type, message)
      } catch (error) {
        this.triggerEvent('error', error)
      }
    }

    this.socket.onclose = (event) => {
      this.triggerEvent('close', event)
    }

    this.socket.onerror = (error) => {
      this.triggerEvent('error', error)
    }
  }

  disconnect(): void {
    if (this.socket) {
      this.socket.close()
      this.socket = null
    }
  }

  sendMessage(message: object): boolean {
    if (!this.socket || this.socket.readyState !== WebSocket.OPEN) {
      return false
    }

    this.socket.send(JSON.stringify(message))
    return true
  }

  on(type: string, handler: EventHandler): void {
    const handlers = this.eventHandlers.get(type) ?? new Set<EventHandler>()
    handlers.add(handler)
    this.eventHandlers.set(type, handlers)
  }

  private triggerEvent(type: string, data?: unknown): void {
    this.eventHandlers.get(type)?.forEach((handler) => handler(data))
  }
}
