/** Aparência comum às listas do chat: cor do avatar, iniciais e quando foi a última mensagem. */
import { ref } from 'vue'

// tons médios, legíveis com letra branca nos temas claro e escuro
const CORES = [
  '#e67e22',
  '#16a085',
  '#2980b9',
  '#8e44ad',
  '#c0392b',
  '#27ae60',
  '#d35400',
  '#2c3e50',
  '#7f8c8d',
  '#b7950b',
  '#1abc9c',
  '#e84393'
]

/** A mesma pessoa tem sempre a mesma cor, em qualquer tela. */
export const corDoAvatar = (nome?: string) => {
  let h = 0
  for (const ch of nome || '?') h = (h * 31 + ch.charCodeAt(0)) >>> 0
  return CORES[h % CORES.length]
}

/** "Ana Batista Souza" → "AS"; um nome só → a primeira letra. */
export const iniciais = (nome?: string) => {
  const partes = (nome || '?').trim().split(/\s+/).filter(Boolean)
  if (partes.length < 2) return (partes[0] || '?').charAt(0).toUpperCase()
  return (partes[0].charAt(0) + partes[partes.length - 1].charAt(0)).toUpperCase()
}

const DIAS = ['domingo', 'segunda', 'terça', 'quarta', 'quinta', 'sexta', 'sábado']

/** Hoje mostra a hora; ontem, "Ontem"; na última semana, o dia; antes disso, a data. */
export const quando = (t?: number) => {
  if (!t) return ''
  const d = new Date(t)
  const hoje = new Date()
  const dias = Math.round(
    (new Date(hoje.toDateString()).getTime() - new Date(d.toDateString()).getTime()) / 86400000
  )
  if (dias <= 0) return d.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })
  if (dias === 1) return 'Ontem'
  if (dias < 7) return DIAS[d.getDay()]
  return d.toLocaleDateString('pt-BR', {
    day: '2-digit',
    month: '2-digit',
    year: d.getFullYear() === hoje.getFullYear() ? undefined : '2-digit'
  })
}

// ------------------------------------------------------------------ visto por último
/** Relógio de meio em meio minuto: "há 5 min" muda sozinho, sem recarregar */
export const agora = ref(Date.now())
setInterval(() => (agora.value = Date.now()), 30000)

const horaMinuto = (d: Date) => d.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })

/**
 * "Visto por último há 5 min", "hoje às 14:32", "ontem às 09:10", "segunda às 17:45", "em 03/12 às 08:00". Vazio se
 * não se sabe (a pessoa não aparece há mais de 90 dias).
 */
export const vistoPorUltimo = (t?: number) => {
  if (!t) return ''
  const minutos = Math.floor((agora.value - t) / 60000)
  if (minutos < 1) return 'Visto por último agora há pouco'
  if (minutos < 60) return `Visto por último há ${minutos} min`
  const d = new Date(t)
  const hoje = new Date(agora.value)
  const dias = Math.round(
    (new Date(hoje.toDateString()).getTime() - new Date(d.toDateString()).getTime()) / 86400000
  )
  if (dias <= 0) return `Visto por último hoje às ${horaMinuto(d)}`
  if (dias === 1) return `Visto por último ontem às ${horaMinuto(d)}`
  if (dias < 7) return `Visto por último ${DIAS[d.getDay()]} às ${horaMinuto(d)}`
  const data = d.toLocaleDateString('pt-BR', {
    day: '2-digit',
    month: '2-digit',
    year: d.getFullYear() === hoje.getFullYear() ? undefined : '2-digit'
  })
  return `Visto por último em ${data} às ${horaMinuto(d)}`
}

/** Online, inativo ou, fora do chat, quando foi visto por último */
export const textoPresenca = (p: { online?: boolean; inativo?: boolean; vistoEm?: number }) =>
  p.online
    ? 'Online'
    : p.inativo
      ? 'Inativo (portal aberto em segundo plano)'
      : vistoPorUltimo(p.vistoEm) || 'Fora do chat'

// ------------------------------------------------------------------ mensagem de voz
const AUDIOS: Record<string, string> = { webm: 'audio/webm', ogg: 'audio/ogg', m4a: 'audio/mp4' }
const extensao = (nome?: string) => (nome || '').split('.').pop()?.toLowerCase() || ''

export const ehAudio = (nome?: string) => extensao(nome) in AUDIOS
export const tipoDoAudio = (nome?: string) => AUDIOS[extensao(nome)] || 'audio/webm'

/** O nome da gravação leva a duração ("mensagem-de-voz-42s.webm"), que o webm do Chrome não guarda. */
export const nomeDaGravacao = (segundos: number, tipo: string) => {
  const ext = tipo.includes('ogg') ? 'ogg' : tipo.includes('mp4') ? 'm4a' : 'webm'
  return `mensagem-de-voz-${Math.max(1, Math.round(segundos))}s.${ext}`
}
export const duracaoNoNome = (nome?: string) => {
  const m = (nome || '').match(/-(\d+)s\.\w+$/)
  return m ? Number(m[1]) : 0
}
