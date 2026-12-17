<!-- Pergunta "aprovador" do catálogo: busca quem tem o papel Aprovador pelo nome e guarda o e-mail dessa pessoa -->
<template>
  <el-select
    :loading="carregando"
    :model-value="modelValue || undefined"
    :remote-method="buscar"
    class="w-full"
    clearable
    filterable
    no-data-text="Ninguém com esse nome pode aprovar"
    placeholder="Digite o nome de quem vai aprovar"
    remote
    remote-show-suffix
    @update:model-value="escolher"
    @visible-change="(aberto: boolean) => aberto && !resultados.length && buscar('')"
  >
    <el-option v-for="a in opcoes" :key="a.email" :label="rotulo(a)" :value="a.email">
      <span>{{ a.nome || a.email }}</span>
      <span v-if="a.nome" class="aprovador__email">{{ a.email }}</span>
      <span v-if="a.setor" class="aprovador__setor">{{ a.setor }}</span>
    </el-option>
  </el-select>
</template>

<script lang="ts" setup>
import { buscarAprovadoresDoPortal } from '@/api/itsm'

defineOptions({ name: 'AprovadorSelect' })

type Aprovador = { nome: string; email: string; setor?: string }

const props = defineProps<{ modelValue?: string }>()
const emit = defineEmits<{ (e: 'update:modelValue', v: string): void }>()

const resultados = ref<Aprovador[]>([])
const escolhido = ref<Aprovador>()
const carregando = ref(false)
let ultimaBusca = 0

const rotulo = (a: Aprovador) => (a.nome ? `${a.nome} (${a.email})` : a.email)

// o já escolhido continua entre as opções, para o campo mostrar o nome e não só o e-mail
const opcoes = computed(() => {
  const v = props.modelValue
  if (!v || resultados.value.some((a) => a.email === v)) return resultados.value
  const extra = escolhido.value?.email === v ? escolhido.value : { nome: '', email: v }
  return [extra, ...resultados.value]
})

const escolher = (v?: string) => {
  escolhido.value = resultados.value.find((a) => a.email === v) || escolhido.value
  emit('update:modelValue', v || '')
}

async function buscar(texto: string) {
  const minha = ++ultimaBusca
  carregando.value = true
  try {
    const lista = await buscarAprovadoresDoPortal(texto || '')
    if (minha === ultimaBusca) resultados.value = lista
  } finally {
    if (minha === ultimaBusca) carregando.value = false
  }
}
</script>

<style scoped lang="scss">
.aprovador__email {
  margin-left: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.aprovador__setor {
  float: right;
  margin-left: 12px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
