<template>
  <el-select
    v-model="valor"
    :loading="carregando"
    :placeholder="placeholder || 'Escolha a unidade'"
    class="w-full"
    clearable
    filterable
  >
    <el-option v-for="u in lista" :key="u.id" :label="u.nome" :value="u.id" />
  </el-select>
</template>

<script lang="ts" setup>
/** Unidade do chamado: a cadastrada em Monitoramento → Unidades e endereços (não é setor). */
import * as ItsmApi from '@/api/itsm'

defineOptions({ name: 'UnidadeSelect' })

defineProps<{ placeholder?: string }>()
const valor = defineModel<number | undefined>()
const lista = ref<{ id: number; nome: string }[]>([])
const carregando = ref(true)

onMounted(async () => {
  try {
    lista.value = (await ItsmApi.getUnidadesChamado()).lista
  } finally {
    carregando.value = false
  }
})
</script>
