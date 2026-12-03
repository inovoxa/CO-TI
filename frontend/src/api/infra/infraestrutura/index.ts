import request from '@/config/axios'

export interface Area {
  chave: string
  rotulo: string
  bytes: number
  linhas: number
  crescimentoPorDia: number
  guarda: string
}

export interface Capacidade {
  totalBytes: number
  usadoBytes: number
  livreBytes: number
  percentual: number
  pelaReserva: boolean
  dadosBytes: number
  crescimentoPorDia: number
  diasAteEncher: number | null
  diasDeHistorico: number
  diasMinimos: number
  areas: Area[]
}

export interface ItemRetencao {
  chave: string
  rotulo: string
  ajuda: string
  unidade: string
  padrao: number
  minimo: number
  semLimite: boolean
  zero: string | null
  valor: number
}

export interface Rotina {
  nome: string
  rotulo: string
  ultimaExecucao: string | null
  duracaoMs: number
  status: 'ok' | 'erro'
  ultimoErro: string | null
  execucoes: number
  falhas: number
  ultimaFalha: string | null
}

export const getCapacidade = (): Promise<Capacidade> => request.get({ url: '/infraestrutura/capacidade' })
export const getRetencao = (): Promise<ItemRetencao[]> => request.get({ url: '/infraestrutura/retencao' })
export const salvarRetencao = (chave: string, valor: number) =>
  request.put({ url: '/infraestrutura/retencao', data: { chave, valor } })
export const getRotinas = (): Promise<Rotina[]> => request.get({ url: '/infraestrutura/rotinas' })

/** Situação do backup: ok | atrasado | falhou | sem_pasta */
export interface Backup {
  situacao: string
  mensagem: string
  ultimo?: string
  bytesBanco?: number
  bytesAnexos?: number
  falhaEm?: string
  erro?: string
  arquivos: number
  totalBytes: number
  maisAntigo?: string
  hora?: string
  dias?: number
}
export const getBackup = (): Promise<Backup> => request.get({ url: '/infraestrutura/backup' })

/** Versão instalada: a tag da imagem (ex.: 1.4.0), "main" (imagem do main) ou "local" (build no servidor) */
export const getVersao = (): Promise<{ versao: string; commit: string }> =>
  request.get({ url: '/infraestrutura/versao' })

// ------------------------------------------------------------------ Diretório LDAP (AD)

export interface DadosAd {
  habilitado: boolean
  servidores: string
  porta: number | null
  seguranca: 'ldaps' | 'starttls' | 'nenhuma'
  certificadoCa: string | null
  bindDn: string
  baseUsuarios: string
  filtro: string | null
  ouRaiz: string | null
  espelharOus: boolean
  deptRaizId: number | null
  perfilPadrao: string | null
  grupoAprovadores: string | null
  gruposPerfis: Record<string, string>
  desativarAusentes: boolean
}

export interface TelaAd {
  dados: DadosAd
  senhaSalva: boolean
  origem: 'ambiente' | 'tela'
  atualizadoPor: string | null
  atualizadoEm: string | null
  conectado: boolean
  erroConexao: string | null
}

export interface TesteAd {
  ok: boolean
  etapas: string[]
  erro: string | null
}

export interface CertificadoAd {
  assunto: string
  emissor: string
  validoAte: string
  sha256: string
  ca: boolean
  pem: string
}

export interface ResumoSincronizacao {
  lidas: number
  sincronizadas: number
  ignoradas: number
  desativadas: number
  desativacaoSuspensa: boolean
}

export const getAd = (): Promise<TelaAd> => request.get({ url: '/infraestrutura/ad' })
export const salvarAd = (dados: DadosAd, senha: string) => request.put({ url: '/infraestrutura/ad', data: { dados, senha } })
export const testarAd = (dados: DadosAd, senha: string, login: string, senhaUsuario: string): Promise<TesteAd> =>
  request.post({ url: '/infraestrutura/ad/testar', data: { dados, senha, login, senhaUsuario } })
export const certificadosAd = (servidores: string, porta: number | null, seguranca: string): Promise<CertificadoAd[]> =>
  request.post({ url: '/infraestrutura/ad/certificados', data: { servidores, porta, seguranca } })
export const sincronizarAd = (): Promise<ResumoSincronizacao> => request.post({ url: '/infraestrutura/ad/sincronizar' })

// ------------------------------------------------------------------ Higiene do AD

export interface ContaHigieneAd {
  login: string
  nome?: string
  dn: string
  descricao?: string
  ativa: boolean
  bloqueada: boolean
  senhaNuncaExpira: boolean
  privilegiada: boolean
  gruposPrivilegiados?: string
  ultimoLogin?: string
  senhaTrocadaEm?: string
  criadaEm?: string
  pessoaId?: number
  pessoa?: string
  /** 0 = ativa no CO-TI, 1 = desativada; vazio sem vínculo */
  statusNoCoti?: number
  /** desativado_no_coti | sem_uso | privilegiada | senha_nunca_expira | senha_antiga */
  achados: string[]
}
export interface HigieneAd {
  adLigado: boolean
  ultimaVarredura?: string
  contas: number
  ativas: number
  diasSemLogin: number
  diasSenha: number
  contagens: Record<string, number>
  lista: ContaHigieneAd[]
  cortado: boolean
}
export const ACHADOS_AD: Record<string, { rotulo: string; cor: 'danger' | 'warning' | 'info' | 'primary'; ajuda: string }> = {
  desativado_no_coti: {
    rotulo: 'Desativada no CO-TI, ativa no AD',
    cor: 'danger',
    ajuda: 'A pessoa foi desativada no CO-TI, mas a conta continua entrando na rede. Desative no AD quem já saiu.'
  },
  sem_uso: {
    rotulo: 'Sem uso',
    cor: 'warning',
    ajuda: 'Conta ativa sem login no período (ou nunca usada, criada há mais de 30 dias). Desative ou confirme o motivo.'
  },
  privilegiada: {
    rotulo: 'Privilegiada',
    cor: 'primary',
    ajuda: 'Conta com poder de administrador (adminCount ou grupo de administradores). Confira se cada uma ainda precisa.'
  },
  senha_nunca_expira: {
    rotulo: 'Senha nunca expira',
    cor: 'warning',
    ajuda: 'Só faz sentido em contas de serviço, e mesmo assim com senha forte e documentada.'
  },
  senha_antiga: {
    rotulo: 'Senha antiga',
    cor: 'info',
    ajuda: 'Senha sem troca no período: a política de expiração pode não estar sendo aplicada.'
  }
}
export const getHigieneAd = (params: { diasSemLogin: number; diasSenha: number }): Promise<HigieneAd> =>
  request.get({ url: '/identidade/higiene-ad', params })
export const varrerHigieneAd = (): Promise<number> => request.post({ url: '/identidade/higiene-ad/varrer' })
export const exportarHigieneAd = (params: { diasSemLogin: number; diasSenha: number }): Promise<Blob> =>
  request.download({ url: '/identidade/higiene-ad/exportar', params })
