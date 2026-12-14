<!-- Uptime Kuma ao vivo: o Kuma verifica e o CO-TI espelha o estado de cada monitor pelo /metrics -->
<template>
  <Dialog v-model="visivel" :title="titulo" width="960px">
    <!-- lista -->
    <template v-if="modo === 'lista'">
      <p class="mt-0 text-13px text-[var(--el-text-color-secondary)]">
        O Kuma continua verificando os links e serviços. O CO-TI lê o estado de cada monitor no
        <code>/metrics</code> do Kuma e cuida do telão, dos avisos, do chamado automático e do
        histórico. No Kuma, crie a chave em <b>Configurações → Chaves de API</b>.
      </p>
      <el-table :data="lista" size="small">
        <el-table-column label="Kuma" min-width="160" prop="nome" />
        <el-table-column label="Endereço" min-width="240" prop="url" />
        <el-table-column label="Monitores" prop="monitores" width="90" />
        <el-table-column label="" width="230">
          <template #default="{ row }">
            <el-button link type="primary" @click="abrirSincronizar(row)">Sincronizar</el-button>
            <el-button link type="primary" @click="editar(row)">Editar</el-button>
            <el-button link type="danger" @click="excluir(row)">Excluir</el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>

    <!-- cadastro -->
    <el-form
      v-else-if="modo === 'editar'"
      ref="formRef"
      :model="dados"
      :rules="regras"
      label-width="150px"
    >
      <el-form-item label="Nome" prop="nome">
        <el-input v-model="dados.nome" maxlength="100" placeholder="Ex.: Kuma da Prefeitura" />
      </el-form-item>
      <el-form-item label="Endereço" prop="url">
        <el-input
          v-model="dados.url"
          placeholder="https://kuma.orgao.gov.br ou http://10.0.0.5:3001"
        />
      </el-form-item>
      <el-form-item label="Chave de API" prop="chave">
        <el-input
          v-model="dados.chave"
          :placeholder="
            dados.chaveDefinida ? 'guardada (cifrada): deixe em branco para manter' : 'uk1_...'
          "
          show-password
        />
      </el-form-item>
      <el-form-item label="">
        <el-checkbox v-model="loginComum">
          O Kuma não tem chave de API (entrar com usuário e senha)
        </el-checkbox>
      </el-form-item>
      <el-form-item v-if="loginComum" label="Usuário">
        <el-input v-model="dados.usuario" maxlength="100" />
        <div class="text-12px text-[var(--el-text-color-secondary)]">
          A senha vai no campo acima. Com chave de API, deixe desmarcado: o Kuma ignora o usuário.
        </div>
      </el-form-item>
      <el-form-item v-if="/^https:/i.test(dados.url || '')" label="">
        <el-checkbox v-model="dados.ignorarTls">
          Ignorar erros de TLS (certificado autoassinado na rede interna)
        </el-checkbox>
      </el-form-item>
      <el-alert
        v-if="resultado"
        :closable="false"
        :title="resultado"
        class="mb-8px"
        show-icon
        type="success"
      />
    </el-form>

    <!-- sincronizar: prévia do que entra, muda e sai -->
    <template v-else>
      <div class="mb-8px flex flex-wrap items-center gap-8px text-13px">
        <el-check-tag
          v-for="v in VISOES"
          :key="v.valor"
          :checked="visao === v.valor"
          @change="visao = v.valor"
        >
          {{ v.rotulo }} ({{ v.conta(contagem) }})
        </el-check-tag>
        <span class="flex-1"></span>
        <el-select
          v-if="tiposKuma.length > 1"
          v-model="tipoKuma"
          class="!w-150px"
          clearable
          placeholder="Tipo no Kuma"
        >
          <el-option v-for="t in tiposKuma" :key="t" :label="t" :value="t" />
        </el-select>
        <el-input
          v-model="busca"
          class="!w-200px"
          clearable
          placeholder="Buscar nome ou endereço"
        />
      </div>
      <div class="mb-6px text-12px text-[var(--el-text-color-secondary)]">
        Nada novo vem marcado: escolha o que trazer. O que não interessa (redes de teste, grupos,
        sobras do Kuma), marque e clique em <b>Ignorar</b>: não aparece mais entre os novos deste
        Kuma. Para desfazer, veja em <b>Ignorados</b>.
      </div>
      <el-table
        ref="tabela"
        v-loading="carregando"
        :data="filtrados"
        max-height="400"
        row-key="chaveLinha"
        size="small"
        @selection-change="(l: Linha[]) => (escolhidos = l)"
      >
        <el-table-column
          :reserve-selection="true"
          :selectable="(r: Linha) => r.situacao !== 'igual'"
          type="selection"
          width="40"
        />
        <el-table-column label="Monitor no Kuma" min-width="220">
          <template #default="{ row }">
            <div class="font-medium">{{ row.nome }}</div>
            <div class="break-all text-12px text-[var(--el-text-color-secondary)]">
              {{ row.alvo }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="Tipo lá" prop="tipoKuma" width="90" />
        <el-table-column label="Agora" width="110">
          <template #default="{ row }">
            <el-tag
              v-if="row.estado !== undefined && row.estado !== null && ESTADOS[row.estado]"
              :type="ESTADOS[row.estado].cor"
              disable-transitions
              size="small"
              >{{ ESTADOS[row.estado].rotulo }}</el-tag
            >
          </template>
        </el-table-column>
        <el-table-column label="O que acontece" min-width="260">
          <template #default="{ row }">
            <span v-if="row.situacao === 'novo'">marcado, passa a ser acompanhado</span>
            <span
              v-else-if="row.situacao === 'ignorado'"
              class="text-[var(--el-text-color-secondary)]"
              >ignorado: marque e clique em "Voltar a mostrar" para desfazer</span
            >
            <span v-else-if="row.situacao === 'igual'" class="text-[var(--el-text-color-secondary)]"
              >já acompanhado ({{ row.monitorNome }})</span
            >
            <span v-else-if="row.situacao === 'muda'" class="text-[var(--el-color-warning)]">
              atualiza {{ row.mudanca }}
            </span>
            <span v-else class="text-[var(--el-color-danger)]">
              {{ row.mudanca }} — marcado, o monitor do CO-TI é excluído
            </span>
          </template>
        </el-table-column>
      </el-table>
      <el-form class="mt-12px" label-width="190px">
        <el-form-item label="Unidade dos novos (opcional)">
          <el-select
            v-model="opcoes.unidadeId"
            class="!w-300px"
            clearable
            filterable
            placeholder="definir depois, um a um"
          >
            <el-option v-for="u in unidades" :key="u.id" :label="u.nome" :value="u.id!" />
          </el-select>
        </el-form-item>
        <el-form-item label="Ler o estado a cada">
          <el-input-number
            v-model="opcoes.intervaloS"
            :max="3600"
            :min="15"
            controls-position="right"
          />
          <span class="ml-8px text-12px text-[var(--el-text-color-secondary)]">segundos</span>
        </el-form-item>
        <el-form-item label="">
          <el-checkbox v-model="opcoes.abrirChamado">
            Abrir chamado quando o Kuma disser que caiu (vale para os novos)
          </el-checkbox>
        </el-form-item>
      </el-form>
      <el-alert
        v-if="feito"
        :closable="false"
        :title="feito"
        class="mb-8px"
        show-icon
        type="success"
      />
    </template>

    <template #footer>
      <template v-if="modo === 'editar'">
        <el-button :loading="testando" @click="testar">Testar conexão</el-button>
        <el-button :loading="salvando" type="primary" @click="salvar">Salvar</el-button>
        <el-button @click="voltar">Voltar</el-button>
      </template>
      <template v-else-if="modo === 'sincronizar'">
        <el-button
          v-if="paraVoltar.length"
          :loading="salvando"
          plain
          @click="sincronizar('voltar')"
        >
          Voltar a mostrar {{ paraVoltar.length }}
        </el-button>
        <el-button
          :disabled="!paraIgnorar.length"
          :loading="salvando"
          plain
          type="info"
          @click="sincronizar('ignorar')"
        >
          Ignorar {{ paraIgnorar.length }}
        </el-button>
        <el-button
          :disabled="!paraAplicar.length"
          :loading="salvando"
          type="primary"
          @click="sincronizar('aplicar')"
        >
          Aplicar {{ paraAplicar.length }}
        </el-button>
        <el-button @click="voltar">Voltar</el-button>
      </template>
      <template v-else>
        <el-button type="primary" @click="editar()">Novo Kuma</el-button>
        <el-button @click="visivel = false">Fechar</el-button>
      </template>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
import * as Mon from '@/api/monitoramento'
import { ESTADOS } from '@/api/monitoramento'

defineOptions({ name: 'MonitoramentoKumaServidores' })
const emit = defineEmits<{ mudou: [] }>()
const message = useMessage()

type Linha = Mon.ItemAoVivo & { chaveLinha: string }

const visivel = ref(false)
const modo = ref<'lista' | 'editar' | 'sincronizar'>('lista')
const salvando = ref(false)
const testando = ref(false)
const carregando = ref(false)
const resultado = ref('')
const feito = ref('')
const lista = ref<Mon.KumaServidor[]>([])
const dados = ref<Mon.KumaServidor>({ nome: '', url: '' })
const loginComum = ref(false)
const formRef = ref()
const servidor = ref<Mon.KumaServidor>()
const itens = ref<Linha[]>([])
const escolhidos = ref<Linha[]>([])
const busca = ref('')
const tabela = ref()
const unidades = ref<Mon.Unidade[]>([])
const opcoes = reactive({
  unidadeId: undefined as number | undefined,
  intervaloS: 30,
  abrirChamado: false
})

const titulo = computed(() =>
  modo.value === 'sincronizar'
    ? `Sincronizar com ${servidor.value?.nome ?? 'o Kuma'}`
    : 'Uptime Kuma ao vivo'
)
const regras = computed(() => ({
  nome: [{ required: true, message: 'Informe o nome', trigger: 'blur' }],
  url: [{ required: true, message: 'Informe o endereço', trigger: 'blur' }],
  chave: dados.value.chaveDefinida
    ? []
    : [{ required: true, message: 'Informe a chave de API (ou a senha)', trigger: 'blur' }]
}))
type Contagem = Record<Mon.ItemAoVivo['situacao'], number>
/** Recortes da prévia; "a decidir" deixa de fora o que já é acompanhado e o que foi ignorado */
const VISOES: {
  valor: string
  rotulo: string
  conta: (c: Contagem) => number
  situacoes?: string[]
}[] = [
  {
    valor: 'decidir',
    rotulo: 'A decidir',
    conta: (c) => c.novo + c.muda + c.sumiu,
    situacoes: ['novo', 'muda', 'sumiu']
  },
  { valor: 'novo', rotulo: 'Novos', conta: (c) => c.novo, situacoes: ['novo'] },
  { valor: 'muda', rotulo: 'Mudaram no Kuma', conta: (c) => c.muda, situacoes: ['muda'] },
  { valor: 'sumiu', rotulo: 'Sumiram do Kuma', conta: (c) => c.sumiu, situacoes: ['sumiu'] },
  { valor: 'igual', rotulo: 'Já acompanhados', conta: (c) => c.igual, situacoes: ['igual'] },
  { valor: 'ignorado', rotulo: 'Ignorados', conta: (c) => c.ignorado, situacoes: ['ignorado'] },
  { valor: 'todos', rotulo: 'Todos', conta: (c) => Object.values(c).reduce((a, b) => a + b, 0) }
]
const visao = ref('decidir')
const tipoKuma = ref<string>()
const contagem = computed(() => {
  const c: Contagem = { novo: 0, igual: 0, muda: 0, sumiu: 0, ignorado: 0 }
  itens.value.forEach((i) => c[i.situacao]++)
  return c
})
const tiposKuma = computed(() =>
  [...new Set(itens.value.map((i) => i.tipoKuma).filter((t): t is string => !!t))].sort()
)
const filtrados = computed(() => {
  const b = busca.value.trim().toLowerCase()
  const situacoes = VISOES.find((v) => v.valor === visao.value)?.situacoes
  return itens.value.filter(
    (i) =>
      (!situacoes || situacoes.includes(i.situacao)) &&
      (!tipoKuma.value || i.tipoKuma === tipoKuma.value) &&
      (!b || `${i.nome ?? ''} ${i.alvo ?? ''}`.toLowerCase().includes(b))
  )
})
const paraAplicar = computed(() =>
  escolhidos.value.filter((i) => ['novo', 'muda', 'sumiu'].includes(i.situacao))
)
const paraIgnorar = computed(() => escolhidos.value.filter((i) => i.situacao === 'novo'))
const paraVoltar = computed(() => escolhidos.value.filter((i) => i.situacao === 'ignorado'))

const carregar = async () => {
  lista.value = await Mon.getKumaServidores()
}
const abrir = async () => {
  modo.value = 'lista'
  await carregar()
  visivel.value = true
}
defineExpose({ abrir })

const voltar = async () => {
  modo.value = 'lista'
  await carregar()
}
const editar = (s?: Mon.KumaServidor) => {
  dados.value = s ? { ...s, chave: '' } : { nome: '', url: 'https://', ignorarTls: false }
  loginComum.value = !!s?.usuario
  resultado.value = ''
  modo.value = 'editar'
}
const pedido = (): Mon.KumaServidor => ({
  ...dados.value,
  usuario: loginComum.value ? dados.value.usuario : ''
})
const testar = async () => {
  await formRef.value.validate()
  testando.value = true
  try {
    resultado.value = `Conectou: ${await Mon.testarKumaServidor(pedido())}`
  } finally {
    testando.value = false
  }
}
const salvar = async () => {
  await formRef.value.validate()
  salvando.value = true
  try {
    const id = await Mon.salvarKumaServidor(pedido())
    message.success('Kuma salvo')
    emit('mudou')
    await carregar()
    const salvo = lista.value.find((s) => s.id === id)
    // recém-cadastrado: já mostra o que dá para acompanhar
    if (salvo && !dados.value.id) await abrirSincronizar(salvo)
    else modo.value = 'lista'
  } finally {
    salvando.value = false
  }
}
const excluir = async (s: Mon.KumaServidor) => {
  await message.delConfirm(`Excluir o Kuma "${s.nome}"?`)
  await Mon.excluirKumaServidor(s.id!)
  await carregar()
  emit('mudou')
}

/** @param recarregar depois de aplicar: mantém o recorte e a busca da pessoa */
const abrirSincronizar = async (s: Mon.KumaServidor, recarregar = false) => {
  servidor.value = s
  feito.value = ''
  if (!recarregar) {
    visao.value = 'decidir'
    busca.value = ''
    tipoKuma.value = undefined
  }
  itens.value = []
  escolhidos.value = []
  modo.value = 'sincronizar'
  carregando.value = true
  try {
    const [p, u] = await Promise.all([Mon.previaKuma(s.id!), Mon.getUnidades()])
    unidades.value = u
    itens.value = p.itens.map((i) => ({
      ...i,
      chaveLinha: `${i.situacao}:${i.monitorId ?? ''}:${i.chave}`
    }))
    await nextTick()
    tabela.value?.clearSelection()
    // só a atualização do que já é acompanhado vem marcada; novo entra e sumido sai só se a pessoa marcar
    itens.value
      .filter((i) => i.situacao === 'muda')
      .forEach((i) => tabela.value?.toggleRowSelection(i, true))
  } catch (e) {
    modo.value = 'lista'
    throw e
  } finally {
    carregando.value = false
  }
}
/** aplicar: traz os novos, atualiza e exclui os sumidos marcados; ignorar e voltar só mexem na lista de ignorados */
const sincronizar = async (acao: 'aplicar' | 'ignorar' | 'voltar') => {
  const remover = acao === 'aplicar' ? paraAplicar.value.filter((i) => i.situacao === 'sumiu') : []
  if (remover.length) {
    await message.confirm(
      `Excluir ${remover.length} monitor(es) do CO-TI que não estão mais no Kuma, com o histórico deles?`
    )
  }
  salvando.value = true
  try {
    const aplicar = acao === 'aplicar' ? paraAplicar.value : []
    const r = await Mon.sincronizarKuma({
      servidorId: servidor.value!.id!,
      adicionar: aplicar.filter((i) => i.situacao === 'novo').map((i) => i.chave),
      atualizar: aplicar.filter((i) => i.situacao === 'muda').map((i) => i.monitorId!),
      remover: remover.map((i) => i.monitorId!),
      ignorar: acao === 'ignorar' ? paraIgnorar.value.map((i) => i.chave) : [],
      voltar: acao === 'voltar' ? paraVoltar.value.map((i) => i.chave) : [],
      ...opcoes
    })
    if (acao === 'aplicar') emit('mudou')
    await abrirSincronizar(servidor.value!, true)
    feito.value =
      acao === 'ignorar'
        ? `${r.ignorados} ignorado(s): não aparecem mais entre os novos deste Kuma.`
        : acao === 'voltar'
          ? `${r.voltaram} voltaram a aparecer entre os novos.`
          : `${r.adicionados} passaram a ser acompanhados, ${r.atualizados} atualizados e ${r.removidos} excluídos. Em cada monitor, escolha a unidade e o papel no telão.`
  } finally {
    salvando.value = false
  }
}
</script>
