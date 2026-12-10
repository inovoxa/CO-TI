<!--
  Service Desk → Execuções no AD: operações que o sistema faz sozinho no Active Directory a partir dos formulários
  (criar conta, resetar senha, reativar, transferir, desativar). Abre no que precisa de alguém: erro e confirmação.
-->
<template>
  <!-- contadores: clicar filtra -->
  <ContentWrap>
    <el-alert
      v-if="pausa.pausada"
      :closable="false"
      class="mb-12px"
      show-icon
      type="error"
      :title="`Automação no AD pausada${pausa.alteradoPor ? ' por ' + pausa.alteradoPor : ''}${
        pausa.alteradoEm ? ' em ' + formatDate(pausa.alteradoEm as any, 'DD/MM/YYYY HH:mm') : ''
      }: as operações entram na fila, mas nenhuma roda até retomar.`"
      :description="pausa.motivo ? 'Motivo: ' + pausa.motivo : undefined"
    />
    <div class="cartoes">
      <div
        v-for="c in cartoes"
        :key="c.status"
        :class="['cartao', c.tipo, { ativo: f.status === c.status }]"
        @click="porCartao(c.status)"
      >
        <div class="numero">{{ c.total }}</div>
        <div class="rotulo">{{ c.rotulo }}</div>
        <div class="dica">{{ c.dica }}</div>
      </div>
      <div class="flex-1"></div>
      <el-tag
        :type="modo === 'ssh' ? 'success' : modo === 'simulado' ? 'warning' : 'info'"
        class="self-start"
        disable-transitions
        effect="plain"
      >
        Automação no AD: {{ ROTULO_MODO[modo] || modo }}
      </el-tag>
      <router-link v-hasPermi="['itsm:conexao-ad:query']" class="self-start" to="/servicedesk/conexao-ad">
        <el-button plain>
          <Icon class="mr-5px" icon="ep:connection" />
          Conexão com o AD
        </el-button>
      </router-link>
      <el-button
        v-if="modo !== 'desligado'"
        v-hasRole="['super_admin']"
        :type="pausa.pausada ? 'success' : 'danger'"
        class="self-start"
        plain
        @click="alternarPausa"
      >
        <Icon :icon="pausa.pausada ? 'ep:video-play' : 'ep:video-pause'" class="mr-5px" />
        {{ pausa.pausada ? 'Retomar automação' : 'Pausar automação' }}
      </el-button>
    </div>
  </ContentWrap>

  <ContentWrap>
    <div class="filtro">
      <el-select v-model="f.status" class="!w-220px" clearable placeholder="Todas as situações" @change="buscar">
        <el-option label="Precisa de atenção (erro ou confirmação)" value="atencao" />
        <el-option v-for="(s, k) in ItsmApi.STATUS_EXECUCAO" :key="k" :label="s.rotulo" :value="k" />
      </el-select>
      <el-select v-model="f.acao" class="!w-190px" clearable placeholder="Todas as operações" @change="buscar">
        <el-option v-for="a in ItsmApi.ACOES_AD" :key="a.valor" :label="a.rotulo" :value="a.valor" />
      </el-select>
      <el-input
        v-model="f.texto"
        class="!w-240px"
        clearable
        placeholder="Login ou nome da pessoa"
        @change="buscar"
        @keyup.enter="buscar"
      >
        <template #prefix><Icon icon="ep:search" /></template>
      </el-input>
      <el-input-number
        v-model="f.chamadoId"
        :controls="false"
        :min="1"
        class="!w-130px"
        placeholder="Nº do chamado"
        @change="buscar"
      />
      <el-date-picker
        v-model="f.periodo"
        class="!w-250px"
        end-placeholder="até"
        format="DD/MM/YYYY"
        range-separator="a"
        start-placeholder="criada de"
        type="daterange"
        value-format="YYYY-MM-DD"
        @change="buscar"
      />
      <el-button @click="atualizar"><Icon class="mr-4px" icon="ep:refresh" />Atualizar</el-button>
      <el-button v-if="filtrando" link type="primary" @click="limpar">Limpar filtros</el-button>
      <div class="flex-1"></div>
      <el-button v-hasRole="['super_admin']" :loading="exportando" plain @click="exportar">
        <Icon class="mr-4px" icon="ep:download" />Exportar
      </el-button>
    </div>
  </ContentWrap>

  <ContentWrap>
    <el-table v-loading="loading" :data="lista" row-key="id">
      <el-table-column type="expand">
        <template #default="{ row }">
          <div class="detalhe">
            <el-alert
              v-if="row.mensagem"
              :closable="false"
              :title="row.mensagem"
              :type="row.status === 'erro' ? 'error' : 'info'"
              class="mb-10px"
              show-icon
            />
            <el-descriptions
              v-if="row.campos.length"
              :column="2"
              border
              size="small"
              title="Dados enviados ao script"
            >
              <el-descriptions-item v-for="c in row.campos" :key="c.campo" :label="c.campo">
                {{ c.valor }}
              </el-descriptions-item>
            </el-descriptions>
            <div v-if="row.resultado" class="mt-10px text-12px">
              <b>Resultado do script:</b> <code class="break-all">{{ row.resultado }}</code>
            </div>
            <div class="nota mt-8px">
              Criada em {{ formatDate(row.criadoEm) }}
              <template v-if="row.senhaVistaEm">
                · senha provisória vista pelo solicitante em {{ formatDate(row.senhaVistaEm) }}
              </template>
            </div>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="Chamado" width="100">
        <template #default="{ row }">
          <el-button link type="primary" @click="detalheRef?.open(row.chamadoId)">
            #{{ row.chamadoId }}
          </el-button>
        </template>
      </el-table-column>
      <el-table-column label="Pedido" min-width="220" prop="chamadoTitulo" show-overflow-tooltip />
      <el-table-column label="Operação" width="150">
        <template #default="{ row }">{{ rotuloAcao(row.acao) }}</template>
      </el-table-column>
      <el-table-column label="Conta no AD" min-width="190">
        <template #default="{ row }">
          <span v-if="row.conta" class="conta">{{ row.conta }}</span>
          <span v-else class="nota">{{ row.acao === 'Criar' ? 'a criar' : '—' }}</span>
          <div v-if="row.pessoa" class="nota">{{ row.pessoa }}</div>
        </template>
      </el-table-column>
      <el-table-column label="Situação" width="200">
        <template #default="{ row }">
          <el-tag :type="(ItsmApi.STATUS_EXECUCAO[row.status]?.cor as any) || 'info'" disable-transitions>
            {{ ItsmApi.STATUS_EXECUCAO[row.status]?.rotulo || row.status }}
          </el-tag>
          <el-tag
            v-if="row.senhaGuardada"
            class="ml-4px"
            disable-transitions
            effect="plain"
            size="small"
            >senha guardada</el-tag
          >
          <div v-if="row.status === 'aguardando_aprovacao'" class="nota">
            a aprovação está no chamado
          </div>
          <div v-if="row.status === 'pronta' && row.proximaTentativa" class="nota">
            {{ row.tentativas ? 'nova tentativa' : 'agendada para' }}
            {{ formatDate(row.proximaTentativa, 'DD/MM HH:mm') }}
          </div>
        </template>
      </el-table-column>
      <el-table-column align="center" label="Tentativas" width="95" prop="tentativas" />
      <el-table-column label="Mensagem" min-width="200" prop="mensagem" show-overflow-tooltip />
      <el-table-column :formatter="dateFormatter" label="Executada em" prop="executadoEm" width="160" />
      <el-table-column align="center" label="Ações" width="150">
        <template #default="{ row }">
          <el-button
            v-if="row.status === 'aguardando_confirmacao'"
            v-hasPermi="['itsm:execucao:update']"
            link
            type="primary"
            @click="confirmar(row)"
          >
            Confirmar
          </el-button>
          <el-button
            v-if="row.status === 'erro' || row.status === 'cancelada'"
            v-hasPermi="['itsm:execucao:update']"
            link
            type="primary"
            @click="repetir(row)"
          >
            Repetir
          </el-button>
          <el-button
            v-if="['erro', 'pronta', 'aguardando_aprovacao', 'aguardando_confirmacao'].includes(row.status)"
            v-hasPermi="['itsm:execucao:update']"
            link
            type="danger"
            @click="cancelar(row)"
          >
            Cancelar
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <Pagination
      v-model:limit="query.pageSize"
      v-model:page="query.pageNo"
      :total="total"
      @pagination="carregar"
    />
  </ContentWrap>

  <ChamadoDetalhe ref="detalheRef" @alterado="atualizar" />
</template>

<script lang="ts" setup>
import { ElMessageBox } from 'element-plus'
import { dateFormatter, formatDate } from '@/utils/formatTime'
import download from '@/utils/download'
import * as ItsmApi from '@/api/itsm'
import ChamadoDetalhe from '../chamado/ChamadoDetalhe.vue'

defineOptions({ name: 'ItsmExecucaoAd' })
const message = useMessage()

const ROTULO_MODO: Record<string, string> = {
  desligado: 'desligada (técnicos executam)',
  simulado: 'simulada',
  ssh: 'ligada (SSH)'
}

const loading = ref(true)
const lista = ref<ItsmApi.Execucao[]>([])
const total = ref(0)
const modo = ref('')
const pausa = ref<ItsmApi.PausaAd>({ pausada: false })
const contagens = ref<Record<string, number>>({})
const query = reactive({ pageNo: 1, pageSize: 20 })
const detalheRef = ref<InstanceType<typeof ChamadoDetalhe>>()
const vazio = () => ({
  status: undefined as string | undefined,
  acao: undefined as string | undefined,
  texto: '',
  chamadoId: undefined as number | undefined,
  periodo: null as string[] | null
})
const f = ref(vazio())

const qtd = (...s: string[]) => s.reduce((t, x) => t + (contagens.value[x] ?? 0), 0)
const cartoes = computed(() => [
  {
    status: 'atencao',
    rotulo: 'Precisam de atenção',
    dica: 'erro ou aguardando confirmação',
    total: qtd('erro', 'aguardando_confirmacao'),
    tipo: qtd('erro', 'aguardando_confirmacao') ? 'perigo' : ''
  },
  {
    status: 'aguardando_aprovacao',
    rotulo: 'Aguardando aprovação',
    dica: 'a aprovação está no chamado',
    total: qtd('aguardando_aprovacao'),
    tipo: 'aviso'
  },
  { status: 'pronta', rotulo: 'Na fila', dica: 'vão rodar em seguida', total: qtd('pronta', 'executando'), tipo: '' },
  { status: 'sucesso', rotulo: 'Concluídas', dica: 'feitas no AD', total: qtd('sucesso'), tipo: 'ok' }
])

const filtrando = computed(
  () => !!(f.value.status || f.value.acao || f.value.texto || f.value.chamadoId || f.value.periodo?.length)
)

const filtro = (): ItsmApi.FiltroExecucao => ({
  status: f.value.status || undefined,
  acao: f.value.acao || undefined,
  texto: f.value.texto.trim() || undefined,
  chamadoId: f.value.chamadoId || undefined,
  de: f.value.periodo?.[0],
  ate: f.value.periodo?.[1]
})

const carregar = async () => {
  loading.value = true
  try {
    const data = await ItsmApi.getExecucoes({ ...query, ...filtro() })
    lista.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
  }
}

const buscar = () => {
  query.pageNo = 1
  carregar()
}

const atualizar = async () => {
  contagens.value = await ItsmApi.getContagensExecucoes()
  await carregar()
}

/** Clicar no cartão filtra por ele; clicar de novo tira o filtro */
const porCartao = (status: string) => {
  f.value.status = f.value.status === status ? undefined : status
  buscar()
}

const limpar = () => {
  f.value = vazio()
  buscar()
}

const rotuloAcao = (a: string) => ItsmApi.ACOES_AD.find((x) => x.valor === a)?.rotulo || a

const exportando = ref(false)
const exportar = async () => {
  exportando.value = true
  try {
    download.excel(await ItsmApi.exportarExecucoes(filtro()), 'execucoes-ad.xlsx')
    message.success('Planilha gerada, sem os dados pessoais do formulário')
  } finally {
    exportando.value = false
  }
}

const confirmar = async (e: ItsmApi.Execucao) => {
  await message.confirm(
    `Confirmar a operação "${e.acao}" do chamado #${e.chamadoId}? Ela será executada no AD em seguida.`
  )
  await ItsmApi.confirmarExecucao(e.id)
  message.success('Confirmada')
  await atualizar()
}

const repetir = async (e: ItsmApi.Execucao) => {
  await message.confirm(
    e.acao === 'Criar' || e.acao === 'Transferir'
      ? 'Confira no AD se a operação não foi feita em parte antes de repetir. Repetir agora?'
      : 'Colocar a operação na fila de novo?'
  )
  await ItsmApi.repetirExecucao(e.id)
  message.success('Na fila')
  await atualizar()
}

const cancelar = async (e: ItsmApi.Execucao) => {
  const { value } = await ElMessageBox.prompt('Motivo (ex.: feito manualmente)', 'Cancelar execução', {
    confirmButtonText: 'Cancelar execução',
    cancelButtonText: 'Voltar'
  })
  await ItsmApi.cancelarExecucao(e.id, value)
  await atualizar()
}

onMounted(async () => {
  const [c, m, p] = await Promise.all([
    ItsmApi.getContagensExecucoes(),
    ItsmApi.getModoAd(),
    ItsmApi.getPausaAd()
  ])
  contagens.value = c
  modo.value = m
  pausa.value = p
  // vindo do aviso do sino, mostra a operação daquele chamado; senão abre no que precisa de alguém
  if (chamadoDoLink()) f.value.chamadoId = chamadoDoLink()
  else if (qtd('erro', 'aguardando_confirmacao')) f.value.status = 'atencao'
  await carregar()
})

/** Pausa geral: só o Administrador; fica na auditoria */
const alternarPausa = async () => {
  if (pausa.value.pausada) {
    await message.confirm('Retomar a automação no AD? As operações na fila voltam a rodar em seguida.')
    await ItsmApi.pausarAd(false)
  } else {
    const { value } = await ElMessageBox.prompt(
      'As operações continuam entrando na fila, mas nenhuma roda até alguém retomar. Motivo (opcional):',
      'Pausar a automação no AD',
      { confirmButtonText: 'Pausar', cancelButtonText: 'Voltar', inputPattern: /^.{0,500}$/s }
    )
    await ItsmApi.pausarAd(true, value || undefined)
  }
  pausa.value = await ItsmApi.getPausaAd()
  message.success(pausa.value.pausada ? 'Automação pausada' : 'Automação retomada')
}

/** ?chamado= do link do aviso de erro no sino */
const route = useRoute()
const chamadoDoLink = () => {
  const n = Number(route.query.chamado)
  return Number.isInteger(n) && n > 0 ? n : undefined
}
// outro aviso clicado com a tela já aberta
watch(
  () => route.query.chamado,
  async () => {
    const id = chamadoDoLink()
    if (!id) return
    f.value = { ...vazio(), chamadoId: id }
    query.pageNo = 1
    await atualizar()
  }
)
</script>

<style scoped>
.cartoes {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}

.cartao {
  min-width: 170px;
  padding: 10px 14px;
  cursor: pointer;
  border: 1px solid var(--el-border-color);
  border-left: 4px solid var(--el-color-info-light-5);
  border-radius: 6px;
  transition: background 0.15s;
}

.cartao:hover {
  background: var(--el-fill-color-light);
}

.cartao.ativo {
  background: var(--el-color-primary-light-9);
  border-color: var(--el-color-primary);
}

.cartao.perigo {
  border-left-color: var(--el-color-danger);
}

.cartao.aviso {
  border-left-color: var(--el-color-warning);
}

.cartao.ok {
  border-left-color: var(--el-color-success);
}

.numero {
  font-size: 22px;
  font-weight: 600;
  line-height: 1.2;
}

.cartao.perigo .numero {
  color: var(--el-color-danger);
}

.rotulo {
  font-size: 13px;
}

.dica,
.nota {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.filtro {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
}

.detalhe {
  padding: 4px 16px 8px;
}

.conta {
  font-family: Consolas, monospace;
}
</style>
