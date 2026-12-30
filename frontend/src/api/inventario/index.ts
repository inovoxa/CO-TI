import request from '@/config/axios'
import type { ImportacaoPrevia, ImportacaoResultado } from '@/api/monitoramento'

export interface Ativo {
  id: number
  tipo: string
  nome: string
  situacao: string
  patrimonio?: string
  numeroSerie?: string
  fabricante?: string
  modelo?: string
  soNome?: string
  soVersao?: string
  soArquitetura?: string
  soSemSuporte?: boolean
  cpu?: string
  cpuNucleos?: number
  memoriaMb?: number
  discoTotalMb?: number
  discoLivreMb?: number
  discoTipo?: string
  ip?: string
  /** Todos os IPs, o principal primeiro */
  ips?: string
  mac?: string
  dominio?: string
  usuarioLogin?: string
  usuarioId?: number
  usuarioNome?: string
  deptId?: number
  deptNome?: string
  deptManual?: boolean
  antivirus: string
  origem: string
  agente?: string
  primeiroInventario?: string
  ultimoInventario?: string
  ultimoContato?: string
  semContato?: boolean
  observacao?: string
  paginas?: number
  localizacao?: string
  /** Versão do firmware (SNMP) */
  firmware?: string
  /** O que o aparelho diz que é (sysDescr do SNMP) */
  descricaoSnmp?: string
  tag?: string
  /** Ramal do telefone: lido do aparelho (pelo OID do modelo), digitado ou da planilha */
  ramal?: string
  /** snmp = lido do próprio aparelho; manual ou vazio = digitado ou da planilha */
  ramalOrigem?: 'snmp' | 'manual'
  /** Gateway de rede do telefone */
  gateway?: string
  /** aparelho = o telefone informou; sub-rede = o das máquinas com agente na mesma sub-rede */
  gatewayOrigem?: 'aparelho' | 'sub-rede'
  /** Só na lista de impressoras: toner, cilindro e kits, com o nível em % quando informado */
  suprimentos?: { descricao: string; percentual?: number }[]
  /** Só na lista de impressoras: menor nível (%) entre os suprimentos */
  menorSuprimento?: number
  /** Só na lista de impressoras: páginas impressas desde o dia 1 */
  paginasMes?: number
  /** Só na lista de telefones: última vez que a descoberta de rede viu o MAC */
  vistoNaRede?: string
  /** Só na lista de telefones: switch e porta em que o MAC aparece */
  switchNome?: string
  switchPorta?: string
  /** Só na lista de telefones: sem sinal (rede nem SNMP) há mais dias que o configurado */
  semSinal?: boolean
  /** Só na lista de telefones: quem é o ramal na lista "Ramais e telefones" */
  ramalNome?: string
}

export interface Componente {
  id: number
  tipo: string
  descricao: string
  dados: Record<string, any>
}

export interface SoftwareInstalado {
  id: number
  softwareId: number
  nome: string
  editora?: string
  versao: string
  instaladoEm?: string
  arquitetura?: string
}

export interface ChamadoVinculado {
  id: number
  chamadoId: number
  titulo: string
  status: number
  abertoEm: string
}

export interface Detalhe {
  ativo: Ativo
  componentes: Componente[]
  softwares: SoftwareInstalado[]
  chamados: ChamadoVinculado[]
  /** Peças do estoque da GTI instaladas nesta máquina (ou que saíram dela) */
  estoque?: {
    quando: string
    movimento: string
    quantidade: number
    item: string
    tipoItem?: string
    identificador?: string
    pessoa?: string
    chamadoId?: number
  }[]
  alertas: Alerta[]
}

export interface Historico {
  id: number
  quando: string
  tipo: string
  campo?: string
  antes?: string
  depois?: string
  usuario: string
}

export interface Software {
  id: number
  nome: string
  editora?: string
  instalacoes: number
  versoes: number
  licencas?: string[]
}

export interface PainelAgentes {
  endereco: string
  redes: string[]
  comSenha: boolean
  prologoHoras: number
  inventarioDias: number
  semContatoDias: number
  porOrigem: Record<string, number>
  versoes: { origem: string; agente: string; total: number }[]
  semContato: number
  ultimas24h: number
  recentes: Ativo[]
}

export const TIPOS_ATIVO = [
  { valor: 'desktop', rotulo: 'Desktop', icone: 'ep:monitor' },
  { valor: 'notebook', rotulo: 'Notebook', icone: 'ep:notebook' },
  { valor: 'servidor', rotulo: 'Servidor', icone: 'ep:coin' },
  { valor: 'virtual', rotulo: 'Máquina virtual', icone: 'ep:copy-document' },
  { valor: 'impressora', rotulo: 'Impressora', icone: 'ep:printer' },
  { valor: 'monitor', rotulo: 'Monitor', icone: 'ep:monitor' },
  { valor: 'rede', rotulo: 'Equipamento de rede', icone: 'ep:connection' },
  { valor: 'telefone', rotulo: 'Telefone', icone: 'ep:phone' },
  { valor: 'outro', rotulo: 'Outro', icone: 'ep:box' }
]

export const SITUACOES_ATIVO = [
  { valor: 'em_uso', rotulo: 'Em uso', cor: 'success' },
  { valor: 'estoque', rotulo: 'Estoque', cor: 'info' },
  { valor: 'manutencao', rotulo: 'Manutenção', cor: 'warning' },
  { valor: 'baixado', rotulo: 'Baixado', cor: 'danger' }
]

export const ANTIVIRUS = [
  { valor: 'ativo', rotulo: 'Ativo', cor: 'success' },
  { valor: 'desatualizado', rotulo: 'Desatualizado', cor: 'warning' },
  { valor: 'ausente', rotulo: 'Ausente', cor: 'danger' },
  { valor: 'desconhecido', rotulo: 'Desconhecido', cor: 'info' }
]

/** Tipo de disco, classificado pelo modelo de cada disco que o agente informou */
export const DISCOS = [
  { valor: 'com_ssd', rotulo: 'Com SSD (SSD ou misto)', cor: 'success', filtro: true },
  { valor: 'ssd', rotulo: 'SSD', cor: 'success' },
  { valor: 'hdd', rotulo: 'HD', cor: 'warning' },
  { valor: 'misto', rotulo: 'SSD + HD', cor: 'primary' },
  { valor: 'desconhecido', rotulo: 'Não identificado', cor: 'info' }
]

export const ORIGENS = {
  ocs: 'Agente OCS',
  glpi_agent: 'GLPI Agent',
  snmp: 'SNMP',
  manual: 'Cadastro manual'
} as Record<string, string>

export const COMPONENTES = {
  bios: 'Sistema e BIOS',
  processador: 'Processadores',
  memoria: 'Memória',
  disco: 'Armazenamento (discos físicos)',
  volume: 'Discos (partições)',
  rede: 'Placas de rede',
  video: 'Placas de vídeo',
  monitor: 'Monitores',
  impressora: 'Impressoras',
  controlador: 'Controladoras',
  usb: 'Dispositivos USB',
  bateria: 'Baterias',
  som: 'Som',
  entrada: 'Dispositivos de entrada',
  slot: 'Slots',
  modem: 'Modems',
  suprimento: 'Suprimentos'
} as Record<string, string>

export const rotulo = (lista: { valor: string; rotulo: string }[], v?: string) =>
  lista.find((x) => x.valor === v)?.rotulo ?? v ?? '—'
export const cor = (lista: { valor: string; cor: string }[], v?: string): any =>
  lista.find((x) => x.valor === v)?.cor ?? 'info'
export const gb = (mb?: number | null) =>
  mb === undefined || mb === null
    ? '—'
    : `${(mb / 1024).toLocaleString('pt-BR', { maximumFractionDigits: 1 })} GB`

export const getAtivos = (params: any) => request.get({ url: '/inventario/ativo/page', params })
export const exportarAtivos = (params: any): Promise<Blob> =>
  request.download({ url: '/inventario/ativo/exportar-excel', params })
/** Relatório de equipamentos em PDF (por unidade), com os filtros da tela */
export const exportarAtivosPdf = (params: any): Promise<Blob> =>
  request.download({ url: '/inventario/ativo/relatorio-pdf', params, timeout: 120000 })
export interface Opcoes {
  sistemas: { valor: string; total: number }[]
  fabricantes: { valor: string; total: number }[]
  modelos: { valor: string; total: number }[]
  tags: { valor: string; total: number }[]
}
export const getOpcoes = (): Promise<Opcoes> => request.get({ url: '/inventario/ativo/opcoes' })
export const getContagens = (params?: {
  semTelefones?: boolean
}): Promise<Record<string, number>> => request.get({ url: '/inventario/ativo/contagens', params })
export const getAtivo = (id: number): Promise<Detalhe> =>
  request.get({ url: '/inventario/ativo/get', params: { id } })

/** Ligação na rede pelo SNMP dos switches */
export interface ConexaoItem {
  porta?: string
  /** mac | lldp */
  tipo: string
  mac?: string
  vlan?: number
  ativoId?: number
  ativoNome?: string
  ativoTipo?: string
  vizinho?: string
  vizinhoPorta?: string
  macsNaPorta?: number
}
export interface Conexao {
  conectadoEm?: {
    switchId: number
    switchNome: string
    switchIp?: string
    porta: string
    vlan?: number
    macsNaPorta: number
    subida: boolean
    vistoEm?: string
  }
  portas: ConexaoItem[]
}
export const getConexaoAtivo = (id: number): Promise<Conexao> =>
  request.get({ url: '/inventario/ativo/conexao', params: { id } })
/** Mapa de impacto: o que fica sem rede se o ativo parar e de quem ele depende */
export interface ImpactoAcima {
  ativoId: number
  nome: string
  tipo: string
  ip?: string
  porta?: string
  nivel: number
}
export interface ImpactoAfetado {
  ativoId: number
  nome: string
  tipo: string
  ip?: string
  situacao: string
  usuario?: string
  unidade?: string
  paiId: number
  paiNome?: string
  porta?: string
  nivel: number
  vistoEm?: string
}
export interface Impacto {
  acima: ImpactoAcima[]
  afetados: ImpactoAfetado[]
  porTipo: Record<string, number>
  pessoas: { usuarioId: number; nome?: string; equipamentos: number }[]
  unidades: { nome: string; equipamentos: number }[]
  sistemas: { monitorId: number; nome: string; alvo: string; estado?: number; ativoNome: string }[]
  /** monitor SNMP do Kuma pelo IP do próprio equipamento */
  monitoradoPor: { origem: string; nome?: string; estado?: number }[]
  semDados: boolean
  cortado?: boolean
  atualizadoEm?: string
}
export const getImpactoAtivo = (id: number): Promise<Impacto> =>
  request.get({ url: '/inventario/ativo/impacto', params: { id } })
export const exportarImpactoAtivo = (id: number): Promise<Blob> =>
  request.download({ url: '/inventario/ativo/impacto/exportar', params: { id } })
/** Mudança com itens afetados: os equipamentos em que ela mexe e o impacto somado */
export interface EquipamentoMudanca {
  ativoId: number
  nome: string
  tipo: string
  ip?: string
  unidade?: string
  incluidoPor?: string
  incluidoEm?: string
}
export interface ImpactoMudanca {
  mudancaId: number
  equipamentos: EquipamentoMudanca[]
  afetados: ImpactoAfetado[]
  porTipo: Record<string, number>
  pessoas: Impacto['pessoas']
  unidades: Impacto['unidades']
  /** monitores dos escolhidos e dos afetados: ficam em manutenção durante a janela */
  sistemas: Impacto['sistemas']
  cortado?: boolean
  semDados: boolean
  atualizadoEm?: string
  inicioPrevisto?: string
  fimPrevisto?: string
  emJanela: boolean
  /** por que os monitores não vão entrar em manutenção; vazio = vão entrar */
  semManutencao?: string
  podeEditar: boolean
}
export const getImpactoMudanca = (mudancaId: number): Promise<ImpactoMudanca> =>
  request.get({ url: '/inventario/mudanca-impacto/get', params: { mudancaId } })
export const incluirEquipamentoMudanca = (mudancaId: number, ativoId: number) =>
  request.post({ url: '/inventario/mudanca-impacto/equipamento', data: { mudancaId, ativoId } })
export const tirarEquipamentoMudanca = (mudancaId: number, ativoId: number) =>
  request.delete({ url: '/inventario/mudanca-impacto/equipamento', params: { mudancaId, ativoId } })
export const exportarImpactoMudanca = (mudancaId: number): Promise<Blob> =>
  request.download({ url: '/inventario/mudanca-impacto/exportar', params: { mudancaId } })
/** Topologia da unidade: a árvore pelo mapa de impacto, com o estado dos monitores */
export interface EstadoTopologia {
  /** 0 fora, 1 no ar, 2 pendente, 3 manutenção; null = ainda não verificado */
  estado?: number
  origem?: string
}
export interface NoTopologia {
  id: number
  nome: string
  tipo: string
  ip?: string
  usuario?: string
  paiId?: number
  porta?: string
  foraDaUnidade?: boolean
  estado?: EstadoTopologia
  vistoEm?: string
}
export interface DesconhecidoTopologia {
  switchId: number
  switchNome?: string
  porta?: string
  mac: string
  ip?: string
  nome?: string
  fabricante?: string
  aleatorio?: boolean
  vistoEm?: string
}
/** Monitor da unidade (Monitoramento → Monitores) */
export interface MonitorUnidade {
  nome: string
  alvo?: string
  papel: string
  estado?: number | null
}
/** Um switch da unidade e até onde chegou: cadastrado, responde ao SNMP do CTI, portas lidas */
export interface SwitchUnidade {
  ip: string
  nome?: string
  origem: string
  estado?: number | null
  ativoId?: number
  outraUnidade?: boolean
  unidadeDoAtivo?: string
  respondeu?: boolean | null
  erro?: string
  portas?: number
}
/** O que a unidade tem: inventário por tipo, faixas de IP e switches */
export interface SituacaoUnidade {
  ativos: number
  porTipo: Record<string, number>
  faixas: string[]
  switches: SwitchUnidade[]
}
export interface Topologia {
  deptId: number
  unidade?: string
  link?: EstadoTopologia
  monitores: MonitorUnidade[]
  situacao: SituacaoUnidade
  nos: NoTopologia[]
  desconhecidos: DesconhecidoTopologia[]
  semDados: boolean
  atualizadoEm?: string
  /** Posições arrumadas à mão; quem não está aqui entra na arrumação automática */
  posicoes: PosicaoTopologia[]
  /** Por que o mapa está vazio (só quando semDados) */
  diagnostico?: {
    credenciais: number
    servidoresKuma: number
    switchesDoKuma: number
    tentados: number
    responderam: number
    comPortas: number
    ultimaVarredura?: string
    intervaloHoras: number
    erros: string[]
  }
}
/** chave: link | a:<id do ativo> | g:<id do switch>:<tipo> | d:<id do switch>:<MAC> */
export interface PosicaoTopologia {
  chave: string
  x: number
  y: number
}
export const getTopologia = (deptId: number): Promise<Topologia> =>
  request.get({ url: '/inventario/topologia/unidade', params: { deptId } })
export const exportarTopologia = (deptId: number): Promise<Blob> =>
  request.download({ url: '/inventario/topologia/exportar', params: { deptId } })
export const salvarPosicoesTopologia = (deptId: number, posicoes: PosicaoTopologia[]) =>
  request.put({ url: '/inventario/topologia/posicoes', data: { deptId, posicoes } })
export const reorganizarTopologia = (deptId: number): Promise<number> =>
  request.delete({ url: '/inventario/topologia/posicoes', params: { deptId } })
export const exportarPosicoesTopologia = (deptId: number): Promise<Blob> =>
  request.download({ url: '/inventario/topologia/posicoes/exportar', params: { deptId } })
export const analisarPosicoesTopologia = (deptId: number, arquivo: File) =>
  enviarPlanilha<ImportacaoPrevia>(
    `/inventario/topologia/posicoes/importar/analisar?deptId=${deptId}`,
    { arquivo }
  )
export const importarPosicoesTopologia = (deptId: number, arquivo: File, removerIds: number[]) =>
  enviarPlanilha<ImportacaoResultado>(`/inventario/topologia/posicoes/importar?deptId=${deptId}`, {
    arquivo,
    removerIds: removerIds.join(',')
  })
export const getHistorico = (params: { id: number; pageNo: number; pageSize: number }) =>
  request.get({ url: '/inventario/ativo/historico', params })
export const getAtivosDoUsuario = (usuarioId: number): Promise<Ativo[]> =>
  request.get({ url: '/inventario/ativo/do-usuario', params: { usuarioId } })
export const criarAtivo = (data: any): Promise<number> =>
  request.post({ url: '/inventario/ativo/create', data })
export const atualizarAtivo = (data: any) => request.put({ url: '/inventario/ativo/update', data })
/** Ativos com estes IPs (o de contato mais recente primeiro) */
export const getAtivosDosIps = (ips: string[]): Promise<Ativo[]> =>
  request.get({ url: '/inventario/ativo/dos-ips', params: { ips: ips.join(',') } })
export const getSoftwares = (params: any) =>
  request.get({ url: '/inventario/ativo/software/page', params })
export interface Fatia {
  valor: string
  total: number
}
export interface PainelInventario {
  totais: Record<string, number>
  series: Record<string, Fatia[]>
  semContatoDias: number
}
export const getPainelInventario = (): Promise<PainelInventario> =>
  request.get({ url: '/inventario/ativo/painel' })
export const getPainelAgentes = (): Promise<PainelAgentes> =>
  request.get({ url: '/inventario/ativo/agentes' })

// ---------- envios dos agentes e limpeza ----------
export interface Envio {
  id: number
  quando: string
  ip?: string
  deviceId?: string
  formato?: string
  consulta?: string
  resultado: string
  detalhe?: string
  agente?: string
  bytes?: number
  ms?: number
  ativoId?: number
  ativoNome?: string
  ativoRemovido?: boolean
}
export interface ResumoEnvios {
  porResultado: Record<string, number>
  maquinas: number
  recusas: { ip: string; resultado: string; vezes: number; ultima: string }[]
  dias: number
}
export interface GrupoRepetido {
  motivos: string[]
  ativos: Ativo[]
  chamados: number[]
}
type CorTag = 'success' | 'warning' | 'danger' | 'info' | 'primary'
export const RESULTADOS_ENVIO: Record<string, { rotulo: string; cor: CorTag }> = {
  gravado: { rotulo: 'Inventário gravado', cor: 'success' },
  enviar: { rotulo: 'Pediu para enviar', cor: 'primary' },
  aguardar: { rotulo: 'Ainda não é hora', cor: 'info' },
  pacote: { rotulo: 'Resultado de pacote', cor: 'info' },
  recusado_rede: { rotulo: 'Recusado: rede', cor: 'danger' },
  recusado_senha: { rotulo: 'Recusado: senha', cor: 'danger' },
  invalido: { rotulo: 'Pedido inválido', cor: 'warning' },
  erro: { rotulo: 'Erro ao gravar', cor: 'danger' },
  nao_suportado: { rotulo: 'Não suportado', cor: 'warning' }
}
export const getEnvios = (params: any) => request.get({ url: '/inventario/limpeza/envios', params })
export const getResumoEnvios = (): Promise<ResumoEnvios> =>
  request.get({ url: '/inventario/limpeza/envios/resumo' })
export const exportarEnvios = (params: any): Promise<Blob> =>
  request.download({ url: '/inventario/limpeza/envios/exportar', params })
export const getRepetidas = (): Promise<GrupoRepetido[]> =>
  request.get({ url: '/inventario/limpeza/repetidas' })
export const mesclarAtivos = (manterId: number, ids: number[]) =>
  request.post({ url: '/inventario/limpeza/mesclar', data: { manterId, ids } })
export const marcarDistintos = (ids: number[]) =>
  request.post({ url: '/inventario/limpeza/distintos', data: { ids } })
export const getParadas = (dias: number): Promise<Ativo[]> =>
  request.get({ url: '/inventario/limpeza/paradas', params: { dias } })
export const baixarAtivos = (ids: number[]): Promise<number> =>
  request.post({ url: '/inventario/limpeza/baixar', data: { ids } })

export const getAtivosDoChamado = (chamadoId: number): Promise<Ativo[]> =>
  request.get({ url: '/inventario/ativo/do-chamado', params: { chamadoId } })
export const vincularAtivo = (chamadoId: number, ativoId: number) =>
  request.post({ url: '/inventario/ativo/vincular', data: { chamadoId, ativoId } })
export const desvincularAtivo = (chamadoId: number, ativoId: number) =>
  request.post({ url: '/inventario/ativo/desvincular', data: { chamadoId, ativoId } })

// ========== alertas ==========

export interface RegraAlerta {
  id: number
  codigo: string
  nome: string
  ativo: boolean
  abrirChamado: boolean
  limite?: number
  categoriaId?: number
  urgencia: number
  abertos: number
}

export interface Alerta {
  id: number
  regra: string
  regraNome: string
  objeto: 'ativo' | 'licenca' | 'rede'
  objetoId: number
  titulo: string
  detalhe?: string
  deptNome?: string
  inicio: string
  fim?: string
  chamadoId?: number
}

export const getRegrasAlerta = (): Promise<RegraAlerta[]> =>
  request.get({ url: '/inventario/alerta/regras' })
export const salvarRegraAlerta = (data: RegraAlerta) =>
  request.put({ url: '/inventario/alerta/regra', data })
export const getAlertas = (params: any) => request.get({ url: '/inventario/alerta/page', params })
export const avaliarAlertas = (): Promise<{
  abertos: number
  encerrados: number
  chamados: number
}> => request.post({ url: '/inventario/alerta/avaliar' })

// ========== licenças × softwares ==========

export interface Conformidade {
  licencaId: number
  quantidade: number
  emUso: number
  instalacoes: number
  excedida: boolean
  softwares: Software[]
  ativos: Ativo[]
}

export const getConformidade = (licencaId: number): Promise<Conformidade> =>
  request.get({ url: '/inventario/licenca/conformidade', params: { licencaId } })
export const getInstalacoesLicencas = (): Promise<Record<number, number>> =>
  request.get({ url: '/inventario/licenca/instalacoes' })
export const vincularSoftwareLicenca = (licencaId: number, softwareId: number) =>
  request.post({ url: '/inventario/licenca/software/vincular', data: { licencaId, softwareId } })
export const desvincularSoftwareLicenca = (licencaId: number, softwareId: number) =>
  request.post({ url: '/inventario/licenca/software/desvincular', data: { licencaId, softwareId } })

// ========== descoberta de rede ==========

export interface Subrede {
  subrede: string
  mascara?: string
  dispositivos: number
  desconhecidos: number
  varredores: string[]
  ultimaVarredura?: string
}

export interface DispositivoRede {
  id: number
  mac: string
  ip: string
  nome?: string
  subrede?: string
  /** Pelo começo do MAC */
  fabricante?: string
  /** Tipo de ativo que o fabricante sugere (telefone) */
  tipoSugerido?: string
  ativoId?: number
  ativoNome?: string
  ativoTipo?: string
  vistoPor?: string
  ignorado: boolean
  observacao?: string
  primeiraVez: string
  ultimaVez: string
}

export const getSubredes = (): Promise<Subrede[]> =>
  request.get({ url: '/inventario/rede/subredes' })
export const getDispositivosRede = (params: any) =>
  request.get({ url: '/inventario/rede/page', params })
export const exportarRede = (params: any): Promise<Blob> =>
  request.download({ url: '/inventario/rede/exportar', params })
export const cadastrarDispositivoRede = (data: any): Promise<number> =>
  request.post({ url: '/inventario/rede/cadastrar', data })
/** Cadastra vários de uma vez, com o mesmo tipo; devolve quantos foram cadastrados */
export const cadastrarLoteRede = (data: {
  ids: number[]
  tipo: string
  deptId?: number
}): Promise<number> => request.post({ url: '/inventario/rede/cadastrar-lote', data })
export const ignorarDispositivoRede =(id: number, ignorado: boolean, observacao?: string) =>
  request.post({ url: '/inventario/rede/ignorar', data: { id, ignorado, observacao } })

// ========== SNMP ==========

export interface CredencialSnmp {
  id?: number
  nome: string
  versao: 'v2c' | 'v3'
  comunidade?: string
  usuario?: string
  nivel?: string
  authProtocolo?: string
  authSenha?: string
  privProtocolo?: string
  privSenha?: string
  porta: number
  ordem: number
  ativo: boolean
  comunidadeDefinida?: boolean
  authSenhaDefinida?: boolean
  privSenhaDefinida?: boolean
}

export interface ResultadoSnmp {
  ip: string
  respondeu: boolean
  credencial?: string
  nome?: string
  tipo?: string
  fabricante?: string
  modelo?: string
  numeroSerie?: string
  descricao?: string
  paginas?: number
  suprimentos?: string[]
  interfaces: number
  ativoId?: number
  erro?: string
}

export interface AlvoSnmp {
  ip: string
  credencial?: string
  /** IP vindo de outra fonte: "Kuma prefeitura · SW-CORE" */
  origem?: string
  ativoId?: number
  ativoNome?: string
  ativoTipo?: string
  ultimaTentativa?: string
  ultimaResposta?: string
  erro?: string
}

export const getCredenciaisSnmp = (): Promise<CredencialSnmp[]> =>
  request.get({ url: '/inventario/snmp/credenciais' })
export const salvarCredencialSnmp = (data: CredencialSnmp): Promise<number> =>
  request.post({ url: '/inventario/snmp/credencial', data })
export const excluirCredencialSnmp = (id: number) =>
  request.delete({ url: '/inventario/snmp/credencial', params: { id } })
export type SituacaoAlvoSnmp = '' | 'respondem' | 'pararam' | 'mudos'
export interface ResumoAlvosSnmp {
  total: number
  /** responderam ao menos uma vez */
  respondem: number
  /** responderam antes, mas não na última tentativa */
  pararam: number
  /** nunca responderam */
  mudos: number
}
export const getAlvosSnmp = (params?: { situacao?: SituacaoAlvoSnmp; busca?: string }): Promise<AlvoSnmp[]> =>
  request.get({ url: '/inventario/snmp/alvos', params })
export const getResumoAlvosSnmp = (): Promise<ResumoAlvosSnmp> =>
  request.get({ url: '/inventario/snmp/alvos/resumo' })
export const exportarAlvosSnmp = (params?: { situacao?: SituacaoAlvoSnmp; busca?: string }) =>
  request.download({ url: '/inventario/snmp/alvos/exportar', params })
export const consultarSnmp = (ip: string): Promise<ResultadoSnmp> =>
  request.post({ url: '/inventario/snmp/consultar', params: { ip }, timeout: 120000 })
export const varrerSnmp = (): Promise<{
  alvos: number
  responderam: number
  gravados: number
  /** IPs que vieram dos monitores SNMP do Kuma */
  externos: number
}> =>
  request.post({ url: '/inventario/snmp/varrer', timeout: 600000 })

export interface FaixasSnmp {
  /** Uma faixa CIDR por linha */
  faixas?: string
  ips?: number
  alteradoPor?: string
  alteradoEm?: string
}
export const getFaixasSnmp = (): Promise<FaixasSnmp> => request.get({ url: '/inventario/snmp/faixas' })
export const salvarFaixasSnmp = (faixas: string): Promise<FaixasSnmp> =>
  request.put({ url: '/inventario/snmp/faixas', data: { faixas } })

export interface PaginasLinha {
  ativoId: number
  nome: string
  fabricante?: string
  modelo?: string
  numeroSerie?: string
  unidade?: string
  ip?: string
  /** Contador na última leitura */
  contador?: number
  ultimaLeitura?: string
  /** AAAA-MM → páginas; null = sem leitura no mês ou contador zerado */
  meses: Record<string, number | null>
  total?: number
}
export interface PaginasImpressoras {
  meses: string[]
  linhas: PaginasLinha[]
}
/** Páginas impressas por mês (de/ate no formato AAAA-MM; padrão: últimos 6 meses) */
export const getPaginasImpressoras = (params: {
  de?: string
  ate?: string
  deptId?: number
  ativoId?: number
}): Promise<PaginasImpressoras> => request.get({ url: '/inventario/snmp/paginas', params })
export const exportarPaginasImpressoras = (params: any): Promise<Blob> =>
  request.download({ url: '/inventario/snmp/paginas/exportar', params })

// ========== pacotes (teledeploy) ==========

export interface Pacote {
  id?: number
  nome: string
  descricao?: string
  plataforma: string
  acao: 'EXECUTE' | 'STORE' | 'LAUNCH'
  comando?: string
  caminho?: string
  prioridade: number
  notificar: boolean
  notificarTexto?: string
  ativo: boolean
  fileid?: string
  arquivoNome?: string
  tamanho?: number
  sha256?: string
  fragmentos?: number
  contagens?: Record<string, number>
}

export interface Implantacao {
  id: number
  pacoteId: number
  pacoteNome?: string
  ativoId: number
  ativoNome: string
  situacao: string
  codigo?: string
  pedidoEm: string
  notificadoEm?: string
  concluidoEm?: string
}

export const getPacotes = (): Promise<Pacote[]> => request.get({ url: '/inventario/pacote/list' })
export const salvarPacote = (data: Pacote): Promise<number> =>
  request.post({ url: '/inventario/pacote/save', data })
/** Corpo bruto (sem multipart): pacotes passam do limite de upload comum */
export const enviarArquivoPacote = (id: number, arquivo: File, progresso?: (p: number) => void) =>
  request.put({
    url: '/inventario/pacote/arquivo',
    params: { id, nome: arquivo.name },
    data: arquivo,
    headersType: 'application/octet-stream',
    timeout: 900000,
    onUploadProgress: (e: any) =>
      progresso && e.total && progresso(Math.round((e.loaded * 100) / e.total))
  })
export const implantarPacote = (data: {
  pacoteId: number
  ativoIds?: number[]
  deptId?: number
}): Promise<{ pedidos: number; jaPendentes: number; ignorados: number }> =>
  request.post({ url: '/inventario/pacote/implantar', data })
export const cancelarImplantacao = (id: number) =>
  request.post({ url: '/inventario/pacote/cancelar', params: { id } })
export const getImplantacoes = (params: any) =>
  request.get({ url: '/inventario/pacote/implantacoes', params })

// ---------- unidade pela faixa de IP ----------
export interface FaixaUnidade {
  id: number
  cidr: string
  deptId: number
  deptNome?: string
  observacao?: string
  maquinas: number
}
export interface SugestaoFaixa {
  cidr: string
  deptId: number
  deptNome: string
  maquinas: number
  naUnidade: number
}
export const getFaixas = (): Promise<FaixaUnidade[]> =>
  request.get({ url: '/inventario/unidade-rede/list' })
export const getSugestoesFaixa = (): Promise<SugestaoFaixa[]> =>
  request.get({ url: '/inventario/unidade-rede/sugestoes' })
export const salvarFaixa = (data: {
  id?: number
  cidr: string
  deptId: number
  observacao?: string
}): Promise<number> => request.post({ url: '/inventario/unidade-rede/save', data })
export const excluirFaixa = (id: number) =>
  request.delete({ url: '/inventario/unidade-rede/delete', params: { id } })
export const aplicarFaixas = (): Promise<number> =>
  request.post({ url: '/inventario/unidade-rede/aplicar' })
export const exportarFaixas = (): Promise<Blob> =>
  request.download({ url: '/inventario/unidade-rede/exportar' })
const enviarPlanilha = async <T>(url: string, data: object): Promise<T> =>
  (await request.upload<{ data: T }>({ url, data })).data
export const analisarImportacaoFaixas = (arquivo: File) =>
  enviarPlanilha<ImportacaoPrevia>('/inventario/unidade-rede/importar/analisar', { arquivo })
export const importarFaixas = (arquivo: File, removerIds: number[]) =>
  enviarPlanilha<ImportacaoResultado>('/inventario/unidade-rede/importar', {
    arquivo,
    removerIds: removerIds.join(',')
  })

// ---------- telefones ----------
export const getTelefones = (params: any) => request.get({ url: '/inventario/telefone/page', params })
export interface ContagensTelefones {
  todos: number
  sem_ramal: number
  sem_sinal: number
  /** Vistos pela descoberta de rede (MAC de telefone) e ainda não cadastrados */
  nao_cadastrados: number
  /** Dias sem sinal para contar como sumido (o mesmo "sem contato" dos agentes) */
  dias: number
}
export const getContagensTelefones = (): Promise<ContagensTelefones> =>
  request.get({ url: '/inventario/telefone/contagens' })
export const exportarTelefones = (params: any): Promise<Blob> =>
  request.download({ url: '/inventario/telefone/exportar', params })
export const analisarImportacaoTelefones = (arquivo: File) =>
  enviarPlanilha<ImportacaoPrevia>('/inventario/telefone/importar/analisar', { arquivo })
export const importarTelefones = (arquivo: File, removerIds: number[]) =>
  enviarPlanilha<ImportacaoResultado>('/inventario/telefone/importar', {
    arquivo,
    removerIds: removerIds.join(',')
  })

// ---------- impressoras ----------
export const getImpressoras = (params: any) => request.get({ url: '/inventario/impressora/page', params })
export interface ContagensImpressoras {
  todas: number
  suprimento_baixo: number
  sem_contato: number
  /** Abaixo de quantos % o suprimento está acabando (o limite do alerta) */
  limite: number
  dias: number
}
export const getContagensImpressoras = (): Promise<ContagensImpressoras> =>
  request.get({ url: '/inventario/impressora/contagens' })
export const exportarImpressoras = (params: any): Promise<Blob> =>
  request.download({ url: '/inventario/impressora/exportar', params })
export const analisarImportacaoImpressoras = (arquivo: File) =>
  enviarPlanilha<ImportacaoPrevia>('/inventario/impressora/importar/analisar', { arquivo })
export const importarImpressoras = (arquivo: File, removerIds: number[]) =>
  enviarPlanilha<ImportacaoResultado>('/inventario/impressora/importar', {
    arquivo,
    removerIds: removerIds.join(',')
  })

// ---------- OIDs do número e da série por modelo de telefone ----------
export interface CampoOid {
  id?: number
  oid?: string
  origem?: 'aprendido' | 'manual'
  /** Vezes que outro aparelho do modelo confirmou o OID */
  confirmacoes: number
  /** OIDs que deram o valor certo (o primeiro é o usado) */
  candidatos?: string[]
  aprendidoDe?: string
  aprendidoEm?: string
  /** Informado: quem salvou o OID. Aprendido: quem digitou o valor no aparelho de onde ele foi aprendido */
  gravadoPor?: string
  gravadoEm?: string
}
export interface ModeloTelefone {
  modelo: string
  fabricante?: string
  telefones: number
  /** Quantos já têm o ramal lido do aparelho */
  numeroDoAparelho: number
  /** Quantos têm ramal digitado ou da planilha (é deles que o OID é aprendido) */
  numeroConhecido: number
  numero?: CampoOid
  serie?: CampoOid
  modeloExato?: CampoOid
  firmware?: CampoOid
  /** Modelos exatos já conhecidos dos aparelhos deste modelo ("9608G, J139") */
  exatos?: string
}
/** Campos que o CTI lê do telefone pelo OID do modelo */
export type CampoOidTelefone = 'numero' | 'serie' | 'modelo' | 'firmware'
export const getOidsTelefone = (): Promise<ModeloTelefone[]> =>
  request.get({ url: '/inventario/telefone/oids' })
/** OID vazio esquece o que havia: o modelo volta a aprender */
export const salvarOidTelefone = (data: { modelo: string; campo: CampoOidTelefone; oid?: string }) =>
  request.put({ url: '/inventario/telefone/oids', data })
export const exportarOidsTelefone = (): Promise<Blob> =>
  request.download({ url: '/inventario/telefone/oids/exportar' })
export const analisarImportacaoOidsTelefone = (arquivo: File) =>
  enviarPlanilha<ImportacaoPrevia>('/inventario/telefone/oids/importar/analisar', { arquivo })
export const importarOidsTelefone = (arquivo: File, removerIds: number[]) =>
  enviarPlanilha<ImportacaoResultado>('/inventario/telefone/oids/importar', {
    arquivo,
    removerIds: removerIds.join(',')
  })

// ---------- inconsistências (unidade pela faixa de IP, usuário pelo login) ----------
export interface InconsistenciaItem {
  id: number
  nome: string
  tipo: 'unidade' | 'usuario'
  atual?: string
  correto?: string
  motivo: string
  ips?: string
  login?: string
}
export interface Inconsistencias {
  ativos: number
  unidadeErrada: number
  semFaixa: number
  usuarioErrado: number
  itens: InconsistenciaItem[]
  redesSemFaixa: { rede: string; maquinas: number }[]
  /** Setores com máquinas fora de qualquer unidade (na coluna Unidade aparecem "—") */
  setoresForaDeUnidade: { setor: string; maquinas: number }[]
  /** Unidades ativas sem faixa de IP (nem num subsetor) */
  unidadesSemFaixa: { unidade: string; maquinas: number }[]
  /** Computadores em uso sem número de patrimônio */
  semPatrimonio: number
  exemplosSemPatrimonio: { id: number; nome: string; unidade: string }[]
  /** O mesmo patrimônio em mais de um ativo */
  patrimoniosRepetidos: { patrimonio: string; ativos: { id: number; nome: string }[] }[]
}
/** tipo: só os ativos deste tipo (ex.: telefone); sem ele, todos */
export const getInconsistencias = (tipo?: string): Promise<Inconsistencias> =>
  request.get({ url: '/inventario/ativo/inconsistencias', params: tipo ? { tipo } : {} })
export const corrigirInconsistencias = (
  tipos: string[],
  tipo?: string
): Promise<Record<string, number>> =>
  request.post({
    url:
      '/inventario/ativo/inconsistencias/corrigir?tipos=' +
      tipos.join(',') +
      (tipo ? '&tipo=' + encodeURIComponent(tipo) : '')
  })

/** Unidade de Monitoramento → Unidades e endereços (filtro e cadastro do ativo; o valor é o departamento dela) */
export interface UnidadeAtivo {
  id: number
  nome: string
  deptId: number
  ativa: boolean
}
// ========== painel da unidade ==========

export interface PainelUnidade {
  deptId: number
  unidade: string
  porTipo: Record<string, number>
  computadores: number
  discos: Record<string, number>
  semSuporte: number
  antivirus: number
  semContato: number
  semPatrimonio: number
  estoque: number
  manutencao: number
  telefones: number
  telefonesSemRamal: number
  faixas: string[]
  alertas: { id: number; titulo: string; inicio: string }[]
  alertasAbertos: number
  chamados: { id: number; titulo: string; abertoEm: string }[]
  renovacaoSubstituir: number
  renovacaoMelhorar: number
  movimentacoes30Dias: number
}
/** Manda para quem pediu o relatório mensal da unidade (o mês anterior); devolve quantos e-mails entraram na fila */
export const testarRelatorioMensal = (deptId: number): Promise<number> =>
  request.post({ url: '/inventario/ativo/relatorio-mensal/testar', params: { deptId } })
export const getPainelUnidade = (deptId: number): Promise<PainelUnidade> =>
  request.get({ url: '/inventario/ativo/painel-unidade', params: { deptId } })

// ========== plano de renovação ==========

export interface RenovacaoUnidade {
  unidade: string
  computadores: number
  substituir: number
  ssd: number
  memoria: number
  sistema: number
}
export interface RenovacaoMaquina {
  id: number
  nome: string
  patrimonio?: string
  unidade: string
  /** substituir | melhorar */
  acao: string
  motivos: string[]
  memoriaGb?: number
  disco?: string
  sistema?: string
}
export interface Renovacao {
  computadores: number
  substituir: number
  melhorar: number
  ssd: number
  memoria: number
  sistema: number
  porUnidade: RenovacaoUnidade[]
  maquinas: RenovacaoMaquina[]
  cortado: boolean
  /** No estoque da GTI, prontos para usar */
  estoqueSsd: number
  estoqueMemoria: number
  estoqueComputadores: number
}
export const getRenovacao = (deptId?: number): Promise<Renovacao> =>
  request.get({ url: '/inventario/ativo/renovacao', params: { deptId } })
export const exportarRenovacao = (deptId?: number): Promise<Blob> =>
  request.download({ url: '/inventario/ativo/renovacao/exportar', params: { deptId } })

// ========== movimentações entre unidades ==========

export interface Movimentacao {
  quando: string
  ativoId: number
  ativo: string
  tipo: string
  patrimonio?: string
  de?: string
  para?: string
  /** faixa | faixas_aplicadas | sem_faixa | manual */
  como: string
  quem: string
}
export const COMO_MOVIMENTACAO: Record<string, string> = {
  faixa: 'Faixa de IP (mudou de rede)',
  faixas_aplicadas: 'Faixas aplicadas',
  sem_faixa: 'Saiu das faixas',
  manual: 'Escolhida à mão'
}
export const getMovimentacoes = (
  params: { dias: number; unidade?: string }
): Promise<{ dias: number; lista: Movimentacao[]; cortado: boolean }> =>
  request.get({ url: '/inventario/ativo/movimentacoes', params })
export const exportarMovimentacoes = (params: { dias: number; unidade?: string }): Promise<Blob> =>
  request.download({ url: '/inventario/ativo/movimentacoes/exportar', params })

/** Computadores (desktop e notebook) em uso por unidade, com os subsetores: departamento da unidade → quantidade */
export const getComputadoresPorUnidade = (): Promise<Record<number, number>> =>
  request.get({ url: '/inventario/ativo/computadores-por-unidade' })
// ========== acesso remoto (programa do técnico, ex.: Aspia) ==========

/** O IP da máquina para colar no programa (o pedido fica na auditoria e no histórico do ativo) */
// ========== Acesso remoto ==========

export interface AcessoRemotoPerfil {
  id?: number
  nome: string
  programa: string
  programaRotulo?: string
  porta?: number
  /** segredo do cofre com usuário e senha (a senha nunca vem para a tela) */
  segredoId?: number
  segredoNome?: string
  roteadorEndereco?: string
  roteadorPorta?: number
  roteadorSegredoId?: number
  roteadorSegredoNome?: string
  /** faixas CIDR, uma por linha */
  faixas?: string
  ordem?: number
  ativo: boolean
}
export interface AcessoRemotoOpcao {
  id: number
  nome: string
  programa: string
  programaRotulo: string
  sugerido: boolean
  semCredencial: boolean
}
export interface AcessoRemotoPrograma {
  chave: string
  rotulo: string
  portaPadrao: number
  pedeUsuario: boolean
  /** false: o programa pede a senha na tela (RealVNC) */
  aceitaSenha: boolean
}

/** Registra o pedido e devolve o IP; com perfil, também o ticket de uso único do lançador */
export const registrarAcessoRemoto = (
  id: number,
  perfilId?: number
): Promise<{ ip: string; ticket?: string }> =>
  request.post({ url: '/inventario/ativo/acesso-remoto', params: { id, perfilId } })
export const getAcessoRemotoOpcoes = (ativoId: number): Promise<AcessoRemotoOpcao[]> =>
  request.get({ url: '/inventario/acesso-remoto/opcoes', params: { ativoId } })
export const getAcessoRemotoPerfis = (): Promise<AcessoRemotoPerfil[]> =>
  request.get({ url: '/inventario/acesso-remoto/perfil/lista' })
export const getAcessoRemotoProgramas = (): Promise<AcessoRemotoPrograma[]> =>
  request.get({ url: '/inventario/acesso-remoto/programas' })
export const salvarAcessoRemotoPerfil = (data: AcessoRemotoPerfil): Promise<number> =>
  request.post({ url: '/inventario/acesso-remoto/perfil/salvar', data })
export const excluirAcessoRemotoPerfil = (id: number) =>
  request.delete({ url: '/inventario/acesso-remoto/perfil/excluir', params: { id } })
export const baixarLancadorAcessoRemoto = (servidor: string): Promise<Blob> =>
  request.download({ url: '/inventario/acesso-remoto/lancador', params: { servidor } })
export const planilhaAcessoRemoto = {
  exportar: (): Promise<Blob> => request.download({ url: '/inventario/acesso-remoto/perfil/exportar' }),
  analisar: (arquivo: File) =>
    enviarPlanilha<ImportacaoPrevia>('/inventario/acesso-remoto/perfil/importar/analisar', { arquivo }),
  aplicar: (arquivo: File, removerIds: number[]) =>
    enviarPlanilha<ImportacaoResultado>('/inventario/acesso-remoto/perfil/importar', {
      arquivo,
      removerIds: removerIds.join(',')
    })
}

export const getUnidadesAtivo = (): Promise<UnidadeAtivo[]> =>
  request.get({ url: '/inventario/ativo/unidades' })

// ========== conferência de patrimônio ==========

export interface ConferenciaResumo {
  id: number
  deptId: number
  unidade: string
  iniciadaEm: string
  iniciadaPor?: string
  concluidaEm?: string
  concluidaPor?: string
  observacao?: string
  /** resultado → quantidade */
  contagens: Record<string, number>
}
export interface ConferenciaItem {
  id: number
  ativoId?: number
  /** estava na unidade quando a conferência começou */
  esperado: boolean
  /** pendente | encontrado | nao_encontrado | de_outra_unidade | nao_cadastrado */
  resultado: string
  lido?: string
  observacao?: string
  quem?: string
  quando?: string
  nome?: string
  tipo?: string
  patrimonio?: string
  numeroSerie?: string
  modelo?: string
  usuario?: string
  localizacao?: string
  unidadeCadastrada?: string
}
export const RESULTADOS_CONFERENCIA: Record<string, { rotulo: string; cor: CorTag }> = {
  pendente: { rotulo: 'Pendente', cor: 'info' },
  encontrado: { rotulo: 'Encontrado', cor: 'success' },
  nao_encontrado: { rotulo: 'Não encontrado', cor: 'danger' },
  de_outra_unidade: { rotulo: 'É de outra unidade', cor: 'warning' },
  nao_cadastrado: { rotulo: 'Não cadastrado', cor: 'warning' }
}
export const getConferencias = (): Promise<ConferenciaResumo[]> =>
  request.get({ url: '/inventario/conferencia/list' })
export const getConferencia = (
  id: number
): Promise<{ conferencia: ConferenciaResumo; itens: ConferenciaItem[] }> =>
  request.get({ url: '/inventario/conferencia/get', params: { id } })
export const iniciarConferencia = (deptId: number): Promise<number> =>
  request.post({ url: '/inventario/conferencia/iniciar', data: { deptId } })
export const lerConferencia = (
  conferenciaId: number,
  codigo: string
): Promise<{ situacao: string; item: ConferenciaItem }> =>
  request.post({ url: '/inventario/conferencia/ler', data: { conferenciaId, codigo } })
export const marcarConferencia = (itemId: number, resultado: string, observacao?: string) =>
  request.post({ url: '/inventario/conferencia/marcar', data: { itemId, resultado, observacao } })
export const removerItemConferencia = (id: number) =>
  request.delete({ url: '/inventario/conferencia/item', params: { id } })
export const concluirConferencia = (id: number, observacao?: string) =>
  request.post({ url: '/inventario/conferencia/concluir', data: { id, observacao } })
export const excluirConferencia = (id: number) =>
  request.delete({ url: '/inventario/conferencia/delete', params: { id } })
export const exportarConferencia = (id: number): Promise<Blob> =>
  request.download({ url: '/inventario/conferencia/exportar', params: { id } })

// ---------- softwares desatualizados e sem suporte ----------
export interface RegraSoftware {
  id?: number
  nome: string
  /** Palavras que precisam aparecer no nome do software */
  padrao: string
  /** Palavras que descartam o software (no nome ou na versão) */
  excluir?: string
  tipo: 'minima' | 'recente' | 'sem_suporte' | 'suspeito'
  versaoMinima?: string
  tolerancia?: number
  motivo?: string
  ativo?: boolean
  /** Pacote do OCS que remove o software ("Remover nas N máquinas") */
  pacoteRemocaoId?: number
  pacoteRemocao?: string
  /** Versão mínima ou a mais recente vista no parque */
  referencia?: string
  /** Computadores com o software */
  instalacoes?: number
  problemas?: number
  softwares?: string[]
}
export interface ItemSoftwareDesatualizado {
  ativoId: number
  ativo: string
  unidade?: string
  usuario?: string
  regraId: number
  regra: string
  software: string
  versao?: string
  situacao: 'desatualizado' | 'sem_suporte' | 'suspeito'
  referencia?: string
  motivo?: string
  deptId?: number
  /** Problema aceito por exceção vigente (o texto dela) */
  aceite?: string
}
export interface SoftwaresDesatualizados {
  computadores: number
  computadoresComProblema: number
  problemas: number
  /** Aceitos por exceção vigente (fora de problemas) */
  aceitos: number
  regras: RegraSoftware[]
  itens: ItemSoftwareDesatualizado[]
  cortado: boolean
}
export const TIPOS_REGRA_SOFTWARE: Record<string, string> = {
  recente: 'Atrás da mais recente do parque',
  minima: 'Abaixo da versão mínima',
  sem_suporte: 'Sem suporte do fabricante',
  suspeito: 'Suspeito ou não autorizado'
}
/** Software que apareceu pela primeira vez em computadores no período */
export interface SoftwareRecente {
  softwareId: number
  software: string
  editora?: string
  maquinas: number
  primeiraVez: string
  ultimaVez: string
  exemplos: string[]
  regra?: string
  regraTipo?: string
}
export const getSoftwaresRecentes = (params: {
  deptId?: number
  dias: number
}): Promise<SoftwareRecente[]> =>
  request.get({ url: '/inventario/software-desatualizado/recentes', params })
export const getSoftwaresDesatualizados = (params: {
  deptId?: number
  regraId?: number
}): Promise<SoftwaresDesatualizados> =>
  request.get({ url: '/inventario/software-desatualizado', params })
export const exportarSoftwaresDesatualizados = (params: { deptId?: number; regraId?: number }) =>
  request.download({ url: '/inventario/software-desatualizado/exportar', params })
export const salvarRegraSoftware = (data: RegraSoftware): Promise<number> =>
  request.post({ url: '/inventario/software-desatualizado/regra', data })
export const excluirRegraSoftware = (id: number) =>
  request.delete({ url: '/inventario/software-desatualizado/regra?id=' + id })

// ---------- exceções com prazo nas regras de software ----------
export interface ExcecaoSoftware {
  id?: number
  regraId: number
  /** Um computador ou... */
  ativoId?: number
  /** ...uma unidade inteira (com os subsetores) */
  deptId?: number
  motivo: string
  responsavel: string
  /** yyyy-MM-dd */
  validoAte: string
  regra?: string
  ativo?: string
  unidade?: string
  vigente?: boolean
  criadoEm?: string
}
export const getExcecoesSoftware = (): Promise<ExcecaoSoftware[]> =>
  request.get({ url: '/inventario/software-desatualizado/excecoes' })
export const salvarExcecaoSoftware = (data: ExcecaoSoftware): Promise<number> =>
  request.post({ url: '/inventario/software-desatualizado/excecao', data })
export const excluirExcecaoSoftware = (id: number) =>
  request.delete({ url: '/inventario/software-desatualizado/excecao?id=' + id })
export const exportarExcecoesSoftware = () =>
  request.download({ url: '/inventario/software-desatualizado/excecoes/exportar' })
/** Pede o pacote de remoção da regra para os computadores com o programa */
export const removerSoftware = (
  regraId: number,
  deptId?: number
): Promise<{ pedidos: number; jaPendentes: number; ignorados: number }> =>
  request.post({ url: '/inventario/software-desatualizado/remover', params: { regraId, deptId } })

// ---------- nota de segurança e meu computador ----------
export interface MaquinaSeguranca {
  ativoId: number
  nome: string
  unidade?: string
  deptId?: number
  usuario?: string
  nota: number
  faixa: 'boa' | 'atencao' | 'critica'
  riscos: string[]
  softwares: string[]
}
export interface UnidadeSeguranca {
  unidade: string
  computadores: number
  media: number
  criticas: number
  atencao: number
  riscos: Record<string, number>
}
export interface Seguranca {
  computadores: number
  media: number
  boas: number
  atencao: number
  criticas: number
  riscos: Record<string, number>
  unidades: UnidadeSeguranca[]
  maquinas: MaquinaSeguranca[]
  cortado: boolean
}
export const getSeguranca = (deptId?: number): Promise<Seguranca> =>
  request.get({ url: '/inventario/seguranca', params: { deptId } })
export const exportarSeguranca = (deptId?: number) =>
  request.download({ url: '/inventario/seguranca/exportar', params: { deptId } })
export interface MeuComputador {
  id: number
  nome: string
  tipo: string
  patrimonio?: string
  fabricante?: string
  modelo?: string
  numeroSerie?: string
  sistema?: string
  processador?: string
  memoriaMb?: number
  discoTotalMb?: number
  discoLivreMb?: number
  discoTipo?: string
  ip?: string
  unidade?: string
  ultimoContato?: string
  chamadosAbertos: number
  avisos: { nivel: 'info' | 'atencao' | 'perigo'; texto: string }[]
}
export const getMeuComputador = (): Promise<MeuComputador[]> =>
  request.get({ url: '/inventario/meu-computador' })
