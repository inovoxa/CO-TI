<!-- Softwares desatualizados e sem suporte nos computadores em uso, pelas regras por software (versão mínima, mais
     recente do parque ou sem suporte), e o cadastro dessas regras -->
<template>
  <div class="mb-12px flex flex-wrap items-center gap-8px">
    <el-select
      v-model="q.deptId"
      class="!w-240px"
      clearable
      filterable
      placeholder="Todas as unidades"
      @change="carregar"
    >
      <el-option v-for="u in unidades" :key="u.id" :label="u.nome" :value="u.deptId" />
    </el-select>
    <el-tag v-if="r" disable-transitions type="info">{{ r.computadores }} computadores em uso</el-tag>
    <el-tag v-if="r" :type="r.computadoresComProblema ? 'warning' : 'success'" disable-transitions>
      {{ r.computadoresComProblema }} com algum problema
    </el-tag>
    <el-tag v-if="suspeitos" disable-transitions type="danger">
      {{ suspeitos }} com software suspeito ou não autorizado
    </el-tag>
    <span class="flex-1"></span>
    <el-button :loading="carregando" @click="carregar">
      <Icon class="mr-5px" icon="ep:refresh" /> Atualizar
    </el-button>
    <el-button v-hasRole="['super_admin']" plain @click="baixar">
      <Icon class="mr-4px" icon="ep:download" /> Excel
    </el-button>
    <el-button v-if="pode" plain type="primary" @click="abrirRegra()">
      <Icon class="mr-4px" icon="ep:plus" /> Nova regra
    </el-button>
  </div>

  <div v-loading="carregando" class="regras">
    <div
      v-for="g in regrasOrdenadas"
      :key="g.id"
      :class="['regra', { 'regra--escolhida': q.regraId === g.id, 'regra--desligada': !g.ativo }]"
      @click="escolher(g.id!)"
    >
      <div class="flex items-start gap-6px">
        <span class="flex-1 font-bold">{{ g.nome }}</span>
        <el-tag v-if="!g.ativo" disable-transitions size="small" type="info">desligada</el-tag>
        <el-tag
          v-else
          :type="g.problemas ? (g.tipo === 'sem_suporte' || g.tipo === 'suspeito' ? 'danger' : 'warning') : 'success'"
          disable-transitions
          size="small"
          >{{ g.problemas }}</el-tag
        >
        <el-button v-if="pode" link size="small" type="primary" @click.stop="abrirRegra(g)">
          <Icon icon="ep:edit" />
        </el-button>
      </div>
      <div class="text-12px text-[var(--el-text-color-secondary)]">
        {{ TIPOS_REGRA_SOFTWARE[g.tipo] }}<template v-if="g.tipo === 'recente' && g.referencia">
          : {{ g.referencia }} (tolerância {{ g.tolerancia }})</template
        ><template v-else-if="g.tipo === 'minima'">: {{ g.versaoMinima }}</template>
      </div>
      <div class="text-12px text-[var(--el-text-color-secondary)]">
        {{ g.instalacoes }} computador(es) com o software
      </div>
    </div>
  </div>

  <div class="mb-6px mt-12px flex items-center gap-8px">
    <span class="font-bold">
      {{ regraEscolhida ? regraEscolhida.nome : 'Todos os problemas' }} ({{ r?.problemas ?? 0 }})
    </span>
    <el-link v-if="q.regraId" type="primary" :underline="false" @click="escolher(undefined)"
      >ver todos</el-link
    >
  </div>
  <el-table
    v-loading="carregando"
    :data="r?.itens ?? []"
    class="cursor-pointer"
    max-height="520"
    size="small"
    @row-click="(i) => fichaRef?.abrir(i.ativoId)"
  >
    <el-table-column label="Computador" min-width="150" prop="ativo" show-overflow-tooltip />
    <el-table-column label="Unidade" min-width="140" show-overflow-tooltip>
      <template #default="{ row }">{{ row.unidade || '—' }}</template>
    </el-table-column>
    <el-table-column label="Usuário" min-width="120" show-overflow-tooltip>
      <template #default="{ row }">{{ row.usuario || '—' }}</template>
    </el-table-column>
    <el-table-column label="Software" min-width="220" show-overflow-tooltip>
      <template #default="{ row }">
        <b>{{ row.regra }}</b>
        <div class="truncate text-12px text-[var(--el-text-color-secondary)]">{{ row.software }}</div>
      </template>
    </el-table-column>
    <el-table-column label="Instalada" min-width="110" show-overflow-tooltip>
      <template #default="{ row }">{{ row.versao || '—' }}</template>
    </el-table-column>
    <el-table-column label="Situação" min-width="220">
      <template #default="{ row }">
        <el-tag
          :type="row.situacao === 'desatualizado' ? 'warning' : 'danger'"
          :effect="row.situacao === 'suspeito' ? 'dark' : 'light'"
          disable-transitions
          size="small"
          >{{ SITUACOES[row.situacao] }}</el-tag
        >
        <div class="text-12px text-[var(--el-text-color-secondary)]">
          <template v-if="row.situacao !== 'desatualizado'">{{ row.motivo }}</template>
          <template v-else>Referência: {{ row.referencia }}</template>
        </div>
      </template>
    </el-table-column>
  </el-table>
  <div v-if="r?.cortado" class="mt-4px text-12px text-[var(--el-text-color-secondary)]">
    Mostrando {{ r.itens.length }} de {{ r.problemas }}; o Excel leva todos.
  </div>
  <div class="mt-6px text-12px text-[var(--el-text-color-secondary)]">
    Vem dos softwares que o agente OCS informa nos computadores em uso. "Mais recente do parque" é a maior
    versão vista em todos os computadores. O alerta "Software desatualizado ou sem suporte" (Inventário →
    Alertas) usa as mesmas regras e pode abrir chamado; os suspeitos têm alerta próprio, "Software suspeito
    ou não autorizado". Não substitui o antivírus: o agente só vê o que está instalado. Clique numa linha
    para abrir a ficha do computador.
  </div>

  <el-divider />
  <div class="mb-6px flex flex-wrap items-center gap-8px">
    <span class="font-bold">Instalados recentemente</span>
    <el-radio-group v-model="recentes.dias" size="small" @change="carregarRecentes">
      <el-radio-button :value="7">7 dias</el-radio-button>
      <el-radio-button :value="30">30 dias</el-radio-button>
    </el-radio-group>
    <span class="text-12px text-[var(--el-text-color-secondary)]">
      Programas que apareceram pela primeira vez nos computadores (troca de versão não conta). Muitas
      máquinas de uma vez: instalação em massa ou algo se espalhando.
    </span>
  </div>
  <el-table v-loading="recentes.carregando" :data="recentes.lista" max-height="420" size="small">
    <el-table-column label="Software" min-width="230" show-overflow-tooltip>
      <template #default="{ row }">
        <b>{{ row.software }}</b>
        <div v-if="row.editora" class="text-12px text-[var(--el-text-color-secondary)]">
          {{ row.editora }}
        </div>
      </template>
    </el-table-column>
    <el-table-column align="right" label="Máquinas" prop="maquinas" width="90" />
    <el-table-column label="Apareceu" width="150">
      <template #default="{ row }">{{ dia(row.primeiraVez) }}<template v-if="dia(row.ultimaVez) !== dia(row.primeiraVez)">
          a {{ dia(row.ultimaVez) }}</template
        ></template>
    </el-table-column>
    <el-table-column label="Onde" min-width="200" show-overflow-tooltip>
      <template #default="{ row }"
        >{{ row.exemplos.join(', ') }}<template v-if="row.maquinas > row.exemplos.length">
          e mais {{ row.maquinas - row.exemplos.length }}</template
        ></template
      >
    </el-table-column>
    <el-table-column label="Regra" min-width="170">
      <template #default="{ row }">
        <el-tag
          v-if="row.regra"
          :type="row.regraTipo === 'suspeito' || row.regraTipo === 'sem_suporte' ? 'danger' : 'info'"
          disable-transitions
          size="small"
          >{{ row.regra }}</el-tag
        >
        <el-button v-else-if="pode" link size="small" type="danger" @click="marcarSuspeito(row)"
          >Marcar como não autorizado</el-button
        >
      </template>
    </el-table-column>
  </el-table>

  <Dialog v-model="form.visivel" :title="form.dados.id ? 'Editar regra' : 'Nova regra'" width="620px">
    <el-form label-position="top">
      <el-row :gutter="12">
        <el-col :span="12">
          <el-form-item label="Nome" required>
            <el-input v-model="form.dados.nome" maxlength="100" placeholder="Ex.: Google Chrome" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="Tipo" required>
            <el-select v-model="form.dados.tipo" class="w-full">
              <el-option v-for="(n, t) in TIPOS_REGRA_SOFTWARE" :key="t" :label="n" :value="t" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="Palavras do nome do software" required>
            <el-input v-model="form.dados.padrao" maxlength="200" placeholder="Ex.: google chrome" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="Descartar se tiver (opcional)">
            <el-input v-model="form.dados.excluir" maxlength="200" placeholder="Ex.: update esr" />
          </el-form-item>
        </el-col>
        <el-col v-if="form.dados.tipo === 'minima'" :span="12">
          <el-form-item label="Versão mínima" required>
            <el-input v-model="form.dados.versaoMinima" maxlength="50" placeholder="Ex.: 24.08" />
          </el-form-item>
        </el-col>
        <el-col v-if="form.dados.tipo === 'recente'" :span="12">
          <el-form-item label="Versões principais de atraso aceitas">
            <el-input-number v-model="form.dados.tolerancia" :max="20" :min="0" />
          </el-form-item>
        </el-col>
        <el-col :span="24">
          <el-form-item label="Motivo (aparece na lista e no alerta)">
            <el-input
              v-model="form.dados.motivo"
              maxlength="300"
              placeholder="Ex.: Fim do suporte em 14/10/2025; não permitido pela política do órgão"
            />
          </el-form-item>
        </el-col>
        <el-col :span="24">
          <el-checkbox v-model="form.dados.ativo">Regra ligada</el-checkbox>
        </el-col>
      </el-row>
    </el-form>
    <div class="dica">
      Todas as palavras precisam aparecer no nome do software, sem contar acento e maiúsculas ("2.7"
      também pega "2.7.18"). As palavras de descartar valem para o nome e para a versão (ex.: "esr"
      descarta o Firefox ESR).
      <template v-if="form.dados.softwares?.length">
        Hoje pega: {{ form.dados.softwares.join('; ') }}.
      </template>
    </div>
    <template #footer>
      <el-button
        v-if="form.dados.id"
        :loading="form.salvando"
        class="float-left"
        plain
        type="danger"
        @click="excluir"
        >Excluir</el-button
      >
      <el-button :loading="form.salvando" type="primary" @click="salvar">Salvar</el-button>
      <el-button @click="form.visivel = false">Cancelar</el-button>
    </template>
  </Dialog>

  <FichaAtivo ref="fichaRef" />
</template>

<script lang="ts" setup>
import download from '@/utils/download'
import * as Inv from '@/api/inventario'
import { TIPOS_REGRA_SOFTWARE } from '@/api/inventario'
import { checkPermi } from '@/utils/permission'
import FichaAtivo from '../ativo/FichaAtivo.vue'

const message = useMessage()
const pode = checkPermi(['inventario:alerta:update'])
const carregando = ref(false)
const r = ref<Inv.SoftwaresDesatualizados>()
const unidades = ref<Inv.UnidadeAtivo[]>([])
const q = reactive({ deptId: undefined as number | undefined, regraId: undefined as number | undefined })
const fichaRef = ref<InstanceType<typeof FichaAtivo>>()
const regraEscolhida = computed(() => r.value?.regras.find((g) => g.id === q.regraId))
const SITUACOES: Record<string, string> = {
  desatualizado: 'Desatualizado',
  sem_suporte: 'Sem suporte',
  suspeito: 'Suspeito ou não autorizado'
}
const ORDEM: Record<string, number> = { suspeito: 0, sem_suporte: 1, minima: 2, recente: 3 }
/** suspeitos primeiro; dentro do tipo, os com problema */
const regrasOrdenadas = computed(() =>
  [...(r.value?.regras ?? [])].sort(
    (a, b) =>
      (ORDEM[a.tipo] ?? 9) - (ORDEM[b.tipo] ?? 9) ||
      (b.problemas ?? 0) - (a.problemas ?? 0) ||
      a.nome.localeCompare(b.nome)
  )
)
const suspeitos = computed(
  () => new Set(r.value?.itens.filter((i) => i.situacao === 'suspeito').map((i) => i.ativoId)).size
)
const dia = (d?: string) => (d ? new Date(d).toLocaleDateString('pt-BR') : '')

const recentes = reactive({ dias: 7, carregando: false, lista: [] as Inv.SoftwareRecente[] })
const carregarRecentes = async () => {
  recentes.carregando = true
  try {
    recentes.lista = await Inv.getSoftwaresRecentes({ deptId: q.deptId, dias: recentes.dias })
  } finally {
    recentes.carregando = false
  }
}
/** Nova regra já preenchida com o nome do software, como suspeito */
const marcarSuspeito = (s: Inv.SoftwareRecente) => {
  form.dados = {
    nome: s.software.slice(0, 100),
    padrao: s.software.slice(0, 200),
    excluir: '',
    tipo: 'suspeito',
    tolerancia: 0,
    motivo: 'Não autorizado pela TI',
    ativo: true
  }
  form.visivel = true
}

const params = () => ({ deptId: q.deptId, regraId: q.regraId })
const carregar = async () => {
  carregando.value = true
  try {
    r.value = await Inv.getSoftwaresDesatualizados(params())
  } finally {
    carregando.value = false
  }
  carregarRecentes()
}
const escolher = (id?: number) => {
  q.regraId = q.regraId === id ? undefined : id
  carregar()
}
const baixar = async () =>
  download.excel(await Inv.exportarSoftwaresDesatualizados(params()), 'softwares-desatualizados.xlsx')

const form = reactive({ visivel: false, salvando: false, dados: {} as Inv.RegraSoftware })
const abrirRegra = (g?: Inv.RegraSoftware) => {
  form.dados = g
    ? { ...g }
    : { nome: '', padrao: '', excluir: '', tipo: 'recente', tolerancia: 2, motivo: '', ativo: true }
  form.visivel = true
}
const salvar = async () => {
  form.salvando = true
  try {
    await Inv.salvarRegraSoftware(form.dados)
    message.success('Regra salva')
    form.visivel = false
    await carregar()
  } finally {
    form.salvando = false
  }
}
const excluir = async () => {
  await message.confirm(`Excluir a regra "${form.dados.nome}"? Para só parar de avaliar, desligue a regra.`)
  form.salvando = true
  try {
    await Inv.excluirRegraSoftware(form.dados.id!)
    message.success('Regra excluída')
    form.visivel = false
    if (q.regraId === form.dados.id) q.regraId = undefined
    await carregar()
  } finally {
    form.salvando = false
  }
}

const iniciar = () => {
  if (!unidades.value.length) Inv.getUnidadesAtivo().then((u) => (unidades.value = u))
  if (!r.value) carregar()
}
defineExpose({ iniciar })
</script>

<style scoped>
.regras {
  display: grid;
  gap: 8px;
  grid-template-columns: repeat(auto-fill, minmax(230px, 1fr));
}

.regra {
  padding: 8px 10px;
  cursor: pointer;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
}

.regra:hover,
.regra--escolhida {
  border-color: var(--el-color-primary);
}

.regra--desligada {
  opacity: 0.6;
}

.dica {
  margin-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
