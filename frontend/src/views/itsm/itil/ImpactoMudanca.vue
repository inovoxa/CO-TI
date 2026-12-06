<!-- Mudança com itens afetados: os equipamentos em que a mudança mexe, o que fica sem rede por causa deles (mapa de
     impacto) e os monitores que entram em manutenção sozinhos durante a janela prevista. -->
<template>
  <div v-loading="carregando" class="min-h-120px">
    <template v-if="d">
      <el-alert
        :closable="false"
        :title="avisoJanela.titulo"
        :type="avisoJanela.tipo"
        class="mb-10px"
        show-icon
      />

      <div v-if="d.podeEditar" class="mb-8px flex flex-wrap items-center gap-8px">
        <el-select
          v-model="escolhido"
          :loading="buscando"
          :remote-method="buscar"
          class="!w-360px"
          clearable
          filterable
          placeholder="Procure o equipamento pelo nome, IP ou patrimônio"
          remote
          @change="incluir"
        >
          <el-option
            v-for="a in opcoes"
            :key="a.id"
            :disabled="d.equipamentos.some((e) => e.ativoId === a.id)"
            :label="[a.nome, a.ip].filter(Boolean).join(' · ')"
            :value="a.id"
          />
        </el-select>
        <span class="text-12px text-[var(--el-text-color-secondary)]">
          Inclua o switch, o servidor ou o link em que a mudança vai mexer.
        </span>
      </div>

      <el-empty
        v-if="!d.equipamentos.length"
        :image-size="60"
        description="Nenhum equipamento incluído nesta mudança"
      />
      <template v-else>
        <el-table :data="d.equipamentos" class="mb-12px" size="small">
          <el-table-column label="Equipamento da mudança" min-width="180" show-overflow-tooltip>
            <template #default="{ row }">
              <Icon :icon="icone(row.tipo)" class="mr-4px align-middle" />
              <el-link type="primary" @click="fichaRef?.abrir(row.ativoId)">{{ row.nome }}</el-link>
            </template>
          </el-table-column>
          <el-table-column label="IP" prop="ip" width="130" />
          <el-table-column label="Unidade" min-width="150" prop="unidade" show-overflow-tooltip />
          <el-table-column label="Incluído" min-width="150" show-overflow-tooltip>
            <template #default="{ row }"
              >{{ row.incluidoPor ?? '—' }} · {{ formatDate(row.incluidoEm) }}</template
            >
          </el-table-column>
          <el-table-column v-if="d.podeEditar" align="right" width="70">
            <template #default="{ row }">
              <el-button link title="Tirar da mudança" type="danger" @click="tirar(row)">
                <Icon icon="ep:delete" />
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <el-alert
          v-if="d.semDados"
          :closable="false"
          class="mb-8px"
          show-icon
          title="O mapa de impacto ainda está vazio: cadastre a credencial SNMP em Inventário → SNMP para saber o que fica sem rede."
          type="info"
        />
        <div v-else class="resumo">
          <div class="text-14px font-600">{{ frase }}</div>
          <div v-if="d.unidades.length" class="mt-6px flex flex-wrap items-center gap-6px">
            <span class="text-12px text-[var(--el-text-color-secondary)]">Unidades:</span>
            <el-tag
              v-for="u in d.unidades"
              :key="u.nome"
              disable-transitions
              size="small"
              type="info"
              >{{ u.nome }} · {{ u.equipamentos }}</el-tag
            >
          </div>
          <div v-if="d.cortado" class="mt-4px text-12px text-[var(--el-color-warning)]">
            A lista foi cortada no limite; a planilha mostra o mesmo corte.
          </div>
        </div>

        <div class="mb-8px mt-10px flex flex-wrap items-center gap-8px">
          <el-radio-group v-model="aba" size="small">
            <el-radio-button value="afetados"
              >Ficam sem rede ({{ d.afetados.length }})</el-radio-button
            >
            <el-radio-button value="pessoas">Pessoas ({{ d.pessoas.length }})</el-radio-button>
            <el-radio-button value="monitores"
              >Monitores em manutenção ({{ d.sistemas.length }})</el-radio-button
            >
          </el-radio-group>
          <el-input
            v-if="aba === 'afetados'"
            v-model="filtro"
            class="!w-220px"
            clearable
            placeholder="Filtrar"
            size="small"
          />
          <div class="flex-1"></div>
          <el-button
            v-hasRole="['super_admin']"
            :loading="exportando"
            plain
            size="small"
            @click="exportar"
            ><Icon class="mr-4px" icon="ep:download" />Excel</el-button
          >
        </div>
        <el-table
          v-if="aba === 'afetados'"
          :data="afetadosFiltrados"
          empty-text="Nada fica sem rede, pelo que o SNMP viu"
          max-height="420"
          size="small"
        >
          <el-table-column fixed label="Equipamento" min-width="220">
            <template #default="{ row }">
              <span class="nome-linha" :title="row.nome">
                <Icon :icon="icone(row.tipo)" class="mr-4px flex-none" />
                <el-link type="primary" @click="fichaRef?.abrir(row.ativoId)">{{
                  row.nome
                }}</el-link>
              </span>
            </template>
          </el-table-column>
          <el-table-column label="IP" prop="ip" width="110" />
          <el-table-column label="Usuário" min-width="150" prop="usuario" show-overflow-tooltip />
          <el-table-column label="Unidade" min-width="130" prop="unidade" show-overflow-tooltip />
          <el-table-column label="Ligado em" min-width="160" show-overflow-tooltip>
            <template #default="{ row }"
              >{{ row.paiNome ?? '—'
              }}<span v-if="row.porta" class="text-12px text-[var(--el-text-color-secondary)]">
                · {{ row.porta }}</span
              ></template
            >
          </el-table-column>
        </el-table>
        <el-table
          v-else-if="aba === 'pessoas'"
          :data="d.pessoas"
          empty-text="Nenhum equipamento afetado tem usuário"
          max-height="420"
          size="small"
        >
          <el-table-column label="Pessoa" min-width="200" prop="nome" />
          <el-table-column label="Equipamentos afetados" prop="equipamentos" width="180" />
        </el-table>
        <el-table
          v-else
          :data="d.sistemas"
          empty-text="Nenhum monitor do CO-TI aponta para esses equipamentos"
          max-height="420"
          size="small"
        >
          <el-table-column label="Monitor" min-width="180" prop="nome" show-overflow-tooltip />
          <el-table-column label="Alvo" min-width="180" prop="alvo" show-overflow-tooltip />
          <el-table-column
            label="Equipamento"
            min-width="160"
            prop="ativoNome"
            show-overflow-tooltip
          />
        </el-table>
        <div class="mt-4px text-12px text-[var(--el-text-color-secondary)]">
          Os monitores do Uptime Kuma continuam avisando pelo próprio Kuma: lá a manutenção é
          marcada à mão.
        </div>
      </template>
    </template>
  </div>
  <FichaAtivo ref="fichaRef" />
</template>

<script lang="ts" setup>
import * as Inv from '@/api/inventario'
import { TIPOS_ATIVO } from '@/api/inventario'
import download from '@/utils/download'
import { formatDate } from '@/utils/formatTime'
import FichaAtivo from '../../inventario/ativo/FichaAtivo.vue'

defineOptions({ name: 'ImpactoMudanca' })

const props = defineProps<{ mudancaId: number }>()
const emit = defineEmits<{ alterado: [] }>()
const message = useMessage()

const d = ref<Inv.ImpactoMudanca>()
const carregando = ref(false)
const exportando = ref(false)
const aba = ref('afetados')
const filtro = ref('')
const escolhido = ref<number>()
const opcoes = ref<{ id: number; nome: string; ip?: string }[]>([])
const buscando = ref(false)
const fichaRef = ref<InstanceType<typeof FichaAtivo>>()

/** singular e plural de cada tipo, para a frase do resumo */
const NOMES_TIPO: Record<string, [string, string]> = {
  desktop: ['computador', 'computadores'],
  notebook: ['notebook', 'notebooks'],
  servidor: ['servidor', 'servidores'],
  virtual: ['máquina virtual', 'máquinas virtuais'],
  impressora: ['impressora', 'impressoras'],
  monitor: ['monitor', 'monitores'],
  rede: ['equipamento de rede', 'equipamentos de rede'],
  telefone: ['telefone', 'telefones'],
  outro: ['outro equipamento', 'outros equipamentos']
}
const icone = (tipo: string) => TIPOS_ATIVO.find((x) => x.valor === tipo)?.icone ?? 'ep:box'
const hora = (s?: string) => (s ? formatDate(s, 'DD/MM/YYYY HH:mm') : '')

const frase = computed(() => {
  const r = d.value
  if (!r) return ''
  if (!r.afetados.length)
    return 'Nada mais fica sem rede por causa desses equipamentos, pelo que o SNMP viu.'
  const partes = Object.entries(r.porTipo)
    .sort((x, y) => y[1] - x[1])
    .map(([t, n]) => {
      const [um, varios] = NOMES_TIPO[t] ?? [t, t]
      return `${n.toLocaleString('pt-BR')} ${n === 1 ? um : varios}`
    })
  const lista =
    partes.length > 1
      ? `${partes.slice(0, -1).join(', ')} e ${partes[partes.length - 1]}`
      : partes[0]
  const p = r.pessoas.length
  return `Durante a mudança: ${lista} sem rede${
    p ? `, afetando ${p.toLocaleString('pt-BR')} ${p === 1 ? 'pessoa' : 'pessoas'}` : ''
  }.`
})

const avisoJanela = computed((): { titulo: string; tipo: 'success' | 'info' | 'warning' } => {
  const r = d.value!
  const n = r.sistemas.length
  const monitores = `${n} ${n === 1 ? 'monitor' : 'monitores'}`
  if (!r.equipamentos.length)
    return {
      tipo: 'info',
      titulo:
        'Inclua os equipamentos em que a mudança mexe: o CO-TI mostra o que fica sem rede e, na janela prevista, segura os avisos.'
    }
  if (r.emJanela)
    return {
      tipo: 'warning',
      titulo: `Em manutenção agora: ${monitores} não ${n === 1 ? 'avisa' : 'avisam'} nem ${n === 1 ? 'abre' : 'abrem'} chamado até ${hora(r.fimPrevisto)} (fim previsto) ou até a mudança ser aplicada.`
    }
  if (r.semManutencao) return { tipo: 'info', titulo: r.semManutencao }
  return {
    tipo: 'success',
    titulo: `De ${hora(r.inicioPrevisto)} a ${hora(r.fimPrevisto)}, ${monitores} ${n === 1 ? 'entra' : 'entram'} em manutenção sozinhos, sem avisar.`
  }
})

const afetadosFiltrados = computed(() => {
  const f = filtro.value.trim().toLowerCase()
  const l = d.value?.afetados ?? []
  return f
    ? l.filter((a) =>
        `${a.nome} ${a.ip ?? ''} ${a.usuario ?? ''} ${a.unidade ?? ''} ${a.paiNome ?? ''}`
          .toLowerCase()
          .includes(f)
      )
    : l
})

const carregar = async () => {
  carregando.value = true
  try {
    d.value = await Inv.getImpactoMudanca(props.mudancaId)
  } finally {
    carregando.value = false
  }
}

const buscar = async (q: string) => {
  if (!q || q.trim().length < 2) {
    opcoes.value = []
    return
  }
  buscando.value = true
  try {
    const r = await Inv.getAtivos({ pageNo: 1, pageSize: 20, busca: q.trim() })
    opcoes.value = (r?.list ?? []).map((a: any) => ({ id: a.id, nome: a.nome, ip: a.ip }))
  } finally {
    buscando.value = false
  }
}
const incluir = async (id?: number) => {
  if (!id) return
  try {
    await Inv.incluirEquipamentoMudanca(props.mudancaId, id)
  } finally {
    escolhido.value = undefined
    opcoes.value = []
  }
  await carregar()
  emit('alterado')
}
const tirar = async (e: Inv.EquipamentoMudanca) => {
  try {
    await message.confirm(`Tirar ${e.nome} desta mudança?`)
  } catch {
    return
  }
  await Inv.tirarEquipamentoMudanca(props.mudancaId, e.ativoId)
  await carregar()
  emit('alterado')
}
const exportar = async () => {
  exportando.value = true
  try {
    download.excel(
      await Inv.exportarImpactoMudanca(props.mudancaId),
      `mudanca-${props.mudancaId}-impacto.xlsx`
    )
  } finally {
    exportando.value = false
  }
}

onMounted(carregar)
</script>

<style scoped>
.nome-linha {
  display: inline-flex;
  align-items: center;
  max-width: 100%;
  white-space: nowrap;
}
.resumo {
  padding: 10px 12px;
  border-radius: 6px;
  background: var(--el-color-warning-light-9);
  color: var(--el-color-warning-dark-2);
}
</style>
