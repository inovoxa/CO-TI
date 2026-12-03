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
      {{ r.computadoresComProblema }} com software desatualizado ou sem suporte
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
      v-for="g in r?.regras ?? []"
      :key="g.id"
      :class="['regra', { 'regra--escolhida': q.regraId === g.id, 'regra--desligada': !g.ativo }]"
      @click="escolher(g.id!)"
    >
      <div class="flex items-start gap-6px">
        <span class="flex-1 font-bold">{{ g.nome }}</span>
        <el-tag v-if="!g.ativo" disable-transitions size="small" type="info">desligada</el-tag>
        <el-tag
          v-else
          :type="g.problemas ? (g.tipo === 'sem_suporte' ? 'danger' : 'warning') : 'success'"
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
          :type="row.situacao === 'sem_suporte' ? 'danger' : 'warning'"
          disable-transitions
          size="small"
          >{{ row.situacao === 'sem_suporte' ? 'Sem suporte' : 'Desatualizado' }}</el-tag
        >
        <div class="text-12px text-[var(--el-text-color-secondary)]">
          <template v-if="row.situacao === 'sem_suporte'">{{ row.motivo }}</template>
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
    Alertas) usa as mesmas regras e pode abrir chamado. Clique numa linha para abrir a ficha do computador.
  </div>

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

const params = () => ({ deptId: q.deptId, regraId: q.regraId })
const carregar = async () => {
  carregando.value = true
  try {
    r.value = await Inv.getSoftwaresDesatualizados(params())
  } finally {
    carregando.value = false
  }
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
