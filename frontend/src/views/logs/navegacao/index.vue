<!-- Logs → Navegação: sites, categorias e bloqueios do Web Filter do FortiGate, por pessoa, máquina e unidade. -->
<template>
  <div class="navegacao">
    <ContentWrap>
      <div class="filtro">
        <el-select v-model="f.periodo" class="!w-180px">
          <el-option v-for="p in Api.PERIODOS" :key="p.valor" :label="p.rotulo" :value="p.valor" />
        </el-select>
        <el-input
          v-model="f.site"
          class="!w-220px"
          clearable
          placeholder="Site ou endereço (ex.: youtube)"
          @keyup.enter="buscar"
        />
        <el-select
          v-model="f.categoria"
          allow-create
          class="!w-220px"
          clearable
          filterable
          placeholder="Categoria"
        >
          <el-option v-for="c in categorias" :key="c" :label="c" :value="c" />
        </el-select>
        <UsuarioSelect v-model="f.usuarioId" class="!w-220px" clearable placeholder="Pessoa" />
        <el-input v-model="f.ip" class="!w-150px" clearable placeholder="IP" @keyup.enter="buscar" />
        <el-select v-model="f.deptId" class="!w-200px" clearable filterable placeholder="Unidade">
          <el-option v-for="u in unidades" :key="u.deptId" :label="u.nome" :value="u.deptId" />
        </el-select>
        <el-checkbox v-model="f.bloqueados">Só bloqueados</el-checkbox>
        <el-select
          v-model="f.semCategorias"
          class="!w-260px"
          clearable
          collapse-tags
          collapse-tags-tooltip
          filterable
          allow-create
          multiple
          placeholder="Ignorar categorias"
        >
          <template #header>
            <el-button link size="small" type="primary" @click="ignorarTrabalho">
              Ignorar as categorias de trabalho
            </el-button>
          </template>
          <el-option v-for="c in opcoesIgnorar" :key="c" :label="c" :value="c" />
        </el-select>
        <el-button type="success" @click="buscar"><Icon class="mr-4px" icon="ep:search" />Buscar</el-button>
        <el-button v-if="filtrando" @click="limpar">Limpar</el-button>
        <div class="flex-1"></div>
        <el-button plain @click="relatorio">
          <Icon class="mr-4px" icon="ep:document" />Relatório PDF
        </el-button>
        <el-button v-hasRole="['super_admin']" :loading="exportando" plain @click="exportar">
          <Icon class="mr-4px" icon="ep:download" />Exportar
        </el-button>
      </div>
      <div class="nota">
        Fonte: log de Web Filter do FortiGate (fluxo Firewall). A pessoa vem do usuário do FortiGate (FSSO) ou, sem ele,
        da máquina que tem hoje aquele IP no inventário; com DHCP o IP pode ter sido de outra máquina na época.
        Consultar uma pessoa ou um IP e exportar ficam registrados na auditoria.
      </div>
    </ContentWrap>

    <div v-if="erro" class="erro"><Icon icon="ep:warning" /> {{ erro }}</div>

    <div v-loading="carregando" class="kpis">
      <div class="kpi">
        <span>Acessos</span><b>{{ Api.numero(resumo?.acessos) }}</b><small>{{ resumo?.periodo }}</small>
      </div>
      <div class="kpi" :class="{ alerta: resumo?.bloqueados }">
        <span>Bloqueados</span><b>{{ Api.numero(resumo?.bloqueados) }}</b>
        <el-button v-if="resumo?.bloqueados && !f.bloqueados" link type="primary" @click="ver({ bloqueados: true })">
          ver só os bloqueados
        </el-button>
      </div>
      <div class="kpi">
        <span>
          Tempo estimado
          <el-tooltip placement="top">
            <template #content>
              <div class="max-w-320px">
                O FortiGate registra cada acesso, não quanto tempo a página ficou aberta. Acessos de uma mesma máquina
                com até {{ resumo?.intervalo ?? f.intervalo }} min entre eles contam como uma sessão, do primeiro ao
                último acesso (+1 min). Programas abertos (Teams, Outlook, atualizações) também geram acessos: use
                "Ignorar categorias" para ver só a navegação fora do trabalho.
              </div>
            </template>
            <Icon class="ml-2px cursor-help" icon="ep:question-filled" :size="12" />
          </el-tooltip>
        </span>
        <b>{{ resumo ? Api.duracao(resumo.minutos) : '—' }}</b>
        <small>
          sessão termina após
          <el-select v-model="f.intervalo" class="intervalo" size="small" @change="buscar">
            <el-option v-for="m in [1, 2, 5, 10, 15, 30]" :key="m" :label="`${m} min`" :value="m" />
          </el-select>
          sem acesso
        </small>
      </div>
      <div class="kpi"><span>Sites diferentes</span><b>{{ Api.numero(resumo?.sites) }}</b></div>
      <div class="kpi"><span>Máquinas (IPs)</span><b>{{ Api.numero(resumo?.ips) }}</b></div>
    </div>

    <div class="tops">
      <ContentWrap>
        <div class="titulo">Sites mais acessados</div>
        <div v-for="s in resumo?.sitesMais" :key="s.valor" class="linha" @click="ver({ site: s.valor })">
          <span class="nome" :title="s.valor">{{ s.valor }}</span>
          <el-tag v-if="s.bloqueados" size="small" type="danger">{{ Api.numero(s.bloqueados) }} bloq.</el-tag>
          <span class="tempo" title="tempo estimado">≈ {{ Api.duracao(s.minutos) }}</span>
          <span class="qtd">{{ Api.numero(s.total) }}</span>
          <i class="barra" :style="{ width: proporcao(s.total, resumo?.sitesMais) }"></i>
        </div>
        <el-empty v-if="resumo && !resumo.sitesMais.length" :image-size="50" description="Nada no período" />
      </ContentWrap>
      <ContentWrap>
        <div class="titulo">Categorias</div>
        <div v-for="c in resumo?.categorias" :key="c.valor" class="linha" @click="ver({ categoria: c.valor })">
          <span class="nome" :title="c.valor">{{ c.valor }}</span>
          <el-tag v-if="c.bloqueados" size="small" type="danger">{{ Api.numero(c.bloqueados) }} bloq.</el-tag>
          <span class="tempo" title="tempo estimado">≈ {{ Api.duracao(c.minutos) }}</span>
          <span class="qtd">{{ Api.numero(c.total) }}</span>
          <i class="barra" :style="{ width: proporcao(c.total, resumo?.categorias) }"></i>
        </div>
        <el-empty v-if="resumo && !resumo.categorias.length" :image-size="50" description="Nada no período" />
      </ContentWrap>
      <ContentWrap>
        <div class="titulo">Quem mais navegou</div>
        <div v-for="q in resumo?.quem" :key="q.quem.ip" class="linha" @click="ver({ ip: q.quem.ip })">
          <span class="nome" :title="descricao(q.quem)">
            {{ q.quem.usuario || q.quem.maquina || q.quem.ip }}
            <small>{{ [q.quem.usuario ? q.quem.maquina : null, q.quem.ip].filter(Boolean).join(' · ') }}</small>
          </span>
          <el-tag v-if="q.bloqueados" size="small" type="danger">{{ Api.numero(q.bloqueados) }} bloq.</el-tag>
          <span class="tempo" title="tempo estimado">≈ {{ Api.duracao(q.minutos) }}</span>
          <span class="qtd">{{ Api.numero(q.total) }}</span>
          <i class="barra" :style="{ width: proporcao(q.total, resumo?.quem) }"></i>
        </div>
        <el-empty v-if="resumo && !resumo.quem.length" :image-size="50" description="Nada no período" />
      </ContentWrap>
    </div>

    <ContentWrap>
      <div class="titulo">
        Acessos
        <small v-if="acessos">{{ acessos.maisQue ? 'mais de ' : '' }}{{ Api.numero(acessos.total) }}</small>
      </div>
      <el-table v-loading="carregandoLista" :data="acessos?.lista ?? []" size="small" stripe>
        <el-table-column label="Data e hora" width="150">
          <template #default="{ row }">{{ quando(row.momento) }}</template>
        </el-table-column>
        <el-table-column label="Pessoa / máquina" min-width="200">
          <template #default="{ row }">
            <div>{{ row.loginFortigate || row.quem?.usuario || '—' }}</div>
            <div class="sub">
              <el-link :underline="false" type="primary" @click="ver({ ip: row.quem?.ip })">{{ row.quem?.ip }}</el-link>
              <span v-if="row.quem?.maquina"> · {{ row.quem.maquina }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="Unidade" min-width="140" show-overflow-tooltip>
          <template #default="{ row }">{{ row.quem?.unidade || '—' }}</template>
        </el-table-column>
        <el-table-column label="Site" min-width="220">
          <template #default="{ row }">
            <el-link :underline="false" @click="ver({ site: row.site })">{{ row.site }}</el-link>
            <div class="sub url" :title="row.url">{{ row.url }}</div>
          </template>
        </el-table-column>
        <el-table-column label="Categoria" min-width="170" show-overflow-tooltip>
          <template #default="{ row }">
            <el-link :underline="false" @click="ver({ categoria: row.categoria })">{{ row.categoria }}</el-link>
          </template>
        </el-table-column>
        <el-table-column label="Resultado" width="100">
          <template #default="{ row }">
            <el-tag :type="row.bloqueado ? 'danger' : 'success'" size="small">
              {{ row.bloqueado ? 'Bloqueado' : 'Liberado' }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
      <Pagination
        v-model:limit="tamanho"
        v-model:page="pagina"
        :total="Math.min(acessos?.total ?? 0, 10000)"
        @pagination="carregarLista"
      />
    </ContentWrap>
    <VisualizarPdf ref="pdfRef" arquivo="Relatorio_Navegacao.pdf" titulo="Relatório de Navegação" />
  </div>
</template>

<script lang="ts" setup>
import * as Api from '@/api/logs'
import UsuarioSelect from '@/components/UsuarioSelect/index.vue'
import download from '@/utils/download'
import VisualizarPdf from '@/components/VisualizarPdf/index.vue'
import { garantirUsuarios } from '@/hooks/web/useUsuarios'
import { quando } from '../contexto'

defineOptions({ name: 'LogsNavegacao' })

const message = useMessage()
const route = useRoute()

const vazio = (): Api.FiltroNavegacao => ({ periodo: '1d', bloqueados: false, intervalo: 5, semCategorias: [] })
const f = reactive<Api.FiltroNavegacao>(vazio())
/** O filtro da última busca (a paginação e o exportar usam esse, não o que está sendo digitado) */
let aplicado: Api.FiltroNavegacao = { ...f }

const resumo = ref<Api.ResumoNavegacao>()
const acessos = ref<Api.AcessosNavegacao>()
const unidades = ref<{ deptId: number; nome: string }[]>([])
const carregando = ref(false)
const carregandoLista = ref(false)
const exportando = ref(false)
const erro = ref('')
const pagina = ref(1)
const tamanho = ref(50)

const categorias = computed(() => {
  const l = (resumo.value?.categorias ?? []).map((c) => c.valor)
  return f.categoria && !l.includes(f.categoria) ? [f.categoria, ...l] : l
})
const filtrando = computed(
  () =>
    !!(
      f.site ||
      f.categoria ||
      f.ip ||
      f.usuarioId ||
      f.deptId ||
      f.bloqueados ||
      f.semCategorias?.length ||
      f.periodo !== '1d'
    )
)
/** As categorias que já apareceram e as de trabalho, para o "Ignorar categorias" */
const opcoesIgnorar = computed(() => [
  ...new Set([...Api.CATEGORIAS_TRABALHO, ...categorias.value, ...(f.semCategorias ?? [])])
])
const ignorarTrabalho = () => {
  f.semCategorias = [...new Set([...(f.semCategorias ?? []), ...Api.CATEGORIAS_TRABALHO])]
}

const limpo = (x: Api.FiltroNavegacao) =>
  Object.fromEntries(
    Object.entries(x).filter(
      ([, v]) => v !== undefined && v !== null && v !== '' && !(Array.isArray(v) && !v.length)
    )
  ) as Api.FiltroNavegacao

const proporcao = (n: number, lista?: { total: number }[]) => {
  const max = Math.max(1, ...(lista ?? []).map((i) => i.total))
  return `${Math.round((n / max) * 100)}%`
}
const descricao = (q: Api.QuemNavegou) =>
  [q.usuario, q.maquina, q.ip, q.unidade].filter(Boolean).join(' · ')

const carregarLista = async () => {
  carregandoLista.value = true
  try {
    acessos.value = await Api.getAcessosNavegacao({ ...aplicado, pagina: pagina.value, tamanho: tamanho.value })
  } finally {
    carregandoLista.value = false
  }
}

const buscar = async () => {
  aplicado = limpo({ ...f })
  pagina.value = 1
  erro.value = ''
  carregando.value = true
  try {
    const [r] = await Promise.all([Api.getResumoNavegacao(aplicado), carregarLista()])
    resumo.value = r
  } catch (e: any) {
    erro.value = e?.msg || e?.message || 'Falha ao consultar'
  } finally {
    carregando.value = false
  }
}

/** Clique num site, categoria ou IP: filtra por ele */
const ver = (x: Partial<Api.FiltroNavegacao>) => {
  if (Object.values(x).every((v) => v === undefined || v === null || v === '')) return
  Object.assign(f, x)
  buscar()
}

const limpar = () => {
  Object.keys(f).forEach((k) => delete (f as any)[k])
  Object.assign(f, vazio())
  buscar()
}

const pdfRef = ref<InstanceType<typeof VisualizarPdf>>()
/** O relatório usa o filtro da última busca (o mesmo dos números da tela) */
const relatorio = () => pdfRef.value?.abrir(() => Api.relatorioNavegacao(aplicado))

const exportar = async () => {
  exportando.value = true
  try {
    download.excel(await Api.exportarNavegacao(aplicado), 'navegacao.xlsx')
    message.success('Planilha gerada (no máximo 50 mil acessos, os mais recentes)')
  } finally {
    exportando.value = false
  }
}

onMounted(async () => {
  // atalhos pela URL: ?usuarioId=, ?ip=, ?site=, ?periodo=
  const q = route.query
  if (q.usuarioId) {
    // o nome antes do número, para o campo Pessoa já abrir com o nome
    await garantirUsuarios([Number(q.usuarioId)])
    f.usuarioId = Number(q.usuarioId)
  }
  if (q.ip) f.ip = String(q.ip)
  if (q.site) f.site = String(q.site)
  if (q.periodo) f.periodo = String(q.periodo)
  Api.getUnidadesNavegacao().then((l) => (unidades.value = l))
  buscar()
})
</script>

<style lang="scss" scoped>
.filtro {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.nota {
  margin-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.erro {
  margin: 8px 0;
  color: var(--el-color-danger);
}

.kpis {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 10px;
  margin-bottom: 12px;
}

.kpi {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 12px 14px;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;

  span {
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }

  b {
    font-size: 22px;
    font-variant-numeric: tabular-nums;
  }

  small {
    font-size: 11px;
    color: var(--el-text-color-secondary);
  }

  .intervalo {
    width: 76px;
    margin: 0 2px;
  }

  &.alerta b {
    color: var(--el-color-danger);
  }

  .el-button {
    align-self: flex-start;
    padding: 0;
    font-size: 12px;
  }
}

.tops {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}

.titulo {
  margin-bottom: 8px;
  font-weight: 600;

  small {
    margin-left: 6px;
    font-weight: 400;
    color: var(--el-text-color-secondary);
  }
}

.linha {
  position: relative;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 5px 6px;
  cursor: pointer;
  border-radius: 4px;

  &:hover {
    background: var(--el-fill-color-light);
  }

  .nome {
    z-index: 1;
    flex: 1;
    min-width: 0;
    overflow: hidden;
    font-size: 13px;
    text-overflow: ellipsis;
    white-space: nowrap;

    small {
      margin-left: 4px;
      color: var(--el-text-color-secondary);
    }
  }

  .tempo {
    z-index: 1;
    font-size: 11px;
    color: var(--el-text-color-secondary);
    white-space: nowrap;
  }

  .qtd {
    z-index: 1;
    font-size: 12px;
    font-variant-numeric: tabular-nums;
  }

  .barra {
    position: absolute;
    bottom: 1px;
    left: 6px;
    height: 2px;
    max-width: calc(100% - 12px);
    background: var(--el-color-primary-light-5);
    border-radius: 1px;
  }
}

.sub {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.url {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

@media (width <= 1100px) {
  .kpis {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .tops {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
