<!-- Sistemas que os formulários do catálogo oferecem nas perguntas do tipo "sistema", separados por escopo -->
<template>
  <ContentWrap>
    <el-form class="-mb-15px" inline>
      <el-form-item label="Buscar">
        <el-input v-model="busca" class="!w-240px" clearable placeholder="Nome do sistema" />
      </el-form-item>
      <el-form-item label="Escopo">
        <el-select v-model="escopo" class="!w-160px" clearable placeholder="Todos">
          <el-option
            v-for="e in ItsmApi.ESCOPOS_SISTEMA"
            :key="e.valor"
            :label="e.rotulo"
            :value="e.valor"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button v-hasPermi="['itsm:sistema:create']" plain type="primary" @click="abrir()">
          <Icon class="mr-5px" icon="ep:plus" /> Novo sistema
        </el-button>
        <el-button v-hasRole="['super_admin']" plain @click="exportar">
          <Icon class="mr-5px" icon="ep:download" /> Exportar
        </el-button>
        <el-button
          v-hasPermi="['itsm:sistema:create', 'itsm:sistema:update']"
          v-hasRole="['super_admin']"
          plain
          @click="importador?.abrir()"
        >
          <Icon class="mr-5px" icon="ep:upload" /> Importar
        </el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>

  <ContentWrap>
    <p class="mt-0 text-13px text-[var(--el-text-color-secondary)]">
      Aparecem nas perguntas do tipo <b>Sistema</b> dos formulários do catálogo, agrupados pelo
      escopo. O chamado guarda o nome escolhido: renomear ou desativar não muda pedidos já abertos.
    </p>
    <el-table v-loading="loading" :data="filtrados">
      <el-table-column label="Sistema" min-width="280" prop="nome" />
      <el-table-column label="Escopo" width="140">
        <template #default="{ row }">{{ rotuloEscopo(row.escopo) }}</template>
      </el-table-column>
      <el-table-column align="center" label="Pede dados da Saúde" width="160">
        <template #default="{ row }">{{ row.exigeDadosSaude ? 'Sim' : 'Não' }}</template>
      </el-table-column>
      <el-table-column align="center" label="Ativo" width="80">
        <template #default="{ row }">{{ row.ativo ? 'Sim' : 'Não' }}</template>
      </el-table-column>
      <el-table-column align="center" label="Ações" width="150">
        <template #default="{ row }">
          <el-button v-hasPermi="['itsm:sistema:update']" link type="primary" @click="abrir(row)"
            >Editar</el-button
          >
          <el-button v-hasPermi="['itsm:sistema:delete']" link type="danger" @click="excluir(row)"
            >Excluir</el-button
          >
        </template>
      </el-table-column>
    </el-table>
  </ContentWrap>

  <Dialog v-model="dialogo" :title="form.id ? 'Editar sistema' : 'Novo sistema'" width="480px">
    <el-form ref="formRef" :model="form" :rules="regras" label-width="90px">
      <el-form-item label="Nome" prop="nome">
        <el-input v-model="form.nome" maxlength="150" />
      </el-form-item>
      <el-form-item label="Escopo" prop="escopo">
        <el-radio-group v-model="form.escopo">
          <el-radio v-for="e in ItsmApi.ESCOPOS_SISTEMA" :key="e.valor" :value="e.valor">
            {{ e.rotulo }}
          </el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="Saúde">
        <el-checkbox v-model="form.exigeDadosSaude">Pede os dados da Saúde</el-checkbox>
        <div class="text-12px leading-snug text-[var(--el-text-color-secondary)]">
          Escolhido no formulário, mostra a seção Dados da Saúde (CNS, conselho de classe,
          endereço).
        </div>
      </el-form-item>
      <el-form-item label="Ativo"><el-switch v-model="form.ativo" /></el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" @click="salvar">Salvar</el-button>
      <el-button @click="dialogo = false">Cancelar</el-button>
    </template>
  </Dialog>

  <ImportarPlanilha
    ref="importador"
    :analisar="ItsmApi.planilhaSistemas.analisar"
    :aplicar="ItsmApi.planilhaSistemas.aplicar"
    desativar
    nome-plural="sistemas"
    nome-singular="sistema"
    @importado="carregar"
  />
</template>

<script lang="ts" setup>
import download from '@/utils/download'
import ImportarPlanilha from '@/components/ImportarPlanilha/index.vue'
import * as ItsmApi from '@/api/itsm'

defineOptions({ name: 'ItsmSistema' })
const message = useMessage()

const loading = ref(true)
const lista = ref<ItsmApi.Sistema[]>([])
const busca = ref('')
const escopo = ref<ItsmApi.EscopoSistema>()
const dialogo = ref(false)
const formRef = ref()
const vazio = (): ItsmApi.Sistema => ({
  nome: '',
  escopo: 'geral',
  exigeDadosSaude: false,
  ativo: true
})
const form = ref<ItsmApi.Sistema>(vazio())
const regras = {
  nome: [{ required: true, message: 'Informe o nome', trigger: 'blur' }],
  escopo: [{ required: true, message: 'Escolha o escopo', trigger: 'change' }]
}
const importador = ref<InstanceType<typeof ImportarPlanilha>>()

const rotuloEscopo = (e: string) => ItsmApi.ESCOPOS_SISTEMA.find((x) => x.valor === e)?.rotulo || e
const simples = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()

const filtrados = computed(() => {
  const t = simples(busca.value.trim())
  return lista.value.filter(
    (s) => (!escopo.value || s.escopo === escopo.value) && (!t || simples(s.nome).includes(t))
  )
})

const exportar = async () =>
  download.excel(await ItsmApi.planilhaSistemas.exportar(), 'sistemas.xlsx')

const carregar = async () => {
  loading.value = true
  try {
    lista.value = await ItsmApi.getSistemas()
  } finally {
    loading.value = false
  }
}

const abrir = (s?: ItsmApi.Sistema) => {
  form.value = s ? { ...s } : vazio()
  dialogo.value = true
}

const salvar = async () => {
  if (!(await formRef.value.validate().catch(() => false))) return
  await ItsmApi.salvarSistema(form.value)
  message.success('Sistema salvo')
  dialogo.value = false
  await carregar()
}

const excluir = async (s: ItsmApi.Sistema) => {
  await message.delConfirm(
    `Excluir o sistema "${s.nome}"? Ele some da lista dos formulários; chamados já abertos continuam com o nome.`
  )
  await ItsmApi.excluirSistema(s.id!)
  message.success('Excluído')
  await carregar()
}

onMounted(carregar)
</script>
