<!-- Plano de renovação: computadores em uso a substituir ou melhorar, por unidade (subsetores na unidade "mãe"). -->
<template>
  <Dialog v-model="visivel" title="Plano de renovação" width="1100px">
    <div v-loading="carregando">
      <div class="mb-10px flex flex-wrap items-center gap-8px">
        <el-select
          v-model="deptId"
          class="!w-260px"
          clearable
          filterable
          placeholder="Todas as unidades"
          @change="carregar"
        >
          <el-option v-for="u in unidades" :key="u.id" :label="u.nome" :value="u.deptId" />
        </el-select>
        <span class="flex-1"></span>
        <el-button v-hasRole="['super_admin']" plain :loading="exportando" @click="exportar">
          <Icon class="mr-4px" icon="ep:download" /> Exportar
        </el-button>
      </div>
      <template v-if="r">
        <div class="mb-10px flex flex-wrap gap-8px">
          <el-tag disable-transitions type="info">{{ r.computadores }} computadores em uso</el-tag>
          <el-tag :type="r.substituir ? 'danger' : 'success'" disable-transitions
            >{{ r.substituir }} para substituir</el-tag
          >
          <el-tag :type="r.ssd ? 'warning' : 'success'" disable-transitions
            >{{ r.ssd }} trocar HD por SSD</el-tag
          >
          <el-tag :type="r.memoria ? 'warning' : 'success'" disable-transitions
            >{{ r.memoria }} aumentar memória</el-tag
          >
          <el-tag :type="r.sistema ? 'warning' : 'success'" disable-transitions
            >{{ r.sistema }} atualizar sistema</el-tag
          >
        </div>
        <div class="mb-10px flex flex-wrap items-center gap-8px text-13px">
          <span>No estoque da GTI:</span>
          <el-tag disable-transitions :type="r.estoqueComputadores >= r.substituir ? 'success' : 'info'"
            >{{ r.estoqueComputadores }} computador(es)</el-tag
          >
          <el-tag disable-transitions :type="r.estoqueSsd >= r.ssd ? 'success' : 'info'"
            >{{ r.estoqueSsd }} SSD(s)</el-tag
          >
          <el-tag disable-transitions :type="r.estoqueMemoria >= r.memoria ? 'success' : 'info'"
            >{{ r.estoqueMemoria }} memória(s)</el-tag
          >
          <span v-if="faltam" class="dica">· faltam {{ faltam }}</span>
        </div>
        <div class="dica mb-8px">
          <b>Substituir</b>: até 4 GB de memória, ou sistema sem suporte com menos de 8 GB (não
          aguenta atualizar). <b>Melhorar</b>: só HD → SSD; menos de 8 GB → mais memória; sistema
          sem suporte → atualizar. Só computadores (desktop e notebook) em uso, pelos dados do
          agente. Clique numa unidade para ver as máquinas dela.
        </div>
        <el-table
          :data="r.porUnidade"
          highlight-current-row
          max-height="240"
          size="small"
          @current-change="(u: Inv.RenovacaoUnidade | null) => (unidadeAberta = u?.unidade)"
        >
          <el-table-column label="Unidade" min-width="200" prop="unidade" show-overflow-tooltip />
          <el-table-column align="right" label="Em uso" prop="computadores" sortable width="90" />
          <el-table-column align="right" label="Substituir" prop="substituir" sortable width="110" />
          <el-table-column align="right" label="SSD" prop="ssd" sortable width="80" />
          <el-table-column align="right" label="Memória" prop="memoria" sortable width="100" />
          <el-table-column align="right" label="Sistema" prop="sistema" sortable width="100" />
        </el-table>
        <div class="mt-12px mb-6px flex items-center gap-8px">
          <b>Máquinas{{ unidadeAberta ? ` · ${unidadeAberta}` : '' }}</b>
          <el-button v-if="unidadeAberta" link type="primary" @click="unidadeAberta = undefined"
            >ver todas</el-button
          >
          <el-radio-group v-model="acao" size="small">
            <el-radio-button value="">Todas</el-radio-button>
            <el-radio-button value="substituir">Substituir</el-radio-button>
            <el-radio-button value="melhorar">Melhorar</el-radio-button>
          </el-radio-group>
        </div>
        <el-table :data="maquinas" max-height="300" size="small">
          <el-table-column label="Máquina" min-width="160" show-overflow-tooltip>
            <template #default="{ row }">
              <el-link type="primary" @click="emit('abrir', row.id)">{{ row.nome }}</el-link>
              <span
                v-if="row.patrimonio"
                class="ml-4px text-12px text-[var(--el-text-color-secondary)]"
                >· {{ row.patrimonio }}</span
              >
            </template>
          </el-table-column>
          <el-table-column label="Unidade" min-width="150" prop="unidade" show-overflow-tooltip />
          <el-table-column label="Ação" width="100">
            <template #default="{ row }">
              <el-tag
                :type="row.acao === 'substituir' ? 'danger' : 'warning'"
                disable-transitions
                size="small"
                >{{ row.acao === 'substituir' ? 'Substituir' : 'Melhorar' }}</el-tag
              >
            </template>
          </el-table-column>
          <el-table-column label="Motivos" min-width="260" show-overflow-tooltip>
            <template #default="{ row }">{{ row.motivos.join('; ') }}</template>
          </el-table-column>
          <el-table-column label="Sistema" min-width="160" prop="sistema" show-overflow-tooltip />
        </el-table>
        <div class="dica mt-6px">
          {{ maquinas.length }} máquina(s)<template v-if="r.cortado">
            (mostrando as 3.000 primeiras; a planilha também)</template
          >
        </div>
      </template>
    </div>
  </Dialog>
</template>

<script lang="ts" setup>
import * as Inv from '@/api/inventario'
import download from '@/utils/download'

const emit = defineEmits<{ abrir: [id: number] }>()
const visivel = ref(false)
const carregando = ref(false)
const exportando = ref(false)
const deptId = ref<number>()
const unidades = ref<Inv.UnidadeAtivo[]>([])
const r = ref<Inv.Renovacao>()
const unidadeAberta = ref<string>()
const acao = ref('')

/** O que falta comprar, além do que já está no estoque */
const faltam = computed(() => {
  if (!r.value) return ''
  const f: string[] = []
  const c = r.value.substituir - r.value.estoqueComputadores
  const s = r.value.ssd - r.value.estoqueSsd
  const m = r.value.memoria - r.value.estoqueMemoria
  if (c > 0) f.push(`${c} computador(es)`)
  if (s > 0) f.push(`${s} SSD(s)`)
  if (m > 0) f.push(`${m} memória(s)`)
  return f.join(', ')
})
const maquinas = computed(() =>
  (r.value?.maquinas ?? []).filter(
    (m) => (!unidadeAberta.value || m.unidade === unidadeAberta.value) && (!acao.value || m.acao === acao.value)
  )
)

const carregar = async () => {
  carregando.value = true
  unidadeAberta.value = undefined
  try {
    r.value = await Inv.getRenovacao(deptId.value || undefined)
  } finally {
    carregando.value = false
  }
}

const exportar = async () => {
  exportando.value = true
  try {
    download.excel(await Inv.exportarRenovacao(deptId.value || undefined), 'renovacao.xlsx')
  } finally {
    exportando.value = false
  }
}

/** Abre já numa unidade (departamento), se vier */
const abrir = async (unidade?: number) => {
  visivel.value = true
  deptId.value = unidade
  if (!unidades.value.length) unidades.value = await Inv.getUnidadesAtivo()
  carregar()
}

defineExpose({ abrir })
</script>

<style scoped>
.dica {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
