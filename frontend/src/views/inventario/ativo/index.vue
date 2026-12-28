<template>
  <ContentWrap>
    <div class="mb-12px flex flex-wrap items-center gap-8px">
      <el-check-tag :checked="!q.alerta" @change="alertar('')"
        >Todos ({{ contagens.todos ?? 0 }})</el-check-tag
      >
      <el-check-tag :checked="q.alerta === 'sem_suporte'" @change="alertar('sem_suporte')">
        Sistema sem suporte ({{ contagens.sem_suporte ?? 0 }})
      </el-check-tag>
      <el-check-tag :checked="q.alerta === 'antivirus'" @change="alertar('antivirus')">
        Antivírus com problema ({{ contagens.antivirus ?? 0 }})
      </el-check-tag>
      <el-check-tag :checked="q.alerta === 'sem_contato'" @change="alertar('sem_contato')">
        Sem comunicação ({{ contagens.sem_contato ?? 0 }})
      </el-check-tag>
      <span class="flex-1"></span>
      <el-dropdown trigger="click" @command="relatorio">
        <el-button>
          <Icon class="mr-5px" icon="ep:data-analysis" /> Relatórios
          <Icon class="ml-4px" icon="ep:arrow-down" />
        </el-button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="painel">
              <Icon class="mr-5px" icon="ep:office-building" /> Painel da unidade
            </el-dropdown-item>
            <el-dropdown-item command="renovacao">
              <Icon class="mr-5px" icon="ep:refresh-right" /> Plano de renovação
            </el-dropdown-item>
            <el-dropdown-item command="movimentacoes">
              <Icon class="mr-5px" icon="ep:switch" /> Movimentações entre unidades
            </el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
      <el-button @click="inconsistenciasRef.abrir()">
        <Icon class="mr-5px" icon="ep:warning" /> Inconsistências
      </el-button>
      <el-button :loading="loading" @click="carregar">
        <Icon class="mr-5px" icon="ep:refresh" /> Atualizar
      </el-button>
    </div>
    <el-form :inline="true" class="-mb-15px" label-width="0">
      <el-form-item>
        <el-input
          v-model="q.busca"
          class="!w-280px"
          clearable
          placeholder="Nome, patrimônio, série, IP, MAC ou usuário"
          @keyup.enter="buscar"
        >
          <template #prefix><Icon icon="ep:search" /></template>
        </el-input>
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
        <el-button @click="buscar"><Icon class="mr-5px" icon="ep:search" /> Buscar</el-button>
        <el-button
          v-hasRole="['super_admin']"
          v-hasPermi="['inventario:ativo:exportar']"
          :loading="exportando"
          @click="exportarExcel"
        >
          <Icon class="mr-5px" icon="ep:download" /> Excel
        </el-button>
        <el-tooltip
          content="Relatório de equipamentos da unidade escolhida no filtro, com espaço para a conferência"
          placement="top"
        >
          <el-button
            v-hasPermi="['inventario:ativo:query']"
            :loading="gerandoPdf"
            @click="exportarPdf"
          >
            <Icon class="mr-5px" icon="ep:document" /> PDF
          </el-button>
        </el-tooltip>
        <el-button v-if="pode" plain type="primary" @click="abrirNovo">
          <Icon class="mr-5px" icon="ep:plus" /> Cadastrar sem agente
        </el-button>
      </el-form-item>
    </el-form>
    <el-form :inline="true" class="mt-10px -mb-15px" label-width="0">
      <el-form-item>
        <el-select
          v-model="q.sistema"
          class="!w-260px"
          clearable
          filterable
          placeholder="Sistema operacional"
          @change="buscar"
        >
          <el-option
            v-for="o in opcoes.sistemas"
            :key="o.valor"
            :label="`${o.valor} (${o.total})`"
            :value="o.valor"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-select
          v-model="q.fabricante"
          class="!w-190px"
          clearable
          filterable
          placeholder="Fabricante"
          @change="buscar"
        >
          <el-option
            v-for="o in opcoes.fabricantes"
            :key="o.valor"
            :label="`${o.valor} (${o.total})`"
            :value="o.valor"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-select
          v-model="q.modelo"
          class="!w-200px"
          clearable
          filterable
          placeholder="Modelo"
          @change="buscar"
        >
          <el-option
            v-for="o in opcoes.modelos"
            :key="o.valor"
            :label="`${o.valor} (${o.total})`"
            :value="o.valor"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-select
          v-model="q.tag"
          class="!w-170px"
          clearable
          filterable
          placeholder="TAG"
          @change="buscar"
        >
          <el-option
            v-for="o in opcoes.tags"
            :key="o.valor"
            :label="`${o.valor} (${o.total})`"
            :value="o.valor"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-select
          v-model="q.antivirus"
          class="!w-160px"
          clearable
          placeholder="Antivírus"
          @change="buscar"
        >
          <el-option v-for="av in ANTIVIRUS" :key="av.valor" :label="av.rotulo" :value="av.valor" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-select
          v-model="q.discoTipo"
          class="!w-190px"
          clearable
          placeholder="Tipo de disco"
          @change="buscar"
        >
          <el-option v-for="d in DISCOS" :key="d.valor" :label="d.rotulo" :value="d.valor" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-select
          v-model="q.origem"
          class="!w-170px"
          clearable
          placeholder="Origem"
          @change="buscar"
        >
          <el-option v-for="(r, v) in ORIGENS" :key="v" :label="r" :value="v" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <span class="mr-6px text-13px">Memória</span>
        <el-input-number
          v-model="q.memoriaMinGb"
          :min="0"
          class="!w-110px"
          controls-position="right"
          placeholder="de (GB)"
          @change="buscar"
        />
        <span class="mx-4px">a</span>
        <el-input-number
          v-model="q.memoriaMaxGb"
          :min="0"
          class="!w-110px"
          controls-position="right"
          placeholder="até (GB)"
          @change="buscar"
        />
      </el-form-item>
      <el-form-item>
        <el-button v-if="filtrosExtras" link type="primary" @click="limparExtras">
          <Icon class="mr-4px" icon="ep:close" /> Limpar filtros ({{ filtrosExtras }})
        </el-button>
      </el-form-item>
    </el-form>
    <div v-if="q.softwareId || q.tipo" class="mt-10px flex flex-wrap gap-6px">
      <el-tag v-if="q.tipo" closable disable-transitions @close="limparTipo"
        >Só
        {{
          q.tipo === 'computador' ? 'computadores (desktop e notebook)' : rotulo(TIPOS_ATIVO, q.tipo)
        }}</el-tag
      >
      <el-tag v-if="q.softwareId" closable disable-transitions @close="limparSoftware"
        >Com o software: {{ route.query.software || '#' + q.softwareId }}</el-tag
      >
    </div>
  </ContentWrap>

  <ContentWrap>
    <el-table
      v-loading="loading"
      :data="lista"
      :default-sort="{ prop: 'nome', order: 'ascending' }"
      class="cursor-pointer"
      @row-click="(r) => abrir(r.id)"
      @sort-change="ordenar"
    >
      <el-table-column label="Nome" min-width="190" prop="nome" sortable="custom">
        <template #default="{ row }">
          <Icon :icon="icone(row.tipo)" class="mr-6px align-middle" />
          <span class="font-medium">{{ row.nome }}</span>
          <div v-if="row.patrimonio" class="text-12px text-[var(--el-text-color-secondary)]">
            Patrimônio {{ row.patrimonio }}
          </div>
        </template>
      </el-table-column>
      <el-table-column label="Disco" min-width="135" prop="disco" sortable="custom">
        <template #default="{ row }">
          <template v-if="row.discoTotalMb || row.discoTipo">
            <el-tag
              v-if="row.discoTipo"
              :type="cor(DISCOS, row.discoTipo)"
              class="mr-4px"
              disable-transitions
              size="small"
              >{{ rotulo(DISCOS, row.discoTipo) }}</el-tag
            >
            <span v-if="row.discoTotalMb">{{ gb(row.discoTotalMb) }}</span>
          </template>
          <span v-else>—</span>
        </template>
      </el-table-column>
      <el-table-column
        label="Sistema"
        min-width="200"
        prop="sistema"
        show-overflow-tooltip
        sortable="custom"
      >
        <template #default="{ row }">
          {{ row.soNome || '—' }}
          <el-tag
            v-if="row.soSemSuporte"
            class="ml-4px"
            disable-transitions
            size="small"
            type="danger"
            >sem suporte</el-tag
          >
        </template>
      </el-table-column>
      <el-table-column
        label="Usuário"
        min-width="150"
        prop="usuario"
        show-overflow-tooltip
        sortable="custom"
      >
        <template #default="{ row }">{{ row.usuarioNome || row.usuarioLogin || '—' }}</template>
      </el-table-column>
      <el-table-column
        label="Unidade"
        min-width="150"
        prop="unidade"
        show-overflow-tooltip
        sortable="custom"
      >
        <template #default="{ row }">
          <template v-if="row.deptNome">{{ row.deptNome }}</template>
          <el-tooltip
            v-else
            :content="row.deptId ? 'O setor do ativo não fica dentro de nenhuma unidade' : 'Nenhum IP da máquina cai numa faixa de unidade'"
            placement="top"
          >
            <span class="text-[var(--el-text-color-placeholder)]">—</span>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column label="IP" prop="ip" sortable="custom" width="140">
        <template #default="{ row }">
          {{ row.ip || '—' }}
          <el-tooltip v-if="outrosIps(row).length" :content="'Outros IPs: ' + outrosIps(row).join(', ')">
            <el-tag class="ml-2px" disable-transitions size="small" type="info"
              >+{{ outrosIps(row).length }}</el-tag
            >
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column label="Memória" prop="memoria" sortable="custom" width="105">
        <template #default="{ row }">{{ gb(row.memoriaMb) }}</template>
      </el-table-column>
      <el-table-column label="Antivírus" prop="antivirus" sortable="custom" width="125">
        <template #default="{ row }">
          <el-tag
            v-if="AGENTES.includes(row.origem)"
            :type="cor(ANTIVIRUS, row.antivirus)"
            disable-transitions
            size="small"
            >{{ rotulo(ANTIVIRUS, row.antivirus) }}</el-tag
          >
          <span v-else>—</span>
        </template>
      </el-table-column>
      <el-table-column label="Último contato" prop="contato" sortable="custom" width="150">
        <template #default="{ row }">
          <span :class="row.semContato ? 'text-[var(--el-color-danger)]' : ''">{{
            quando(row.ultimoContato)
          }}</span>
        </template>
      </el-table-column>
      <el-table-column label="Situação" prop="situacao" sortable="custom" width="115">
        <template #default="{ row }">
          <el-tag :type="cor(SITUACOES_ATIVO, row.situacao)" disable-transitions size="small">{{
            rotulo(SITUACOES_ATIVO, row.situacao)
          }}</el-tag>
        </template>
      </el-table-column>
    </el-table>
    <Pagination
      v-model:limit="q.pageSize"
      v-model:page="q.pageNo"
      :total="total"
      @pagination="carregar"
    />
  </ContentWrap>

  <FichaAtivo ref="fichaRef" @editar="abrirEdicao" />

  <!-- edição / cadastro -->
  <Dialog
    v-model="form.visivel"
    :title="form.novo ? 'Cadastrar ativo' : 'Editar ativo'"
    width="720px"
  >
    <el-alert
      v-if="!form.novo && !form.manual"
      :closable="false"
      class="mb-12px"
      show-icon
      title="Nome, peças, sistema e usuário vêm do agente de inventário e são atualizados por ele."
      type="info"
    />
    <el-form ref="formRef" :model="form.dados" :rules="regras" label-width="120px">
      <el-row :gutter="12">
        <template v-if="form.novo || form.manual">
          <el-col :span="12">
            <el-form-item label="Nome" prop="nome"
              ><el-input v-model="form.dados.nome" maxlength="255"
            /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="Tipo" prop="tipo">
              <el-select v-model="form.dados.tipo" class="w-full">
                <el-option
                  v-for="t in TIPOS_ATIVO"
                  :key="t.valor"
                  :label="t.rotulo"
                  :value="t.valor"
                />
              </el-select>
            </el-form-item>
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
            <el-form-item label="Número de série"
              ><el-input v-model="form.dados.numeroSerie" maxlength="100"
            /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="IP"
              ><el-input v-model="form.dados.ip" maxlength="64"
            /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="MAC"
              ><el-input v-model="form.dados.mac" maxlength="17" placeholder="00:1B:4F:12:34:56"
            /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="Usuário">
              <UsuarioSelect v-model="form.dados.usuarioId" class="w-full" clearable filterable />
            </el-form-item>
          </el-col>
        </template>
        <el-col :span="12">
          <el-form-item label="Patrimônio"
            ><el-input v-model="form.dados.patrimonio" maxlength="100"
          /></el-form-item>
        </el-col>
        <el-col v-if="form.dados.tipo === 'telefone' || form.dados.ramal" :span="12">
          <el-form-item label="Ramal"
            ><el-input v-model="form.dados.ramal" maxlength="20"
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
              :disabled="form.dados.deptAutomatico"
              class="w-full"
              clearable
              filterable
              placeholder="A da faixa de IP"
            >
              <el-option v-for="u in opcoesUnidade" :key="u.deptId" :label="u.nome" :value="u.deptId" />
            </el-select>
            <el-checkbox
              v-if="!form.novo && form.deptManual"
              v-model="form.dados.deptAutomatico"
              class="mt-4px"
              >Voltar a seguir a faixa de IP</el-checkbox
            >
          </el-form-item>
        </el-col>
        <el-col :span="24">
          <el-form-item label="Observação"
            ><el-input v-model="form.dados.observacao" :rows="3" type="textarea"
          /></el-form-item>
        </el-col>
      </el-row>
    </el-form>
    <template #footer>
      <el-button type="primary" @click="salvar">Salvar</el-button>
      <el-button @click="form.visivel = false">Cancelar</el-button>
    </template>
  </Dialog>
  <InconsistenciasInventario ref="inconsistenciasRef" @corrigido="carregar" />
  <PainelUnidade
    ref="painelRef"
    @filtrar="filtrarDoPainel"
    @movimentacoes="(u) => movimentacoesRef?.abrir(u)"
    @renovacao="(d) => renovacaoRef?.abrir(d)"
  />
  <RenovacaoInventario ref="renovacaoRef" @abrir="abrir" />
  <MovimentacoesInventario ref="movimentacoesRef" @abrir="abrir" />
</template>

<script lang="ts" setup>
import InconsistenciasInventario from './InconsistenciasInventario.vue'
import MovimentacoesInventario from './MovimentacoesInventario.vue'
import PainelUnidade from './PainelUnidade.vue'
import RenovacaoInventario from './RenovacaoInventario.vue'
import UsuarioSelect from '@/components/UsuarioSelect/index.vue'
import FichaAtivo from './FichaAtivo.vue'
import * as Inv from '@/api/inventario'
import {
  ANTIVIRUS,
  DISCOS,
  ORIGENS,
  SITUACOES_ATIVO,
  TIPOS_ATIVO,
  cor,
  gb,
  rotulo
} from '@/api/inventario'
import download from '@/utils/download'
import { formatDate } from '@/utils/formatTime'
import { checkPermi } from '@/utils/permission'

defineOptions({ name: 'InventarioAtivo' })
/** Origens com agente instalado (antivírus e contato só fazem sentido nelas) */
const AGENTES = ['ocs', 'glpi_agent']
const message = useMessage()
const route = useRoute()
const router = useRouter()
const pode = checkPermi(['inventario:ativo:update'])
const regras = {
  nome: [{ required: true, message: 'Informe o nome', trigger: 'blur' }],
  tipo: [{ required: true, message: 'Escolha o tipo', trigger: 'change' }]
}

const loading = ref(true)
const lista = ref<Inv.Ativo[]>([])
const total = ref(0)
const contagens = ref<Record<string, number>>({})
/** Unidades de Monitoramento → Unidades e endereços; o valor é o departamento da unidade */
const unidades = ref<Inv.UnidadeAtivo[]>([])
/** No cadastro: as unidades e, se o ativo estiver hoje num setor que não é unidade, esse setor (para não sumir) */
const opcoesUnidade = computed(() => {
  const d = form.dados.deptId
  if (!d || unidades.value.some((u) => u.deptId === d)) return unidades.value
  return [{ id: 0, deptId: d, nome: 'Setor atual (não é uma unidade)', ativa: true }, ...unidades.value]
})
const q = reactive({
  pageNo: 1,
  pageSize: 20,
  busca: '',
  tipo: undefined as string | undefined,
  situacao: undefined as string | undefined,
  deptId: undefined as number | undefined,
  alerta: '',
  softwareId: undefined as number | undefined,
  sistema: undefined as string | undefined,
  fabricante: undefined as string | undefined,
  modelo: undefined as string | undefined,
  antivirus: undefined as string | undefined,
  discoTipo: undefined as string | undefined,
  origem: undefined as string | undefined,
  memoriaMinGb: undefined as number | undefined,
  memoriaMaxGb: undefined as number | undefined,
  tag: undefined as string | undefined,
  ordem: 'nome',
  direcao: 'asc'
})
const opcoes = ref<Inv.Opcoes>({ sistemas: [], fabricantes: [], modelos: [], tags: [] })
const EXTRAS = [
  'busca',
  'situacao',
  'deptId',
  'sistema',
  'fabricante',
  'modelo',
  'antivirus',
  'discoTipo',
  'origem',
  'memoriaMinGb',
  'memoriaMaxGb',
  'tag'
] as const
const filtrosExtras = computed(
  () => EXTRAS.filter((k) => q[k] !== undefined && q[k] !== null && q[k] !== '').length
)
const limparExtras = () => {
  for (const k of EXTRAS) (q as any)[k] = undefined
  q.busca = ''
  buscar()
}
const fichaRef = ref<InstanceType<typeof FichaAtivo>>()
const formRef = ref()
const form = reactive({
  visivel: false,
  novo: false,
  manual: false,
  deptManual: false,
  /** O ativo como estava ao abrir a edição */
  original: undefined as Inv.Ativo | undefined,
  dados: {} as any
})

const icone = (tipo: string) => TIPOS_ATIVO.find((t) => t.valor === tipo)?.icone ?? 'ep:box'
const quando = (d?: string) =>
  d ? new Date(d).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' }) : '—'

const inconsistenciasRef = ref()
const outrosIps = (r: Inv.Ativo) => (r.ips || '').split(',').filter((x) => x && x !== r.ip)

const carregar = async () => {
  loading.value = true
  try {
    // telefones e impressoras têm tela própria (Inventário → Telefones / Impressoras); o PDF por unidade continua com eles
    const params: any = { ...q, semTelefones: true }
    for (const k of Object.keys(params)) {
      if (params[k] === '' || params[k] === null || params[k] === undefined) delete params[k]
    }
    const [r, c] = await Promise.all([
      Inv.getAtivos(params),
      Inv.getContagens({ semTelefones: true })
    ])
    lista.value = r.list
    total.value = r.total
    contagens.value = c
  } finally {
    loading.value = false
  }
}
const exportando = ref(false)
const exportarExcel = async () => {
  exportando.value = true
  try {
    download.excel(
      await Inv.exportarAtivos({ ...q, semTelefones: true }),
      `inventario-${formatDate(new Date(), 'YYYY-MM-DD')}.xlsx`
    )
  } finally {
    exportando.value = false
  }
}

const gerandoPdf = ref(false)
const exportarPdf = async () => {
  gerandoPdf.value = true
  try {
    download.pdf(
      await Inv.exportarAtivosPdf(q),
      `equipamentos-${formatDate(new Date(), 'YYYY-MM-DD')}.pdf`
    )
  } finally {
    gerandoPdf.value = false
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
const alertar = (v: string) => {
  q.alerta = v
  buscar()
}
const limparTipo = () => {
  q.tipo = undefined
  if (route.query.tipo) router.replace({ query: { ...route.query, tipo: undefined } })
  buscar()
}
const limparSoftware = () => {
  q.softwareId = undefined
  router.replace({ query: {} })
  buscar()
}

const abrir = (id: number) => fichaRef.value?.abrir(id)

// ---------- relatórios: painel da unidade, plano de renovação e movimentações ----------
const painelRef = ref<InstanceType<typeof PainelUnidade>>()
const renovacaoRef = ref<InstanceType<typeof RenovacaoInventario>>()
const movimentacoesRef = ref<InstanceType<typeof MovimentacoesInventario>>()
/** Os relatórios abrem na unidade do filtro, se houver */
const relatorio = (r: string) => {
  const unidade = unidades.value.find((u) => u.deptId === q.deptId)
  if (r === 'painel') painelRef.value?.abrir(q.deptId)
  else if (r === 'renovacao') renovacaoRef.value?.abrir(q.deptId)
  else movimentacoesRef.value?.abrir(unidade?.nome)
}
/** Clique num número do painel: a lista na unidade, só com aquele filtro */
const filtrarDoPainel = (f: Record<string, string | number>) => {
  q.deptId = Number(f.deptId)
  q.tipo = f.tipo ? String(f.tipo) : undefined
  q.situacao = f.situacao ? String(f.situacao) : undefined
  q.alerta = f.alerta ? String(f.alerta) : ''
  q.discoTipo = f.discoTipo ? String(f.discoTipo) : undefined
  buscar()
}

const carregarListas = async () => {}

const abrirNovo = async () => {
  form.novo = true
  form.manual = true
  form.deptManual = false
  form.original = undefined
  form.dados = { nome: '', tipo: 'impressora' }
  form.visivel = true
  await carregarListas()
}
const abrirEdicao = async (x: Inv.Ativo) => {
  form.novo = false
  form.original = x
  form.manual = x.origem === 'manual'
  form.deptManual = !!x.deptManual
  form.dados = {
    id: x.id,
    nome: x.nome,
    tipo: x.tipo,
    fabricante: x.fabricante,
    modelo: x.modelo,
    numeroSerie: x.numeroSerie,
    ip: x.ip,
    mac: x.mac ?? '',
    ramal: x.ramal ?? '',
    usuarioId: x.usuarioId,
    patrimonio: x.patrimonio ?? '',
    situacao: x.situacao,
    deptId: x.deptId,
    deptAutomatico: false,
    observacao: x.observacao ?? ''
  }
  form.visivel = true
  if (form.manual) await carregarListas()
}
const salvar = async () => {
  await formRef.value.validate()
  let id: number
  if (form.novo) {
    id = await Inv.criarAtivo(form.dados)
    message.success('Ativo cadastrado')
  } else {
    const d = { ...form.dados }
    if (!form.manual) {
      for (const k of ['nome', 'tipo', 'fabricante', 'modelo', 'numeroSerie', 'ip', 'mac', 'usuarioId'])
        delete d[k]
    }
    if (d.deptAutomatico || d.deptId === form.original?.deptId) delete d.deptId
    await Inv.atualizarAtivo(d)
    id = d.id
    message.success('Ativo atualizado')
  }
  form.visivel = false
  await carregar()
  await abrir(id)
}

/** Filtros vindos de outras telas (softwares, agentes); a página fica em cache, então vale também ao voltar */
const aplicarQuery = async () => {
  const telaPropria: Record<string, string> = {
    telefone: '/inventario/telefones',
    impressora: '/inventario/impressoras'
  }
  if (telaPropria[String(route.query.tipo)] && !route.query.id) {
    // telefone e impressora não aparecem aqui: o clique no painel vai para a tela deles
    router.replace({ path: telaPropria[String(route.query.tipo)] })
    return
  }
  q.softwareId = route.query.softwareId ? Number(route.query.softwareId) : undefined
  if (route.query.alerta) q.alerta = String(route.query.alerta)
  // filtros vindos do painel (clique num gráfico)
  const filtros = [
    'tipo',
    'situacao',
    'origem',
    'sistema',
    'fabricante',
    'modelo',
    'antivirus',
    'discoTipo',
    'tag'
  ] as const
  if (filtros.some((k) => route.query[k])) {
    for (const k of filtros) (q as any)[k] = route.query[k] ? String(route.query[k]) : undefined
  }
  // vindo de Unidades e endereços (coluna Computadores em uso): a unidade, com os subsetores
  if (route.query.deptId) q.deptId = Number(route.query.deptId)
  // vindo de Unidades e endereços (botão Painel): abre o painel da unidade
  if (route.query.painel) painelRef.value?.abrir(Number(route.query.painel))
  q.pageNo = 1
  await carregar()
  const id = Number(route.query.id)
  if (id) abrir(id)
}

watch(
  () => route.fullPath,
  () => {
    if (route.name === 'InventarioAtivo' && Object.keys(route.query).length) aplicarQuery()
  }
)

onMounted(async () => {
  unidades.value = await Inv.getUnidadesAtivo()
  Inv.getOpcoes().then((o) => (opcoes.value = o))
  await aplicarQuery()
})
</script>
