<!-- Movimentações entre unidades: as trocas de unidade dos ativos no período, de onde para onde e como. -->
<template>
  <Dialog v-model="visivel" title="Movimentações entre unidades" width="1040px">
    <div class="mb-10px flex flex-wrap items-center gap-8px">
      <el-radio-group v-model="dias" @change="carregar">
        <el-radio-button :value="7">7 dias</el-radio-button>
        <el-radio-button :value="30">30 dias</el-radio-button>
        <el-radio-button :value="90">90 dias</el-radio-button>
        <el-radio-button :value="365">1 ano</el-radio-button>
      </el-radio-group>
      <el-select
        v-model="unidade"
        class="!w-240px"
        clearable
        filterable
        placeholder="Todas as unidades"
        @change="carregar"
      >
        <el-option v-for="u in unidades" :key="u.id" :label="u.nome" :value="u.nome" />
      </el-select>
      <el-select v-model="como" class="!w-220px" clearable placeholder="Qualquer origem">
        <el-option v-for="(r, v) in Inv.COMO_MOVIMENTACAO" :key="v" :label="r" :value="v" />
      </el-select>
      <span class="flex-1"></span>
      <el-button v-hasRole="['super_admin']" plain :loading="exportando" @click="exportar">
        <Icon class="mr-4px" icon="ep:download" /> Exportar
      </el-button>
    </div>
    <div class="dica mb-8px">
      Trocas de unidade registradas no histórico dos ativos: pelo agente quando a máquina aparece em
      outra rede, ao aplicar as faixas, ou escolhidas à mão no cadastro.
      <template v-if="cortado"> Período grande: mostrando só as 2.000 mais recentes.</template>
    </div>
    <el-table v-loading="carregando" :data="filtradas" max-height="460" size="small">
      <el-table-column label="Quando" width="140">
        <template #default="{ row }">{{ quando(row.quando) }}</template>
      </el-table-column>
      <el-table-column label="Ativo" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">
          <el-link type="primary" @click="emit('abrir', row.ativoId)">{{ row.ativo }}</el-link>
          <span v-if="row.patrimonio" class="ml-4px text-12px text-[var(--el-text-color-secondary)]"
            >· {{ row.patrimonio }}</span
          >
        </template>
      </el-table-column>
      <el-table-column label="De" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">{{ row.de || '(sem unidade)' }}</template>
      </el-table-column>
      <el-table-column label="Para" min-width="150" show-overflow-tooltip>
        <template #default="{ row }"
          ><b>{{ row.para || '(sem unidade)' }}</b></template
        >
      </el-table-column>
      <el-table-column label="Como" min-width="170">
        <template #default="{ row }">
          <el-tag
            :type="row.como === 'manual' ? 'primary' : row.como === 'sem_faixa' ? 'warning' : 'info'"
            disable-transitions
            size="small"
            >{{ Inv.COMO_MOVIMENTACAO[row.como] ?? row.como }}</el-tag
          >
        </template>
      </el-table-column>
      <el-table-column label="Quem" min-width="120" prop="quem" show-overflow-tooltip />
    </el-table>
    <el-empty
      v-if="!carregando && !filtradas.length"
      :image-size="60"
      description="Nenhuma troca de unidade no período."
    />
    <div v-else class="dica mt-6px">{{ filtradas.length }} movimentação(ões)</div>
  </Dialog>
</template>

<script lang="ts" setup>
import * as Inv from '@/api/inventario'
import download from '@/utils/download'

const emit = defineEmits<{ abrir: [id: number] }>()
const visivel = ref(false)
const carregando = ref(false)
const exportando = ref(false)
const dias = ref(30)
const unidade = ref<string>()
const como = ref<string>()
const lista = ref<Inv.Movimentacao[]>([])
const cortado = ref(false)
const unidades = ref<Inv.UnidadeAtivo[]>([])

const filtradas = computed(() => (como.value ? lista.value.filter((m) => m.como === como.value) : lista.value))
const quando = (d: string) =>
  new Date(d).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' })

const carregar = async () => {
  carregando.value = true
  try {
    const r = await Inv.getMovimentacoes({ dias: dias.value, unidade: unidade.value || undefined })
    lista.value = r.lista
    cortado.value = r.cortado
  } finally {
    carregando.value = false
  }
}

const exportar = async () => {
  exportando.value = true
  try {
    download.excel(
      await Inv.exportarMovimentacoes({ dias: dias.value, unidade: unidade.value || undefined }),
      'movimentacoes.xlsx'
    )
  } finally {
    exportando.value = false
  }
}

/** Abre já filtrado por uma unidade (nome), se vier */
const abrir = async (nomeUnidade?: string) => {
  visivel.value = true
  unidade.value = nomeUnidade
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
