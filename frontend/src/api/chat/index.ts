import request from '@/config/axios'

export interface Pessoa {
  id: number
  nome: string
  unidade?: string
  avatar?: string
  online?: boolean
  /** portal aberto, mas em segundo plano */
  inativo?: boolean
  /** visto por último: quando esteve com o portal à vista (ms) */
  vistoEm?: number
}

export interface Membro {
  id: number
  nome: string
  unidade?: string
  avatar?: string
  papel: 'admin' | 'membro'
  online?: boolean
  inativo?: boolean
  /** visto por último (ms) */
  vistoEm?: number
  /** até onde a pessoa leu: é o "visto por" */
  ultimaLidaSeq?: number
}

export interface Conversa {
  id: number
  tipo: 'direta' | 'grupo'
  nome: string
  avatar?: string
  outroId?: number
  /** conversa direta: unidade (setor) da outra pessoa */
  unidade?: string
  online?: boolean
  inativo?: boolean
  /** conversa direta: quando a outra pessoa foi vista por último (ms) */
  vistoEm?: number
  /** conversa direta com pessoa desativada no sistema */
  desativado?: boolean
  silenciada?: boolean
  fixada?: boolean
  ausente?: boolean
  ausenteAte?: string
  papel: 'admin' | 'membro'
  naoLidas: number
  ultimaSeq: number
  ultimaLidaSeq: number
  desdeSeq: number
  ultimoTexto?: string
  ultimaMensagemEm?: number
  membros?: Membro[]
}

export interface Anexo {
  id: number
  nome: string
  tamanho: number
  imagem: boolean
  /** o arquivo já foi apagado pela limpeza de anexos */
  expirado?: boolean
}

export interface ConfigChat {
  anexosLigados: boolean
  anexoMaxMb: number
  /** 0 = os anexos ficam para sempre */
  anexosHoras: number
}

export const getConfig = (): Promise<ConfigChat> => request.get({ url: '/chat/config' })

export interface Mensagem {
  id: number
  conversaId: number
  seq: number
  remetenteId: number
  remetente: string
  /** unidade (setor) de quem escreveu */
  unidade?: string
  avatar?: string
  tipo: 'texto' | 'sistema' | 'auto'
  conteudo?: string
  apagada: boolean
  editada: boolean
  clienteId?: string
  resposta?: { id: number; remetente: string; trecho: string }
  mencoes: Pessoa[]
  anexos: Anexo[]
  criadaEm: number
  reacoes?: Reacao[]
  /** Encaminhada de outra conversa */
  encaminhada?: boolean
}

/** Um anexo já trocado na conversa */
export interface AnexoDaConversa {
  anexo: Anexo
  /** Número da mensagem, para ir até ela */
  seq: number
  remetente: string
  enviadoEm: number
}

export interface Reacao {
  emoji: string
  pessoas: Pessoa[]
}

/** Reações rápidas aceitas pelo servidor, na mesma ordem */
export const REACOES = ['👍', '✅', '❤️', '😂', '😮', '🙏']

export interface Ausencia {
  ativa: boolean
  mensagem?: string
  inicio?: string
  fim?: string
}

export interface Achado {
  mensagem: Mensagem
  conversa: string
}

export const getPessoas = (busca: string): Promise<Pessoa[]> =>
  request.get({ url: '/chat/pessoas', params: { busca } })
export const getAusencia = (): Promise<Ausencia> => request.get({ url: '/chat/ausencia' })
export const salvarAusencia = (data: Ausencia) => request.post({ url: '/chat/ausencia', data })
export const presenca = (ativo: boolean) =>
  request.post({ url: '/chat/presenca', params: { ativo } })
export const preferencia = (data: { conversaId: number; silenciada?: boolean; fixada?: boolean }) =>
  request.post({ url: '/chat/conversa/preferencia', data })
export const digitando = (conversaId: number) =>
  request.post({ url: '/chat/digitando', params: { conversaId } })
export const reagir = (mensagemId: number, emoji: string) =>
  request.post({ url: '/chat/reagir', data: { mensagemId, emoji } })
export const getConversas = (): Promise<Conversa[]> => request.get({ url: '/chat/conversas' })
export const getConversa = (id: number): Promise<Conversa> =>
  request.get({ url: '/chat/conversa', params: { id } })
export const getNaoLidas = (): Promise<number> => request.get({ url: '/chat/nao-lidas' })
export const abrirDireta = (userId: number): Promise<number> =>
  request.post({ url: '/chat/direta', data: { userId } })
export const criarGrupo = (data: { nome: string; membros: number[] }): Promise<number> =>
  request.post({ url: '/chat/grupo', data })
export const renomearGrupo = (data: { conversaId: number; nome: string }) =>
  request.post({ url: '/chat/grupo/renomear', data })
export const adicionarMembros = (data: { conversaId: number; userIds: number[] }) =>
  request.post({ url: '/chat/grupo/adicionar', data })
export const removerMembro = (conversaId: number, userId: number) =>
  request.delete({ url: '/chat/grupo/remover', params: { conversaId, userId } })
export const sairDoGrupo = (conversaId: number) =>
  request.post({ url: '/chat/grupo/sair', params: { conversaId } })
export const getMensagens = (params: {
  conversaId: number
  antesDe?: number
  depoisDe?: number
  limite?: number
}): Promise<Mensagem[]> => request.get({ url: '/chat/mensagens', params })
export const enviar = (data: {
  conversaId: number
  clienteId: string
  conteudo: string
  respostaId?: number
  mencoes: number[]
  anexoIds: number[]
}): Promise<Mensagem> => request.post({ url: '/chat/enviar', data })
/** Encaminha a mensagem (texto e anexos) para outras conversas; devolve em quantas entrou */
export const encaminhar = (mensagemId: number, conversaIds: number[]): Promise<number> =>
  request.post({ url: '/chat/encaminhar', data: { mensagemId, conversaIds } })
export const getAnexosDaConversa = (conversaId: number): Promise<AnexoDaConversa[]> =>
  request.get({ url: '/chat/anexos', params: { conversaId } })
export const editar = (data: { mensagemId: number; conteudo: string; mencoes: number[] }) =>
  request.post({ url: '/chat/editar', data })
export const apagar = (mensagemId: number) =>
  request.delete({ url: '/chat/apagar', params: { mensagemId } })
export const marcarLida = (conversaId: number, seq: number) =>
  request.post({ url: '/chat/lida', data: { conversaId, seq } })
export const buscar = (texto: string, conversaId?: number): Promise<Achado[]> =>
  request.get({ url: '/chat/buscar', params: { texto, conversaId } })
export const anexar = (conversaId: number, arquivo: File): Promise<Anexo> => {
  const data = new FormData()
  data.append('conversaId', String(conversaId))
  data.append('arquivo', arquivo)
  // upload devolve a resposta inteira ({ code, data, msg }), diferente de get e post
  return request.upload({ url: '/chat/anexo', data }).then((r: any) => r?.data ?? r)
}
export const baixarAnexo = (id: number): Promise<Blob> =>
  request.download({ url: '/chat/anexo/baixar', params: { id } })
