import request from '@/config/axios'

/** 0 fora, 1 no ar, 2 pendente, 3 manutenção */
export const ESTADOS: Record<
  number,
  { rotulo: string; cor: 'success' | 'warning' | 'danger' | 'info' }
> = {
  0: { rotulo: 'Fora do ar', cor: 'danger' },
  1: { rotulo: 'No ar', cor: 'success' },
  2: { rotulo: 'Pendente', cor: 'warning' },
  3: { rotulo: 'Manutenção', cor: 'info' }
}

export const TIPOS = [
  { valor: 'http', rotulo: 'HTTP(S)', ajuda: 'Responde com um código aceito' },
  {
    valor: 'palavra',
    rotulo: 'HTTP(S) + palavra-chave',
    ajuda: 'A resposta contém (ou não) um texto'
  },
  {
    valor: 'json',
    rotulo: 'HTTP(S) + consulta JSON',
    ajuda: 'Um valor do JSON confere com o esperado'
  },
  { valor: 'tcp', rotulo: 'Porta TCP', ajuda: 'A porta aceita conexão' },
  { valor: 'ping', rotulo: 'Ping', ajuda: 'O host responde ao ping (ICMP)' },
  { valor: 'dns', rotulo: 'DNS', ajuda: 'O nome resolve (e, se quiser, para o valor esperado)' },
  { valor: 'push', rotulo: 'Push', ajuda: 'O serviço chama uma URL de tempos em tempos' },
  { valor: 'manual', rotulo: 'Manual', ajuda: 'O estado é escolhido à mão' },
  { valor: 'postgres', rotulo: 'PostgreSQL', ajuda: 'Conecta e roda uma consulta' },
  { valor: 'mysql', rotulo: 'MySQL / MariaDB', ajuda: 'Conecta e roda uma consulta' },
  { valor: 'sqlserver', rotulo: 'SQL Server', ajuda: 'Conecta e roda uma consulta' },
  { valor: 'oracle', rotulo: 'Oracle', ajuda: 'Conecta e roda uma consulta' },
  { valor: 'snmp', rotulo: 'SNMP', ajuda: 'Lê um OID (switch, roteador, nobreak, impressora)' },
  { valor: 'docker', rotulo: 'Container Docker', ajuda: 'O container está rodando (e saudável)' },
  { valor: 'redis', rotulo: 'Redis', ajuda: 'Responde PONG' },
  { valor: 'mongodb', rotulo: 'MongoDB', ajuda: 'Responde ao ping' },
  { valor: 'smtp', rotulo: 'SMTP', ajuda: 'O servidor de e-mail aceita conexão (e TLS)' },
  { valor: 'radius', rotulo: 'RADIUS', ajuda: 'Aceita o login de um usuário de teste' },
  {
    valor: 'mqtt',
    rotulo: 'MQTT',
    ajuda: 'O broker aceita conexão (e, se quiser, há mensagem no tópico)'
  },
  { valor: 'rabbitmq', rotulo: 'RabbitMQ', ajuda: 'A API de gerenciamento responde sem alarmes' },
  {
    valor: 'kuma',
    rotulo: 'Uptime Kuma (ao vivo)',
    ajuda: 'O Kuma verifica; aqui aparece o estado que ele informa'
  }
]

/** Tipos que usam usuário, senha ou opções próprias (não passam pela planilha) */
export const TIPOS_SERVICO = [
  'postgres',
  'mysql',
  'sqlserver',
  'oracle',
  'snmp',
  'docker',
  'redis',
  'mongodb',
  'smtp',
  'radius',
  'mqtt',
  'rabbitmq',
  'kuma'
]
export const TIPOS_SQL = ['postgres', 'mysql', 'sqlserver', 'oracle']
export const PORTA_PADRAO: Record<string, number> = {
  postgres: 5432,
  mysql: 3306,
  sqlserver: 1433,
  oracle: 1521,
  snmp: 161,
  redis: 6379,
  mongodb: 27017,
  smtp: 25,
  radius: 1812,
  mqtt: 1883
}

export const PAPEIS = [
  { valor: 'principal', rotulo: 'Link principal da unidade' },
  { valor: 'redundante', rotulo: 'Link redundante' },
  { valor: 'servico', rotulo: 'Serviço' }
]

export const CANAIS = [
  { valor: 'email', rotulo: 'E-mail' },
  { valor: 'matrix', rotulo: 'Matrix' },
  { valor: 'telegram', rotulo: 'Telegram' },
  { valor: 'webhook', rotulo: 'Webhook' }
]

export const DIAS = ['', 'Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb', 'Dom']

export interface Batida {
  momento: string
  estado: number
  latenciaMs?: number
  msg?: string
  importante?: boolean
}

export interface Monitor {
  id?: number
  nome: string
  descricao?: string
  tipo: string
  alvo?: string
  porta?: number
  metodo?: string
  corpo?: string
  cabecalhos?: string
  codigosAceitos?: string
  palavra?: string
  palavraInvertida?: boolean
  jsonCaminho?: string
  jsonOperador?: string
  jsonEsperado?: string
  dnsTipo?: string
  dnsServidor?: string
  dnsEsperado?: string
  usuario?: string
  /** só ida: a senha guardada nunca volta (ver senhaDefinida) */
  senha?: string
  segredo?: string
  banco?: string
  consulta?: string
  tls?: boolean
  snmpVersao?: string
  snmpNivel?: string
  snmpAuth?: string
  snmpPriv?: string
  smtpSeguranca?: string
  dockerHostId?: number
  /** tipo kuma: de qual Uptime Kuma vem o estado; o id (ou nome) do monitor lá vai em consulta */
  kumaServidorId?: number
  senhaDefinida?: boolean
  segredoDefinido?: boolean
  intervaloS?: number
  tentativas?: number
  intervaloTentativaS?: number
  tempoLimiteS?: number
  reenviarACada?: number
  invertido?: boolean
  ignorarTls?: boolean
  maxRedirecionamentos?: number
  lentoMs?: number
  certAvisoDias?: number
  unidadeId?: number
  papel?: string
  deptId?: number
  abrirChamado?: boolean
  chamadoCategoriaId?: number
  chamadoUrgencia?: number
  chamadoSolucionar?: boolean
  ativo?: boolean
  canalIds?: number[]
  pushToken?: string
  kumaId?: number
}

export interface MonitorResp {
  id: number
  nome: string
  tipo: string
  alvo?: string
  porta?: number
  unidadeId?: number
  unidadeNome?: string
  papel: string
  ativo: boolean
  intervaloS: number
  estado?: number
  lento?: boolean
  estadoDesde?: string
  ultimaVerificacao?: string
  ultimaLatenciaMs?: number
  ultimaMsg?: string
  certDias?: number
  chamadoId?: number
  emManutencao?: boolean
  historico: Batida[]
  uptime24h?: number
  uptime30d?: number
  latenciaMedia24h?: number
}

export interface Evento {
  monitorId: number
  monitorNome: string
  momento: string
  estado: number
  msg?: string
  duracaoAnteriorS?: number
}

export interface Detalhe {
  config: Monitor
  estado: MonitorResp
  eventos: Evento[]
  uptime1a?: number
  pushUrl?: string
  manutencoes: string[]
}

export interface Ponto {
  momento: string
  media?: number
  minima?: number
  maxima?: number
  falhas: number
  total: number
}

export interface Contagens {
  todos: number
  noAr: number
  fora: number
  pendente: number
  manutencao: number
  pausado: number
  lento: number
  certificadoVencendo: number
}

export interface Manutencao {
  id?: number
  titulo: string
  descricao?: string
  tipo: string
  ativa?: boolean
  inicio?: string
  fim?: string
  diasSemana?: number[]
  horaInicio?: string
  horaFim?: string
  unidadeId?: number
  monitorIds?: number[]
  valendo?: boolean
  unidadeNome?: string
  monitorNomes?: string[]
}

export interface Canal {
  id?: number
  nome: string
  tipo: string
  config?: Record<string, any>
  padrao?: boolean
  ativo?: boolean
  monitores?: number
}

/** Importação de planilha: `de` vazio é dado adicionado; `para` vazio é dado removido */
export interface ImportacaoMudanca {
  campo: string
  de?: string
  para?: string
}
export interface ImportacaoItem {
  id?: number
  nome: string
  mudancas: ImportacaoMudanca[]
  aviso?: string
}
export interface ImportacaoPrevia {
  novos: ImportacaoItem[]
  alterados: ImportacaoItem[]
  ausentes: ImportacaoItem[]
  semMudanca: number
  recusados: number
  erros: string[]
  /** só nas unidades: departamentos que a importação vai criar */
  departamentos?: string[]
}
export interface ImportacaoResultado {
  adicionados: number
  atualizados: number
  removidos: number
  semMudanca: number
  recusados: number
}

/** request.upload devolve a resposta inteira ({ code, data, msg }), ao contrário de get e post. */
const enviarPlanilha = async <T>(url: string, data: object): Promise<T> =>
  (await request.upload<{ data: T }>({ url, data })).data

export interface Unidade {
  id?: number
  nome: string
  deptId?: number
  cep?: string
  logradouro?: string
  numero?: string
  complemento?: string
  bairro?: string
  cidade?: string
  uf?: string
  latitude?: number
  longitude?: number
  ativa?: boolean
  deptNome?: string
  monitores?: number
  manutencoes?: number
  telefones?: number
}

export interface Coordenadas {
  latitude: number
  longitude: number
  precisao: 'endereco' | 'rua' | 'cep' | 'cidade'
  descricao?: string
}

export interface ItemKuma {
  kumaId: number
  nome: string
  tipoKuma?: string
  tipo?: string
  alvo?: string
  ativo?: boolean
  jaImportado?: boolean
  aviso?: string
}

export interface AnaliseKuma {
  token: string
  monitores: ItemKuma[]
  canais: ItemKuma[]
  manutencoes: ItemKuma[]
  batidas30d: number
  etiquetas: number
}

export interface ResultadoKuma {
  monitores: number
  canais: number
  manutencoes: number
  batidas: number
  avisos: string[]
}

// ---------------------------------------------------------------- monitores
export const exportarMonitores = (params: any): Promise<Blob> =>
  request.download({ url: '/monitoramento/monitor/exportar', params })
export const analisarImportacaoMonitores = (arquivo: File) =>
  enviarPlanilha<ImportacaoPrevia>('/monitoramento/monitor/importar/analisar', { arquivo })
export const importarMonitores = (arquivo: File, removerIds: number[]) =>
  enviarPlanilha<ImportacaoResultado>('/monitoramento/monitor/importar', {
    arquivo,
    removerIds: removerIds.join(',')
  })
export const getMonitores = (params: any) =>
  request.get({ url: '/monitoramento/monitor/page', params })
export const getContagens = (): Promise<Contagens> =>
  request.get({ url: '/monitoramento/monitor/contagens' })
export const getMonitoresSimples = (): Promise<
  { id: number; nome: string; unidadeId?: number }[]
> => request.get({ url: '/monitoramento/monitor/simples' })
export const getMonitor = (id: number): Promise<Detalhe> =>
  request.get({ url: '/monitoramento/monitor/get', params: { id } })
export const getSerie = (id: number, periodo: string): Promise<Ponto[]> =>
  request.get({ url: '/monitoramento/monitor/serie', params: { id, periodo } })
export const getEventos = (dias = 7): Promise<Evento[]> =>
  request.get({ url: '/monitoramento/monitor/eventos', params: { dias } })
export const salvarMonitor = (data: Monitor): Promise<number> =>
  request.post({ url: '/monitoramento/monitor/save', data })
export const testarMonitor = (
  data: Monitor
): Promise<{ ok: boolean; latenciaMs?: number; msg: string; certDias?: number }> =>
  request.post({ url: '/monitoramento/monitor/testar', data })
export const ativarMonitor = (id: number, ativo: boolean) =>
  request.post({ url: '/monitoramento/monitor/ativar', params: { id, ativo } })
export const verificarMonitor = (id: number) =>
  request.post({ url: '/monitoramento/monitor/verificar', params: { id } })
export const marcarManual = (id: number, noAr: boolean, msg?: string) =>
  request.post({ url: '/monitoramento/monitor/manual', params: { id, noAr, msg } })
export const excluirMonitor = (id: number) =>
  request.delete({ url: '/monitoramento/monitor/delete', params: { id } })
/** Unidade que o nome do monitor indica; null quando nenhuma se destaca (aí a escolha é à mão). */
export const sugerirUnidade = (nome: string): Promise<number | null> =>
  request.get({ url: '/monitoramento/monitor/sugerir-unidade', params: { nome } })
/** Os marcados (ids) ou, com todos, tudo o que o filtro alcança. Devolve quantos foram alcançados. */
export const executarLote = (data: {
  acao: 'excluir' | 'pausar' | 'retomar'
  ids?: number[]
  todos?: boolean
  busca?: string
  tipo?: string
  situacao?: string
  unidadeId?: number
  papel?: string
}): Promise<number> => request.post({ url: '/monitoramento/monitor/lote', data, timeout: 300000 })

// ---------------------------------------------------------------- manutenções, canais e unidades
export const getManutencoes = (): Promise<Manutencao[]> =>
  request.get({ url: '/monitoramento/manutencao/list' })
export const exportarManutencoes = (): Promise<Blob> =>
  request.download({ url: '/monitoramento/manutencao/exportar' })
export const salvarManutencao = (data: Manutencao): Promise<number> =>
  request.post({ url: '/monitoramento/manutencao/save', data })
export const ativarManutencao = (id: number, ativa: boolean) =>
  request.post({ url: '/monitoramento/manutencao/ativar', params: { id, ativa } })
export const excluirManutencao = (id: number) =>
  request.delete({ url: '/monitoramento/manutencao/delete', params: { id } })

export interface DockerHost {
  id?: number
  nome: string
  url: string
  ca?: string
  certificado?: string
  /** só ida; ver chaveDefinida */
  chave?: string
  chaveDefinida?: boolean
  monitores?: number
}
export const getDockerHosts = (): Promise<DockerHost[]> =>
  request.get({ url: '/monitoramento/docker-host/list' })
export const salvarDockerHost = (data: DockerHost): Promise<number> =>
  request.post({ url: '/monitoramento/docker-host/save', data })
export const testarDockerHost = (data: DockerHost): Promise<string> =>
  request.post({ url: '/monitoramento/docker-host/testar', data })
export const excluirDockerHost = (id: number) =>
  request.delete({ url: '/monitoramento/docker-host/delete', params: { id } })

// ---------------------------------------------------------------- Uptime Kuma ao vivo (/metrics)
export interface KumaServidor {
  id?: number
  nome: string
  url: string
  /** só no login comum (Kuma sem chave de API) */
  usuario?: string
  /** só ida; ver chaveDefinida */
  chave?: string
  chaveDefinida?: boolean
  ignorarTls?: boolean
  monitores?: number
}
export interface ItemAoVivo {
  chave: string
  nome?: string
  tipoKuma?: string
  alvo?: string
  estado?: number
  situacao: 'novo' | 'igual' | 'muda' | 'sumiu' | 'ignorado'
  monitorId?: number
  monitorNome?: string
  mudanca?: string
}
export const getKumaServidores = (): Promise<KumaServidor[]> =>
  request.get({ url: '/monitoramento/kuma-servidor/list' })
export const salvarKumaServidor = (data: KumaServidor): Promise<number> =>
  request.post({ url: '/monitoramento/kuma-servidor/save', data })
export const testarKumaServidor = (data: KumaServidor): Promise<string> =>
  request.post({ url: '/monitoramento/kuma-servidor/testar', data })
export const excluirKumaServidor = (id: number) =>
  request.delete({ url: '/monitoramento/kuma-servidor/delete', params: { id } })
export const previaKuma = (id: number): Promise<{ itens: ItemAoVivo[] }> =>
  request.get({ url: '/monitoramento/kuma-servidor/previa', params: { id } })
export const sincronizarKuma = (data: {
  servidorId: number
  adicionar: string[]
  atualizar: number[]
  remover: number[]
  /** chaves do Kuma que não devem ser trazidas */
  ignorar?: string[]
  /** chaves ignoradas que voltam a aparecer como novas */
  voltar?: string[]
  unidadeId?: number
  abrirChamado?: boolean
  intervaloS?: number
}): Promise<{
  adicionados: number
  atualizados: number
  removidos: number
  ignorados: number
  voltaram: number
}> => request.post({ url: '/monitoramento/kuma-servidor/sincronizar', data, timeout: 120000 })

export const getCanais = (): Promise<Canal[]> => request.get({ url: '/monitoramento/canal/list' })
export const exportarCanais = (): Promise<Blob> =>
  request.download({ url: '/monitoramento/canal/exportar' })
export const salvarCanal = (data: Canal): Promise<number> =>
  request.post({ url: '/monitoramento/canal/save', data })
export const testarCanal = (id: number): Promise<string | null> =>
  request.post({ url: '/monitoramento/canal/testar', params: { id } })
export const excluirCanal = (id: number) =>
  request.delete({ url: '/monitoramento/canal/delete', params: { id } })

export const getUnidades = (): Promise<Unidade[]> =>
  request.get({ url: '/monitoramento/unidade/list' })
export const salvarUnidade = (data: Unidade): Promise<number> =>
  request.post({ url: '/monitoramento/unidade/save', data })
export const exportarUnidades = (): Promise<Blob> =>
  request.download({ url: '/monitoramento/unidade/exportar' })
export const analisarImportacaoUnidades = (arquivo: File) =>
  enviarPlanilha<ImportacaoPrevia>('/monitoramento/unidade/importar/analisar', { arquivo })
export const importarUnidades = (arquivo: File, removerIds: number[]) =>
  enviarPlanilha<ImportacaoResultado>('/monitoramento/unidade/importar', {
    arquivo,
    removerIds: removerIds.join(',')
  })
export const excluirUnidade = (id: number) =>
  request.delete({ url: '/monitoramento/unidade/delete', params: { id } })
/** Junta a repetida (origem) na que fica (destino): monitores, manutenções e telefones passam para ela. */
export const juntarUnidades = (
  origemId: number,
  destinoId: number
): Promise<{ monitores: number; manutencoes: number; telefones: number }> =>
  request.post({ url: '/monitoramento/unidade/juntar', params: { origemId, destinoId } })
export const buscarCep = (
  cep: string
): Promise<{ cep: string; logradouro?: string; bairro?: string; cidade?: string; uf?: string }> =>
  request.get({ url: '/monitoramento/unidade/cep', params: { cep } })
export const geocodificar = (data: Partial<Unidade>): Promise<Coordenadas> =>
  request.post({ url: '/monitoramento/unidade/geocodificar', data })

// ---------------------------------------------------------------- importar do Uptime Kuma
/** Corpo bruto (sem multipart): o kuma.db passa do limite de upload comum */
export const analisarKuma = (
  arquivo: File,
  progresso?: (p: number) => void
): Promise<AnaliseKuma> =>
  request.put({
    url: '/monitoramento/importar/kuma',
    data: arquivo,
    headersType: 'application/octet-stream',
    timeout: 900000,
    onUploadProgress: (e: any) =>
      progresso && e.total && progresso(Math.round((e.loaded * 100) / e.total))
  })
export const confirmarKuma = (data: {
  token: string
  historicoDias: number
  canais: boolean
  manutencoes: boolean
  ignorar: number[]
  unidadeId?: number
}): Promise<ResultadoKuma> =>
  request.post({ url: '/monitoramento/importar/kuma/confirmar', data, timeout: 900000 })

// ---------------------------------------------------------------- apoio
export const duracao = (s?: number) => {
  if (s === undefined || s === null) return '—'
  if (s < 60) return `${s} s`
  const min = Math.floor(s / 60)
  if (min < 60) return `${min} min`
  const h = Math.floor(min / 60)
  if (h < 24) return `${h} h${min % 60 ? ` ${min % 60} min` : ''}`
  return `${Math.floor(h / 24)} d${h % 24 ? ` ${h % 24} h` : ''}`
}
export const quando = (d?: string) =>
  d ? new Date(d).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'medium' }) : '—'
export const pct = (v?: number) =>
  v === undefined || v === null
    ? '—'
    : `${v.toLocaleString('pt-BR', { maximumFractionDigits: 2 })}%`
