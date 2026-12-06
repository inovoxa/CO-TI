<!-- Topologia da unidade: a árvore de equipamentos pelo mapa de impacto (portas dos switches lidas pelo SNMP), com o
     estado dos monitores do CO-TI e do Kuma. Grupos (computadores, telefones, desconhecidos) abrem com um clique;
     um equipamento abre a ficha. A tabela embaixo tem os mesmos dados. -->
<template>
  <ContentWrap>
    <div class="flex flex-wrap items-center gap-8px">
      <el-select
        v-model="deptId"
        class="!w-320px"
        filterable
        placeholder="Escolha a unidade"
        @change="trocarUnidade"
      >
        <el-option v-for="u in unidades" :key="u.id" :label="u.nome" :value="u.deptId" />
      </el-select>
      <el-button :disabled="!deptId" :loading="carregando" @click="carregar()">
        <Icon class="mr-4px" icon="ep:refresh" />Atualizar
      </el-button>
      <el-button
        v-hasRole="['super_admin']"
        :disabled="!t?.nos.length"
        :loading="exportando"
        plain
        @click="exportar"
        ><Icon class="mr-4px" icon="ep:download" />Excel</el-button
      >
      <div class="flex-1"></div>
      <span v-for="e in LEGENDA" :key="e.rotulo" class="legenda">
        <span :style="{ background: e.cor, borderColor: e.borda }" class="bolinha"></span
        >{{ e.rotulo }}
      </span>
    </div>
    <div v-if="t" class="mt-10px flex flex-wrap items-center gap-x-16px gap-y-4px text-13px">
      <span v-if="t.link">
        Link principal: <b>{{ t.link.origem }}</b>
        <el-tag :type="tipoTag(t.link.estado)" class="ml-4px" disable-transitions size="small">{{
          textoEstado(t.link)
        }}</el-tag>
      </span>
      <span>{{ t.nos.length }} equipamentos no mapa</span>
      <span v-if="foraDoAr.length" class="text-[var(--el-color-danger)]">
        <Icon class="mr-2px align-middle" icon="ep:warning-filled" />{{ foraDoAr.length }} fora do
        ar
      </span>
      <span v-if="t.desconhecidos.length">
        <Icon class="mr-2px align-middle" icon="ep:question-filled" />{{ t.desconhecidos.length }}
        {{ t.desconhecidos.length === 1 ? 'desconhecido' : 'desconhecidos' }} nas portas
      </span>
      <span class="text-[var(--el-text-color-secondary)]">
        Portas lidas em {{ quando(t.atualizadoEm) }} · estado atualizado às {{ horaCarga }}
        (a cada minuto)
      </span>
    </div>
  </ContentWrap>

  <ContentWrap>
    <div v-loading="carregando && !t" class="min-h-200px">
      <el-empty v-if="!deptId" :image-size="80" description="Escolha uma unidade" />
      <template v-else-if="t">
        <el-alert
          v-if="t.semDados"
          :closable="false"
          class="mb-8px"
          show-icon
          title="O mapa ainda está vazio"
          type="info"
          >Ele é montado pelas portas dos switches lidas pelo SNMP (tabela de MACs e LLDP). Cadastre
          a credencial SNMP em Inventário → SNMP; os switches dos monitores SNMP do Uptime Kuma
          entram sozinhos na varredura.</el-alert
        >
        <el-empty
          v-else-if="!t.nos.length"
          :image-size="80"
          description="Nenhum equipamento desta unidade aparece nas portas dos switches lidos pelo SNMP"
        />
        <template v-else>
          <div class="mb-6px flex flex-wrap items-center gap-8px">
            <el-button-group>
              <el-button
                size="small"
                title="Diminuir (Ctrl + roda do mouse)"
                @click="zoom(1 / 1.25)"
              >
                <Icon icon="ep:zoom-out" />
              </el-button>
              <el-button size="small" title="Voltar ao tamanho normal" @click="centralizar"
                >{{ Math.round(escala * 100) }}%</el-button
              >
              <el-button size="small" title="Aumentar (Ctrl + roda do mouse)" @click="zoom(1.25)">
                <Icon icon="ep:zoom-in" />
              </el-button>
            </el-button-group>
            <el-button size="small" @click="centralizar">
              <Icon class="mr-4px" icon="ep:aim" />Centralizar
            </el-button>
            <el-button size="small" @click="expandirTudo">
              <Icon class="mr-4px" icon="ep:expand" />Expandir tudo
            </el-button>
            <el-button size="small" @click="recolherTudo">
              <Icon class="mr-4px" icon="ep:fold" />Recolher switches
            </el-button>
            <el-checkbox v-model="soProblemas" size="small">Só problemas</el-checkbox>
            <div class="flex-1"></div>
            <el-select
              v-model="achado"
              class="!w-300px"
              clearable
              default-first-option
              filterable
              placeholder="Localizar equipamento, IP ou MAC"
              size="small"
              @change="localizar"
            >
              <template #prefix><Icon icon="ep:search" /></template>
              <el-option
                v-for="o in opcoesLocalizar"
                :key="o.valor"
                :label="o.rotulo"
                :value="o.valor"
              />
            </el-select>
          </div>
          <div class="mb-4px text-12px text-[var(--el-text-color-secondary)]">
            Arraste para mover · Ctrl + roda do mouse para zoom · no ícone de um switch, recolhe ou
            expande o que está atrás dele; no nome, abre a ficha · num grupo, abre um por um.
          </div>
          <el-empty
            v-if="soProblemas && !temProblemas"
            :image-size="60"
            description="Nada fora do ar, pendente ou desconhecido nesta unidade"
          />
          <div
            v-else
            ref="quadro"
            :class="{ arrastando: arraste.ativo }"
            class="quadro"
            @pointerdown="iniciarArraste"
            @wheel="rodaDoMouse"
          >
            <Echart
              ref="grafico"
              :height="altura"
              :options="opcoes"
              :width="largura"
              not-merge
              @click="clicar"
            />
          </div>
        </template>
      </template>
    </div>
  </ContentWrap>

  <ContentWrap v-if="t?.nos.length">
    <div class="mb-8px flex flex-wrap items-center gap-8px">
      <el-radio-group v-model="aba" size="small">
        <el-radio-button value="equipamentos">Equipamentos ({{ t.nos.length }})</el-radio-button>
        <el-radio-button value="desconhecidos"
          >Desconhecidos ({{ t.desconhecidos.length }})</el-radio-button
        >
      </el-radio-group>
      <el-input
        v-model="filtro"
        class="!w-260px"
        clearable
        placeholder="Filtrar por nome, IP, MAC ou porta"
        size="small"
      />
    </div>
    <el-table v-if="aba === 'equipamentos'" :data="nosFiltrados" max-height="480" size="small">
      <el-table-column label="Equipamento" min-width="180" show-overflow-tooltip>
        <template #default="{ row }">
          <Icon :icon="icone(row.tipo)" class="mr-4px align-middle" />
          <el-link type="primary" @click="fichaRef?.abrir(row.id)">{{ row.nome }}</el-link>
          <span
            v-if="row.foraDaUnidade"
            class="ml-4px text-12px text-[var(--el-text-color-secondary)]"
            >(outra unidade)</span
          >
        </template>
      </el-table-column>
      <el-table-column label="IP" prop="ip" width="120" />
      <el-table-column label="Ligado em" min-width="170" show-overflow-tooltip>
        <template #default="{ row }">
          {{ row.paiId ? porId.get(row.paiId)?.nome : '— topo —'
          }}<span v-if="row.porta" class="text-12px text-[var(--el-text-color-secondary)]">
            · {{ row.porta }}</span
          >
        </template>
      </el-table-column>
      <el-table-column label="Estado" min-width="190" show-overflow-tooltip>
        <template #default="{ row }">
          <el-tag
            :type="tipoTag(row.estado?.estado, !row.estado)"
            disable-transitions
            size="small"
            >{{ textoEstado(row.estado) }}</el-tag
          >
          <span
            v-if="row.estado?.origem"
            class="ml-4px text-12px text-[var(--el-text-color-secondary)]"
            >{{ row.estado.origem }}</span
          >
        </template>
      </el-table-column>
      <el-table-column label="Usuário" min-width="130" prop="usuario" show-overflow-tooltip />
    </el-table>
    <el-table v-else :data="desconhecidosFiltrados" max-height="480" size="small">
      <el-table-column label="Switch" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">
          <el-link type="primary" @click="fichaRef?.abrir(row.switchId)">{{
            row.switchNome
          }}</el-link>
        </template>
      </el-table-column>
      <el-table-column label="Porta" prop="porta" width="100" />
      <el-table-column label="MAC" width="150">
        <template #default="{ row }">
          {{ row.mac }}
          <el-tooltip
            v-if="row.aleatorio"
            content="MAC aleatório: costuma ser celular ou notebook no Wi-Fi, ou máquina virtual"
          >
            <el-tag class="ml-2px" disable-transitions size="small" type="info">aleatório</el-tag>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column label="IP" prop="ip" width="120" />
      <el-table-column
        label="Nome (descoberta)"
        min-width="140"
        prop="nome"
        show-overflow-tooltip
      />
      <el-table-column label="Fabricante" min-width="120" prop="fabricante" show-overflow-tooltip />
      <el-table-column label="Visto em" width="130">
        <template #default="{ row }">{{ quando(row.vistoEm) }}</template>
      </el-table-column>
    </el-table>
    <div class="mt-4px text-12px text-[var(--el-text-color-secondary)]">
      Desconhecido é um MAC numa porta de acesso de um switch da árvore que não é de nenhum ativo.
      Para não listar de novo, cadastre o equipamento ou marque como ignorado em Inventário → Rede.
    </div>
  </ContentWrap>

  <FichaAtivo ref="fichaRef" />
</template>

<script lang="ts" setup>
import type { EChartsOption } from 'echarts'
import * as Inv from '@/api/inventario'
import { TIPOS_ATIVO } from '@/api/inventario'
import download from '@/utils/download'
import { useAppStore } from '@/store/modules/app'
import FichaAtivo from '../ativo/FichaAtivo.vue'

defineOptions({ name: 'InventarioTopologia' })

const route = useRoute()
const router = useRouter()
const appStore = useAppStore()

// cores de status (paleta validada): o estado vai sempre junto em texto, nunca só na cor
const COR = {
  noAr: '#0aac23',
  fora: '#dc3c3d',
  pendente: '#fbb315',
  manutencao: '#6b7fa3',
  sem: '#a8abb2'
}
const LEGENDA = [
  { rotulo: 'No ar', cor: COR.noAr, borda: COR.noAr },
  { rotulo: 'Fora do ar', cor: COR.fora, borda: COR.fora },
  { rotulo: 'Pendente', cor: COR.pendente, borda: COR.pendente },
  { rotulo: 'Manutenção', cor: COR.manutencao, borda: COR.manutencao },
  { rotulo: 'Sem monitor', cor: 'transparent', borda: COR.sem }
]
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
const ALTURA_LINHA = 30

const unidades = ref<Inv.UnidadeAtivo[]>([])
const deptId = ref<number>()
const t = ref<Inv.Topologia>()
const carregando = ref(false)
const exportando = ref(false)
const horaCarga = ref('')
const aba = ref('equipamentos')
const filtro = ref('')
/** Grupos abertos (chave: pai + tipo), mantidos entre as atualizações */
const abertos = reactive(new Set<string>())
const fichaRef = ref<InstanceType<typeof FichaAtivo>>()
/** Switches recolhidos (id do ativo): o que está atrás deles some até expandir */
const recolhidos = reactive(new Set<number>())
const soProblemas = ref(false)
const achado = ref<string>()
/** Zoom: tudo (espaçamento, ícones e letras) cresce junto */
const escala = ref(1)
const ESCALA_MIN = 0.4
const ESCALA_MAX = 2.5
const quadro = ref<HTMLElement>()
const grafico = ref<{ instancia: () => any }>()
const larguraBase = ref(0)

const icone = (tipo: string) => TIPOS_ATIVO.find((x) => x.valor === tipo)?.icone ?? 'ep:box'
const quando = (d?: string) =>
  d ? new Date(d).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' }) : '—'
const textoEstado = (e?: Inv.EstadoTopologia) =>
  !e
    ? 'Sem monitor'
    : e.estado === 0
      ? 'Fora do ar'
      : e.estado === 1
        ? 'No ar'
        : e.estado === 2
          ? 'Pendente'
          : e.estado === 3
            ? 'Manutenção'
            : 'Sem verificação'
const tipoTag = (estado?: number, sem = false) =>
  sem
    ? 'info'
    : estado === 0
      ? 'danger'
      : estado === 1
        ? 'success'
        : estado === 2
          ? 'warning'
          : 'info'
const corEstado = (e?: Inv.EstadoTopologia) =>
  !e || e.estado === undefined || e.estado === null
    ? undefined
    : [COR.fora, COR.noAr, COR.pendente, COR.manutencao][e.estado]

const problema = (n: Inv.NoTopologia) => n.estado?.estado === 0 || n.estado?.estado === 2
const temProblemas = computed(
  () => !!t.value && (t.value.nos.some(problema) || t.value.desconhecidos.length > 0)
)
const porId = computed(() => new Map((t.value?.nos ?? []).map((n) => [n.id, n])))
const foraDoAr = computed(() => (t.value?.nos ?? []).filter((n) => n.estado?.estado === 0))

// ---------------------------------------------------------------- árvore
interface NoArvore {
  name: string
  value?: number
  ativoId?: number
  grupo?: string
  /** Chave para localizar: a:<id do ativo> ou d:<switch>:<mac> */
  busca?: string
  /** Switch com coisas atrás: o ícone recolhe ou expande */
  recolhivel?: boolean
  children?: NoArvore[]
  itemStyle?: Record<string, any>
  label?: Record<string, any>
  symbol?: string
  symbolSize?: number | number[]
  tooltipTexto?: string
}

const simbolo = (tipo: string) =>
  tipo === 'rede' ? 'roundRect' : tipo === 'servidor' || tipo === 'virtual' ? 'rect' : 'circle'

const noDoAtivo = (n: Inv.NoTopologia, filhos: NoArvore[]): NoArvore => {
  const cor = corEstado(n.estado)
  const estado = n.estado ? ` · ${textoEstado(n.estado).toLowerCase()}` : ''
  return {
    name: n.nome,
    ativoId: n.id,
    busca: `a:${n.id}`,
    symbol: simbolo(n.tipo),
    symbolSize: (n.tipo === 'rede' ? 14 : 10) * escala.value,
    itemStyle: cor
      ? { color: cor, borderColor: cor }
      : { color: 'transparent', borderColor: COR.sem, borderWidth: 2 },
    label: {
      formatter: `{nome|${r(n.nome)}}${n.porta ? `{porta|  ${r(n.porta)}}` : ''}${
        n.estado && n.estado.estado !== 1 ? `{estado|${estado}}` : ''
      }${n.foraDaUnidade ? '{porta|  (outra unidade)}' : ''}`
    },
    tooltipTexto: [
      `<b>${esc(n.nome)}</b>`,
      [TIPOS_ATIVO.find((x) => x.valor === n.tipo)?.rotulo, n.ip].filter(Boolean).join(' · '),
      n.usuario ? `Usuário: ${esc(n.usuario)}` : '',
      n.porta ? `Porta no equipamento acima: ${esc(n.porta)}` : '',
      `Estado: ${textoEstado(n.estado)}${n.estado?.origem ? ` (${esc(n.estado.origem)})` : ''}`,
      n.foraDaUnidade ? 'De outra unidade: está no caminho até esta' : ''
    ]
      .filter(Boolean)
      .join('<br>'),
    children: filhos
  }
}

const noGrupo = (
  chave: string,
  rotulo: string,
  filhos: NoArvore[],
  cor: string,
  tracejado = false
): NoArvore => {
  const aberto = abertos.has(chave)
  return {
    name: rotulo,
    grupo: chave,
    symbol: 'diamond',
    symbolSize: 12 * escala.value,
    itemStyle: tracejado
      ? { color: 'transparent', borderColor: COR.sem, borderWidth: 2, borderType: 'dashed' }
      : { color: cor, borderColor: cor },
    label: {
      formatter: `{grupo|${r(rotulo)}}{porta|  ${aberto ? '▾ fechar' : '▸ abrir'}}`,
      // aberto ele vira galho: embaixo do ícone, para não encostar no nome do switch ao lado
      ...(aberto ? { position: 'bottom', distance: 8 * escala.value } : {})
    },
    tooltipTexto: aberto ? 'Clique para fechar o grupo' : 'Clique para ver um por um',
    children: aberto ? filhos : []
  }
}

/** Monta a árvore: um topo (o link da unidade), switches como galhos e grupos para os muitos iguais */
const arvore = computed<NoArvore | undefined>(() => {
  const d = t.value
  if (!d?.nos.length) return undefined
  const filhosDe = new Map<number | undefined, Inv.NoTopologia[]>()
  for (const n of d.nos) {
    const pai = n.paiId && porId.value.has(n.paiId) ? n.paiId : undefined
    if (!filhosDe.has(pai)) filhosDe.set(pai, [])
    filhosDe.get(pai)!.push(n)
  }
  const desconhecidosDe = new Map<number, Inv.DesconhecidoTopologia[]>()
  for (const x of d.desconhecidos) {
    if (!desconhecidosDe.has(x.switchId)) desconhecidosDe.set(x.switchId, [])
    desconhecidosDe.get(x.switchId)!.push(x)
  }

  // "só problemas": fica o que está fora do ar ou pendente, o que tem desconhecido atrás e o caminho até eles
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
  const filtrar = (l: Inv.NoTopologia[]) => (soProblemas.value ? l.filter((f) => manter(f)) : l)
  const contarAtras = (id: number, vistos = new Set<number>()): number => {
    vistos.add(id)
    return (
      (desconhecidosDe.get(id)?.length ?? 0) +
      (filhosDe.get(id) ?? [])
        .filter((f) => !vistos.has(f.id))
        .reduce((s, f) => s + 1 + contarAtras(f.id, vistos), 0)
    )
  }

  const montar = (n: Inv.NoTopologia, vistos: Set<number>): NoArvore => {
    vistos.add(n.id)
    const filhos = filtrar((filhosDe.get(n.id) ?? []).filter((f) => !vistos.has(f.id)))
    if (filhos.length || desconhecidosDe.has(n.id)) {
      if (recolhidos.has(n.id)) {
        const no = noDoAtivo(n, [])
        const qtd = contarAtras(n.id)
        no.recolhivel = true
        no.label!.formatter += `{porta|  ▸ ${qtd} atrás}`
        // sem filhos ele vira "folha" para o ECharts: o rótulo fica acima, como nos outros switches
        Object.assign(no.label!, { position: 'top', distance: 8 * escala.value })
        no.tooltipTexto += '<br><i>Clique no ícone para expandir; no nome, para abrir a ficha</i>'
        return no
      }
    }
    const comFilhos = filhos.filter(
      (f) => (filhosDe.get(f.id) ?? []).length || desconhecidosDe.has(f.id)
    )
    const folhas = filhos.filter((f) => !comFilhos.includes(f))
    const galhos: NoArvore[] = []
    // primeiro o que tem coisa atrás (switches), depois as folhas, agrupadas por tipo quando são muitas
    for (const f of comFilhos) galhos.push(montar(f, vistos))
    const porTipo = new Map<string, Inv.NoTopologia[]>()
    for (const f of folhas) {
      const k = AGRUPAVEIS[f.tipo] ? f.tipo : `_${f.id}`
      if (!porTipo.has(k)) porTipo.set(k, [])
      porTipo.get(k)!.push(f)
    }
    for (const [tipo, lista] of porTipo) {
      if (lista.length > LIMITE_GRUPO && AGRUPAVEIS[tipo]) {
        const algumFora = lista.some((x) => x.estado?.estado === 0)
        const [, varios] = AGRUPAVEIS[tipo]
        const rotulo = `${lista.length} ${varios}${algumFora ? ' · algum fora do ar' : ''}`
        galhos.push(
          noGrupo(
            `${n.id}:${tipo}`,
            rotulo,
            lista.map((x) => noDoAtivo(x, [])),
            algumFora ? COR.fora : COR.sem
          )
        )
      } else {
        lista.forEach((x) => galhos.push(noDoAtivo(x, [])))
      }
    }
    const desc = desconhecidosDe.get(n.id)
    if (desc?.length) {
      galhos.push(
        noGrupo(
          `${n.id}:desconhecidos`,
          `${desc.length} ${desc.length === 1 ? 'desconhecido' : 'desconhecidos'}`,
          desc.map((x) => ({
            name: x.mac,
            busca: `d:${x.switchId}:${x.mac}`,
            symbol: 'circle',
            symbolSize: 8 * escala.value,
            itemStyle: {
              color: 'transparent',
              borderColor: COR.sem,
              borderWidth: 2,
              borderType: 'dashed'
            },
            label: {
              formatter: `{nome|${r(x.nome || x.ip || x.mac)}}{porta|  ${r(x.porta ?? '')}${
                x.aleatorio ? ' · MAC aleatório' : ''
              }}`
            },
            tooltipTexto: [
              `<b>Não está no inventário</b>`,
              `MAC ${x.mac}${x.aleatorio ? ' (aleatório: Wi-Fi ou máquina virtual)' : ''}`,
              x.ip ? `IP ${esc(x.ip)}` : '',
              x.nome ? `Nome: ${esc(x.nome)}` : '',
              x.fabricante ? `Fabricante: ${esc(x.fabricante)}` : '',
              `Porta ${esc(x.porta ?? '—')} de ${esc(x.switchNome ?? '')}`
            ]
              .filter(Boolean)
              .join('<br>')
          })),
          COR.sem,
          true
        )
      )
    }
    const no = noDoAtivo(n, galhos)
    if (galhos.length) {
      no.recolhivel = true
      no.tooltipTexto += '<br><i>Clique no ícone para recolher; no nome, para abrir a ficha</i>'
    }
    return no
  }

  const vistos = new Set<number>()
  const topos = filtrar(filhosDe.get(undefined) ?? []).map((n) => montar(n, vistos))
  const link = d.link
  const corLink = corEstado(link)
  return {
    name: link?.origem ?? d.unidade ?? 'Unidade',
    symbol: 'pin',
    symbolSize: 22 * escala.value,
    itemStyle: corLink ? { color: corLink } : { color: COR.sem },
    label: {
      formatter: `{grupo|${r(link ? rotuloLink(link.origem ?? '') : (d.unidade ?? 'Unidade'))}}${
        link && link.estado !== 1 ? `{estado| · ${textoEstado(link).toLowerCase()}}` : ''
      }`
    },
    tooltipTexto: link
      ? `<b>Link principal</b><br>${esc(link.origem ?? '')}<br>Estado: ${textoEstado(link)}`
      : `<b>${esc(d.unidade ?? '')}</b><br>Sem link principal em Monitoramento → Unidades`,
    children: topos
  }
})

const contarFolhas = (n?: NoArvore): number =>
  !n ? 0 : !n.children?.length ? 1 : n.children.reduce((s, c) => s + contarFolhas(c), 0)
const altura = computed(
  () =>
    `${Math.round(Math.max(360, contarFolhas(arvore.value) * ALTURA_LINHA + 60) * escala.value)}px`
)
const largura = computed(() =>
  escala.value === 1 || !larguraBase.value
    ? '100%'
    : `${Math.round(larguraBase.value * escala.value)}px`
)

const opcoes = computed<EChartsOption>(() => {
  const texto = appStore.getIsDark ? '#e5eaf3' : '#303133'
  const secundario = appStore.getIsDark ? '#a3a6ad' : '#909399'
  const e = escala.value
  const rich = {
    nome: { color: texto, fontSize: 12 * e },
    grupo: { color: texto, fontSize: 12 * e, fontWeight: 'bold' },
    porta: { color: secundario, fontSize: 11 * e },
    estado: { color: COR.fora, fontSize: 11 * e, fontWeight: 'bold' }
  }
  return {
    tooltip: {
      trigger: 'item',
      confine: true,
      formatter: (p: any) => p.data?.tooltipTexto ?? esc(p.name)
    },
    series: [
      {
        type: 'tree',
        data: arvore.value ? [arvore.value as any] : [],
        orient: 'LR',
        top: 20,
        bottom: 20,
        // o rótulo do topo fica centrado acima dele: espaço para o nome do link
        left: 160 * e,
        // a última coluna tem o rótulo à direita do nó: espaço para o nome, a porta e o estado
        right: 300 * e,
        roam: false,
        expandAndCollapse: false,
        initialTreeDepth: -1,
        animationDuration: 300,
        lineStyle: { color: secundario, width: 1, curveness: 0.4 },
        // galhos (switches, link): rótulo acima do nó, para não ficar em cima das linhas
        label: {
          position: 'top',
          distance: 8 * e,
          color: texto,
          rich
        },
        // folhas: rótulo à direita, onde não há linha
        leaves: {
          label: { position: 'right', verticalAlign: 'middle', distance: 6 * e, color: texto, rich }
        },
        emphasis: { focus: 'ancestor' }
      } as any
    ]
  }
})

const clicar = (p: any) => {
  const d = p?.data as NoArvore | undefined
  if (!d || arraste.acabou) return
  // no ícone de um switch recolhe ou expande; no nome (o texto do rótulo) abre a ficha
  const noTexto = p.event?.target?.type === 'text'
  if (d.recolhivel && d.ativoId && !noTexto) {
    if (recolhidos.has(d.ativoId)) recolhidos.delete(d.ativoId)
    else recolhidos.add(d.ativoId)
  } else if (d.grupo) {
    if (abertos.has(d.grupo)) abertos.delete(d.grupo)
    else abertos.add(d.grupo)
  } else if (d.ativoId) {
    fichaRef.value?.abrir(d.ativoId)
  }
}

// ---------------------------------------------------------------- zoom, arraste, localizar
const medirBase = () => {
  if (quadro.value && escala.value === 1) larguraBase.value = quadro.value.clientWidth
}
/** Zoom mantendo parado o ponto (px dentro do quadro); sem ponto, o centro do que está à vista */
const zoom = async (fator: number, ponto?: { x: number; y: number }) => {
  const q = quadro.value
  medirBase()
  const antes = escala.value
  const depois = Math.min(ESCALA_MAX, Math.max(ESCALA_MIN, +(antes * fator).toFixed(3)))
  if (depois === antes) return
  const px = ponto?.x ?? (q ? q.clientWidth / 2 : 0)
  const py = ponto?.y ?? (q ? q.clientHeight / 2 : 0)
  const cx = (q?.scrollLeft ?? 0) + px
  const cy = (q?.scrollTop ?? 0) + py
  escala.value = Math.abs(depois - 1) < 0.01 ? 1 : depois
  await nextTick()
  if (q) {
    const k = escala.value / antes
    q.scrollLeft = cx * k - px
    q.scrollTop = cy * k - py
  }
}
const centralizar = async () => {
  escala.value = 1
  await nextTick()
  quadro.value?.scrollTo({ left: 0, top: 0 })
}
const rodaDoMouse = (ev: WheelEvent) => {
  if (!ev.ctrlKey && !ev.metaKey) return
  ev.preventDefault()
  const r = quadro.value!.getBoundingClientRect()
  zoom(ev.deltaY < 0 ? 1.15 : 1 / 1.15, { x: ev.clientX - r.left, y: ev.clientY - r.top })
}

/** Arrastar o desenho com o botão esquerdo; um arraste não conta como clique */
const arraste = reactive({ ativo: false, acabou: false, x: 0, y: 0, sl: 0, st: 0 })
const moverArraste = (ev: PointerEvent) => {
  const q = quadro.value
  if (!q) return
  const dx = ev.clientX - arraste.x
  const dy = ev.clientY - arraste.y
  if (!arraste.ativo && Math.hypot(dx, dy) < 5) return
  arraste.ativo = true
  q.scrollLeft = arraste.sl - dx
  q.scrollTop = arraste.st - dy
}
const soltarArraste = () => {
  window.removeEventListener('pointermove', moverArraste)
  window.removeEventListener('pointerup', soltarArraste)
  if (arraste.ativo) {
    arraste.acabou = true
    setTimeout(() => (arraste.acabou = false), 0)
  }
  arraste.ativo = false
}
const iniciarArraste = (ev: PointerEvent) => {
  if (ev.button !== 0 || !quadro.value) return
  Object.assign(arraste, {
    ativo: false,
    x: ev.clientX,
    y: ev.clientY,
    sl: quadro.value.scrollLeft,
    st: quadro.value.scrollTop
  })
  window.addEventListener('pointermove', moverArraste)
  window.addEventListener('pointerup', soltarArraste)
}

/** Chaves de todos os grupos, para "Expandir tudo" */
const chavesGrupos = () => {
  const l: string[] = []
  const andar = (n?: NoArvore) => {
    if (!n) return
    if (n.grupo) l.push(n.grupo)
    n.children?.forEach(andar)
  }
  // a árvore com os grupos fechados não tem os filhos deles, mas grupo não tem grupo dentro
  andar(arvore.value)
  return l
}
const expandirTudo = () => {
  recolhidos.clear()
  chavesGrupos().forEach((k) => abertos.add(k))
}
/** Recolhe os switches do segundo nível para baixo (o topo fica aberto, para ver os andares) */
const recolherTudo = () => {
  abertos.clear()
  recolhidos.clear()
  const nivel = new Map<number, number>()
  const d = t.value
  if (!d) return
  const nivelDe = (n: Inv.NoTopologia, vistos = new Set<number>()): number => {
    if (nivel.has(n.id)) return nivel.get(n.id)!
    vistos.add(n.id)
    const pai = n.paiId ? porId.value.get(n.paiId) : undefined
    const v = pai && !vistos.has(pai.id) ? nivelDe(pai, vistos) + 1 : 1
    nivel.set(n.id, v)
    return v
  }
  const temAtras = new Set<number>([
    ...d.nos.filter((n) => n.paiId).map((n) => n.paiId!),
    ...d.desconhecidos.map((x) => x.switchId)
  ])
  const candidatos = d.nos.filter((n) => temAtras.has(n.id))
  const fundo = candidatos.filter((n) => nivelDe(n) >= 2)
  ;(fundo.length ? fundo : candidatos).forEach((n) => recolhidos.add(n.id))
}

const opcoesLocalizar = computed(() => [
  ...(t.value?.nos ?? []).map((n) => ({
    valor: `a:${n.id}`,
    rotulo: [n.nome, n.ip, n.usuario].filter(Boolean).join(' · ')
  })),
  ...(t.value?.desconhecidos ?? []).map((x) => ({
    valor: `d:${x.switchId}:${x.mac}`,
    rotulo: [x.mac, x.ip, x.nome, '(desconhecido)'].filter(Boolean).join(' · ')
  }))
])
/** Abre o caminho até o item (switches recolhidos e grupo), centraliza nele e o destaca */
const localizar = async (valor?: string) => {
  const inst = grafico.value?.instancia()
  inst?.dispatchAction({ type: 'downplay', seriesIndex: 0 })
  inst?.dispatchAction({ type: 'hideTip' })
  if (!valor || !t.value) return
  // a:<id> ou d:<switch>:<mac> (o MAC também tem dois-pontos: só os dois primeiros pedaços importam)
  const [tipo, a] = valor.split(':')
  const switchId = tipo === 'd' ? Number(a) : porId.value.get(Number(a))?.paiId
  const alvo = tipo === 'a' ? porId.value.get(Number(a)) : undefined
  if (
    soProblemas.value &&
    alvo &&
    !problema(alvo) &&
    !t.value.desconhecidos.some((x) => x.switchId === alvo.id)
  )
    soProblemas.value = false
  if (tipo === 'd') abertos.add(`${a}:desconhecidos`)
  else if (alvo && switchId) abertos.add(`${switchId}:${alvo.tipo}`)
  if (tipo === 'a') recolhidos.delete(Number(a))
  for (let id = switchId, n = 0; id && n < 50; id = porId.value.get(id)?.paiId, n++) {
    recolhidos.delete(id)
  }
  // espera o desenho novo (a animação da árvore leva 300 ms)
  await nextTick()
  setTimeout(() => {
    const i2 = grafico.value?.instancia()
    const dados = i2?.getModel?.().getSeriesByIndex(0)?.getData()
    if (!dados || !quadro.value) return
    for (let i = 0; i < dados.count(); i++) {
      if ((dados.getRawDataItem(i) as NoArvore)?.busca !== valor) continue
      const el = dados.getItemGraphicEl(i)
      const [x, y] = el?.transformCoordToGlobal ? el.transformCoordToGlobal(0, 0) : [0, 0]
      const q = quadro.value
      q.scrollTo({
        left: x - q.clientWidth / 2,
        top: y - q.clientHeight / 2,
        behavior: 'smooth'
      })
      // a página também rola até o desenho, quando ele está fora da vista
      q.scrollIntoView({ block: 'nearest', behavior: 'smooth' })
      i2.dispatchAction({ type: 'highlight', seriesIndex: 0, dataIndex: i })
      i2.dispatchAction({ type: 'showTip', seriesIndex: 0, dataIndex: i })
      return
    }
  }, 400)
}

/** Nome do link no topo: sem repetir "Link" quando o monitor já se chama assim */
const rotuloLink = (nome: string) => (/^link(\s|$)/i.test(nome) ? nome : `Link: ${nome}`)
/** Texto dentro do rótulo rico do ECharts: chaves e barra quebrariam a marcação */
const r = (s: string) => s.replace(/[{}|]/g, ' ')
const esc = (s: string) =>
  s.replace(
    /[&<>"']/g,
    (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]!
  )

// ---------------------------------------------------------------- tabela
const nosFiltrados = computed(() => {
  const f = filtro.value.trim().toLowerCase()
  const l = t.value?.nos ?? []
  return f
    ? l.filter((n) =>
        `${n.nome} ${n.ip ?? ''} ${n.porta ?? ''} ${n.usuario ?? ''}`.toLowerCase().includes(f)
      )
    : l
})
const desconhecidosFiltrados = computed(() => {
  const f = filtro.value.trim().toLowerCase()
  const l = t.value?.desconhecidos ?? []
  return f
    ? l.filter((x) =>
        `${x.mac} ${x.ip ?? ''} ${x.nome ?? ''} ${x.porta ?? ''} ${x.switchNome ?? ''} ${x.fabricante ?? ''}`
          .toLowerCase()
          .includes(f)
      )
    : l
})

// ---------------------------------------------------------------- carga
const carregar = async (silencioso = false) => {
  if (!deptId.value) return
  const id = deptId.value
  if (!silencioso) carregando.value = true
  try {
    const r = await Inv.getTopologia(id)
    if (deptId.value === id) {
      t.value = r
      horaCarga.value = new Date().toLocaleTimeString('pt-BR', {
        hour: '2-digit',
        minute: '2-digit'
      })
    }
  } finally {
    carregando.value = false
  }
}
const trocarUnidade = () => {
  t.value = undefined
  abertos.clear()
  recolhidos.clear()
  achado.value = undefined
  soProblemas.value = false
  escala.value = 1
  filtro.value = ''
  router.replace({ query: { ...route.query, deptId: deptId.value } })
  carregar()
}
const exportar = async () => {
  if (!deptId.value) return
  exportando.value = true
  try {
    download.excel(
      await Inv.exportarTopologia(deptId.value),
      `topologia-${t.value?.unidade ?? deptId.value}.xlsx`
    )
  } finally {
    exportando.value = false
  }
}

// estado ao vivo: recarrega a cada minuto enquanto a aba está visível
let relogio: ReturnType<typeof setInterval> | undefined
onMounted(async () => {
  unidades.value = await Inv.getUnidadesAtivo()
  const q = Number(route.query.deptId)
  if (q) {
    deptId.value = q
    carregar()
  }
  relogio = setInterval(() => {
    if (!document.hidden && deptId.value) carregar(true)
  }, 60_000)
})
let observador: ResizeObserver | undefined
watch(quadro, (q) => {
  observador?.disconnect()
  if (q && typeof ResizeObserver !== 'undefined') {
    observador = new ResizeObserver(medirBase)
    observador.observe(q)
  }
})
onBeforeUnmount(() => {
  relogio && clearInterval(relogio)
  observador?.disconnect()
  soltarArraste()
})
</script>

<style scoped>
.quadro {
  max-height: 75vh;
  overflow: auto;
  cursor: grab;
  user-select: none;
  touch-action: none;
}
.quadro.arrastando {
  cursor: grabbing;
}
.legenda {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: var(--el-text-color-regular);
}
.bolinha {
  display: inline-block;
  width: 10px;
  height: 10px;
  border: 2px solid;
  border-radius: 50%;
}
</style>
