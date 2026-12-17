<!-- Pergunta "ocupacao" do catálogo: lista do cadastro de Ocupações (CBO), com busca pelo nome ou pelo código; guarda o nome -->
<template>
  <el-select
    :filter-method="filtrar"
    :loading="carregando"
    :model-value="modelValue || undefined"
    class="w-full"
    clearable
    filterable
    no-data-text="Nenhuma ocupação cadastrada"
    no-match-text="Nenhuma ocupação com esse nome ou código"
    placeholder="Digite o nome ou o código da CBO"
    @update:model-value="(v) => emit('update:modelValue', v || '')"
    @visible-change="(aberto: boolean) => aberto && (termo = '')"
  >
    <el-option
      v-for="o in visiveis"
      :key="o.nome"
      :label="o.codigo ? `${o.nome} (${o.codigo})` : o.nome"
      :value="o.nome"
    />
  </el-select>
</template>

<script lang="ts" setup>
import { ocupacoes, simples, type OpcaoOcupacao } from './listasDoFormulario'

defineOptions({ name: 'OcupacaoSelect' })

const props = defineProps<{ modelValue?: string }>()
const emit = defineEmits<{ (e: 'update:modelValue', v: string): void }>()

const carregando = ref(true)
const termo = ref('')
const LIMITE = 80

const filtrar = (t: string) => (termo.value = t)

// a lista tem centenas de itens: mostra no máximo 80, filtrando por nome ou código
const visiveis = computed<OpcaoOcupacao[]>(() => {
  const t = simples(termo.value)
  const lista = ocupacoes.atual.value
  const achadas = (
    t ? lista.filter((o) => simples(o.nome).includes(t) || (o.codigo || '').startsWith(t)) : lista
  ).slice(0, LIMITE)
  const v = props.modelValue
  // a escolhida continua aparecendo (mesmo desativada depois ou fora do filtro)
  if (v && !achadas.some((o) => o.nome === v)) {
    achadas.unshift(lista.find((o) => o.nome === v) || { nome: v, microarea: false })
  }
  return achadas
})

onMounted(async () => {
  try {
    await ocupacoes.carregar()
  } catch {
    // sem a lista, o campo fica vazio; o aviso de erro já vem da requisição
  } finally {
    carregando.value = false
  }
})
</script>
