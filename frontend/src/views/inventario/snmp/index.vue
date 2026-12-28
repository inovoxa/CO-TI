<template>
  <ContentWrap v-if="pode" title="Credenciais">
    <template #header>
      <el-button plain type="primary" @click="abrirCredencial()">
        <Icon class="mr-5px" icon="ep:plus" /> Nova credencial
      </el-button>
    </template>
    <el-alert
      v-if="!credenciais.some((c) => c.ativo)"
      :closable="false"
      class="mb-8px"
      show-icon
      title="Sem credencial ativa, a varredura usa a comunidade padrão da rede (public, em v2c e depois v1). Cadastre uma credencial para usar outra."
      type="info"
    />
    <el-table :data="credenciais" size="small">
      <el-table-column label="Ordem" prop="ordem" width="70" />
      <el-table-column label="Nome" min-width="160" prop="nome" />
      <el-table-column label="Versão" width="80" prop="versao" />
      <el-table-column label="Detalhe" min-width="220">
        <template #default="{ row }">
          <template v-if="row.versao === 'v2c'">comunidade guardada (cifrada)</template>
          <template v-else
            >usuário {{ row.usuario }} · {{ row.nivel }}
            <template v-if="row.nivel !== 'noAuthNoPriv'"> · {{ row.authProtocolo }}</template>
            <template v-if="row.nivel === 'authPriv'"> / {{ row.privProtocolo }}</template>
          </template>
          <span v-if="row.porta !== 161"> · porta {{ row.porta }}</span>
        </template>
      </el-table-column>
      <el-table-column align="center" label="Ativa" width="70">
        <template #default="{ row }">
          <Icon :icon="row.ativo ? 'ep:check' : 'ep:close'" />
        </template>
      </el-table-column>
      <el-table-column width="130">
        <template #default="{ row }">
          <el-button link type="primary" @click="abrirCredencial(row)">Editar</el-button>
          <el-button link type="danger" @click="excluir(row)">Excluir</el-button>
        </template>
      </el-table-column>
    </el-table>
    <div class="mt-8px text-12px text-[var(--el-text-color-secondary)]">
      As credenciais são tentadas em ordem em cada IP; a que responder fica lembrada para aquele IP.
      Os segredos ficam cifrados e nunca são mostrados de volta.
    </div>
  </ContentWrap>

  <ContentWrap v-if="pode" title="Consultar agora">
    <el-form :inline="true" class="-mb-15px" label-width="0">
      <el-form-item>
        <el-input
          v-model="ip"
          class="!w-200px"
          placeholder="IP (ex.: 10.20.5.50)"
          @keyup.enter="consultar"
        />
      </el-form-item>
      <el-form-item>
        <el-button :disabled="!ip.trim()" :loading="consultando" @click="consultar">
          Consultar IP
        </el-button>
        <el-button :loading="varrendo" type="primary" @click="varrer">
          <Icon class="mr-5px" icon="ep:refresh" /> Varrer todos os alvos
        </el-button>
      </el-form-item>
    </el-form>
    <el-alert
      v-if="resultado"
      :closable="false"
      :type="resultado.respondeu ? 'success' : 'error'"
      class="mt-14px"
      show-icon
    >
      <template #title>
        <template v-if="resultado.respondeu">
          {{ resultado.ip }} respondeu ({{ resultado.credencial }}):
          {{ rotulo(TIPOS_ATIVO, resultado.tipo) }} {{ resultado.nome }}
        </template>
        <template v-else>{{ resultado.ip }}: {{ resultado.erro }}</template>
      </template>
      <div v-if="resultado.respondeu" class="text-13px">
        {{ [resultado.fabricante, resultado.modelo].filter(Boolean).join(' · ') }}
        <span v-if="resultado.numeroSerie"> · série {{ resultado.numeroSerie }}</span>
        <span v-if="resultado.paginas">
          · {{ resultado.paginas.toLocaleString('pt-BR') }} páginas</span
        >
        <span v-if="resultado.interfaces"> · {{ resultado.interfaces }} interfaces</span>
        <div v-if="resultado.suprimentos?.length">{{ resultado.suprimentos.join(' · ') }}</div>
        <el-link
          v-if="resultado.ativoId"
          type="primary"
          @click="router.push({ path: '/inventario/ativos', query: { id: resultado.ativoId } })"
          >Abrir o ativo</el-link
        >
      </div>
    </el-alert>
  </ContentWrap>

  <ContentWrap v-if="pode" title="Faixas extras">
    <div class="mb-8px text-13px text-[var(--el-text-color-secondary)]">
      Redes que o servidor consulta direto, sem depender da descoberta dos agentes: a VLAN de
      gerência dos switches e access points, por exemplo. Uma faixa por linha (10.0.250.0/24), até
      /22 cada. O que não responder não entra na lista de IPs consultados.
    </div>
    <el-input
      v-model="faixas.texto"
      :rows="4"
      class="!w-420px"
      placeholder="10.0.250.0/24&#10;10.0.251.0/24"
      type="textarea"
    />
    <div class="mt-8px flex items-center gap-12px">
      <el-button :loading="faixas.salvando" type="primary" @click="salvarFaixas">Salvar</el-button>
      <span class="text-12px text-[var(--el-text-color-secondary)]">
        {{ faixas.ips || 0 }} IPs
        <template v-if="faixas.alteradoEm">
          · alterado em {{ quando(faixas.alteradoEm) }}
          <template v-if="faixas.alteradoPor">por {{ faixas.alteradoPor }}</template>
        </template>
      </span>
    </div>
  </ContentWrap>

  <ContentWrap title="IPs consultados">
    <div class="mb-10px flex flex-wrap items-center gap-10px">
      <el-radio-group v-model="filtroAlvos.situacao" size="small" @change="carregarAlvos">
        <el-radio-button value="">Todos ({{ resumo?.total ?? '…' }})</el-radio-button>
        <el-radio-button value="respondem">Respondem ({{ resumo?.respondem ?? '…' }})</el-radio-button>
        <el-radio-button value="pararam">Pararam de responder ({{ resumo?.pararam ?? '…' }})</el-radio-button>
        <el-radio-button value="mudos">Nunca responderam ({{ resumo?.mudos ?? '…' }})</el-radio-button>
      </el-radio-group>
      <el-input
        v-model="filtroAlvos.busca"
        class="!w-200px"
        clearable
        placeholder="Parte do IP"
        size="small"
        @clear="carregarAlvos"
        @keyup.enter="carregarAlvos"
      >
        <template #prefix><Icon icon="ep:search" /></template>
      </el-input>
      <el-button plain size="small" @click="exportarAlvos">
        <Icon class="mr-4px" icon="ep:download" /> Exportar
      </el-button>
      <span
        v-if="alvos.length >= LIMITE_ALVOS"
        class="text-12px text-[var(--el-text-color-secondary)]"
      >
        Mostrando os {{ LIMITE_ALVOS }} primeiros, os que responderam por último antes. Use o filtro, a busca
        ou o Exportar para ver todos.
      </span>
    </div>
    <el-table v-loading="loadingAlvos" :data="alvos" size="small">
      <el-table-column label="IP" prop="ip" width="140" />
      <el-table-column label="Ativo" min-width="200">
        <template #default="{ row }">
          <el-link
            v-if="row.ativoId"
            type="primary"
            @click="router.push({ path: '/inventario/ativos', query: { id: row.ativoId } })"
            >{{ row.ativoNome }}</el-link
          >
          <span v-else>—</span>
          <span
            v-if="row.ativoTipo"
            class="ml-4px text-12px text-[var(--el-text-color-secondary)]"
            >{{ rotulo(TIPOS_ATIVO, row.ativoTipo) }}</span
          >
        </template>
      </el-table-column>
      <el-table-column label="De onde veio" min-width="170" show-overflow-tooltip>
        <template #default="{ row }">
          <el-tag v-if="row.origem" disable-transitions size="small" type="info">{{
            row.origem
          }}</el-tag>
          <span v-else class="text-[var(--el-text-color-secondary)]">inventário</span>
        </template>
      </el-table-column>
      <el-table-column label="Credencial" min-width="130" prop="credencial" />
      <el-table-column label="Última resposta" width="150">
        <template #default="{ row }">{{ quando(row.ultimaResposta) }}</template>
      </el-table-column>
      <el-table-column label="Última tentativa" width="150">
        <template #default="{ row }">{{ quando(row.ultimaTentativa) }}</template>
      </el-table-column>
      <el-table-column label="Erro" min-width="200" prop="erro" show-overflow-tooltip />
    </el-table>
  </ContentWrap>

  <ContentWrap title="Impressoras: páginas por mês">
    <el-form :inline="true" class="-mb-15px" label-width="0">
      <el-form-item>
        <el-date-picker
          v-model="pag.periodo"
          :clearable="false"
          class="!w-240px"
          end-placeholder="Até"
          range-separator="a"
          start-placeholder="De"
          type="monthrange"
          value-format="YYYY-MM"
          @change="carregarPaginas"
        />
      </el-form-item>
      <el-form-item>
        <el-tree-select
          v-model="pag.deptId"
          :data="depts"
          :props="defaultProps"
          check-strictly
          class="!w-220px"
          clearable
          node-key="id"
          placeholder="Unidade"
          @change="carregarPaginas"
        />
      </el-form-item>
      <el-form-item>
        <el-button v-hasRole="['super_admin']" plain @click="exportarPaginas">
          <Icon class="mr-4px" icon="ep:download" /> Exportar
        </el-button>
      </el-form-item>
    </el-form>
    <el-table
      v-loading="pag.loading"
      :data="pag.dados?.linhas || []"
      class="mt-12px"
      size="small"
      show-summary
      :summary-method="somarPaginas"
    >
      <el-table-column fixed label="Impressora" min-width="190">
        <template #default="{ row }">
          <el-link
            type="primary"
            @click="router.push({ path: '/inventario/ativos', query: { id: row.ativoId } })"
            >{{ row.nome }}</el-link
          >
          <div class="text-12px text-[var(--el-text-color-secondary)]">
            {{ [row.modelo, row.ip].filter(Boolean).join(' · ') }}
          </div>
        </template>
      </el-table-column>
      <el-table-column label="Unidade" min-width="150" prop="unidade" show-overflow-tooltip />
      <el-table-column
        v-for="m in pag.dados?.meses || []"
        :key="m"
        :label="rotuloMes(m)"
        align="right"
        min-width="80"
      >
        <template #default="{ row }">{{ numero(row.meses[m]) }}</template>
      </el-table-column>
      <el-table-column align="right" label="Total" min-width="90">
        <template #default="{ row }"
          ><span class="font-medium">{{ numero(row.total) }}</span></template
        >
      </el-table-column>
      <el-table-column align="right" label="Contador" min-width="100">
        <template #default="{ row }">{{ numero(row.contador) }}</template>
      </el-table-column>
    </el-table>
    <div class="mt-6px text-12px text-[var(--el-text-color-secondary)]">
      O contador de cada impressora é lido pelo SNMP e guardado uma vez por dia; o mês é a última
      leitura dele menos a do mês anterior. "—" = sem leitura no mês, uma leitura só ou contador
      zerado (troca de placa).
    </div>
  </ContentWrap>

  <Dialog
    v-model="form.visivel"
    :title="form.dados.id ? 'Editar credencial' : 'Nova credencial'"
    width="600px"
  >
    <el-form ref="formRef" :model="form.dados" :rules="regras" label-width="150px">
      <el-form-item label="Nome" prop="nome"
        ><el-input v-model="form.dados.nome" maxlength="100"
      /></el-form-item>
      <el-form-item label="Versão">
        <el-radio-group v-model="form.dados.versao">
          <el-radio-button value="v2c">v2c</el-radio-button>
          <el-radio-button value="v3">v3</el-radio-button>
        </el-radio-group>
      </el-form-item>
      <template v-if="form.dados.versao === 'v2c'">
        <el-form-item label="Comunidade">
          <el-input
            v-model="form.dados.comunidade"
            :placeholder="form.dados.comunidadeDefinida ? 'Guardada. Preencha só para trocar' : ''"
            autocomplete="off"
            maxlength="200"
            show-password
          />
        </el-form-item>
      </template>
      <template v-else>
        <el-form-item label="Usuário"
          ><el-input v-model="form.dados.usuario" autocomplete="off" maxlength="100"
        /></el-form-item>
        <el-form-item label="Segurança">
          <el-select v-model="form.dados.nivel" class="w-full">
            <el-option label="Autenticação e criptografia (authPriv)" value="authPriv" />
            <el-option label="Só autenticação (authNoPriv)" value="authNoPriv" />
            <el-option label="Nenhuma (noAuthNoPriv)" value="noAuthNoPriv" />
          </el-select>
        </el-form-item>
        <template v-if="form.dados.nivel !== 'noAuthNoPriv'">
          <el-form-item label="Autenticação">
            <el-select v-model="form.dados.authProtocolo" class="!w-120px">
              <el-option
                v-for="p in ['SHA', 'SHA256', 'SHA512', 'MD5']"
                :key="p"
                :label="p"
                :value="p"
              />
            </el-select>
            <el-input
              v-model="form.dados.authSenha"
              :placeholder="form.dados.authSenhaDefinida ? 'Guardada' : 'Mínimo 8 caracteres'"
              autocomplete="new-password"
              class="!w-240px ml-8px"
              maxlength="200"
              show-password
            />
          </el-form-item>
        </template>
        <template v-if="form.dados.nivel === 'authPriv'">
          <el-form-item label="Criptografia">
            <el-select v-model="form.dados.privProtocolo" class="!w-120px">
              <el-option v-for="p in ['AES', 'AES256', 'DES']" :key="p" :label="p" :value="p" />
            </el-select>
            <el-input
              v-model="form.dados.privSenha"
              :placeholder="form.dados.privSenhaDefinida ? 'Guardada' : 'Mínimo 8 caracteres'"
              autocomplete="new-password"
              class="!w-240px ml-8px"
              maxlength="200"
              show-password
            />
          </el-form-item>
        </template>
      </template>
      <el-form-item label="Porta">
        <el-input-number
          v-model="form.dados.porta"
          :max="65535"
          :min="1"
          controls-position="right"
        />
      </el-form-item>
      <el-form-item label="Ordem">
        <el-input-number v-model="form.dados.ordem" :min="0" controls-position="right" />
      </el-form-item>
      <el-form-item label="Ativa"><el-switch v-model="form.dados.ativo" /></el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" @click="salvar">Salvar</el-button>
      <el-button @click="form.visivel = false">Cancelar</el-button>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
import * as Inv from '@/api/inventario'
import { TIPOS_ATIVO, rotulo } from '@/api/inventario'
import { checkPermi } from '@/utils/permission'
import * as DeptApi from '@/api/system/dept'
import { defaultProps, handleTree } from '@/utils/tree'
import download from '@/utils/download'

defineOptions({ name: 'InventarioSnmp' })
const message = useMessage()
const router = useRouter()
const pode = checkPermi(['inventario:snmp:update'])
const regras = { nome: [{ required: true, message: 'Informe o nome', trigger: 'blur' }] }

const credenciais = ref<Inv.CredencialSnmp[]>([])
const alvos = ref<Inv.AlvoSnmp[]>([])
const resumo = ref<Inv.ResumoAlvosSnmp>()
const LIMITE_ALVOS = 500
const filtroAlvos = reactive({ situacao: '' as Inv.SituacaoAlvoSnmp, busca: '' })
const loadingAlvos = ref(false)
const loading = ref(true)
const ip = ref('')
const consultando = ref(false)
const varrendo = ref(false)
const resultado = ref<Inv.ResultadoSnmp>()
const formRef = ref()
const form = reactive({ visivel: false, dados: {} as any })

const quando = (d?: string) =>
  d ? new Date(d).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' }) : '—'

const carregar = async () => {
  loading.value = true
  try {
    await carregarAlvos()
    if (pode) credenciais.value = await Inv.getCredenciaisSnmp()
  } finally {
    loading.value = false
  }
}

const carregarAlvos = async () => {
  loadingAlvos.value = true
  try {
    const filtro = { situacao: filtroAlvos.situacao, busca: filtroAlvos.busca.trim() }
    ;[alvos.value, resumo.value] = await Promise.all([Inv.getAlvosSnmp(filtro), Inv.getResumoAlvosSnmp()])
  } finally {
    loadingAlvos.value = false
  }
}

const exportarAlvos = async () =>
  download.excel(
    await Inv.exportarAlvosSnmp({ situacao: filtroAlvos.situacao, busca: filtroAlvos.busca.trim() }),
    'ips-snmp.xlsx'
  )

const abrirCredencial = (c?: Inv.CredencialSnmp) => {
  form.dados = c
    ? { ...c, comunidade: '', authSenha: '', privSenha: '' }
    : {
        nome: '',
        versao: 'v2c',
        nivel: 'authPriv',
        authProtocolo: 'SHA',
        privProtocolo: 'AES',
        porta: 161,
        ordem: credenciais.value.length,
        ativo: true
      }
  form.visivel = true
}
const salvar = async () => {
  await formRef.value.validate()
  await Inv.salvarCredencialSnmp(form.dados)
  message.success('Credencial salva')
  form.visivel = false
  await carregar()
}
const excluir = async (c: Inv.CredencialSnmp) => {
  await message.delConfirm(`Excluir a credencial ${c.nome}?`)
  await Inv.excluirCredencialSnmp(c.id!)
  await carregar()
}

const consultar = async () => {
  consultando.value = true
  try {
    resultado.value = await Inv.consultarSnmp(ip.value.trim())
    await carregar()
  } finally {
    consultando.value = false
  }
}
const varrer = async () => {
  varrendo.value = true
  try {
    const r = await Inv.varrerSnmp()
    message.success(
      `${r.alvos} IPs consultados${r.externos ? ` (${r.externos} dos monitores SNMP do Kuma)` : ''}, ${r.responderam} responderam, ${r.gravados} gravados`
    )
    await carregar()
  } finally {
    varrendo.value = false
  }
}

// faixas extras
const faixas = reactive({
  texto: '',
  ips: 0,
  alteradoPor: undefined as string | undefined,
  alteradoEm: undefined as string | undefined,
  salvando: false
})
const mostrarFaixas = (f: Inv.FaixasSnmp) => {
  faixas.texto = f.faixas || ''
  faixas.ips = f.ips || 0
  faixas.alteradoPor = f.alteradoPor
  faixas.alteradoEm = f.alteradoEm
}
const salvarFaixas = async () => {
  faixas.salvando = true
  try {
    mostrarFaixas(await Inv.salvarFaixasSnmp(faixas.texto))
    message.success('Faixas salvas: entram na próxima varredura')
  } finally {
    faixas.salvando = false
  }
}

// páginas por mês
const mesAtual = () => {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`
}
const seisMesesAtras = () => {
  const d = new Date()
  d.setDate(1)
  d.setMonth(d.getMonth() - 5)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`
}
const depts = ref<any[]>([])
const pag = reactive({
  periodo: [seisMesesAtras(), mesAtual()] as string[],
  deptId: undefined as number | undefined,
  loading: false,
  dados: undefined as Inv.PaginasImpressoras | undefined
})
const NOMES_MES = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez']
const rotuloMes = (m: string) => `${NOMES_MES[Number(m.slice(5, 7)) - 1]}/${m.slice(2, 4)}`
const numero = (n?: number | null) => (n == null ? '—' : n.toLocaleString('pt-BR'))
const filtroPaginas = () => ({ de: pag.periodo[0], ate: pag.periodo[1], deptId: pag.deptId })
const carregarPaginas = async () => {
  pag.loading = true
  try {
    pag.dados = await Inv.getPaginasImpressoras(filtroPaginas())
  } finally {
    pag.loading = false
  }
}
const exportarPaginas = async () =>
  download.excel(await Inv.exportarPaginasImpressoras(filtroPaginas()), 'paginas-impressoras.xlsx')
const somarPaginas = ({ columns }: { columns: any[] }) => {
  const meses = pag.dados?.meses || []
  const linhas = pag.dados?.linhas || []
  const soma = (f: (l: Inv.PaginasLinha) => number | null | undefined) => {
    const v = linhas.map(f).filter((x): x is number => x != null)
    return v.length ? numero(v.reduce((a, b) => a + b, 0)) : '—'
  }
  return columns.map((_c, i) => {
    if (i === 0) return 'Total'
    if (i === 1) return ''
    const m = meses[i - 2]
    if (m) return soma((l) => l.meses[m])
    if (i === meses.length + 2) return soma((l) => l.total)
    return ''
  })
}

onMounted(async () => {
  await Promise.all([
    carregar(),
    carregarPaginas(),
    pode ? Inv.getFaixasSnmp().then(mostrarFaixas) : Promise.resolve()
  ])
  depts.value = handleTree(await DeptApi.getSimpleDeptList())
})
</script>
