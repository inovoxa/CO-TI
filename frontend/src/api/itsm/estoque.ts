import request from '@/config/axios'

export interface Tipo {
  id?: number
  nome: string
  controle?: 'unidade' | 'quantidade'
  ativo?: boolean
}

export interface Item {
  id?: number
  tipoId?: number
  tipo?: string
  controle?: 'unidade' | 'quantidade'
  descricao: string
  identificador?: string
  linha?: string
  patrimonio?: string
  condicao: 'novo' | 'usado'
  situacao?: 'disponivel' | 'em_uso' | 'manutencao' | 'baixado'
  quantidade?: number
  minimo?: number
  baixo?: boolean
  dataCompra?: string
  fornecedor?: string
  notaFiscal?: string
  valor?: number
  garantiaAte?: string
  usadoPor?: string
  responsavel?: string
  /** Usuário que está com o item (quando foi escolhido na lista) */
  responsavelId?: number
  destino?: string
  observacao?: string
}

export interface Movimento {
  id: number
  tipo: string
  quantidade: number
  pessoa?: string
  pessoaId?: number
  destino?: string
  motivo?: string
  itemId?: number
  item?: string
  identificador?: string
  linha?: string
  patrimonio?: string
  tipoItem?: string
  chamadoId?: number
  /** Máquina do inventário em que a peça foi instalada (ou de que saiu) */
  ativoId?: number
  ativoNome?: string
  registradoPor?: string
  quando: string
  /** Termo de responsabilidade digital da retirada */
  termoId?: number
  termoSituacao?: 'pendente' | 'assinado' | 'cancelado'
  termoAssinadoEm?: string
}

/** Pessoa para o campo Pessoa do movimento: usuário do CO-TI (local ou do AD) ou conta só do AD */
export interface PessoaEstoque {
  origem: 'local' | 'ad' | 'ad-externo'
  usuarioId?: number
  login: string
  nome: string
  email?: string
  setor?: string
  unidadeId?: number
  unidade?: string
}

/** Itens em uso com um usuário */
export interface ComPessoa {
  userId: number
  itens: Item[]
}

export interface Resumo {
  tipoId: number
  tipo: string
  disponivel: number
  emUso: number
  manutencao: number
  baixos: number
}

export const getTipos = (): Promise<Tipo[]> => request.get({ url: '/itsm/estoque/tipos' })
export const salvarTipo = (data: Tipo): Promise<number> =>
  request.post({ url: '/itsm/estoque/tipo/salvar', data })
export const getResumo = (): Promise<Resumo[]> => request.get({ url: '/itsm/estoque/resumo' })
export const getPagina = (params: any): Promise<{ list: Item[]; total: number }> =>
  request.get({ url: '/itsm/estoque/page', params })
export const salvar = (data: Item): Promise<number> =>
  request.post({ url: '/itsm/estoque/salvar', data })
export const movimentar = (data: {
  itemId: number
  tipo: string
  quantidade: number
  pessoa?: string
  pessoaId?: number
  destino?: string
  motivo?: string
  chamadoId?: number
  ativoId?: number
}) => request.post({ url: '/itsm/estoque/movimentar', data })
export const getDoChamado = (chamadoId: number): Promise<Movimento[]> =>
  request.get({ url: '/itsm/estoque/do-chamado', params: { chamadoId } })
export const getRelatorio = (params: any): Promise<Item[]> =>
  request.get({ url: '/itsm/estoque/relatorio', params })
export const exportar = (params: any) => request.download({ url: '/itsm/estoque/exportar', params })
export const buscarPessoas = (busca: string): Promise<PessoaEstoque[]> =>
  request.get({ url: '/itsm/estoque/pessoas', params: { busca } })
export const getPessoa = (userId: number): Promise<PessoaEstoque | null> =>
  request.get({ url: '/itsm/estoque/pessoa', params: { userId } })
export const getComAsPessoas = (userIds: number[]): Promise<ComPessoa[]> =>
  request.get({ url: '/itsm/estoque/com-as-pessoas', params: { userIds: userIds.join(',') } })

/** Setor ou unidade de uma pessoa, para o campo do movimento */
export const destinoDe = (p?: PessoaEstoque | null) => p?.unidade || p?.setor || ''

/** Quem fez a última retirada do item (para sugerir na devolução) */
export const ultimaRetirada = async (itemId: number): Promise<Movimento | undefined> =>
  (await getHistorico(itemId)).find((m) => m.tipo === 'retirada' && m.pessoa)

export const getHistorico = (itemId: number): Promise<Movimento[]> =>
  request.get({ url: '/itsm/estoque/historico', params: { itemId } })
