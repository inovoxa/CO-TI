<!-- Pergunta "sistema" do catálogo: lista do cadastro de Sistemas, separada em Saúde, Educação e gerais; guarda o nome -->
<template>
  <el-select
    :loading="carregando"
    :model-value="modelValue || undefined"
    class="w-full"
    clearable
    filterable
    no-data-text="Nenhum sistema cadastrado"
    no-match-text="Nenhum sistema com esse nome"
    placeholder="Escolha ou digite parte do nome"
    @update:model-value="(v) => emit('update:modelValue', v || '')"
  >
    <el-option-group v-for="g in grupos" :key="g.rotulo" :label="g.rotulo">
      <el-option v-for="n in g.nomes" :key="n" :label="n" :value="n" />
    </el-option-group>
  </el-select>
</template>

<script lang="ts" setup>
import { ESCOPOS_SISTEMA } from '@/api/itsm'
import { sistemas } from './listasDoFormulario'

defineOptions({ name: 'SistemaSelect' })

const props = defineProps<{ modelValue?: string }>()
const emit = defineEmits<{ (e: 'update:modelValue', v: string): void }>()

const carregando = ref(true)

const grupos = computed(() => {
  const lista = sistemas.atual.value
  const g = ESCOPOS_SISTEMA.map((e) => ({
    rotulo: e.rotulo,
    nomes: lista.filter((s) => s.escopo === e.valor).map((s) => s.nome)
  })).filter((x) => x.nomes.length)
  // resposta que já não está na lista (sistema desativado depois): continua visível
  const v = props.modelValue
  if (v && !lista.some((s) => s.nome === v)) g.unshift({ rotulo: 'Escolhido', nomes: [v] })
  return g
})

onMounted(async () => {
  try {
    await sistemas.carregar()
  } catch {
    // sem a lista, o campo fica vazio; o aviso de erro já vem da requisição
  } finally {
    carregando.value = false
  }
})
</script>
