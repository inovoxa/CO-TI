import { reactive, ref, watch } from 'vue'
import * as Api from '@/api/chat'
import { ouvirSocket, useMonitorSocket } from '@/hooks/web/useMonitorSocket'
import { useUserStore } from '@/store/modules/user'

/**
 * Estado do chat, uma vez só por aba: contador, lista de conversas, presença, janela flutuante e aviso no navegador
 * continuam em qualquer tela do portal. O WebSocket só apressa a entrega. O que vale é o número sequencial: ao
 * reconectar, a tela busca o que faltou.
 */
const naoLidas = ref(0)
const conversas = ref<Api.Conversa[]>([])
const conversasCarregadas = ref(false)
/** Conversas à vista agora (na tela do chat ou na janela), com quantos painéis mostram cada uma */
const abertas = reactive(new Map<number, number>())
/** A tela inteira do chat está à vista: a janela não abre sozinha por cima dela */
const telaChatVisivel = ref(false)
/** Janela flutuante: aberta pelo ícone do cabeçalho ou sozinha quando chega mensagem */
const janela = reactive<{ aberta: boolean; conversaId: number | null; novas: number[] }>({
  aberta: false,
  conversaId: null,
  novas: []
})
const PREF_AUTO = 'coti.chat.janela-ao-receber'
const abrirAoReceber = ref(localStorage.getItem(PREF_AUTO) !== '0')
watch(abrirAoReceber, (v) => localStorage.setItem(PREF_AUTO, v ? '1' : '0'))
/** Quem está digitando em cada conversa, até quando */
const digitando = reactive(new Map<number, Map<number, { nome: string; ate: number }>>())

const ouvintes = new Set<(tipo: string, conteudo: any) => void>()
const reconexao = new Set<() => void>()
let iniciado = false
let encerrar: Array<() => void> = []

const atualizarTitulo = () => {
  const limpo = document.title.replace(/^\(\d+\) /, '')
  document.title = naoLidas.value > 0 ? `(${naoLidas.value}) ${limpo}` : limpo
}

export const atualizarNaoLidas = async () => {
  naoLidas.value = await Api.getNaoLidas().catch(() => naoLidas.value)
  atualizarTitulo()
}

// várias mudanças seguidas (mensagem, lida, conversa) viram uma consulta só
let atrasoLista: ReturnType<typeof setTimeout> | undefined
const buscarLista = async () => {
  conversas.value = await Api.getConversas().catch(() => conversas.value)
  conversasCarregadas.value = true
}
export const carregarConversas = (imediato = false): Promise<void> => {
  clearTimeout(atrasoLista)
  if (imediato) return buscarLista()
  return new Promise((ok) => {
    atrasoLista = setTimeout(() => buscarLista().then(ok, ok), 250)
  })
}

const estaAberta = (id: number) =>
  (abertas.get(id) || 0) > 0 && document.visibilityState === 'visible'

/** Um painel passa a mostrar a conversa; devolve como desfazer. */
export const registrarAberta = (id: number) => {
  abertas.set(id, (abertas.get(id) || 0) + 1)
  return () => {
    const n = (abertas.get(id) || 1) - 1
    if (n > 0) abertas.set(id, n)
    else abertas.delete(id)
  }
}

export const abrirJanela = (conversaId: number | null = janela.conversaId) => {
  janela.aberta = true
  janela.conversaId = conversaId
  if (conversaId) janela.novas = janela.novas.filter((x) => x !== conversaId)
}
export const fecharJanela = () => {
  janela.aberta = false
}
export const alternarJanela = () => (janela.aberta ? fecharJanela() : abrirJanela())

const nomeDaConversa = (id: number, m?: Api.Mensagem) =>
  conversas.value.find((c) => c.id === id)?.nome || m?.remetente || 'Chat'

const avisarNavegador = (m: Api.Mensagem, mencionado: boolean) => {
  if (typeof Notification === 'undefined' || Notification.permission !== 'granted') return
  const c = conversas.value.find((x) => x.id === m.conversaId)
  const titulo = mencionado
    ? `${m.remetente} mencionou você`
    : c?.tipo === 'grupo'
      ? `${m.remetente} em ${c.nome}`
      : m.remetente
  const n = new Notification(titulo, {
    body: m.conteudo ? m.conteudo.slice(0, 120) : 'Enviou um anexo',
    tag: `chat-${m.conversaId}`
  })
  n.onclick = () => {
    window.focus()
    abrirJanela(m.conversaId)
    n.close()
  }
}

/** Chegou mensagem de outra pessoa numa conversa que não está à vista */
const aoChegar = (m: Api.Mensagem, meuId: number) => {
  if (m.remetenteId === meuId || m.tipo === 'sistema' || estaAberta(m.conversaId)) return
  const mencionado = !!m.mencoes?.some((p) => p.id === meuId)
  // conversa nova ainda não está na lista: não está silenciada
  const silenciada = !!conversas.value.find((c) => c.id === m.conversaId)?.silenciada
  if (silenciada && !mencionado) return
  if (m.tipo !== 'auto') avisarNavegador(m, mencionado)
  if (!abrirAoReceber.value || telaChatVisivel.value) return
  if (!janela.aberta) {
    abrirJanela(m.conversaId)
  } else if (janela.conversaId !== m.conversaId && !janela.novas.includes(m.conversaId)) {
    // não tira a pessoa da conversa em que está: avisa no topo da janela
    janela.novas.push(m.conversaId)
  }
}

const limparDigitando = (conversaId: number, userId: number) => {
  const d = digitando.get(conversaId)
  if (!d) return
  d.delete(userId)
  if (!d.size) digitando.delete(conversaId)
}

export const iniciarChat = () => {
  if (iniciado) return
  iniciado = true
  const meuId = () => useUserStore().getUser.id
  const on = (tipo: string, fn: (c: any) => void) => encerrar.push(ouvirSocket(tipo, fn))
  const { status } = useMonitorSocket()
  const repassar = (tipo: string, c: any) => ouvintes.forEach((fn) => fn(tipo, c))
  on('chat-mensagem', (m: Api.Mensagem) => {
    limparDigitando(m.conversaId, m.remetenteId)
    repassar('chat-mensagem', m)
    aoChegar(m, meuId())
    carregarConversas()
    atualizarNaoLidas()
  })
  on('chat-atualizada', (c: any) => repassar('chat-atualizada', c))
  on('chat-conversa', (c: any) => {
    repassar('chat-conversa', c)
    carregarConversas()
    atualizarNaoLidas()
  })
  on('chat-lida', (c: any) => {
    repassar('chat-lida', c)
    // a leitura de outra pessoa só muda o "visto por"; a minha muda o contador
    if (!c.userId || c.userId === meuId()) {
      carregarConversas()
      atualizarNaoLidas()
    }
  })
  on('chat-digitando', (c: { conversaId: number; userId: number; nome: string }) => {
    if (!digitando.has(c.conversaId)) digitando.set(c.conversaId, new Map())
    digitando.get(c.conversaId)!.set(c.userId, { nome: c.nome, ate: Date.now() + 6000 })
  })
  const limpeza = setInterval(() => {
    const agora = Date.now()
    digitando.forEach((d, conversa) =>
      d.forEach((v, quem) => v.ate < agora && limparDigitando(conversa, quem))
    )
  }, 2000)
  encerrar.push(() => clearInterval(limpeza))
  encerrar.push(
    watch(status, (s, antes) => {
      if (s === 'OPEN' && antes && antes !== 'OPEN') {
        reconexao.forEach((fn) => fn())
        carregarConversas()
        atualizarNaoLidas()
      }
    })
  )
  // presença: com o portal à vista conta como online; escondido, como inativo
  const avisarPresenca = () => Api.presenca(document.visibilityState === 'visible').catch(() => {})
  avisarPresenca()
  const relogio = setInterval(avisarPresenca, 60000)
  document.addEventListener('visibilitychange', avisarPresenca)
  encerrar.push(() => {
    clearInterval(relogio)
    document.removeEventListener('visibilitychange', avisarPresenca)
  })
  carregarConversas(true)
  atualizarNaoLidas()
}

/** Ao sair: nada do chat continua rodando em nome de quem saiu, e o próximo login começa do zero. */
export const encerrarChat = () => {
  encerrar.forEach((fn) => fn())
  encerrar = []
  iniciado = false
  abertas.clear()
  digitando.clear()
  conversas.value = []
  conversasCarregadas.value = false
  Object.assign(janela, { aberta: false, conversaId: null, novas: [] })
  naoLidas.value = 0
  atualizarTitulo()
}

/** Nomes de quem está digitando na conversa agora */
export const quemDigita = (conversaId: number): string[] =>
  [...(digitando.get(conversaId)?.values() || [])].map((v) => v.nome)

export const useChat = () => ({
  naoLidas,
  conversas,
  conversasCarregadas,
  janela,
  abrirAoReceber,
  telaChatVisivel,
  nomeDaConversa,
  ouvir: (fn: (tipo: string, conteudo: any) => void) => {
    ouvintes.add(fn)
    return () => ouvintes.delete(fn)
  },
  aoReconectar: (fn: () => void) => {
    reconexao.add(fn)
    return () => reconexao.delete(fn)
  }
})
