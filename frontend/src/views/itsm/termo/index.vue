<!-- Meus termos: a pessoa lê e assina, com o próprio login, o termo de responsabilidade do equipamento que recebeu da TI -->
<template>
  <ContentWrap>
    <div class="mb-12px flex flex-wrap items-center gap-8px">
      <h3 class="m-0 text-16px">Meus termos de responsabilidade</h3>
      <span class="flex-1"></span>
      <el-button :loading="carregando" @click="carregar">
        <Icon class="mr-5px" icon="ep:refresh" /> Atualizar
      </el-button>
    </div>
    <el-alert
      v-if="pendentes.length"
      :closable="false"
      class="mb-12px"
      show-icon
      :title="`Você tem ${pendentes.length} ${pendentes.length === 1 ? 'termo' : 'termos'} para assinar`"
      type="warning"
    >
      Leia o termo do equipamento que você recebeu e assine com o seu login. Fica registrado o dia, a hora
      e o endereço do computador da assinatura.
    </el-alert>
    <el-empty
      v-if="!carregando && !lista.length"
      description="Você não tem termos de responsabilidade. Eles aparecem aqui quando a equipe de TI entrega um equipamento para você."
    />
    <el-table v-else v-loading="carregando" :data="lista" class="cursor-pointer" @row-click="(r) => abrir(r.id)">
      <el-table-column label="Equipamento" min-width="220">
        <template #default="{ row }">
          <div class="font-medium">{{ row.item || 'Equipamento' }}</div>
          <div class="text-12px text-[var(--el-text-color-secondary)]">
            {{ [row.tipoItem, row.identificador].filter(Boolean).join(' · ') }}
          </div>
        </template>
      </el-table-column>
      <el-table-column label="Entregue em" width="150">
        <template #default="{ row }">{{ dataHora(row.criadoEm) }}</template>
      </el-table-column>
      <el-table-column label="Situação" min-width="200">
        <template #default="{ row }">
          <el-tag :type="SITUACOES_TERMO[row.situacao]?.tipo" disable-transitions size="small">{{
            SITUACOES_TERMO[row.situacao]?.rotulo
          }}</el-tag>
          <div v-if="row.assinadoEm" class="text-12px text-[var(--el-text-color-secondary)]">
            Assinado em {{ dataHora(row.assinadoEm) }}
          </div>
          <div v-if="row.encerramento" class="text-12px text-[var(--el-text-color-secondary)]">
            {{ row.encerramento }}
          </div>
        </template>
      </el-table-column>
      <el-table-column align="right" width="130">
        <template #default="{ row }">
          <el-button v-if="row.situacao === 'pendente'" size="small" type="primary" @click.stop="abrir(row.id)"
            >Ler e assinar</el-button
          >
          <el-button v-else link type="primary" @click.stop="abrir(row.id)">Ver</el-button>
        </template>
      </el-table-column>
    </el-table>
  </ContentWrap>

  <Dialog v-model="ficha.visivel" title="Termo de responsabilidade" width="760px">
    <div v-loading="ficha.carregando">
      <template v-if="ficha.termo">
        <el-alert
          v-if="ficha.termo.integro === false"
          :closable="false"
          class="mb-10px"
          show-icon
          title="O texto guardado deste termo não confere com o código de verificação. Não assine e avise a equipe de TI."
          type="error"
        />
        <pre class="documento">{{ ficha.termo.documento }}</pre>
        <div v-if="ficha.termo.carimbo" class="carimbo">{{ ficha.termo.carimbo }}</div>
        <div v-if="ficha.termo.encerramento" class="mt-8px text-12px text-[var(--el-text-color-secondary)]">
          {{ ficha.termo.encerramento }}
        </div>
        <template v-if="ficha.termo.situacao === 'pendente' && ficha.termo.integro !== false">
          <el-checkbox v-model="ficha.concordo" class="mt-12px !h-auto !whitespace-normal">
            Li o termo acima e declaro que recebi o equipamento e aceito as responsabilidades descritas.
          </el-checkbox>
          <div class="mt-4px text-12px text-[var(--el-text-color-secondary)]">
            Código de verificação: <span class="font-mono break-all">{{ ficha.termo.hash }}</span>
          </div>
        </template>
      </template>
    </div>
    <template #footer>
      <el-button
        v-if="ficha.termo?.situacao === 'pendente' && ficha.termo.integro !== false"
        :disabled="!ficha.concordo"
        :loading="ficha.assinando"
        type="primary"
        @click="assinar"
        >Assinar</el-button
      >
      <el-button v-if="ficha.termo" @click="imprimir">
        <Icon class="mr-5px" icon="ep:printer" /> Imprimir ou salvar em PDF
      </el-button>
      <el-button @click="ficha.visivel = false">Fechar</el-button>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
import * as Api from '@/api/itsm/termo'
import { SITUACOES_TERMO } from '@/api/itsm/termo'
import { imprimirHtml, termoDigitalHtml } from '../estoque/impressao'

defineOptions({ name: 'ItsmMeusTermos' })
const message = useMessage()
const route = useRoute()

const carregando = ref(true)
const lista = ref<Api.Termo[]>([])
const pendentes = computed(() => lista.value.filter((t) => t.situacao === 'pendente'))
const dataHora = (d?: string) =>
  d ? new Date(d).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' }) : ''

const carregar = async () => {
  carregando.value = true
  try {
    lista.value = await Api.getMeus()
  } finally {
    carregando.value = false
  }
}

const ficha = reactive<{
  visivel: boolean
  carregando: boolean
  assinando: boolean
  concordo: boolean
  termo?: Api.Termo
}>({ visivel: false, carregando: false, assinando: false, concordo: false })

const abrir = async (id: number) => {
  Object.assign(ficha, { visivel: true, carregando: true, concordo: false, termo: undefined })
  try {
    ficha.termo = await Api.getMeu(id)
  } finally {
    ficha.carregando = false
  }
}

const assinar = async () => {
  if (!ficha.termo) return
  ficha.assinando = true
  try {
    ficha.termo = await Api.assinar(ficha.termo.id, ficha.termo.hash)
    message.success('Termo assinado. Você pode imprimir ou salvar uma cópia em PDF.')
    await carregar()
  } finally {
    ficha.assinando = false
  }
}

const imprimir = () => ficha.termo && imprimirHtml(termoDigitalHtml(ficha.termo))

// link do sino ou do e-mail: /meus-termos?termo=15 (também com a tela já aberta)
watch(
  () => route.query.termo,
  (v) => {
    const id = Number(v)
    if (id) abrir(id)
  }
)
onMounted(async () => {
  await carregar()
  const id = Number(route.query.termo)
  if (id) abrir(id)
})
// voltando à aba (keep-alive): a lista pode ter mudado; na primeira vez o onMounted já carregou
let primeira = true
onActivated(() => {
  if (primeira) {
    primeira = false
    return
  }
  carregar()
})
</script>

<style scoped>
.documento {
  max-height: 52vh;
  padding: 14px 16px;
  margin: 0;
  overflow: auto;
  font: 13px/1.6 var(--el-font-family);
  white-space: pre-wrap;
  background: var(--el-fill-color-lighter);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
}

.carimbo {
  padding: 10px 12px;
  margin-top: 10px;
  font-size: 12px;
  word-break: break-all;
  white-space: pre-wrap;
  background: var(--el-color-success-light-9);
  border: 1px solid var(--el-color-success-light-5);
  border-radius: 6px;
}
</style>
