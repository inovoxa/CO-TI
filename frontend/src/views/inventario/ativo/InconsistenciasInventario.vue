<!-- Ativos cuja unidade ou usuário não batem com as regras (faixa de IP da unidade; login do agente), e a correção.
     Com a prop tipo (ex.: telefone) só olha os ativos daquele tipo. -->
<template>
  <Dialog
    v-model="visivel"
    :title="telefone ? 'Inconsistências dos telefones' : 'Inconsistências do inventário'"
    width="980px"
  >
    <div v-loading="carregando">
      <template v-if="r">
        <div class="mb-10px flex flex-wrap gap-8px">
          <el-tag disable-transitions type="info"
            >{{ r.ativos }} {{ telefone ? 'telefones' : 'ativos' }} verificados</el-tag
          >
          <el-tag :type="r.unidadeErrada ? 'warning' : 'success'" disable-transitions>
            {{ r.unidadeErrada }} com unidade diferente da faixa de IP
          </el-tag>
          <el-tag
            v-if="!telefone"
            :type="r.usuarioErrado ? 'warning' : 'success'"
            disable-transitions
          >
            {{ r.usuarioErrado }} com usuário diferente do login
          </el-tag>
          <el-tag disable-transitions type="info">{{ r.semFaixa }} sem nenhum IP numa faixa</el-tag>
          <el-tag
            v-if="!telefone"
            :type="r.semPatrimonio ? 'warning' : 'success'"
            disable-transitions
          >
            {{ r.semPatrimonio ?? 0 }} computador(es) em uso sem patrimônio
          </el-tag>
          <el-tag
            :type="r.patrimoniosRepetidos?.length ? 'danger' : 'success'"
            disable-transitions
          >
            {{ r.patrimoniosRepetidos?.length ?? 0 }} patrimônio(s) repetido(s)
          </el-tag>
        </div>
        <div class="dica mb-10px">
          Unidade = a escolhida à mão; senão a da faixa de IP da unidade (Monitoramento → Unidades e
          endereços) do primeiro IP da máquina que cai numa faixa; senão nenhuma.
          <template v-if="!telefone">
            Usuário = a pessoa do portal dona do login que o agente informou.</template
          >
        </div>
        <el-table :data="r.itens" max-height="380" size="small">
          <el-table-column label="Ativo" min-width="150" prop="nome" show-overflow-tooltip />
          <el-table-column label="Campo" width="85">
            <template #default="{ row }">{{ row.tipo === 'unidade' ? 'Unidade' : 'Usuário' }}</template>
          </el-table-column>
          <el-table-column label="Hoje" min-width="150" show-overflow-tooltip>
            <template #default="{ row }">{{ row.atual || '—' }}</template>
          </el-table-column>
          <el-table-column label="Correto" min-width="150" show-overflow-tooltip>
            <template #default="{ row }"
              ><b>{{ row.correto || '(vazio)' }}</b></template
            >
          </el-table-column>
          <el-table-column label="Motivo" min-width="230" prop="motivo" show-overflow-tooltip />
          <el-table-column label="IPs" min-width="140" prop="ips" show-overflow-tooltip />
        </el-table>
        <div v-if="r.itens.length < r.unidadeErrada + r.usuarioErrado" class="dica mt-4px">
          Mostrando {{ r.itens.length }} de {{ r.unidadeErrada + r.usuarioErrado }}; a correção vale
          para todos.
        </div>
        <template v-if="r.redesSemFaixa.length">
          <div class="mt-12px font-bold">Redes sem faixa cadastrada</div>
          <div class="dica mb-4px">
            Cadastre a faixa na unidade (Monitoramento → Unidades e endereços) e as máquinas dessas
            redes passam a ter unidade.
          </div>
          <el-tag
            v-for="x in r.redesSemFaixa"
            :key="x.rede"
            class="mb-4px mr-6px"
            disable-transitions
            type="info"
            >{{ x.rede }} · {{ x.maquinas }} máquina(s)</el-tag
          >
        </template>
        <template v-if="r.setoresForaDeUnidade?.length">
          <div class="mt-12px font-bold">Setores fora de qualquer unidade</div>
          <div class="dica mb-4px">
            As máquinas destes setores aparecem com "—" na coluna Unidade e ficam fora das contagens
            por unidade. Escolha a unidade no ativo ou ligue o setor a uma unidade em Unidades e
            endereços.
          </div>
          <el-tag
            v-for="x in r.setoresForaDeUnidade"
            :key="x.setor"
            class="mb-4px mr-6px"
            disable-transitions
            type="warning"
            >{{ x.setor }} · {{ x.maquinas }} máquina(s)</el-tag
          >
        </template>
        <template v-if="r.unidadesSemFaixa?.length">
          <div class="mt-12px font-bold">Unidades sem faixa de IP</div>
          <div class="dica mb-4px">
            Nenhuma faixa aponta para estas unidades (nem para um subsetor delas): uma máquina nova só
            entra nelas se a unidade for escolhida à mão. Cadastre a faixa em Inventário → Rede.
          </div>
          <el-tag
            v-for="x in r.unidadesSemFaixa"
            :key="x.unidade"
            class="mb-4px mr-6px"
            disable-transitions
            type="info"
            >{{ x.unidade }}{{ x.maquinas ? ` · ${x.maquinas} máquina(s)` : '' }}</el-tag
          >
        </template>
        <template v-if="r.patrimoniosRepetidos?.length">
          <div class="mt-12px font-bold">Patrimônio repetido</div>
          <div class="dica mb-4px">
            O mesmo número (sem contar espaços e zeros à esquerda) está em mais de um ativo. Confira a
            etiqueta de cada máquina e corrija no cadastro.
          </div>
          <el-tag
            v-for="x in r.patrimoniosRepetidos"
            :key="x.patrimonio"
            class="mb-4px mr-6px"
            disable-transitions
            type="danger"
            >{{ x.patrimonio }}: {{ x.ativos.map((a) => a.nome).join(', ') }}</el-tag
          >
        </template>
        <template v-if="r.exemplosSemPatrimonio?.length">
          <div class="mt-12px font-bold">Computadores em uso sem patrimônio</div>
          <div class="dica mb-4px">
            O agente só traz o patrimônio se ele estiver gravado na BIOS (Asset Tag); nos outros,
            digite no cadastro do ativo.
            <template v-if="r.semPatrimonio > r.exemplosSemPatrimonio.length">
              Mostrando {{ r.exemplosSemPatrimonio.length }} de {{ r.semPatrimonio }}.
            </template>
          </div>
          <el-tag
            v-for="x in r.exemplosSemPatrimonio"
            :key="x.id"
            class="mb-4px mr-6px"
            disable-transitions
            type="warning"
            >{{ x.nome }}{{ x.unidade ? ` · ${x.unidade}` : '' }}</el-tag
          >
        </template>
      </template>
    </div>
    <template #footer>
      <el-button @click="carregar">Verificar de novo</el-button>
      <el-button
        v-hasPermi="['inventario:ativo:update']"
        :disabled="!r || !r.unidadeErrada"
        :loading="corrigindo"
        @click="corrigir(['unidade'])"
        >Corrigir unidades ({{ r?.unidadeErrada ?? 0 }})</el-button
      >
      <el-button
        v-if="!telefone"
        v-hasPermi="['inventario:ativo:update']"
        :disabled="!r || !r.usuarioErrado"
        :loading="corrigindo"
        @click="corrigir(['usuario'])"
        >Corrigir usuários ({{ r?.usuarioErrado ?? 0 }})</el-button
      >
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
import * as Inv from '@/api/inventario'

const props = defineProps<{ tipo?: string }>()
const telefone = computed(() => props.tipo === 'telefone')
const emit = defineEmits<{ corrigido: [] }>()
const message = useMessage()
const visivel = ref(false)
const carregando = ref(false)
const corrigindo = ref(false)
const r = ref<Inv.Inconsistencias>()

const carregar = async () => {
  carregando.value = true
  try {
    r.value = await Inv.getInconsistencias(props.tipo)
  } finally {
    carregando.value = false
  }
}

const abrir = () => {
  visivel.value = true
  carregar()
}

const corrigir = async (tipos: string[]) => {
  const n = tipos[0] === 'unidade' ? r.value!.unidadeErrada : r.value!.usuarioErrado
  await message.confirm(
    `Corrigir ${n} ativo(s)? Cada mudança fica no histórico do ativo. Ativos com unidade escolhida à mão não mudam.`
  )
  corrigindo.value = true
  try {
    const x = await Inv.corrigirInconsistencias(tipos, props.tipo)
    message.success(`${(x.unidade ?? 0) + (x.usuario ?? 0)} ativo(s) corrigido(s)`)
    emit('corrigido')
    await carregar()
  } finally {
    corrigindo.value = false
  }
}

defineExpose({ abrir })
</script>

<style scoped>
.dica {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
