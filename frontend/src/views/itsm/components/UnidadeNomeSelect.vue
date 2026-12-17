<!-- Pergunta "location" do catálogo: lista de Unidades e endereços; guarda o nome da unidade -->
<template>
  <el-select
    :loading="carregando"
    :model-value="modelValue || undefined"
    class="w-full"
    clearable
    filterable
    no-data-text="Nenhuma unidade cadastrada"
    no-match-text="Nenhuma unidade com esse nome"
    placeholder="Escolha ou digite parte do nome"
    @update:model-value="(v) => emit('update:modelValue', v || '')"
  >
    <el-option v-for="n in opcoes" :key="n" :label="n" :value="n" />
  </el-select>
</template>

<script lang="ts" setup>
import { unidades } from './listasDoFormulario'

defineOptions({ name: 'UnidadeNomeSelect' })

const props = defineProps<{ modelValue?: string }>()
const emit = defineEmits<{ (e: 'update:modelValue', v: string): void }>()

const carregando = ref(true)

const opcoes = computed(() => {
  const l = unidades.atual.value
  const v = props.modelValue
  return v && !l.includes(v) ? [v, ...l] : l
})

onMounted(async () => {
  try {
    await unidades.carregar()
  } catch {
    // sem a lista, o campo fica vazio; o aviso de erro já vem da requisição
  } finally {
    carregando.value = false
  }
})
</script>
