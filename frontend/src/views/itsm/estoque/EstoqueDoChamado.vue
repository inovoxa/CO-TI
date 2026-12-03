<template>
  <div v-if="podeMovimentar || lista.length" class="caixa">
    <div class="mb-6px flex items-center justify-between">
      <span class="font-bold">Estoque</span>
      <el-button v-if="podeMovimentar" link size="small" type="primary" @click="abrir"
        >Registrar</el-button
      >
    </div>
    <div v-if="!lista.length" class="text-12px text-[var(--el-text-color-secondary)]">
      Nenhum item ligado a este chamado.
    </div>
    <div v-for="m in lista" :key="m.id" class="mb-6px text-12px">
      <b>{{ ROTULOS[m.tipo] }}</b
      >: {{ m.item }}<template v-if="m.pessoa"> · {{ m.pessoa }}</template>
      <el-tag
        v-if="m.termoId"
        :type="SITUACOES_TERMO[m.termoSituacao!]?.tipo"
        class="ml-4px cursor-pointer"
        disable-transitions
        size="small"
        @click="termoRef?.abrir(m.termoId)"
        >Termo: {{ SITUACOES_TERMO[m.termoSituacao!]?.rotulo }}</el-tag
      >
      <el-button
        v-else-if="m.tipo === 'retirada' || m.tipo === 'devolucao'"
        class="ml-4px"
        link
        size="small"
        type="primary"
        @click="imprimirHtml(termoHtml(m))"
        >Termo</el-button
      >
    </div>

    <TermoFicha ref="termoRef" />

    <Dialog v-model="form.visivel" title="Registrar movimento no estoque" width="480px">
      <el-form label-position="top">
        <el-form-item label="Item" required>
          <el-select
            v-model="form.itemId"
            class="w-full"
            :filter-method="procurar"
            filterable
            placeholder="Descrição, IMEI, linha ou patrimônio"
            @change="trocarItem"
          >
            <el-option
              v-for="i in itens"
              :key="i.id"
              :label="`${i.tipo}: ${i.descricao}${i.identificador ? ' · ' + i.identificador : ''}`"
              :value="i.id!"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="Movimento" required>
          <el-select v-model="form.tipo" class="w-full" :disabled="!escolhido" @change="sugerirPessoa">
            <el-option v-for="t in tiposDoItem" :key="t" :label="ROTULOS[t]" :value="t" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="escolhido?.controle === 'quantidade'" label="Quantidade">
          <el-input-number v-model="form.quantidade" :min="1" />
        </el-form-item>
        <template v-if="pedePessoa">
          <el-form-item label="Pessoa" required>
            <CampoPessoa
              v-model:nome="form.pessoa"
              v-model:pessoa-id="form.pessoaId"
              @escolher="(p) => (form.destino = Api.destinoDe(p) || form.destino)"
            />
            <div v-if="form.sugestao" class="text-12px text-[var(--el-text-color-secondary)]">
              {{ form.sugestao }}
            </div>
          </el-form-item>
          <el-form-item label="Setor ou unidade">
            <el-input v-model="form.destino" maxlength="150" />
          </el-form-item>
        </template>
        <el-form-item label="Motivo ou observação" :required="form.tipo === 'baixa' || form.tipo === 'manutencao'">
          <el-input v-model="form.motivo" maxlength="500" type="textarea" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="!form.itemId || !form.tipo" :loading="salvando" type="primary" @click="salvar"
          >Registrar</el-button
        >
        <el-button @click="form.visivel = false">Cancelar</el-button>
      </template>
    </Dialog>
  </div>
</template>

<script lang="ts" setup>
import * as Api from '@/api/itsm/estoque'
import { checkPermi } from '@/utils/permission'
import type { Ator } from '@/api/itsm'
import { imprimirHtml, termoHtml } from './impressao'
import TermoFicha from './TermoFicha.vue'
import { SITUACOES_TERMO } from '@/api/itsm/termo'
import CampoPessoa from './CampoPessoa.vue'

/** Movimentos do estoque ligados a um chamado; quem pode movimentar registra daqui. */
const props = defineProps<{ chamadoId: number; solicitantes?: Ator[] }>()
const message = useMessage()
const podeMovimentar = checkPermi(['itsm:estoque:update'])

const ROTULOS: Record<string, string> = {
  entrada: 'Entrada',
  retirada: 'Retirada',
  devolucao: 'Devolução',
  manutencao: 'Manutenção',
  retorno: 'Retorno da manutenção',
  baixa: 'Baixa'
}

const lista = ref<Api.Movimento[]>([])
const termoRef = ref<InstanceType<typeof TermoFicha>>()
const itens = ref<Api.Item[]>([])
const salvando = ref(false)
const vazio = () => ({
  itemId: undefined as number | undefined,
  tipo: '',
  quantidade: 1,
  pessoa: '',
  pessoaId: undefined as number | undefined,
  destino: '',
  motivo: '',
  /** De onde veio o nome já preenchido; some quando a pessoa é trocada */
  sugestao: undefined as string | undefined,
  /** O nome que foi sugerido: se ainda é ele, pode ser trocado por outra sugestão */
  sugerido: undefined as string | undefined
})
const form = reactive({ visivel: false, ...vazio() })
const pedePessoa = computed(
  () => form.tipo === 'retirada' || (form.tipo === 'devolucao' && escolhido.value?.controle === 'quantidade')
)

const escolhido = computed(() => itens.value.find((i) => i.id === form.itemId))
const tiposDoItem = computed<string[]>(() => {
  const i = escolhido.value
  if (!i) return []
  if (i.controle === 'quantidade') return ['entrada', 'retirada', 'devolucao', 'baixa']
  return (
    {
      disponivel: ['retirada', 'manutencao', 'baixa'],
      em_uso: ['devolucao', 'manutencao', 'baixa'],
      manutencao: ['retorno', 'baixa']
    }[i.situacao as string] || []
  )
})

const carregar = async () => {
  lista.value = await Api.getDoChamado(props.chamadoId)
}
const procurar = async (busca: string) => {
  const r = await Api.getPagina({ pageNo: 1, pageSize: 30, busca })
  itens.value = r.list.filter((i) => i.situacao !== 'baixado')
}
const abrir = async () => {
  Object.assign(form, { visivel: true, ...vazio() })
  await procurar('')
}
const trocarItem = () => {
  form.tipo = ''
}

/**
 * Retirada: já vem o solicitante do chamado. Devolução por quantidade: quem fez a última retirada do item, ou o
 * solicitante. Só preenche se o campo está vazio ou ainda tem a sugestão anterior.
 */
const sugerirPessoa = async () => {
  if (!pedePessoa.value || (form.pessoa && form.pessoa !== form.sugerido)) return
  const item = form.itemId
  const tipo = form.tipo
  const ainda = () => form.visivel && form.itemId === item && form.tipo === tipo && (!form.pessoa || form.pessoa === form.sugerido)
  if (tipo === 'devolucao' && item) {
    const r = await Api.ultimaRetirada(item).catch(() => undefined)
    if (r && ainda()) {
      return aplicar(r.pessoa!, r.pessoaId, r.destino, 'Sugerido: quem fez a última retirada deste item.')
    }
  }
  const s = (props.solicitantes ?? []).find((a) => a.tipo === 1)
  if (!s || !ainda()) return
  const p = s.userId ? await Api.getPessoa(s.userId).catch(() => null) : null
  if (!ainda()) return
  aplicar(p?.nome || s.nome, s.userId, Api.destinoDe(p), 'Sugerido: o solicitante do chamado.')
}
const aplicar = (nome: string, pessoaId: number | undefined, destino: string | undefined, sugestao: string) => {
  Object.assign(form, { pessoa: nome, pessoaId, sugerido: nome, sugestao })
  if (destino) form.destino = destino
}
watch(
  () => form.pessoa,
  (v) => {
    if (v !== form.sugerido) form.sugestao = undefined
  }
)
const salvar = async () => {
  salvando.value = true
  try {
    await Api.movimentar({
      itemId: form.itemId!,
      tipo: form.tipo,
      quantidade: form.quantidade,
      pessoa: form.pessoa,
      pessoaId: form.pessoaId,
      destino: form.destino,
      motivo: form.motivo,
      chamadoId: props.chamadoId
    })
    form.visivel = false
    message.success('Movimento registrado')
    await carregar()
  } finally {
    salvando.value = false
  }
}

watch(() => props.chamadoId, carregar, { immediate: true })
</script>

<style scoped>
.caixa {
  padding: 10px 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
}
</style>
