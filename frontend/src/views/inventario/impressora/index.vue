<template>
  <ContentWrap>
    <div class="mb-12px flex flex-wrap items-center gap-8px">
      <el-check-tag :checked="!q.alerta" @change="alertar('')"
        >Todas ({{ contagens.todas ?? 0 }})</el-check-tag
      >
      <el-tooltip
        :content="`Algum toner, cilindro ou kit abaixo de ${contagens.limite ?? 10}% (o limite do alerta de suprimento)`"
        placement="top"
      >
        <el-check-tag
          :checked="q.alerta === 'suprimento_baixo'"
          @change="alertar('suprimento_baixo')"
        >
          Suprimento acabando ({{ contagens.suprimento_baixo ?? 0 }})
        </el-check-tag>
      </el-tooltip>
      <el-tooltip
        :content="`O SNMP não lê a impressora há mais de ${contagens.dias ?? 30} dias: desligada, trocada de IP ou fora da rede`"
        placement="top"
      >
        <el-check-tag :checked="q.alerta === 'sem_contato'" @change="alertar('sem_contato')">
          Sem contato ({{ contagens.sem_contato ?? 0 }})
        </el-check-tag>
      </el-tooltip>
    </div>
    <el-form :inline="true" class="-mb-15px" label-width="0">
      <el-form-item>
        <el-input
          v-model="q.busca"
          class="!w-300px"
          clearable
          placeholder="Nome, modelo, IP, MAC, série ou patrimônio"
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
        <el-button v-hasPermi="['inventario:ativo:query']" :loading="exportando" @click="exportar">
          <Icon class="mr-5px" icon="ep:download" /> Excel
        </el-button>
        <el-tooltip
          content="A planilha exportada daqui: atualiza patrimônio, unidade, situação e observação pelo ID"
          placement="top"
        >
          <el-button v-if="pode" plain @click="importador?.abrir()">
            <Icon class="mr-5px" icon="ep:upload" /> Importar
          </el-button>
        </el-tooltip>
        <el-button v-if="pode" plain type="primary" @click="abrirNovo">
          <Icon class="mr-5px" icon="ep:plus" /> Cadastrar impressora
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
          <Icon class="mr-6px align-middle" icon="ep:printer" />
          <span class="font-medium">{{ row.nome }}</span>
          <div v-if="row.patrimonio" class="text-12px text-[var(--el-text-color-secondary)]">
            Patrimônio {{ row.patrimonio }}
          </div>
        </template>
      </el-table-column>
      <el-table-column
        label="Fabricante / modelo"
        min-width="170"
        prop="modelo"
        show-overflow-tooltip
        sortable="custom"
      >
        <template #default="{ row }">
          <span v-if="row.fabricante" class="text-[var(--el-text-color-secondary)]"
            >{{ row.fabricante }}
          </span>
          {{ row.modelo || (row.fabricante ? '' : '—') }}
        </template>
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
      <el-table-column align="right" label="Contador" prop="paginas" sortable="custom" width="115">
        <template #default="{ row }">
          <el-tooltip content="Páginas impressas na vida da impressora (SNMP)" placement="top">
            <span>{{ row.paginas != null ? row.paginas.toLocaleString('pt-BR') : '—' }}</span>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column align="right" label="No mês" width="95">
        <template #default="{ row }">
          <el-tooltip
            content="Desde o dia 1: o contador de agora menos a última leitura do mês passado"
            placement="top"
          >
            <span>{{ row.paginasMes != null ? row.paginasMes.toLocaleString('pt-BR') : '—' }}</span>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column label="Suprimentos" min-width="210" prop="suprimento" sortable="custom">
        <template #default="{ row }">
          <template v-if="row.suprimentos?.length">
            <div
              v-for="(s, i) in row.suprimentos.slice(0, 4)"
              :key="i"
              class="suprimento"
              :title="s.descricao + (s.percentual != null ? ` · ${s.percentual}%` : '')"
            >
              <span class="nome-suprimento">{{ s.descricao }}</span>
              <template v-if="s.percentual != null">
                <el-progress
                  class="barra"
                  :color="corSuprimento(s.percentual)"
                  :percentage="Math.min(100, s.percentual)"
                  :show-text="false"
                  :stroke-width="6"
                />
                <span class="pct" :style="{ color: corSuprimento(s.percentual) }"
                  >{{ s.percentual }}%</span
                >
              </template>
              <span v-else class="pct text-[var(--el-text-color-placeholder)]">—</span>
            </div>
            <div
              v-if="row.suprimentos.length > 4"
              class="text-12px text-[var(--el-text-color-secondary)]"
            >
              + {{ row.suprimentos.length - 4 }} (na ficha)
            </div>
          </template>
          <span v-else class="text-[var(--el-text-color-placeholder)]">—</span>
        </template>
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
      <el-table-column label="Último contato" prop="contato" sortable="custom" width="150">
        <template #default="{ row }">
          <el-tooltip
            :content="
              row.origem === 'manual'
                ? 'Cadastrada à mão: o SNMP ainda não respondeu neste IP'
                : row.semContato
                  ? `O SNMP não lê há mais de ${contagens.dias ?? 30} dias`
                  : 'Última leitura pelo SNMP'
            "
            placement="top"
          >
            <span :class="row.semContato ? 'text-[var(--el-color-warning)]' : ''">
              <Icon v-if="row.semContato" class="mr-2px align-middle" icon="ep:warning" />{{
                row.ultimoContato ? quando(row.ultimoContato) : 'nunca'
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
          <el-tooltip content="Editar patrimônio, unidade, situação..." placement="top">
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
      As impressoras entram sozinhas pela varredura SNMP: nome, modelo, série, contador e
      suprimentos vêm delas. Impressora cadastrada à mão com IP passa a ser lida pelo SNMP na
      próxima varredura. Clique na linha para ver a ficha, com as páginas mês a mês.
    </div>
  </ContentWrap>

  <Dialog
    v-model="form.visivel"
    :title="form.novo ? 'Cadastrar impressora' : 'Editar impressora'"
    width="680px"
  >
    <el-alert
      v-if="!form.novo && !form.manual"
      :closable="false"
      class="mb-12px"
      show-icon
      title="Nome, fabricante, modelo, série e IP vêm do SNMP e são atualizados por ele."
      type="info"
    />
    <el-form ref="formRef" :model="form.dados" :rules="regras" label-width="100px">
      <el-row :gutter="12">
        <template v-if="form.novo || form.manual">
          <el-col :span="12">
            <el-form-item label="Nome" prop="nome"
              ><el-input
                v-model="form.dados.nome"
                maxlength="255"
                placeholder="Ex.: Impressora recepção UBS"
            /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="IP"
              ><el-input v-model="form.dados.ip" maxlength="64" placeholder="Para o SNMP ler"
            /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="Fabricante"
              ><el-input v-model="form.dados.fabricante" maxlength="255"
            /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="Modelo"
              ><el-input v-model="form.dados.modelo" maxlength="255"
            /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="Nº de série"
              ><el-input v-model="form.dados.numeroSerie" maxlength="100"
            /></el-form-item>
          </el-col>
        </template>
        <el-col :span="12">
          <el-form-item label="Patrimônio"
            ><el-input v-model="form.dados.patrimonio" maxlength="100"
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

  <ImportarPlanilha
    ref="importador"
    :analisar="Inv.analisarImportacaoImpressoras"
    :aplicar="Inv.importarImpressoras"
    desativar
    nome-plural="impressoras"
    nome-singular="impressora"
    @importado="carregar"
  />
</template>

<script lang="ts" setup>
import * as Inv from '@/api/inventario'
import { SITUACOES_ATIVO, cor, rotulo } from '@/api/inventario'
import ImportarPlanilha from '@/components/ImportarPlanilha/index.vue'
import FichaAtivo from '../ativo/FichaAtivo.vue'
import download from '@/utils/download'
import { formatDate } from '@/utils/formatTime'
import { checkPermi } from '@/utils/permission'

defineOptions({ name: 'InventarioImpressora' })
const message = useMessage()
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
  /** suprimento_baixo | sem_contato */
  alerta: '',
  ordem: 'nome',
  direcao: 'asc'
})
const contagens = ref<Partial<Inv.ContagensImpressoras>>({})

const quando = (d?: string) =>
  d ? new Date(d).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' }) : '—'
/** Abaixo do limite do alerta: vermelho; até o dobro: amarelo; o resto, verde */
const corSuprimento = (p: number) => {
  const limite = contagens.value.limite ?? 10
  return p < limite
    ? 'var(--el-color-danger)'
    : p < limite * 2
      ? 'var(--el-color-warning)'
      : 'var(--el-color-success)'
}
const alertar = (v: string) => {
  q.alerta = v
  buscar()
}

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
    const [r, c] = await Promise.all([
      Inv.getImpressoras(filtros()),
      Inv.getContagensImpressoras()
    ])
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
      await Inv.exportarImpressoras(filtros()),
      `impressoras-${formatDate(new Date(), 'YYYY-MM-DD')}.xlsx`
    )
  } finally {
    exportando.value = false
  }
}

/** A ficha abre aqui mesmo, por cima da lista (é a mesma da tela Ativos) */
const fichaRef = ref<InstanceType<typeof FichaAtivo>>()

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
  form.dados = { nome: '', tipo: 'impressora', ip: '' }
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
    numeroSerie: x.numeroSerie,
    ip: x.ip,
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
      message.success('Impressora cadastrada')
    } else {
      const d = { ...form.dados }
      if (!form.manual) {
        for (const k of ['nome', 'fabricante', 'modelo', 'numeroSerie', 'ip']) delete d[k]
      }
      if (d.deptId === form.original?.deptId) delete d.deptId
      await Inv.atualizarAtivo(d)
      id = d.id
      message.success('Impressora atualizada')
    }
    form.visivel = false
    await carregar()
    // editada pela ficha: ela mostra o que mudou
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

<style scoped>
.suprimento {
  display: flex;
  font-size: 12px;
  line-height: 18px;
  align-items: center;
  gap: 6px;
}

.nome-suprimento {
  width: 90px;
  overflow: hidden;
  color: var(--el-text-color-regular);
  text-overflow: ellipsis;
  white-space: nowrap;
  flex-shrink: 0;
}

.barra {
  flex: 1;
  min-width: 40px;
}

.pct {
  width: 34px;
  font-weight: 600;
  text-align: right;
  flex-shrink: 0;
}
</style>
