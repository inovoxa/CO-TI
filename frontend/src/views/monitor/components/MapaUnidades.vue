<!--
  Mapa das unidades (Leaflet + OpenStreetMap), cada uma colorida pelo status; as com problema pulsam.
  Clicar numa unidade abre o painel da rede dela (link, faixa, disponibilidade, equipamentos, chamados);
  "Filtrar por esta unidade" emite "selecionar" (a página aplica o filtro de unidade).
  Para rede sem internet, troque a URL dos tiles por um servidor de mapas interno (prop "tiles").
-->
<template>
  <div class="mapa-raiz">
    <div ref="el" class="mapa" @wheel="aoRolar"></div>
    <template v-if="interativo">
      <button
        type="button"
        class="mapa-botao ver-todas"
        title="Ver todas as unidades"
        aria-label="Ver todas as unidades"
        @click="verTodas"
      >
        <Icon icon="ep:full-screen" :size="14" />
      </button>
      <el-select
        v-model="procurada"
        class="mapa-busca"
        clearable
        filterable
        placeholder="Procurar unidade no mapa"
        size="small"
        @change="focar"
      >
        <el-option v-for="u in noMapa" :key="u.id" :label="u.name" :value="u.id" />
      </el-select>
    </template>
    <transition name="aviso">
      <div v-if="avisoRodinha" class="mapa-aviso">
        Clique no mapa para aproximar com a rodinha, ou segure Ctrl enquanto rola
      </div>
    </transition>
    <!-- o Leaflet leva este bloco para dentro do popup; o Vue continua atualizando -->
    <div class="hidden">
      <div ref="painelEl" class="painel">
        <template v-if="aberta">
          <div class="painel__topo">
            <b>{{ aberta.name }}</b>
            <span :class="`selo selo--${aberta.kpi?.status || 'ok'}`">{{ rotuloLink }}</span>
          </div>
          <div class="painel__end">{{ aberta.endereco || aberta.city || 'Sem endereço' }}</div>

          <div v-if="carregando" class="painel__carregando">Carregando a rede…</div>
          <template v-else>
            <dl v-if="principal" class="painel__rede">
              <template v-if="faixa">
                <dt>Faixa</dt>
                <dd class="mono">{{ faixa }}</dd>
              </template>
              <dt>Gateway</dt>
              <dd class="mono">{{ principal.alvo }}</dd>
              <dt>Resposta</dt>
              <dd>
                <template v-if="principal.estado === 'down'">sem resposta</template>
                <template v-else>{{ principal.latenciaMs ?? '—' }} ms</template>
                <span v-if="principal.desde" class="painel__desde">
                  · {{ principal.estado === 'down' ? 'fora' : 'no ar' }} há {{ ha(principal.desde) }}</span
                >
              </dd>
              <dt>Disponível</dt>
              <dd>{{ pct(principal.uptime24h) }} em 24 h · {{ pct(principal.uptime30d) }} em 30 dias</dd>
              <template v-if="principal.estado === 'down' && principal.mensagem">
                <dt>Erro</dt>
                <dd class="painel__erro">{{ principal.mensagem }}</dd>
              </template>
            </dl>
            <div v-else class="painel__carregando">Nenhum monitor de link nesta unidade.</div>

            <div v-if="principal?.historico.length" class="painel__barras" title="Últimas verificações">
              <i v-for="(b, i) in principal.historico" :key="i" :class="`b-${b}`"></i>
            </div>

            <div class="painel__numeros">
              <div>
                <b>{{ equipamentos ?? '—' }}</b>
                <span>equipamentos</span>
              </div>
              <div>
                <b>{{ aberta.kpi?.chamadosAbertos ?? 0 }}</b>
                <span>chamados abertos</span>
              </div>
              <div :class="{ alerta: aberta.kpi?.slaVencido }">
                <b>{{ aberta.kpi?.slaVencido ?? 0 }}</b>
                <span>SLA vencido</span>
              </div>
              <div v-if="outros.length">
                <b>{{ outros.filter((l) => l.estado !== 'down').length }}/{{ outros.length }}</b>
                <span>outros serviços</span>
              </div>
            </div>

            <ContatosUnidade
              class="painel__contatos"
              :link-fora="aberta.kpi?.link === 'offline'"
              :unidade-id="aberta.id"
              @carregado="ajustarPopup"
            />
          </template>

          <div v-if="interativo" class="painel__acoes">
            <button type="button" class="primario" @click="filtrar">
              {{ selecionada === aberta.id ? 'Tirar o filtro' : 'Filtrar por esta unidade' }}
            </button>
            <button v-if="principal && rotaMonitor" type="button" @click="abrirMonitor">
              Abrir monitor
            </button>
          </div>
        </template>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue'
import { useRouter } from 'vue-router'
import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { listarEquipamentos, listarLinks, type Link, type MonitorUnit, type Status } from '@/api/monitor'
import ContatosUnidade from '@/views/itsm/telefone/ContatosUnidade.vue'

const props = withDefaults(
  defineProps<{
    unidades: MonitorUnit[]
    selecionada?: number
    tiles?: string
    interativo?: boolean
    /** Só estas cores aparecem (clique na legenda); vazio = todas */
    filtro?: Status[]
  }>(),
  {
    tiles: 'https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png',
    interativo: true
  }
)
const emit = defineEmits<{ (e: 'selecionar', id: number | undefined): void }>()

const CORES = { ok: '#16a34a', atencao: '#d97706', critico: '#dc2626' } as const
const LINK = { online: 'No ar', degradado: 'Lento', offline: 'Fora do ar' } as const
const router = useRouter()
const el = ref<HTMLElement>()
const painelEl = ref<HTMLElement>()
const mapa = shallowRef<L.Map>()
const marcadores = new Map<number, L.CircleMarker>()
const pulsos = new Map<number, L.Marker>()

// ---------- painel da unidade
const abertaId = ref<number>()
const aberta = computed(() => props.unidades.find((u) => u.id === abertaId.value))
const links = ref<Link[]>([])
const equipamentos = ref<number>()
const carregando = ref(false)
const principal = computed(
  () => links.value.find((l) => l.papel === 'principal') ?? links.value.find((l) => l.tipo === 'ping')
)
const outros = computed(() => links.value.filter((l) => l !== principal.value))
const faixa = computed(() => principal.value?.descricao?.match(/Faixa\s+(\S+)/)?.[1])
const rotuloLink = computed(() => {
  const k = aberta.value?.kpi
  if (!k) return 'Sem leitura'
  return k.status === 'critico' && k.link !== 'offline' ? 'Com problema' : LINK[k.link]
})
const rotaMonitor = computed(() => router.hasRoute('MonitoramentoMonitor'))

const pct = (v?: number) => (v == null ? '—' : `${v.toFixed(v >= 99.95 || v === 0 ? 0 : 2)}%`)
const ha = (desde: number) => {
  const min = Math.max(0, Math.round((Date.now() - desde) / 60000))
  if (min < 60) return `${min} min`
  const h = Math.floor(min / 60)
  return h < 48 ? `${h} h ${min % 60} min` : `${Math.floor(h / 24)} dias`
}

let pedido = 0
async function carregarPainel(id: number) {
  const meu = ++pedido
  carregando.value = true
  links.value = []
  equipamentos.value = undefined
  try {
    const [l, e] = await Promise.allSettled([
      listarLinks({ unidadeId: id }),
      listarEquipamentos({ unidadeId: id })
    ])
    if (meu !== pedido) return
    if (l.status === 'fulfilled') links.value = l.value.lista
    if (e.status === 'fulfilled') equipamentos.value = e.value.total
  } finally {
    if (meu === pedido) {
      carregando.value = false
      ajustarPopup()
    }
  }
}

/** O conteúdo cresceu: o Leaflet reposiciona o popup para caber no mapa */
function ajustarPopup() {
  setTimeout(() => mapa.value?.eachLayer((c) => c instanceof L.Popup && c.update()))
}

function abrir(u: MonitorUnit) {
  mexeu = true
  abertaId.value = u.id
  carregarPainel(u.id)
  L.popup({ maxWidth: 340, minWidth: 300, className: 'popup-unidade', autoPanPadding: [20, 20] })
    .setLatLng([Number(u.latitude), Number(u.longitude)])
    .setContent(painelEl.value!)
    .openOn(mapa.value!)
}

function filtrar() {
  const id = aberta.value?.id
  emit('selecionar', props.selecionada === id ? undefined : id)
  mapa.value?.closePopup()
}

function abrirMonitor() {
  if (principal.value)
    router.push({ name: 'MonitoramentoMonitor', query: { id: String(principal.value.id) } })
}

// ---------- marcadores
/** A partir deste zoom (rua) cada unidade aparece sozinha */
const ZOOM_SEM_GRUPO = 15
/** Unidades normais a menos deste tanto de pixels viram um grupo com o número */
const CELULA = 46
const grupos = shallowRef<L.LayerGroup>()

const posicao = (u: MonitorUnit): L.LatLngTuple => [Number(u.latitude), Number(u.longitude)]
/** Ponto inválido (vazio ou 0,0) puxaria o enquadramento para o oceano */
const temPonto = (u: MonitorUnit) => {
  const [la, lo] = posicao(u)
  return Number.isFinite(la) && Number.isFinite(lo) && !(la === 0 && lo === 0)
}
const noMapa = computed(() =>
  props.unidades.filter(temPonto).sort((a, b) => a.name.localeCompare(b.name, 'pt-BR'))
)
const visiveis = computed(() =>
  noMapa.value.filter((u) => !props.filtro?.length || props.filtro.includes(u.kpi?.status || 'ok'))
)

/**
 * Desenha as unidades. Longe do zoom de rua, as normais (verdes) próximas viram um grupo com o número, que se abre ao
 * clicar; as com problema e a selecionada ficam sempre sozinhas, para nunca se esconderem dentro de um grupo.
 */
function desenhar() {
  const m = mapa.value
  if (!m || !grupos.value) return
  const lista = visiveis.value
  const raio = lista.length > 40 ? 6 : 10
  const zoom = m.getZoom()
  const soltas: MonitorUnit[] = []
  const celulas = new Map<string, MonitorUnit[]>()
  lista.forEach((u) => {
    const status = u.kpi?.status || 'ok'
    if (zoom >= ZOOM_SEM_GRUPO || status !== 'ok' || u.id === props.selecionada) {
      soltas.push(u)
      return
    }
    const p = m.project(posicao(u), zoom)
    const k = `${Math.floor(p.x / CELULA)}:${Math.floor(p.y / CELULA)}`
    const c = celulas.get(k)
    if (c) c.push(u)
    else celulas.set(k, [u])
  })

  grupos.value.clearLayers()
  celulas.forEach((us) => {
    if (us.length === 1) {
      soltas.push(us[0])
      return
    }
    const lat = us.reduce((s, u) => s + posicao(u)[0], 0) / us.length
    const lng = us.reduce((s, u) => s + posicao(u)[1], 0) / us.length
    const tam = us.length < 10 ? 28 : us.length < 50 ? 34 : 40
    const apagado = !!props.selecionada
    const g = L.marker([lat, lng], {
      keyboard: false,
      interactive: props.interativo,
      icon: L.divIcon({
        className: `grupo-unidades${apagado ? ' grupo-unidades--apagado' : ''}`,
        iconSize: [tam, tam],
        html: `<span>${us.length}</span>`
      })
    })
    if (props.interativo) {
      g.bindTooltip(`${us.length} unidades normais · clique para aproximar`, { direction: 'top' })
      g.on('click', () =>
        m.fitBounds(L.latLngBounds(us.map(posicao)), { padding: [40, 40], maxZoom: ZOOM_SEM_GRUPO })
      )
    }
    grupos.value!.addLayer(g)
  })

  const vistos = new Set<number>()
  soltas.forEach((u) => {
    vistos.add(u.id)
    const status = u.kpi?.status || 'ok'
    const pos = posicao(u)
    let mk = marcadores.get(u.id)
    if (!mk) {
      mk = L.circleMarker(pos, { radius: raio, weight: 2, color: '#fff', fillOpacity: 0.95 })
      if (props.interativo) mk.on('click', () => abrir(u))
      marcadores.set(u.id, mk)
    }
    mk.setLatLng(pos)
    if (!m.hasLayer(mk)) mk.addTo(m)
    const apagado = props.selecionada && props.selecionada !== u.id
    mk.setStyle({
      fillColor: CORES[status],
      fillOpacity: apagado ? 0.35 : 0.95,
      radius: raio + (status === 'critico' ? 3 : 0)
    })
    mk.bindTooltip(u.name, props.interativo ? { direction: 'top', offset: [0, -6] } : undefined)
    if (status === 'critico') mk.bringToFront()

    // pulso nos pontos de atenção (fora do ar pulsa forte; atenção, devagar)
    const pulso = pulsos.get(u.id)
    if (status === 'ok' || apagado) {
      pulso?.remove()
      pulsos.delete(u.id)
    } else if (!pulso || !pulso.getElement()?.classList.contains(`pulso--${status}`)) {
      pulso?.remove()
      const tam = (raio + 3) * 2
      pulsos.set(
        u.id,
        L.marker(pos, {
          interactive: false,
          keyboard: false,
          zIndexOffset: -1000,
          icon: L.divIcon({
            className: `pulso pulso--${status}`,
            iconSize: [tam, tam],
            html: '<i></i><i></i>'
          })
        }).addTo(m)
      )
    }
  })
  // dentro de um grupo, fora do filtro ou fora da lista: sai do mapa (o círculo fica guardado para voltar)
  marcadores.forEach((mk, id) => {
    if (vistos.has(id)) return
    mk.remove()
    pulsos.get(id)?.remove()
    pulsos.delete(id)
    if (!props.unidades.some((u) => u.id === id)) marcadores.delete(id)
  })
}

/** O usuário arrastou ou aproximou: o mapa deixa de se reenquadrar sozinho quando muda de tamanho */
let mexeu = false

function enquadrar() {
  const m = mapa.value
  if (!m) return
  const sel = noMapa.value.find((u) => u.id === props.selecionada)
  if (sel) {
    m.flyTo(posicao(sel), Math.max(m.getZoom(), 15), { duration: 0.6 })
    return
  }
  const lista = visiveis.value.length ? visiveis.value : noMapa.value
  if (!lista.length) return
  m.fitBounds(L.latLngBounds(lista.map(posicao)), { padding: [30, 30], maxZoom: 16 })
}

/** Botão "Ver todas as unidades": volta ao enquadramento de todas (as do filtro de cor, se houver) */
function verTodas() {
  mexeu = false
  procurada.value = undefined
  mapa.value?.closePopup()
  const lista = visiveis.value.length ? visiveis.value : noMapa.value
  if (mapa.value && lista.length)
    mapa.value.flyToBounds(L.latLngBounds(lista.map(posicao)), {
      padding: [30, 30],
      maxZoom: 16,
      duration: 0.6
    })
}

// ---------- busca no mapa
const procurada = ref<number>()
function focar(id?: number) {
  const u = noMapa.value.find((x) => x.id === id)
  const m = mapa.value
  if (!u || !m) return
  mexeu = true
  m.closePopup()
  m.once('moveend', () => {
    desenhar()
    abrir(u)
  })
  m.flyTo(posicao(u), Math.max(m.getZoom(), ZOOM_SEM_GRUPO + 1), { duration: 0.6 })
}

// ---------- rodinha do mouse: rolar a página não pode mexer no mapa sem querer
const avisoRodinha = ref(false)
let avisoTimer: ReturnType<typeof setTimeout> | undefined
function aoRolar(e: WheelEvent) {
  const m = mapa.value
  if (!m || !props.interativo || m.scrollWheelZoom.enabled()) return
  if (e.ctrlKey) {
    // Ctrl + rodinha aproxima no ponto do mouse (sem dar zoom na página do navegador)
    e.preventDefault()
    mexeu = true
    m.setZoomAround(m.mouseEventToLatLng(e), m.getZoom() + (e.deltaY < 0 ? 1 : -1))
    return
  }
  avisoRodinha.value = true
  clearTimeout(avisoTimer)
  avisoTimer = setTimeout(() => (avisoRodinha.value = false), 1600)
}

let observador: ResizeObserver | undefined

onMounted(() => {
  const m = L.map(el.value!, {
    zoomControl: props.interativo,
    attributionControl: true,
    // a rodinha só aproxima depois de clicar no mapa (ou com Ctrl); antes, ela rola a página
    scrollWheelZoom: false,
    // os pontos ficam muito juntos: dois cliques abririam uma unidade em vez de aproximar
    doubleClickZoom: false
  }).setView([-15.8, -47.9], 4)
  mapa.value = m
  L.tileLayer(props.tiles, { maxZoom: 19, attribution: '&copy; OpenStreetMap' }).addTo(m)
  grupos.value = L.layerGroup().addTo(m)
  m.on('popupclose', () => (abertaId.value = undefined))
  m.on('zoomend', desenhar)
  m.on('dragstart', () => (mexeu = true))
  if (props.interativo) {
    m.on('click', () => {
      m.scrollWheelZoom.enable()
      avisoRodinha.value = false
    })
    m.on('mouseout', () => m.scrollWheelZoom.disable())
    m.on('zoomstart', () => {
      if (m.scrollWheelZoom.enabled()) mexeu = true
    })
  }
  desenhar()
  enquadrar()
  // o cartão ganha a altura final depois de montar: sem isto o primeiro enquadramento sai torto, num canto
  observador = new ResizeObserver(() => {
    m.invalidateSize()
    if (!mexeu) enquadrar()
  })
  observador.observe(el.value!)
})
// redesenha quando muda a cor, o nome ou o ponto de alguma unidade (a lista é recarregada quando o cadastro muda)
watch(
  () => props.unidades.map((u) => `${u.id}:${u.kpi?.status}:${u.name}:${u.latitude}:${u.longitude}`).join('|'),
  desenhar
)
watch(
  () => props.unidades.length,
  () => {
    desenhar()
    if (!mexeu) enquadrar()
  }
)
watch(
  () => props.selecionada,
  () => {
    desenhar()
    enquadrar()
  }
)
watch(
  () => (props.filtro || []).join(','),
  () => {
    mapa.value?.closePopup()
    desenhar()
    enquadrar()
  }
)
// estado mudou com o painel aberto (WebSocket): recarrega a rede da unidade
watch(
  () => aberta.value?.kpi?.status,
  (s, antes) => {
    if (aberta.value && antes && s !== antes) carregarPainel(aberta.value.id)
  }
)
onBeforeUnmount(() => {
  observador?.disconnect()
  clearTimeout(avisoTimer)
})
onBeforeUnmount(() => mapa.value?.remove())
</script>

<style scoped lang="scss">
.mapa-raiz {
  position: relative;
  width: 100%;
  height: 100%;
}

/* os controles do Leaflet ficam em z-index 1000: estes vão por cima do mapa, junto deles */
.mapa-botao {
  position: absolute;
  z-index: 1000;
  display: flex;
  width: 30px;
  height: 30px;
  color: #1f2937;
  cursor: pointer;
  background: #fff;
  border: 2px solid rgb(0 0 0 / 20%);
  border-radius: 4px;
  background-clip: padding-box;
  align-items: center;
  justify-content: center;

  &:hover {
    background-color: #f4f4f4;
  }
}

/* logo abaixo do + e do − */
.ver-todas {
  top: 84px;
  left: 10px;
}

.mapa-busca {
  position: absolute;
  top: 10px;
  right: 10px;
  z-index: 1000;
  width: min(260px, calc(100% - 70px));
  box-shadow: 0 1px 4px rgb(0 0 0 / 25%);
}

.mapa-aviso {
  position: absolute;
  bottom: 28px;
  left: 50%;
  z-index: 1000;
  max-width: calc(100% - 40px);
  padding: 7px 14px;
  font-size: 13px;
  color: #fff;
  text-align: center;
  pointer-events: none;
  background: rgb(17 24 39 / 85%);
  border-radius: 999px;
  transform: translateX(-50%);
}

.aviso-enter-active,
.aviso-leave-active {
  transition: opacity 0.2s;
}

.aviso-enter-from,
.aviso-leave-to {
  opacity: 0;
}

.mapa {
  width: 100%;
  height: 100%;
  min-height: 320px;
  border-radius: 8px;
}

.painel {
  font-size: 12.5px;
  line-height: 1.45;
  color: #1f2937;
}

.painel__topo {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;

  b {
    font-size: 14px;
    line-height: 1.3;
  }
}

.selo {
  padding: 1px 8px;
  font-size: 11px;
  font-weight: 600;
  color: #fff;
  white-space: nowrap;
  border-radius: 999px;

  &--ok {
    background: #16a34a;
  }

  &--atencao {
    background: #d97706;
  }

  &--critico {
    background: #dc2626;
  }
}

.painel__end {
  margin-top: 2px;
  color: #6b7280;
}

.painel__carregando {
  margin: 12px 0 4px;
  color: #6b7280;
}

.painel__rede {
  display: grid;
  margin: 10px 0 0;
  grid-template-columns: 74px 1fr;
  gap: 3px 8px;

  dt {
    color: #6b7280;
  }

  dd {
    margin: 0;
  }
}

.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
}

.painel__desde {
  color: #6b7280;
}

.painel__erro {
  color: #b91c1c;
}

.painel__barras {
  display: flex;
  height: 18px;
  margin-top: 10px;
  gap: 2px;

  i {
    flex: 1;
    background: #16a34a;
    border-radius: 2px;
  }

  .b-p {
    background: #d97706;
  }

  .b-d {
    background: #dc2626;
  }
}

.painel__numeros {
  display: grid;
  margin-top: 10px;
  grid-template-columns: repeat(auto-fit, minmax(60px, 1fr));
  gap: 6px;

  div {
    padding: 6px;
    text-align: center;
    background: #f3f4f6;
    border-radius: 6px;
  }

  b {
    display: block;
    font-size: 16px;
    font-variant-numeric: tabular-nums;
  }

  span {
    font-size: 11px;
    color: #6b7280;
  }

  .alerta b {
    color: #b91c1c;
  }
}

.painel__contatos {
  max-height: 180px;
  padding-top: 8px;
  margin-top: 10px;
  overflow-y: auto;
  border-top: 1px solid #e5e7eb;
}

.painel__acoes {
  display: flex;
  margin-top: 12px;
  gap: 6px;

  button {
    padding: 5px 10px;
    font-size: 12px;
    color: #1f2937;
    cursor: pointer;
    background: #fff;
    border: 1px solid #d1d5db;
    border-radius: 6px;

    &:hover {
      border-color: #9ca3af;
    }
  }

  .primario {
    color: #fff;
    background: #2563eb;
    border-color: #2563eb;

    &:hover {
      background: #1d4ed8;
    }
  }
}
</style>

<style>
/* fora do escopo: o Leaflet cria estes elementos */
.pulso {
  pointer-events: none;
}

.pulso i {
  position: absolute;
  inset: 0;
  border-radius: 50%;
  opacity: 0;
  animation: pulso-onda 1.8s ease-out infinite;
}

.pulso i + i {
  animation-delay: 0.9s;
}

.pulso--critico i {
  border: 2px solid rgb(220 38 38 / 85%);
}

.pulso--atencao i {
  border: 2px solid rgb(217 119 6 / 75%);
  animation-duration: 2.8s;
}

.pulso--atencao i + i {
  animation-delay: 1.4s;
}

@keyframes pulso-onda {
  0% {
    opacity: 0.9;
    transform: scale(0.6);
  }

  100% {
    opacity: 0;
    transform: scale(2.4);
  }
}

@media (prefers-reduced-motion: reduce) {
  .pulso i {
    opacity: 0.5;
    animation: none;
    transform: scale(1.8);
  }
}

/* grupo de unidades normais próximas: verde, com o número */
.grupo-unidades {
  display: flex;
  font-size: 12px;
  font-weight: 700;
  color: #fff;
  background: rgb(22 163 74 / 90%);
  border: 3px solid rgb(255 255 255 / 85%);
  border-radius: 50%;
  box-shadow: 0 0 0 4px rgb(22 163 74 / 25%);
  align-items: center;
  justify-content: center;
  font-variant-numeric: tabular-nums;
}

.grupo-unidades--apagado {
  opacity: 0.4;
}

.popup-unidade .leaflet-popup-content {
  margin: 12px 14px;
}
</style>
