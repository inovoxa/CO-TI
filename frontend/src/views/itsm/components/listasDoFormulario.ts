/**
 * Listas de cadastro que as perguntas do catálogo oferecem (sistemas, ocupações, unidades), carregadas uma vez e
 * divididas entre as perguntas abertas; valem por 5 minutos, para um item novo aparecer logo.
 *
 * Também os marcadores das opções escolhidas, para as condições: a mesma regra do servidor (sistema que pede os
 * dados da Saúde marca "dados_saude"; ocupação que pede a microárea marca "microarea").
 */
import { shallowRef } from 'vue'
import {
  getOcupacoesDoPortal,
  getSistemasDoPortal,
  getUnidadesChamado,
  type EscopoSistema
} from '@/api/itsm'

export type OpcaoSistema = { nome: string; escopo: EscopoSistema; dadosSaude: boolean }
export type OpcaoOcupacao = { nome: string; codigo?: string; microarea: boolean }

const VALIDADE = 5 * 60_000

/** Lista em cache; carregada, fica também em `atual` (reativa), que as condições leem. */
const lista = <T>(buscar: () => Promise<T[]>) => {
  const atual = shallowRef<T[]>([])
  let pedido: Promise<T[]> | null = null
  let pedidoEm = 0
  const carregar = () => {
    if (!pedido || Date.now() - pedidoEm > VALIDADE) {
      pedidoEm = Date.now()
      pedido = buscar().then(
        (l) => (atual.value = l),
        (e) => {
          pedido = null
          throw e
        }
      )
    }
    return pedido
  }
  return { atual, carregar }
}

export const sistemas = lista<OpcaoSistema>(getSistemasDoPortal)
export const ocupacoes = lista<OpcaoOcupacao>(getOcupacoesDoPortal)
export const unidades = lista<string>(async () =>
  (await getUnidadesChamado()).lista.map((u) => u.nome)
)

/** Mesmo critério do servidor para casar o nome: sem acento, maiúscula nem espaço a mais. */
export const simples = (s: string) =>
  s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().trim().replace(/\s+/g, ' ')

/** Marcadores da resposta de uma pergunta de cadastro (vazio para os outros tipos ou lista ainda não carregada). */
export const marcadores = (tipo: string, valor: string): string[] => {
  const v = simples(valor)
  if (tipo === 'sistema') {
    const s = sistemas.atual.value.find((x) => simples(x.nome) === v)
    return s ? [`escopo:${s.escopo}`, ...(s.dadosSaude ? ['dados_saude'] : [])] : []
  }
  if (tipo === 'ocupacao') {
    const o = ocupacoes.atual.value.find((x) => simples(x.nome) === v)
    return o?.microarea ? ['microarea'] : []
  }
  return []
}
