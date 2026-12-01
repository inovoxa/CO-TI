<template>
  <div class="mt-12px">
    <div class="mb-6px text-13px font-medium">Páginas por mês</div>
    <el-table v-loading="loading" :data="linhas" border size="small">
      <el-table-column v-for="m in meses" :key="m" :label="rotuloMes(m)" align="right" min-width="70">
        <template #default="{ row }">{{ numero(row.meses[m]) }}</template>
      </el-table-column>
      <el-table-column align="right" label="Total" min-width="80">
        <template #default="{ row }"
          ><span class="font-medium">{{ numero(row.total) }}</span></template
        >
      </el-table-column>
    </el-table>
    <div class="mt-4px text-12px text-[var(--el-text-color-secondary)]">
      Pelo contador lido via SNMP, uma leitura por dia. "—" = sem leitura no mês ou contador zerado.
    </div>
  </div>
</template>

<script lang="ts" setup>
import * as Inv from '@/api/inventario'

const props = defineProps<{ ativoId: number }>()
const loading = ref(true)
const meses = ref<string[]>([])
const linhas = ref<Inv.PaginasLinha[]>([])

const NOMES = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez']
const rotuloMes = (m: string) => `${NOMES[Number(m.slice(5, 7)) - 1]}/${m.slice(2, 4)}`
const numero = (n?: number | null) => (n == null ? '—' : n.toLocaleString('pt-BR'))

const carregar = async () => {
  loading.value = true
  try {
    const r = await Inv.getPaginasImpressoras({ ativoId: props.ativoId })
    meses.value = r.meses
    linhas.value = r.linhas
  } finally {
    loading.value = false
  }
}

watch(() => props.ativoId, carregar)
onMounted(carregar)
</script>
