<!-- Desenho da topologia no estilo de um canvas (Vue Flow): cartões que se arrastam, com as linhas acompanhando.
     Arrastar grava só a posição (por unidade, para toda a equipe); as ligações continuam vindo do SNMP. Quem não tem
     posição salva entra na arrumação automática (dagre), relativa ao de cima: mover um switch leva os de trás junto. -->
<template>
  <div class="mb-6px flex flex-wrap items-center gap-8px">
    <el-button-group>
      <el-button size="small" title="Diminuir (Ctrl + roda do mouse)" @click="zoomOut({ duration: 200 })">
        <Icon icon="ep:zoom-out" />
      </el-button>
      <el-button size="small" title="Tamanho normal" @click="zoomTo(1, { duration: 200 })"
        >{{ Math.round(viewport.zoom * 100) }}%</el-button
      >
      <el-button size="small" title="Aumentar (Ctrl + roda do mouse)" @click="zoomIn({ duration: 200 })">
        <Icon icon="ep:zoom-in" />
      </el-button>
    </el-button-group>
    <el-button size="small" @click="ajustar">
      <Icon class="mr-4px" icon="ep:full-screen" />Ajustar à tela
    </el-button>
    <el-button size="small" @click="expandirTudo">
      <Icon class="mr-4px" icon="ep:expand" />Expandir tudo
    </el-button>
    <el-button size="small" @click="recolherTudo">
      <Icon class="mr-4px" icon="ep:fold" />Recolher switches
    </el-button>
    <el-checkbox v-model="soProblemas" size="small">Só problemas</el-checkbox>
    <el-button
      v-if="pode"
      :disabled="!posicoes.size"
      :loading="reorganizando"
      size="small"
      title="Descarta o que foi arrumado à mão nesta unidade"
      @click="reorganizar"
    >
      <Icon class="mr-4px" icon="ep:magic-stick" />Reorganizar
    </el-button>
    <el-dropdown v-hasRole="['super_admin']" trigger="click" @command="planilha">
      <el-button plain size="small">
        <Icon class="mr-4px" icon="ep:document" />Posições<Icon
          class="ml-4px"
          icon="ep:arrow-down"
        />
      </el-button>
      <template #dropdown>
        <el-dropdown-menu>
          <el-dropdown-item command="exportar">
            <Icon class="mr-4px" icon="ep:download" />Exportar posições
          </el-dropdown-item>
          <el-dropdown-item v-if="pode" command="importar">
            <Icon class="mr-4px" icon="ep:upload" />Importar posições
          </el-dropdown-item>
        </el-dropdown-menu>
      </template>
    </el-dropdown>
    <div class="flex-1"></div>
    <el-select
      v-model="achado"
      class="!w-260px"
      clearable
      default-first-option
      filterable
      placeholder="Localizar equipamento, IP ou MAC"
      size="small"
      @change="localizar"
    >
      <template #prefix><Icon icon="ep:search" /></template>
      <el-option v-for="o in opcoesLocalizar" :key="o.valor" :label="o.rotulo" :value="o.valor" />
    </el-select>
  </div>
  <div class="mb-4px text-12px text-[var(--el-text-color-secondary)]">
    <template v-if="pode">
      Arraste os cartões para arrumar (os de trás vão junto; com Shift, só ele) ·
    </template>
    Ctrl + roda do mouse: zoom · arraste o fundo para mover · clique abre a ficha · num grupo, abre um por
    um.
    <span v-if="salvando"> · gravando…</span>
  </div>
  <el-empty
    v-if="soProblemas && !temProblemas"
    :image-size="60"
    description="Nada fora do ar, pendente ou desconhecido nesta unidade"
  />
  <div v-else class="desenho">
    <VueFlow
      :id="`topologia-${topologia.deptId}`"
      :edges="arestas"
      :max-zoom="2.5"
      :min-zoom="0.15"
      :nodes="nos"
      :nodes-connectable="false"
      :nodes-draggable="pode"
      :prevent-scrolling="false"
      :selection-key-code="false"
      :zoom-on-scroll="false"
      zoom-activation-key-code="Control"
      :zoom-on-double-click="false"
      @node-click="clicar"
      @node-drag="arrastar"
      @node-drag-start="comecarArraste"
      @node-drag-stop="soltar"
      @nodes-initialized="primeiraVez"
    >
      <Background :gap="18" :size="1" pattern-color="var(--el-border-color)" />
      <MiniMap
        :mask-color="appStore.getIsDark ? 'rgba(0,0,0,0.55)' : 'rgba(240,240,240,0.6)'"
        :node-color="corMinimapa"
        pannable
        zoomable
      />

      <template #node-link="{ data }">
        <div :class="{ achado: achado === data.chave }" :style="borda(data)" class="cartao link">
          <Icon :style="{ color: cor(data.estado) ?? COR.sem }" class="icone" icon="ep:location" />
          <div class="min-w-0">
            <div class="nome">{{ data.titulo }}</div>
            <div class="linha">{{ data.subtitulo }}</div>
          </div>
        </div>
        <Handle :position="Position.Right" type="source" />
      </template>

      <template #node-ativo="{ data }">
        <Handle :position="Position.Left" type="target" />
        <div
          :class="{ achado: achado === data.chave, fora: data.no.estado?.estado === 0 }"
          :style="borda(data)"
          :title="data.dica"
          class="cartao"
        >
          <Icon :icon="icone(data.no.tipo)" :style="{ color: cor(data.no.estado) }" class="icone" />
          <div class="min-w-0 flex-1">
            <div class="nome">
              {{ data.no.nome }}
              <span v-if="data.no.foraDaUnidade" class="detalhe">(outra unidade)</span>
            </div>
            <div class="linha">
              {{
                [data.no.ip, data.no.porta ? `porta ${data.no.porta}` : '']
                  .filter(Boolean)
                  .join(' · ') || '—'
              }}
            </div>
            <div :style="{ color: corTexto(data.no.estado) }" class="linha estado">
              {{ textoEstado(data.no.estado)
              }}<template v-if="data.semRede"> · sem rede (acima parado)</template>
            </div>
          </div>
          <span
            v-if="data.recolhivel"
            class="alternar"
            title="Recolher ou expandir o que está atrás"
          >
            {{ data.recolhido ? `▸ ${data.atras}` : '▾' }}
          </span>
        </div>
        <Handle :position="Position.Right" type="source" />
      </template>

      <template #node-grupo="{ data }">
        <Handle :position="Position.Left" type="target" />
        <div
          :class="{ achado: achado === data.chave, tracejado: data.desconhecidos }"
          :style="borda(data)"
          class="cartao grupo"
        >
          <Icon
            :icon="data.desconhecidos ? 'ep:question-filled' : 'ep:files'"
            :style="{ color: data.algumFora ? COR.fora : COR.sem }"
            class="icone"
          />
          <div class="min-w-0 flex-1">
            <div class="nome">{{ data.titulo }}</div>
            <div
              :style="{ color: data.algumFora ? corTexto({ estado: 0 }) : undefined }"
              class="linha"
            >
              {{ data.subtitulo }}
            </div>
          </div>
          <span class="alternar">{{ data.aberto ? '▾ fechar' : '▸ abrir' }}</span>
        </div>
        <Handle :position="Position.Right" type="source" />
      </template>

      <template #node-desconhecido="{ data }">
        <Handle :position="Position.Left" type="target" />
        <div :class="{ achado: achado === data.chave }" :title="data.dica" class="cartao tracejado">
          <Icon :style="{ color: COR.sem }" class="icone" icon="ep:question-filled" />
          <div class="min-w-0">
            <div class="nome">{{ data.desc.nome || data.desc.ip || data.desc.mac }}</div>
            <div class="linha">
              {{
                [
                  data.desc.nome || data.desc.ip ? data.desc.mac : '',
                  `porta ${data.desc.porta ?? '—'}`
                ]
                  .filter(Boolean)
                  .join(' · ')
              }}
            </div>
            <div class="linha">
              Não está no inventário<template v-if="data.desc.aleatorio"> · MAC aleatório</template>
            </div>
          </div>
        </div>
      </template>
    </VueFlow>
  </div>

  <ImportarPlanilha
    ref="importador"
    :analisar="(f: File) => Inv.analisarPosicoesTopologia(topologia.deptId, f)"
    :aplicar="(f: File, ids: number[]) => Inv.importarPosicoesTopologia(topologia.deptId, f, ids)"
    nome-plural="posições"
    nome-singular="posição"
    @importado="emit('recarregar')"
  />
</template>

<script lang="ts" setup>
import dagre from '@dagrejs/dagre'
import { Handle, Position, VueFlow, useVueFlow } from '@vue-flow/core'
import type { Edge, Node, NodeDragEvent, NodeMouseEvent } from '@vue-flow/core'
import { Background } from '@vue-flow/background'
import { MiniMap } from '@vue-flow/minimap'
import '@vue-flow/core/dist/style.css'
import '@vue-flow/core/dist/theme-default.css'
import '@vue-flow/minimap/dist/style.css'
import * as Inv from '@/api/inventario'
import { TIPOS_ATIVO } from '@/api/inventario'
import download from '@/utils/download'
import { checkPermi } from '@/utils/permission'
import { useAppStore } from '@/store/modules/app'
import ImportarPlanilha from '@/components/ImportarPlanilha/index.vue'

defineOptions({ name: 'DesenhoTopologia' })

const props = defineProps<{ topologia: Inv.Topologia }>()
const emit = defineEmits<{ abrir: [id: number]; recarregar: [] }>()

const appStore = useAppStore()
const message = useMessage()
const pode = checkPermi(['inventario:ativo:update'])

// cores de status (as mesmas da legenda da página): o estado também vai escrito no cartão
const COR = {
  noAr: '#0aac23',
  fora: '#dc3c3d',
  pendente: '#fbb315',
  manutencao: '#6b7fa3',
  sem: '#a8abb2'
}
/** Tipos que viram grupo quando há mais de LIMITE_GRUPO no mesmo switch */
const AGRUPAVEIS: Record<string, [string, string]> = {
  desktop: ['computador', 'computadores'],
  notebook: ['notebook', 'notebooks'],
  impressora: ['impressora', 'impressoras'],
  telefone: ['telefone', 'telefones'],
  monitor: ['monitor', 'monitores'],
  outro: ['outro', 'outros']
}
const LIMITE_GRUPO = 3
const TAMANHO: Record<string, [number, number]> = {
  link: [240, 56],
  ativo: [240, 66],
  grupo: [210, 50],
  desconhecido: [220, 62]
}

const { viewport, zoomIn, zoomOut, zoomTo, fitView, setCenter, findNode } = useVueFlow(
  `topologia-${props.topologia.deptId}`
)

/** Grupos abertos (g:<switch>:<tipo>) e switches recolhidos (id do ativo), mantidos entre as atualizações */
const abertos = reactive(new Set<string>())
const recolhidos = reactive(new Set<number>())
const soProblemas = ref(false)
const achado = ref<string>()
/** Posições arrumadas à mão (chave → canto de cima à esquerda do cartão) */
const posicoes = reactive(new Map<string, { x: number; y: number }>())
const salvando = ref(false)
const reorganizando = ref(false)
const importador = ref<InstanceType<typeof ImportarPlanilha>>()

watch(
  () => props.topologia,
  (t) => {
    posicoes.clear()
    t.posicoes?.forEach((p) => posicoes.set(p.chave, { x: p.x, y: p.y }))
  },
  { immediate: true }
)

// ---------------------------------------------------------------- textos e cores
const icone = (tipo: string) => TIPOS_ATIVO.find((x) => x.valor === tipo)?.icone ?? 'ep:box'
const textoEstado = (e?: { estado?: number | null }) =>
  !e
    ? 'Sem monitor'
    : (['Fora do ar', 'No ar', 'Pendente', 'Manutenção'][e.estado ?? -1] ?? 'Sem verificação')
const cor = (e?: { estado?: number | null }) =>
  !e || e.estado === undefined || e.estado === null
    ? undefined
    : [COR.fora, COR.noAr, COR.pendente, COR.manutencao][e.estado]
/** Texto do estado: cor de texto (as de status ficam nos ícones e bordas); fora do ar em vermelho legível */
const corTexto = (e?: { estado?: number | null }) =>
  e?.estado === 0
    ? 'var(--el-color-danger)'
    : e?.estado === 2
      ? 'var(--el-color-warning)'
      : 'var(--el-text-color-secondary)'
const borda = (d: any) => {
  const c =
    d.tipo === 'link'
      ? cor(d.estado)
      : d.tipo === 'grupo'
        ? d.algumFora
          ? COR.fora
          : undefined
        : cor(d.no?.estado)
  return c ? { borderLeftColor: c, borderLeftWidth: '4px' } : {}
}
const corMinimapa = (n: Node) =>
  n.type === 'ativo'
    ? (cor(n.data.no.estado) ?? COR.sem)
    : n.type === 'grupo' && n.data.algumFora
      ? COR.fora
      : n.type === 'link'
        ? (cor(n.data.estado) ?? COR.sem)
        : COR.sem

// ---------------------------------------------------------------- estrutura visível
interface Elemento {
  chave: string
  tipo: 'link' | 'ativo' | 'grupo' | 'desconhecido'
  pai?: string
  semRede?: boolean
  no?: Inv.NoTopologia
  desc?: Inv.DesconhecidoTopologia
  titulo?: string
  subtitulo?: string
  dica?: string
  estado?: number | null
  aberto?: boolean
  algumFora?: boolean
  desconhecidos?: boolean
  recolhivel?: boolean
  recolhido?: boolean
  atras?: number
}

const porId = computed(() => new Map(props.topologia.nos.map((n) => [n.id, n])))
const problema = (n: Inv.NoTopologia) => n.estado?.estado === 0 || n.estado?.estado === 2
const temProblemas = computed(
  () => props.topologia.nos.some(problema) || props.topologia.desconhecidos.length > 0
)

const estrutura = computed<Elemento[]>(() => {
  const t = props.topologia
  const l: Elemento[] = []
  const filhosDe = new Map<number | undefined, Inv.NoTopologia[]>()
  for (const n of t.nos) {
    const pai = n.paiId && porId.value.has(n.paiId) ? n.paiId : undefined
    if (!filhosDe.has(pai)) filhosDe.set(pai, [])
    filhosDe.get(pai)!.push(n)
  }
  const desconhecidosDe = new Map<number, Inv.DesconhecidoTopologia[]>()
  for (const x of t.desconhecidos) {
    if (!desconhecidosDe.has(x.switchId)) desconhecidosDe.set(x.switchId, [])
    desconhecidosDe.get(x.switchId)!.push(x)
  }
  // "só problemas": o que está fora do ar ou pendente, o que tem desconhecido atrás e o caminho até eles
  const mantido = new Map<number, boolean>()
  const manter = (n: Inv.NoTopologia, vistos = new Set<number>()): boolean => {
    if (mantido.has(n.id)) return mantido.get(n.id)!
    vistos.add(n.id)
    const r =
      problema(n) ||
      desconhecidosDe.has(n.id) ||
      (filhosDe.get(n.id) ?? []).some((f) => !vistos.has(f.id) && manter(f, vistos))
    mantido.set(n.id, r)
    return r
  }
  const filtrar = (x: Inv.NoTopologia[]) => (soProblemas.value ? x.filter((f) => manter(f)) : x)
  const contarAtras = (id: number, vistos = new Set<number>()): number => {
    vistos.add(id)
    return (
      (desconhecidosDe.get(id)?.length ?? 0) +
      (filhosDe.get(id) ?? [])
        .filter((f) => !vistos.has(f.id))
        .reduce((s, f) => s + 1 + contarAtras(f.id, vistos), 0)
    )
  }
  const dica = (n: Inv.NoTopologia) =>
    [
      n.nome,
      [TIPOS_ATIVO.find((x) => x.valor === n.tipo)?.rotulo, n.ip].filter(Boolean).join(' · '),
      n.usuario ? `Usuário: ${n.usuario}` : '',
      n.porta ? `Porta no equipamento acima: ${n.porta}` : '',
      `Estado: ${textoEstado(n.estado)}${n.estado?.origem ? ` (${n.estado.origem})` : ''}`,
      n.foraDaUnidade ? 'De outra unidade: está no caminho até esta' : ''
    ]
      .filter(Boolean)
      .join('\n')

  const vistos = new Set<number>()
  const montar = (n: Inv.NoTopologia, pai: string, semRede: boolean) => {
    vistos.add(n.id)
    const chave = `a:${n.id}`
    const filhos = filtrar((filhosDe.get(n.id) ?? []).filter((f) => !vistos.has(f.id)))
    const desc = desconhecidosDe.get(n.id) ?? []
    const recolhivel = filhos.length > 0 || desc.length > 0
    const recolhido = recolhivel && recolhidos.has(n.id)
    l.push({
      chave,
      tipo: 'ativo',
      pai,
      no: n,
      semRede,
      dica: dica(n),
      recolhivel,
      recolhido,
      atras: recolhido ? contarAtras(n.id) : undefined
    })
    if (recolhido) return
    const abaixoSemRede = semRede || n.estado?.estado === 0
    const comFilhos = filhos.filter(
      (f) => (filhosDe.get(f.id) ?? []).length || desconhecidosDe.has(f.id)
    )
    for (const f of comFilhos) montar(f, chave, abaixoSemRede)
    const porTipo = new Map<string, Inv.NoTopologia[]>()
    for (const f of filhos.filter((x) => !comFilhos.includes(x))) {
      const k = AGRUPAVEIS[f.tipo] ? f.tipo : `_${f.id}`
      if (!porTipo.has(k)) porTipo.set(k, [])
      porTipo.get(k)!.push(f)
    }
    for (const [tipo, lista] of porTipo) {
      if (lista.length > LIMITE_GRUPO && AGRUPAVEIS[tipo]) {
        const g = `g:${n.id}:${tipo}`
        const fora = lista.filter((x) => x.estado?.estado === 0).length
        l.push({
          chave: g,
          tipo: 'grupo',
          pai: chave,
          titulo: `${lista.length} ${AGRUPAVEIS[tipo][1]}`,
          subtitulo: fora
            ? `${fora} fora do ar`
            : abaixoSemRede
              ? 'sem rede (acima parado)'
              : 'clique para ver',
          algumFora: fora > 0 || abaixoSemRede,
          aberto: abertos.has(g)
        })
        if (abertos.has(g)) {
          lista.forEach((x) =>
            l.push({
              chave: `a:${x.id}`,
              tipo: 'ativo',
              pai: g,
              no: x,
              semRede: abaixoSemRede,
              dica: dica(x)
            })
          )
        }
      } else {
        lista.forEach((x) =>
          l.push({
            chave: `a:${x.id}`,
            tipo: 'ativo',
            pai: chave,
            no: x,
            semRede: abaixoSemRede,
            dica: dica(x)
          })
        )
      }
    }
    if (desc.length) {
      const g = `g:${n.id}:desconhecidos`
      l.push({
        chave: g,
        tipo: 'grupo',
        pai: chave,
        desconhecidos: true,
        titulo: `${desc.length} ${desc.length === 1 ? 'desconhecido' : 'desconhecidos'}`,
        subtitulo: 'MACs fora do inventário',
        aberto: abertos.has(g)
      })
      if (abertos.has(g)) {
        desc.forEach((x) =>
          l.push({
            chave: `d:${x.switchId}:${x.mac}`,
            tipo: 'desconhecido',
            pai: g,
            desc: x,
            dica: [
              `MAC ${x.mac}${x.aleatorio ? ' (aleatório: Wi-Fi ou máquina virtual)' : ''}`,
              x.ip ? `IP ${x.ip}` : '',
              x.nome ? `Nome: ${x.nome}` : '',
              x.fabricante ? `Fabricante: ${x.fabricante}` : '',
              `Porta ${x.porta ?? '—'} de ${x.switchNome ?? ''}`
            ]
              .filter(Boolean)
              .join('\n')
          })
        )
      }
    }
  }

  const link = t.link
  l.push({
    chave: 'link',
    tipo: 'link',
    titulo: link?.origem
      ? /^link(\s|$)/i.test(link.origem)
        ? link.origem
        : `Link: ${link.origem}`
      : (t.unidade ?? 'Unidade'),
    subtitulo: link ? textoEstado(link) : 'Sem link principal em Monitoramento → Unidades',
    estado: link?.estado
  })
  const linkFora = link?.estado === 0
  for (const n of filtrar(filhosDe.get(undefined) ?? [])) montar(n, 'link', linkFora)
  return l
})

// ---------------------------------------------------------------- posições: automática + arrumadas à mão
/** Arrumação automática: da esquerda para a direita, do link às máquinas (canto de cima à esquerda) */
const automatica = computed(() => {
  const g = new dagre.graphlib.Graph()
  g.setGraph({ rankdir: 'LR', nodesep: 14, ranksep: 70, marginx: 10, marginy: 10 })
  g.setDefaultEdgeLabel(() => ({}))
  for (const e of estrutura.value) {
    const [w, h] = TAMANHO[e.tipo]
    g.setNode(e.chave, { width: w, height: h })
    if (e.pai) g.setEdge(e.pai, e.chave)
  }
  dagre.layout(g)
  const r = new Map<string, { x: number; y: number }>()
  for (const e of estrutura.value) {
    const n = g.node(e.chave)
    const [w, h] = TAMANHO[e.tipo]
    r.set(e.chave, { x: n.x - w / 2, y: n.y - h / 2 })
  }
  return r
})

/**
 * Onde cada cartão fica: a posição arrumada, ou a automática relativa ao de cima (se o switch foi arrastado, o que está
 * atrás dele e nunca foi arrumado vai junto). A estrutura vem de cima para baixo, então o pai já está calculado.
 */
const lugares = computed(() => {
  const r = new Map<string, { x: number; y: number }>()
  for (const e of estrutura.value) {
    const salvo = posicoes.get(e.chave)
    const auto = automatica.value.get(e.chave)!
    if (salvo) r.set(e.chave, { ...salvo })
    else if (e.pai && r.has(e.pai)) {
      const pai = r.get(e.pai)!
      const autoPai = automatica.value.get(e.pai)!
      r.set(e.chave, { x: pai.x + auto.x - autoPai.x, y: pai.y + auto.y - autoPai.y })
    } else r.set(e.chave, { ...auto })
  }
  return r
})

const nos = computed<Node[]>(() =>
  estrutura.value.map((e) => ({
    id: e.chave,
    type: e.tipo,
    position: lugares.value.get(e.chave)!,
    data: e,
    draggable: pode,
    selectable: false
  }))
)

const arestas = computed<Edge[]>(() => {
  const linha = appStore.getIsDark ? '#6b6f76' : '#b1b3b8'
  return estrutura.value
    .filter((e) => e.pai)
    .map((e) => {
      const semRede = e.semRede && e.tipo !== 'desconhecido'
      return {
        id: `${e.pai}>${e.chave}`,
        source: e.pai!,
        target: e.chave,
        type: 'default',
        style: semRede
          ? { stroke: COR.fora, strokeWidth: 1.5, strokeDasharray: '6 4' }
          : e.tipo === 'desconhecido' || e.desconhecidos
            ? { stroke: linha, strokeWidth: 1, strokeDasharray: '4 4' }
            : { stroke: linha, strokeWidth: 1.5 }
      }
    })
})

/** Filhos visíveis de cada cartão, para o arraste levar os de trás junto */
const filhosVisiveis = computed(() => {
  const m = new Map<string, string[]>()
  for (const e of estrutura.value) {
    if (!e.pai) continue
    if (!m.has(e.pai)) m.set(e.pai, [])
    m.get(e.pai)!.push(e.chave)
  }
  return m
})
const descendentes = (chave: string) => {
  const r: string[] = []
  const fila = [...(filhosVisiveis.value.get(chave) ?? [])]
  while (fila.length) {
    const c = fila.shift()!
    r.push(c)
    fila.push(...(filhosVisiveis.value.get(c) ?? []))
  }
  return r
}

// ---------------------------------------------------------------- arrastar
let arraste:
  | {
      chave: string
      x: number
      y: number
      sozinho: boolean
      de: Map<string, { x: number; y: number }>
    }
  | undefined
const comecarArraste = ({ node, event }: NodeDragEvent) => {
  const de = new Map<string, { x: number; y: number }>()
  for (const c of descendentes(node.id)) {
    const n = findNode(c)
    if (n) de.set(c, { ...n.position })
  }
  arraste = {
    chave: node.id,
    x: node.position.x,
    y: node.position.y,
    sozinho: !!(event as MouseEvent)?.shiftKey,
    de
  }
}
const arrastar = ({ node }: NodeDragEvent) => {
  if (!arraste || arraste.sozinho || arraste.chave !== node.id) return
  const dx = node.position.x - arraste.x
  const dy = node.position.y - arraste.y
  for (const [c, p] of arraste.de) {
    const n = findNode(c)
    if (n) n.position = { x: p.x + dx, y: p.y + dy }
  }
}
const soltar = async ({ node }: NodeDragEvent) => {
  const a = arraste
  arraste = undefined
  if (!a || a.chave !== node.id) return
  if (Math.abs(node.position.x - a.x) < 1 && Math.abs(node.position.y - a.y) < 1) return
  const gravar: Inv.PosicaoTopologia[] = [{ chave: node.id, ...arredondar(node.position) }]
  for (const [c, p] of a.de) {
    const n = findNode(c)
    if (!n) continue
    // levado junto: só regrava quem já tinha posição (os outros seguem o de cima sozinhos).
    // Com Shift o de cima saiu do lugar: os de trás ficam onde estão, gravados
    if (a.sozinho || posicoes.has(c))
      gravar.push({ chave: c, ...arredondar(a.sozinho ? p : n.position) })
  }
  gravar.forEach((p) => posicoes.set(p.chave, { x: p.x, y: p.y }))
  salvando.value = true
  try {
    await Inv.salvarPosicoesTopologia(props.topologia.deptId, gravar)
  } catch {
    message.error('Não deu para gravar a posição; o desenho volta como estava.')
    emit('recarregar')
  } finally {
    salvando.value = false
  }
}
const arredondar = (p: { x: number; y: number }) => ({
  x: Math.round(p.x * 10) / 10,
  y: Math.round(p.y * 10) / 10
})

// ---------------------------------------------------------------- cliques e ferramentas
const clicar = ({ node, event }: NodeMouseEvent) => {
  const e = node.data as Elemento
  const noAlternar = (event.target as HTMLElement | null)?.closest?.('.alternar')
  if (e.tipo === 'grupo') {
    if (abertos.has(e.chave)) abertos.delete(e.chave)
    else abertos.add(e.chave)
  } else if (e.tipo === 'ativo' && e.no) {
    if (noAlternar && e.recolhivel) {
      if (recolhidos.has(e.no.id)) recolhidos.delete(e.no.id)
      else recolhidos.add(e.no.id)
    } else emit('abrir', e.no.id)
  }
}

let ajustado = false
const primeiraVez = () => {
  if (ajustado) return
  ajustado = true
  ajustar()
}
const ajustar = () => fitView({ padding: 0.12, maxZoom: 1, duration: 200 })

const chavesGrupos = () => estrutura.value.filter((e) => e.tipo === 'grupo').map((e) => e.chave)
const expandirTudo = async () => {
  recolhidos.clear()
  // grupos dentro de switches recolhidos só aparecem depois de expandir
  await nextTick()
  chavesGrupos().forEach((k) => abertos.add(k))
}
/** Recolhe os switches do segundo nível para baixo (o topo fica aberto, para ver os andares) */
const recolherTudo = () => {
  abertos.clear()
  recolhidos.clear()
  const t = props.topologia
  const nivel = new Map<number, number>()
  const nivelDe = (n: Inv.NoTopologia, vistos = new Set<number>()): number => {
    if (nivel.has(n.id)) return nivel.get(n.id)!
    vistos.add(n.id)
    const pai = n.paiId ? porId.value.get(n.paiId) : undefined
    const v = pai && !vistos.has(pai.id) ? nivelDe(pai, vistos) + 1 : 1
    nivel.set(n.id, v)
    return v
  }
  const temAtras = new Set<number>([
    ...t.nos.filter((n) => n.paiId).map((n) => n.paiId!),
    ...t.desconhecidos.map((x) => x.switchId)
  ])
  const candidatos = t.nos.filter((n) => temAtras.has(n.id))
  const fundo = candidatos.filter((n) => nivelDe(n) >= 2)
  ;(fundo.length ? fundo : candidatos).forEach((n) => recolhidos.add(n.id))
}

const reorganizar = async () => {
  try {
    await message.confirm(
      'O desenho desta unidade volta para a arrumação automática, para toda a equipe. Continuar?',
      'Reorganizar'
    )
  } catch {
    return
  }
  reorganizando.value = true
  try {
    await Inv.reorganizarTopologia(props.topologia.deptId)
    posicoes.clear()
    await nextTick()
    ajustar()
  } finally {
    reorganizando.value = false
  }
}

const planilha = async (c: string) => {
  if (c === 'importar') {
    importador.value?.abrir()
    return
  }
  download.excel(
    await Inv.exportarPosicoesTopologia(props.topologia.deptId),
    `topologia-posicoes-${props.topologia.unidade ?? props.topologia.deptId}.xlsx`
  )
}

// ---------------------------------------------------------------- localizar
const opcoesLocalizar = computed(() => [
  ...props.topologia.nos.map((n) => ({
    valor: `a:${n.id}`,
    rotulo: [n.nome, n.ip, n.usuario].filter(Boolean).join(' · ')
  })),
  ...props.topologia.desconhecidos.map((x) => ({
    valor: `d:${x.switchId}:${x.mac}`,
    rotulo: [x.mac, x.ip, x.nome, '(desconhecido)'].filter(Boolean).join(' · ')
  }))
])
/** Abre o caminho até o item (switches recolhidos e grupo), centraliza nele e o destaca */
const localizar = async (valor?: string) => {
  if (!valor) return
  // a:<id> ou d:<switch>:<mac> (o MAC também tem dois-pontos: só os dois primeiros pedaços importam)
  const [tipo, a] = valor.split(':')
  const alvo = tipo === 'a' ? porId.value.get(Number(a)) : undefined
  const switchId = tipo === 'd' ? Number(a) : alvo?.paiId
  if (
    soProblemas.value &&
    alvo &&
    !problema(alvo) &&
    !props.topologia.desconhecidos.some((x) => x.switchId === alvo.id)
  )
    soProblemas.value = false
  if (tipo === 'd') abertos.add(`g:${a}:desconhecidos`)
  else if (alvo && switchId) abertos.add(`g:${switchId}:${alvo.tipo}`)
  if (alvo) recolhidos.delete(alvo.id)
  for (let id = switchId, n = 0; id && n < 50; id = porId.value.get(id)?.paiId, n++)
    recolhidos.delete(id)
  await nextTick()
  // espera o Vue Flow medir os cartões novos
  await new Promise((r) => requestAnimationFrame(() => requestAnimationFrame(r)))
  const n = findNode(valor)
  if (!n) return
  const [w, h] = TAMANHO[n.type ?? 'ativo']
  setCenter(n.position.x + w / 2, n.position.y + h / 2, {
    zoom: Math.max(viewport.value.zoom, 1),
    duration: 500
  })
}

defineExpose({ localizar })
</script>

<style scoped>
.desenho {
  height: max(420px, 72vh);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  background: var(--el-bg-color);
}
.cartao {
  display: flex;
  align-items: center;
  gap: 8px;
  box-sizing: border-box;
  width: 240px;
  min-height: 66px;
  padding: 8px 10px;
  border: 1px solid var(--el-border-color);
  border-radius: 6px;
  background: var(--el-bg-color-overlay);
  color: var(--el-text-color-primary);
  cursor: pointer;
  box-shadow: var(--el-box-shadow-lighter);
}
.cartao.link {
  min-height: 56px;
}
.cartao.grupo {
  width: 210px;
  min-height: 50px;
}
.cartao.tracejado {
  width: 220px;
  min-height: 62px;
  border-style: dashed;
  cursor: default;
}
.cartao.grupo.tracejado {
  width: 210px;
  min-height: 50px;
  cursor: pointer;
}
.cartao.achado {
  outline: 3px solid var(--el-color-primary);
  outline-offset: 2px;
}
.icone {
  flex: none;
  font-size: 20px;
}
.nome {
  overflow: hidden;
  font-size: 12px;
  font-weight: 600;
  line-height: 16px;
  white-space: nowrap;
  text-overflow: ellipsis;
}
.linha {
  overflow: hidden;
  font-size: 11px;
  line-height: 15px;
  color: var(--el-text-color-secondary);
  white-space: nowrap;
  text-overflow: ellipsis;
}
.linha.estado {
  font-weight: 600;
}
.detalhe {
  font-size: 11px;
  font-weight: 400;
  color: var(--el-text-color-secondary);
}
.alternar {
  flex: none;
  padding: 2px 6px;
  font-size: 11px;
  border-radius: 4px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color);
}
.alternar:hover {
  background: var(--el-fill-color-darker);
}
:deep(.vue-flow__handle) {
  width: 6px;
  height: 6px;
  min-width: 0;
  min-height: 0;
  border: none;
  background: var(--el-border-color-darker);
}
:deep(.vue-flow__node) {
  padding: 0;
  border: none;
  background: transparent;
}
:deep(.vue-flow__minimap) {
  background: var(--el-bg-color-overlay);
}
</style>
