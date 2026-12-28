<template>
  <ContentWrap>
    <div class="mb-12px flex flex-wrap items-center gap-8px">
      <el-check-tag :checked="!q.alerta" @change="alertar('')"
        >Todos ({{ contagens.todos ?? 0 }})</el-check-tag
      >
      <el-check-tag :checked="q.alerta === 'sem_ramal'" @change="alertar('sem_ramal')">
        Sem número ({{ contagens.sem_ramal ?? 0 }})
      </el-check-tag>
      <el-tooltip
        :content="`Nem a descoberta de rede nem o SNMP viram o telefone nos últimos ${contagens.dias ?? 30} dias: desligado, trocado ou com o MAC errado`"
        placement="top"
      >
        <el-check-tag :checked="q.alerta === 'sem_sinal'" @change="alertar('sem_sinal')">
          Sem sinal na rede ({{ contagens.sem_sinal ?? 0 }})
        </el-check-tag>
      </el-tooltip>
    </div>
    <el-alert
      v-if="contagens.nao_cadastrados"
      :closable="false"
      class="mb-12px"
      show-icon
      type="warning"
    >
      <template #title>
        {{ contagens.nao_cadastrados }}
        {{ contagens.nao_cadastrados === 1 ? 'telefone visto' : 'telefones vistos' }} na rede ainda
        {{ contagens.nao_cadastrados === 1 ? 'não está cadastrado' : 'não estão cadastrados' }}
        (pelo fabricante do MAC).
        <el-link class="ml-4px align-baseline" type="primary" @click="verNaRede"
          >Ver e cadastrar na tela Rede</el-link
        >
      </template>
    </el-alert>
    <el-form :inline="true" class="-mb-15px" label-width="0">
      <el-form-item>
        <el-input
          v-model="q.busca"
          class="!w-300px"
          clearable
          placeholder="Nome, número, IP, MAC, série ou patrimônio"
          @keyup.enter="buscar"
        >
          <template #prefix><Icon icon="ep:search" /></template>
        </el-input>
      </el-form-item>
      <el-form-item>
        <el-select
          v-model="q.deptId"
          class="!w-220px"
          clearable
          filterable
          placeholder="Unidade"
          @change="buscar"
        >
          <el-option v-for="u in unidades" :key="u.id" :label="u.nome" :value="u.deptId" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-select
          v-model="q.situacao"
          class="!w-150px"
          clearable
          placeholder="Situação"
          @change="buscar"
        >
          <el-option
            v-for="s in SITUACOES_ATIVO"
            :key="s.valor"
            :label="s.rotulo"
            :value="s.valor"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button @click="buscar"><Icon class="mr-5px" icon="ep:search" /> Buscar</el-button>
        <el-button :loading="loading" @click="carregar">
          <Icon class="mr-5px" icon="ep:refresh" /> Atualizar
        </el-button>
        <el-tooltip
          content="De onde o CTI lê o número (ramal) e o nº de série de cada modelo de telefone"
          placement="top"
        >
          <el-button @click="oidsRef?.abrir()">
            <Icon class="mr-5px" icon="ep:cpu" /> OIDs por modelo
          </el-button>
        </el-tooltip>
        <el-button @click="inconsistenciasRef?.abrir()">
          <Icon class="mr-5px" icon="ep:warning" /> Inconsistências
        </el-button>
        <el-button
          v-hasRole="['super_admin']"
          v-hasPermi="['inventario:ativo:query']"
          :loading="exportando"
          @click="exportar"
        >
          <Icon class="mr-5px" icon="ep:download" /> Excel
        </el-button>
        <el-tooltip
          content="A planilha exportada daqui (dica: exporte só os Sem número) ou a da central, com as colunas MAC e Número (ou Ramal): atualiza pelo ID ou pelo MAC e cadastra os MACs novos"
          placement="top"
        >
          <el-button v-if="pode" v-hasRole="['super_admin']" plain @click="importador?.abrir()">
            <Icon class="mr-5px" icon="ep:upload" /> Importar
          </el-button>
        </el-tooltip>
        <el-button v-if="pode" plain type="primary" @click="abrirNovo">
          <Icon class="mr-5px" icon="ep:plus" /> Cadastrar telefone
        </el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>

  <ContentWrap>
    <el-table
      v-loading="loading"
      :data="lista"
      :default-sort="{ prop: 'nome', order: 'ascending' }"
      class="cursor-pointer"
      @row-click="(r) => fichaRef?.abrir(r.id)"
      @sort-change="ordenar"
    >
      <el-table-column label="Nome" min-width="180" prop="nome" sortable="custom">
        <template #default="{ row }">
          <Icon class="mr-6px align-middle" icon="ep:phone" />
          <span class="font-medium">{{ row.nome }}</span>
          <div v-if="row.patrimonio" class="text-12px text-[var(--el-text-color-secondary)]">
            Patrimônio {{ row.patrimonio }}
          </div>
        </template>
      </el-table-column>
      <el-table-column label="Número (ramal)" min-width="170" prop="ramal" sortable="custom">
        <template #default="{ row }">
          <template v-if="row.ramal">
            <b>{{ row.ramal }}</b>
            <el-tooltip
              :content="
                row.ramalOrigem === 'snmp'
                  ? 'Lido do próprio aparelho, pelo OID do modelo'
                  : 'Digitado ou da planilha: o CTI usa para aprender o OID do modelo'
              "
              placement="top"
            >
              <Icon
                class="ml-4px align-middle"
                :class="
                  row.ramalOrigem === 'snmp'
                    ? 'text-[var(--el-color-success)]'
                    : 'text-[var(--el-text-color-placeholder)]'
                "
                :icon="row.ramalOrigem === 'snmp' ? 'ep:connection' : 'ep:edit-pen'"
                :size="12"
              />
            </el-tooltip>
            <el-tooltip
              v-if="row.ramalNome"
              content="Na lista Ramais e telefones"
              placement="top"
            >
              <div class="truncate text-12px text-[var(--el-text-color-secondary)]">
                {{ row.ramalNome }}
              </div>
            </el-tooltip>
          </template>
          <span v-else class="text-[var(--el-text-color-placeholder)]">—</span>
        </template>
      </el-table-column>
      <el-table-column label="MAC" prop="mac" sortable="custom" width="160">
        <template #default="{ row }"
          ><span class="font-mono text-12px">{{ row.mac || '—' }}</span></template
        >
      </el-table-column>
      <el-table-column
        label="Fabricante"
        min-width="120"
        prop="fabricante"
        show-overflow-tooltip
        sortable="custom"
      >
        <template #default="{ row }">{{ row.fabricante || '—' }}</template>
      </el-table-column>
      <el-table-column
        label="Modelo"
        min-width="120"
        prop="modelo"
        show-overflow-tooltip
        sortable="custom"
      >
        <template #default="{ row }">{{ row.modelo || '—' }}</template>
      </el-table-column>
      <el-table-column
        label="Nº de série"
        min-width="130"
        prop="serie"
        show-overflow-tooltip
        sortable="custom"
      >
        <template #default="{ row }">{{ row.numeroSerie || '—' }}</template>
      </el-table-column>
      <el-table-column label="IP" prop="ip" sortable="custom" width="125">
        <template #default="{ row }">{{ row.ip || '—' }}</template>
      </el-table-column>
      <el-table-column
        label="Unidade"
        min-width="150"
        prop="unidade"
        show-overflow-tooltip
        sortable="custom"
      >
        <template #default="{ row }">{{ row.deptNome || '—' }}</template>
      </el-table-column>
      <el-table-column label="Switch / porta" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">
          <template v-if="row.switchNome"
            >{{ row.switchNome }}
            <span class="text-12px text-[var(--el-text-color-secondary)]"
              >· {{ row.switchPorta }}</span
            ></template
          >
          <span v-else class="text-[var(--el-text-color-placeholder)]">—</span>
        </template>
      </el-table-column>
      <el-table-column label="Visto na rede" prop="visto" sortable="custom" width="150">
        <template #default="{ row }">
          <el-tooltip
            :content="
              row.semSinal
                ? `Sem sinal há mais de ${contagens.dias ?? 30} dias (descoberta de rede e SNMP)`
                : 'Última vez que a descoberta de rede viu o MAC'
            "
            placement="top"
          >
            <span :class="row.semSinal ? 'text-[var(--el-color-warning)]' : ''">
              <Icon v-if="row.semSinal" class="mr-2px align-middle" icon="ep:warning" />{{
                row.vistoNaRede ? quando(row.vistoNaRede) : 'nunca'
              }}
            </span>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column label="Situação" prop="situacao" sortable="custom" width="125">
        <template #default="{ row }">
          <el-tag :type="cor(SITUACOES_ATIVO, row.situacao)" disable-transitions size="small">{{
            rotulo(SITUACOES_ATIVO, row.situacao)
          }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column v-if="pode" align="center" fixed="right" width="60">
        <template #default="{ row }">
          <el-tooltip content="Editar número, patrimônio, unidade..." placement="top">
            <el-button link type="primary" @click.stop="abrirEdicao(row)">
              <Icon icon="ep:edit" />
            </el-button>
          </el-tooltip>
        </template>
      </el-table-column>
    </el-table>
    <Pagination
      v-model:limit="q.pageSize"
      v-model:page="q.pageNo"
      :total="total"
      @pagination="carregar"
    />
    <div class="mt-6px text-12px text-[var(--el-text-color-secondary)]">
      Os telefones entram sozinhos pela descoberta de rede (pelo fabricante do MAC) e pelo SNMP. O
      número completo vem do próprio aparelho quando o CTI conhece o OID do modelo: para ele
      aprender, basta preencher (ou importar) o ramal ou o número de um telefone de cada modelo. Clique na linha para ver a
      ficha completa, com o gateway de rede.
    </div>
  </ContentWrap>

  <Dialog v-model="form.visivel" :title="form.novo ? 'Cadastrar telefone' : 'Editar telefone'" width="680px">
    <el-alert
      v-if="!form.novo && !form.manual"
      :closable="false"
      class="mb-12px"
      show-icon
      type="info"
    >
      <template #title>
        Nome, fabricante, IP e MAC vêm do SNMP. Número, modelo, série e firmware podem ser digitados:
        num telefone de cada modelo, ensinam ao CTI onde o aparelho guarda esse dado, e ele preenche
        os outros na próxima varredura.
      </template>
    </el-alert>
    <el-form ref="formRef" :model="form.dados" :rules="regras" label-width="100px">
      <el-row :gutter="12">
        <!-- Ramal primeiro: é o que a equipe mais preenche; nome, MAC e o resto só no telefone sem SNMP -->
        <el-col v-if="form.novo || form.manual" :span="12">
          <el-form-item label="Nome" prop="nome"
            ><el-input v-model="form.dados.nome" maxlength="255" placeholder="Ex.: Recepção UBS"
          /></el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="Número"
            ><el-input
              v-model="form.dados.ramal"
              maxlength="20"
              placeholder="Ex.: (16) 3301-2031 ou 2031"
            />
            <div
              v-if="form.original?.ramalOrigem === 'snmp'"
              class="text-12px leading-16px text-[var(--el-text-color-secondary)]"
            >
              Lido do aparelho: a próxima varredura troca pelo que o telefone informar.
            </div></el-form-item
          >
        </el-col>
        <el-col v-if="form.novo || form.manual" :span="12">
          <el-form-item label="MAC" prop="mac"
            ><el-input v-model="form.dados.mac" maxlength="17" placeholder="00:1B:4F:12:34:56"
          /></el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="Patrimônio"
            ><el-input v-model="form.dados.patrimonio" maxlength="100"
          /></el-form-item>
        </el-col>
        <el-col v-if="form.novo || form.manual" :span="12">
          <el-form-item label="Fabricante"
            ><el-input v-model="form.dados.fabricante" maxlength="255"
          /></el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="Modelo"
            ><el-input v-model="form.dados.modelo" maxlength="255" placeholder="Ex.: 9608G ou J139"
          /></el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="Nº de série"
            ><el-input
              v-model="form.dados.numeroSerie"
              maxlength="100"
              placeholder="O da etiqueta do aparelho"
          /></el-form-item>
        </el-col>
        <el-col v-if="!form.novo" :span="12">
          <el-form-item label="Firmware"
            ><el-input
              v-model="form.dados.firmware"
              maxlength="100"
              placeholder="O da tela de informações"
          /></el-form-item>
        </el-col>
        <el-col v-if="form.novo || form.manual" :span="12">
          <el-form-item label="IP"
            ><el-input v-model="form.dados.ip" maxlength="64"
          /></el-form-item>
        </el-col>
        <el-col v-if="!form.novo" :span="12">
          <el-form-item label="Situação">
            <el-select v-model="form.dados.situacao" class="w-full">
              <el-option
                v-for="s in SITUACOES_ATIVO"
                :key="s.valor"
                :label="s.rotulo"
                :value="s.valor"
              />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="Unidade">
            <el-select
              v-model="form.dados.deptId"
              class="w-full"
              clearable
              filterable
              placeholder="A da faixa de IP"
            >
              <el-option v-for="u in unidades" :key="u.id" :label="u.nome" :value="u.deptId" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="24">
          <el-form-item label="Observação"
            ><el-input v-model="form.dados.observacao" :rows="2" type="textarea"
          /></el-form-item>
        </el-col>
      </el-row>
    </el-form>
    <template #footer>
      <el-button :loading="salvando" type="primary" @click="salvar">Salvar</el-button>
      <el-button @click="form.visivel = false">Cancelar</el-button>
    </template>
  </Dialog>

  <FichaAtivo ref="fichaRef" @editar="abrirEdicao" />

  <OidsModelo ref="oidsRef" @alterado="carregar" />

  <InconsistenciasInventario ref="inconsistenciasRef" tipo="telefone" @corrigido="carregar" />

  <ImportarPlanilha
    ref="importador"
    :analisar="Inv.analisarImportacaoTelefones"
    :aplicar="Inv.importarTelefones"
    desativar
    nome-plural="telefones"
    nome-singular="telefone"
    @importado="carregar"
  />
</template>

<script lang="ts" setup>
import * as Inv from '@/api/inventario'
import { SITUACOES_ATIVO, cor, rotulo } from '@/api/inventario'
import ImportarPlanilha from '@/components/ImportarPlanilha/index.vue'
import FichaAtivo from '../ativo/FichaAtivo.vue'
import InconsistenciasInventario from '../ativo/InconsistenciasInventario.vue'
import OidsModelo from './OidsModelo.vue'
import download from '@/utils/download'
import { formatDate } from '@/utils/formatTime'
import { checkPermi } from '@/utils/permission'

defineOptions({ name: 'InventarioTelefone' })
const message = useMessage()
const router = useRouter()
const pode = checkPermi(['inventario:ativo:update'])
const regras = {
  nome: [{ required: true, message: 'Informe o nome', trigger: 'blur' }]
}

const loading = ref(true)
const lista = ref<Inv.Ativo[]>([])
const total = ref(0)
const unidades = ref<Inv.UnidadeAtivo[]>([])
const importador = ref<InstanceType<typeof ImportarPlanilha>>()
const q = reactive({
  pageNo: 1,
  pageSize: 20,
  busca: '',
  situacao: undefined as string | undefined,
  deptId: undefined as number | undefined,
  /** sem_ramal | sem_sinal */
  alerta: '',
  ordem: 'nome',
  direcao: 'asc'
})
const contagens = ref<Partial<Inv.ContagensTelefones>>({})

const quando = (d?: string) =>
  d ? new Date(d).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' }) : '—'
const alertar = (v: string) => {
  q.alerta = v
  buscar()
}
const verNaRede = () => router.push({ path: '/inventario/rede', query: { tipoSugerido: 'telefone' } })

const filtros = () => {
  const p: any = { ...q }
  for (const k of Object.keys(p)) {
    if (p[k] === '' || p[k] === null || p[k] === undefined) delete p[k]
  }
  return p
}
const carregar = async () => {
  loading.value = true
  try {
    const [r, c] = await Promise.all([Inv.getTelefones(filtros()), Inv.getContagensTelefones()])
    lista.value = r.list
    total.value = r.total
    contagens.value = c
  } finally {
    loading.value = false
  }
}
const buscar = () => {
  q.pageNo = 1
  carregar()
}
const ordenar = ({ prop, order }: { prop: string; order: 'ascending' | 'descending' | null }) => {
  q.ordem = order ? prop : 'nome'
  q.direcao = order === 'descending' ? 'desc' : 'asc'
  buscar()
}

const exportando = ref(false)
const exportar = async () => {
  exportando.value = true
  try {
    download.excel(
      await Inv.exportarTelefones(filtros()),
      `telefones-${formatDate(new Date(), 'YYYY-MM-DD')}.xlsx`
    )
  } finally {
    exportando.value = false
  }
}

/** A ficha abre aqui mesmo, por cima da lista (é a mesma da tela Ativos) */
const fichaRef = ref<InstanceType<typeof FichaAtivo>>()
const inconsistenciasRef = ref<InstanceType<typeof InconsistenciasInventario>>()
const oidsRef = ref<InstanceType<typeof OidsModelo>>()

// cadastro e edição
const formRef = ref()
const salvando = ref(false)
const form = reactive({
  visivel: false,
  novo: false,
  manual: false,
  original: undefined as Inv.Ativo | undefined,
  dados: {} as any
})
const abrirNovo = () => {
  form.novo = true
  form.manual = true
  form.original = undefined
  form.dados = { nome: '', tipo: 'telefone', mac: '', ramal: '' }
  form.visivel = true
}
const abrirEdicao = (x: Inv.Ativo) => {
  form.novo = false
  form.manual = x.origem === 'manual'
  form.original = x
  form.dados = {
    id: x.id,
    nome: x.nome,
    fabricante: x.fabricante,
    modelo: x.modelo,
    numeroSerie: x.numeroSerie ?? '',
    firmware: x.firmware ?? '',
    ip: x.ip,
    mac: x.mac ?? '',
    ramal: x.ramal ?? '',
    patrimonio: x.patrimonio ?? '',
    situacao: x.situacao,
    deptId: x.deptId,
    observacao: x.observacao ?? ''
  }
  form.visivel = true
}
const salvar = async () => {
  await formRef.value.validate()
  salvando.value = true
  try {
    let id: number
    if (form.novo) {
      id = await Inv.criarAtivo(form.dados)
      message.success('Telefone cadastrado')
    } else {
      const d = { ...form.dados }
      if (!form.manual) {
        // modelo, série e firmware ficam: digitados num aparelho, ensinam o OID do modelo ao CTI
        for (const k of ['nome', 'fabricante', 'ip', 'mac']) delete d[k]
      }
      if (d.deptId === form.original?.deptId) delete d.deptId
      await Inv.atualizarAtivo(d)
      id = d.id
      message.success('Telefone atualizado')
    }
    form.visivel = false
    await carregar()
    // editado pela ficha: ela mostra o que mudou
    await fichaRef.value?.recarregar(id)
  } finally {
    salvando.value = false
  }
}

onMounted(async () => {
  Inv.getUnidadesAtivo().then((u) => (unidades.value = u))
  await carregar()
})
</script>
