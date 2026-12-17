import request from '@/config/axios'
import qs from 'qs'

export interface NotifyMessageVO {
  id: number
  userId: number
  userType: number
  templateId: number
  templateCode: string
  templateNickname: string
  templateContent: string
  templateType: number
  templateParams: string
  readStatus: boolean
  readTime: Date
  createTime: Date
}

// 查询站内信消息列表
export const getNotifyMessagePage = async (params: PageParam) => {
  return await request.get({ url: '/system/notify-message/page', params })
}

// 获得我的站内信分页
export const getMyNotifyMessagePage = async (params: PageParam) => {
  return await request.get({ url: '/system/notify-message/my-page', params })
}

// 批量标记已读
export const updateNotifyMessageRead = async (ids) => {
  return await request.put({
    url: '/system/notify-message/update-read?' + qs.stringify({ ids: ids }, { indices: false })
  })
}

// 标记所有站内信为已读
export const updateAllNotifyMessageRead = async (categoria?: string) => {
  return await request.put({ url: '/system/notify-message/update-all-read', params: { categoria } })
}

// 获取当前用户的最新站内信列表
export const getUnreadNotifyMessageList = async (categoria?: string, size = 20) => {
  return await request.get({
    url: '/system/notify-message/get-unread-list',
    params: { categoria, size }
  })
}

/** Categoria do sino (Service Desk, Monitoramento...), se está ligada e quantas há sem ler */
export interface NotifyCategoria {
  id: string
  nome: string
  icone: string
  ativa: boolean
  naoLidas: number
}

export const getNotifyCategorias = async (): Promise<NotifyCategoria[]> => {
  return await request.get({ url: '/system/notify-message/categorias' })
}

/** Liga ou desliga a categoria no próprio sino (desligar marca as dela como lidas) */
export const alterarNotifyCategoria = async (categoria: string, ativa: boolean) => {
  return await request.put({
    url: '/system/notify-message/categoria',
    params: { categoria, ativa }
  })
}

// 获得当前用户的未读站内信数量
export const getUnreadNotifyMessageCount = async () => {
  return await request.get({ url: '/system/notify-message/get-unread-count' })
}
