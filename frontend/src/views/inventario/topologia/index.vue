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
        <DesenhoTopologia
          v-else
          :key="t.deptId"
          :topologia="t"
          @abrir="(id: number) => fichaRef?.abrir(id)"
          @recarregar="carregar(true)"
        />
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
import * as Inv from '@/api/inventario'
import { TIPOS_ATIVO } from '@/api/inventario'
import download from '@/utils/download'
import FichaAtivo from '../ativo/FichaAtivo.vue'
import DesenhoTopologia from './DesenhoTopologia.vue'

defineOptions({ name: 'InventarioTopologia' })

const route = useRoute()
const router = useRouter()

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

const unidades = ref<Inv.UnidadeAtivo[]>([])
const deptId = ref<number>()
const t = ref<Inv.Topologia>()
const carregando = ref(false)
const exportando = ref(false)
const horaCarga = ref('')
const aba = ref('equipamentos')
const filtro = ref('')
const fichaRef = ref<InstanceType<typeof FichaAtivo>>()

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
const porId = computed(() => new Map((t.value?.nos ?? []).map((n) => [n.id, n])))
const foraDoAr = computed(() => (t.value?.nos ?? []).filter((n) => n.estado?.estado === 0))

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
onBeforeUnmount(() => relogio && clearInterval(relogio))
</script>

<style scoped>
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
