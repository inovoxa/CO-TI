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
    <el-tag v-if="r?.aceitos" disable-transitions type="info">{{ r.aceitos }} aceito(s) por exceção</el-tag>
    <span class="flex-1"></span>
    <el-button :loading="carregando" @click="carregar">
      <Icon class="mr-5px" icon="ep:refresh" /> Atualizar
    </el-button>
    <el-button v-hasRole="['super_admin']" plain @click="baixar">
      <Icon class="mr-4px" icon="ep:download" /> Excel
    </el-button>
    <el-button plain @click="abrirExcecoes">
      <Icon class="mr-4px" icon="ep:document-checked" /> Exceções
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
      <el-button
        v-if="podePacote && g.pacoteRemocaoId && g.problemas"
        class="mt-2px"
        link
        size="small"
        type="danger"
        @click.stop="remover(g)"
        >Remover nas {{ g.problemas }} máquina(s)</el-button
      >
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
        <el-tag v-if="row.aceite" class="ml-4px" disable-transitions size="small" type="info"
          >aceito</el-tag
        >
        <div class="text-12px text-[var(--el-text-color-secondary)]">
          <template v-if="row.aceite">{{ row.aceite }}</template>
          <template v-else-if="row.situacao !== 'desatualizado'">{{ row.motivo }}</template>
          <template v-else>Referência: {{ row.referencia }}</template>
        </div>
      </template>
    </el-table-column>
    <el-table-column v-if="pode" align="center" fixed="right" width="80">
      <template #default="{ row }">
        <el-tooltip
          v-if="!row.aceite"
          content="Aceitar com prazo (ex.: sistema que precisa desta versão)"
          placement="top"
        >
          <el-button link size="small" type="primary" @click.stop="novaExcecao(row)">Aceitar</el-button>
        </el-tooltip>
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
          <el-form-item label="Pacote que remove o programa (opcional)">
            <el-select
              v-model="form.dados.pacoteRemocaoId"
              class="w-full"
              clearable
              filterable
              placeholder="Crie em Inventário → Pacotes"
            >
              <el-option v-for="p in pacotes" :key="p.id" :label="p.nome" :value="p.id!" />
            </el-select>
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

  <Dialog v-model="exc.visivel" title="Aceitar com prazo" width="560px">
    <div class="mb-10px">
      <b>{{ exc.regra }}</b> em <b>{{ exc.ativo }}</b>
    </div>
    <el-form label-position="top">
      <el-form-item label="Vale para">
        <el-radio-group v-model="exc.alcance">
          <el-radio value="ativo">Só este computador</el-radio>
          <el-radio :disabled="!exc.dados.deptId" value="unidade"
            >Toda a unidade{{ exc.unidade ? ` (${exc.unidade})` : '' }}</el-radio
          >
        </el-radio-group>
      </el-form-item>
      <el-form-item label="Motivo" required>
        <el-input
          v-model="exc.dados.motivo"
          maxlength="300"
          placeholder="Ex.: o sistema de ponto só roda com Java 7"
        />
      </el-form-item>
      <el-row :gutter="12">
        <el-col :span="14">
          <el-form-item label="Responsável" required>
            <el-input
              v-model="exc.dados.responsavel"
              maxlength="150"
              placeholder="Quem autorizou"
            />
          </el-form-item>
        </el-col>
        <el-col :span="10">
          <el-form-item label="Vale até" required>
            <el-date-picker
              v-model="exc.dados.validoAte"
              :disabled-date="foraDoPrazo"
              class="!w-full"
              format="DD/MM/YYYY"
              type="date"
              value-format="YYYY-MM-DD"
            />
          </el-form-item>
        </el-col>
      </el-row>
    </el-form>
    <div class="dica">
      Enquanto vale, o problema aparece como aceito e não abre alerta. No vencimento ele volta sozinho
      (até 2 anos; renove se ainda for preciso).
    </div>
    <template #footer>
      <el-button :loading="exc.salvando" type="primary" @click="salvarExcecao">Aceitar</el-button>
      <el-button @click="exc.visivel = false">Cancelar</el-button>
    </template>
  </Dialog>

  <Dialog v-model="lista.visivel" title="Exceções com prazo" width="1000px">
    <div class="mb-8px flex items-center gap-8px">
      <span class="dica !mt-0">
        Vigentes primeiro (as que vencem antes no topo). As vencidas ficam aqui para revisão: o problema já
        voltou a aparecer.
      </span>
      <span class="flex-1"></span>
      <el-button v-hasRole="['super_admin']" plain size="small" @click="baixarExcecoes">
        <Icon class="mr-4px" icon="ep:download" /> Excel
      </el-button>
    </div>
    <el-table v-loading="lista.carregando" :data="lista.itens" max-height="460" size="small">
      <el-table-column label="Regra" min-width="140" prop="regra" show-overflow-tooltip />
      <el-table-column label="Vale para" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">{{ row.ativo || `Unidade: ${row.unidade}` }}</template>
      </el-table-column>
      <el-table-column label="Motivo" min-width="200" prop="motivo" show-overflow-tooltip />
      <el-table-column label="Responsável" min-width="130" prop="responsavel" show-overflow-tooltip />
      <el-table-column label="Até" width="110">
        <template #default="{ row }">
          <el-tag :type="row.vigente ? 'success' : 'danger'" disable-transitions size="small">{{
            row.validoAte.split('-').reverse().join('/')
          }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column v-if="pode" align="center" width="80">
        <template #default="{ row }">
          <el-button link size="small" type="danger" @click="excluirExcecao(row)">Excluir</el-button>
        </template>
      </el-table-column>
    </el-table>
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
const podePacote = checkPermi(['inventario:pacote:update'])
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
  () =>
    new Set(
      r.value?.itens.filter((i) => i.situacao === 'suspeito' && !i.aceite).map((i) => i.ativoId)
    ).size
)
const dia = (d?: string) => (d ? new Date(d).toLocaleDateString('pt-BR') : '')

// ---------- pacote de remoção ----------
const pacotes = ref<Inv.Pacote[]>([])
const remover = async (g: Inv.RegraSoftware) => {
  await message.confirm(
    `Pedir o pacote "${g.pacoteRemocao}" para as ${g.problemas} máquina(s) com ${g.nome}? O agente OCS executa no próximo contato; acompanhe em Inventário → Pacotes.`
  )
  const x = await Inv.removerSoftware(g.id!, q.deptId)
  message.success(
    `${x.pedidos} pedido(s)` +
      (x.jaPendentes ? `, ${x.jaPendentes} já na fila` : '') +
      (x.ignorados ? `, ${x.ignorados} ignorado(s) (sem agente OCS ou de outro sistema)` : '')
  )
}

// ---------- exceções com prazo ----------
const exc = reactive({
  visivel: false,
  salvando: false,
  regra: '',
  ativo: '',
  unidade: '',
  alcance: 'ativo' as 'ativo' | 'unidade',
  ativoId: 0,
  dados: {} as Inv.ExcecaoSoftware
})
const foraDoPrazo = (d: Date) => {
  const hoje = new Date()
  hoje.setHours(0, 0, 0, 0)
  const limite = new Date(hoje)
  limite.setFullYear(limite.getFullYear() + 2)
  return d < hoje || d > limite
}
const novaExcecao = (i: Inv.ItemSoftwareDesatualizado) => {
  const daqui6 = new Date()
  daqui6.setMonth(daqui6.getMonth() + 6)
  Object.assign(exc, {
    visivel: true,
    regra: i.regra,
    ativo: i.ativo,
    unidade: i.unidade || '',
    alcance: 'ativo',
    ativoId: i.ativoId,
    dados: {
      regraId: i.regraId,
      deptId: i.deptId,
      motivo: '',
      responsavel: '',
      validoAte: daqui6.toISOString().slice(0, 10)
    }
  })
}
const salvarExcecao = async () => {
  exc.salvando = true
  try {
    const unidade = exc.alcance === 'unidade'
    await Inv.salvarExcecaoSoftware({
      ...exc.dados,
      ativoId: unidade ? undefined : exc.ativoId,
      deptId: unidade ? exc.dados.deptId : undefined
    })
    message.success('Exceção registrada')
    exc.visivel = false
    await carregar()
  } finally {
    exc.salvando = false
  }
}
const lista = reactive({ visivel: false, carregando: false, itens: [] as Inv.ExcecaoSoftware[] })
const carregarExcecoes = async () => {
  lista.carregando = true
  try {
    lista.itens = await Inv.getExcecoesSoftware()
  } finally {
    lista.carregando = false
  }
}
const abrirExcecoes = () => {
  lista.visivel = true
  carregarExcecoes()
}
const excluirExcecao = async (e: Inv.ExcecaoSoftware) => {
  await message.confirm(`Excluir a exceção de ${e.regra} em ${e.ativo || e.unidade}? O problema volta a aparecer.`)
  await Inv.excluirExcecaoSoftware(e.id!)
  message.success('Exceção excluída')
  await Promise.all([carregarExcecoes(), carregar()])
}
const baixarExcecoes = async () =>
  download.excel(await Inv.exportarExcecoesSoftware(), 'excecoes-de-software.xlsx')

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
  carregarPacotes()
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
  carregarPacotes()
}
/** Pacotes para escolher o de remoção (só para quem vê os pacotes) */
const carregarPacotes = () => {
  if (!pacotes.value.length && checkPermi(['inventario:pacote:query'])) {
    Inv.getPacotes()
      .then((l) => (pacotes.value = l))
      .catch(() => {})
  }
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
