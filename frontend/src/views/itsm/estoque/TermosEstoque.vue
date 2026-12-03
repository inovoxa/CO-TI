<!-- Termos de responsabilidade digitais do estoque: quem assinou, quem falta, exportar e o texto usado nas próximas retiradas -->
<template>
  <Dialog v-model="visivel" title="Termos de responsabilidade" width="1100px">
    <div class="mb-10px flex flex-wrap items-center gap-8px">
      <el-check-tag :checked="filtro === 'pendente'" @change="filtrar('pendente')">
        Aguardando assinatura ({{ contagens.pendentes ?? 0 }})
      </el-check-tag>
      <el-check-tag :checked="filtro === 'atrasado'" @change="filtrar('atrasado')">
        Pendentes há mais de 7 dias ({{ contagens.atrasados ?? 0 }})
      </el-check-tag>
      <el-check-tag :checked="filtro === 'assinado'" @change="filtrar('assinado')">
        Assinados ({{ contagens.assinados ?? 0 }})
      </el-check-tag>
      <el-check-tag :checked="filtro === ''" @change="filtrar('')">Todos</el-check-tag>
      <span class="flex-1"></span>
      <el-input
        v-model="q.busca"
        class="!w-300px"
        clearable
        placeholder="Pessoa, item, IMEI ou código de verificação"
        @clear="buscar"
        @keyup.enter="buscar"
      >
        <template #prefix><Icon icon="ep:search" /></template>
      </el-input>
      <el-button v-hasRole="['super_admin']" plain @click="baixar">
        <Icon class="mr-4px" icon="ep:download" /> Excel
      </el-button>
      <el-button v-hasPermi="['itsm:estoque:update']" plain @click="abrirTexto">
        <Icon class="mr-4px" icon="ep:edit-pen" /> Texto do termo
      </el-button>
    </div>
    <el-table
      v-loading="carregando"
      :data="lista"
      class="cursor-pointer"
      max-height="460"
      size="small"
      @row-click="(r) => fichaRef?.abrir(r.id)"
    >
      <el-table-column label="Nº" prop="id" width="70" />
      <el-table-column label="Pessoa" min-width="170" show-overflow-tooltip>
        <template #default="{ row }">
          {{ row.pessoa }}
          <span v-if="row.login" class="text-12px text-[var(--el-text-color-secondary)]">
            ({{ row.login }})</span
          >
        </template>
      </el-table-column>
      <el-table-column label="Item" min-width="200" show-overflow-tooltip>
        <template #default="{ row }">
          {{ row.item }}
          <div class="text-12px text-[var(--el-text-color-secondary)]">
            {{ [row.tipoItem, row.identificador].filter(Boolean).join(' · ') }}
          </div>
        </template>
      </el-table-column>
      <el-table-column label="Entregue em" width="140">
        <template #default="{ row }">{{ dataHora(row.criadoEm) }}</template>
      </el-table-column>
      <el-table-column label="Situação" min-width="190">
        <template #default="{ row }">
          <el-tag :type="SITUACOES_TERMO[row.situacao]?.tipo" disable-transitions size="small">{{
            SITUACOES_TERMO[row.situacao]?.rotulo
          }}</el-tag>
          <div v-if="row.assinadoEm" class="text-12px text-[var(--el-text-color-secondary)]">
            {{ dataHora(row.assinadoEm) }}<template v-if="row.ip"> · IP {{ row.ip }}</template>
          </div>
          <div v-if="row.encerramento" class="text-12px text-[var(--el-text-color-secondary)]">
            {{ row.encerramento }}
          </div>
        </template>
      </el-table-column>
      <el-table-column label="Entregue por" prop="entreguePor" width="140" show-overflow-tooltip />
    </el-table>
    <Pagination
      v-model:limit="q.pageSize"
      v-model:page="q.pageNo"
      :total="total"
      @pagination="carregar"
    />
    <div class="mt-6px text-12px text-[var(--el-text-color-secondary)]">
      O termo nasce na retirada de um item com identificação para uma pessoa escolhida na lista (usuário do
      CO-TI). Ela recebe o aviso no sino e por e-mail e assina em "Meus termos"; quem não assina é
      lembrado de novo a cada 3 dias (de manhã, em dia útil). Na devolução, manutenção ou baixa, o termo é encerrado.
    </div>
  </Dialog>

  <Dialog v-model="texto.visivel" title="Texto do termo" width="680px">
    <div class="mb-8px text-12px text-[var(--el-text-color-secondary)]">
      É o parágrafo da declaração. O nome da pessoa, o setor, os dados do item, a data e quem entregou entram
      sozinhos. Vale para as próximas retiradas; os termos que já existem guardam o texto da época. Deixe
      vazio para voltar ao texto padrão.
    </div>
    <el-input v-model="texto.valor" :rows="9" maxlength="4000" show-word-limit type="textarea" />
    <template #footer>
      <el-button :loading="texto.salvando" type="primary" @click="salvarTexto">Salvar</el-button>
      <el-button @click="texto.visivel = false">Cancelar</el-button>
    </template>
  </Dialog>

  <TermoFicha ref="fichaRef" @mudou="carregar" />
</template>

<script lang="ts" setup>
import download from '@/utils/download'
import * as Api from '@/api/itsm/termo'
import { SITUACOES_TERMO } from '@/api/itsm/termo'
import TermoFicha from './TermoFicha.vue'

const emit = defineEmits<{ mudou: [] }>()
const message = useMessage()
const visivel = ref(false)
const carregando = ref(false)
const lista = ref<Api.Termo[]>([])
const total = ref(0)
const contagens = ref<Partial<Api.ContagensTermos>>({})
/** pendente | atrasado | assinado | '' (todos) */
const filtro = ref('pendente')
const q = reactive({ pageNo: 1, pageSize: 20, busca: '' })
const fichaRef = ref<InstanceType<typeof TermoFicha>>()

const dataHora = (d?: string) =>
  d ? new Date(d).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' }) : ''

const params = () => {
  const p: any = { ...q }
  if (!p.busca) delete p.busca
  if (filtro.value === 'atrasado') p.pendenteHaDias = 7
  else if (filtro.value) p.situacao = filtro.value
  return p
}

const carregar = async () => {
  carregando.value = true
  try {
    const [r, c] = await Promise.all([Api.getPagina(params()), Api.getContagens()])
    lista.value = r.list
    total.value = r.total
    contagens.value = c
    emit('mudou')
  } finally {
    carregando.value = false
  }
}
const buscar = () => {
  q.pageNo = 1
  carregar()
}
const filtrar = (f: string) => {
  filtro.value = f
  buscar()
}

const abrir = (f = 'pendente') => {
  visivel.value = true
  filtro.value = f
  q.busca = ''
  buscar()
}

const baixar = async () => {
  const { pageNo, pageSize, ...resto } = params()
  download.excel(await Api.exportar(resto), 'termos-de-responsabilidade.xlsx')
}

const texto = reactive({ visivel: false, salvando: false, valor: '' })
const abrirTexto = async () => {
  texto.valor = await Api.getTexto()
  texto.visivel = true
}
const salvarTexto = async () => {
  texto.salvando = true
  try {
    await Api.salvarTexto(texto.valor)
    message.success('Texto salvo: vale para as próximas retiradas')
    texto.visivel = false
  } finally {
    texto.salvando = false
  }
}

defineExpose({ abrir, abrirTermo: (id: number) => fichaRef.value?.abrir(id) })
</script>
