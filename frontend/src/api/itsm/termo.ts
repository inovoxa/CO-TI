import request from '@/config/axios'

/** Termo de responsabilidade digital (nasce na retirada de um item do estoque para um usuário do CO-TI) */
export interface Termo {
  id: number
  movimentoId: number
  itemId: number
  tipoItem?: string
  item?: string
  identificador?: string
  userId: number
  pessoa: string
  login?: string
  situacao: 'pendente' | 'assinado' | 'cancelado'
  /** SHA-256 do documento: o código de verificação */
  hash: string
  criadoEm: string
  assinadoEm?: string
  ip?: string
  encerradoEm?: string
  encerramento?: string
  avisadoEm?: string
  entreguePor?: string
  /** Só na consulta de um termo */
  documento?: string
  carimbo?: string
  integro?: boolean
}

export interface ContagensTermos {
  pendentes: number
  atrasados: number
  assinados: number
}

export const SITUACOES_TERMO: Record<
  string,
  { rotulo: string; tipo: 'warning' | 'success' | 'info' }
> = {
  pendente: { rotulo: 'Aguardando assinatura', tipo: 'warning' },
  assinado: { rotulo: 'Assinado', tipo: 'success' },
  cancelado: { rotulo: 'Cancelado', tipo: 'info' }
}

// a pessoa
export const getMeus = (): Promise<Termo[]> => request.get({ url: '/itsm/termo/meus' })
export const getMeusPendentes = (): Promise<number> =>
  request.get({ url: '/itsm/termo/meus/pendentes' })
export const getMeu = (id: number): Promise<Termo> =>
  request.get({ url: '/itsm/termo/meu', params: { id } })
export const assinar = (id: number, hash: string): Promise<Termo> =>
  request.post({ url: '/itsm/termo/assinar', data: { id, hash } })

// a equipe do estoque
export const getPagina = (params: any): Promise<{ list: Termo[]; total: number }> =>
  request.get({ url: '/itsm/termo/page', params })
export const getTermo = (id: number): Promise<Termo> =>
  request.get({ url: '/itsm/termo/get', params: { id } })
export const getContagens = (): Promise<ContagensTermos> =>
  request.get({ url: '/itsm/termo/contagens' })
export const cancelar = (id: number, motivo: string) =>
  request.post({ url: '/itsm/termo/cancelar', data: { id, motivo } })
export const reavisar = (id: number) => request.post({ url: '/itsm/termo/reavisar?id=' + id })
export const exportar = (params: any) => request.download({ url: '/itsm/termo/exportar', params })
export const getTexto = (): Promise<string> => request.get({ url: '/itsm/termo/texto' })
export const salvarTexto = (texto: string) =>
  request.put({ url: '/itsm/termo/texto', data: { texto } })
