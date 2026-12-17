<!-- Ocupações (CBO) que os formulários do catálogo oferecem nas perguntas do tipo "ocupacao" -->
<template>
  <ContentWrap>
    <el-form class="-mb-15px" inline>
      <el-form-item label="Buscar">
        <el-input v-model="busca" class="!w-260px" clearable placeholder="Nome ou código da CBO" />
      </el-form-item>
      <el-form-item>
        <el-checkbox v-model="soMicroarea">Só as que pedem microárea</el-checkbox>
      </el-form-item>
      <el-form-item>
        <el-button v-hasPermi="['itsm:ocupacao:create']" plain type="primary" @click="abrir()">
          <Icon class="mr-5px" icon="ep:plus" /> Nova ocupação
        </el-button>
        <el-button v-hasRole="['super_admin']" plain @click="exportar">
          <Icon class="mr-5px" icon="ep:download" /> Exportar
        </el-button>
        <el-button
          v-hasPermi="['itsm:ocupacao:create', 'itsm:ocupacao:update']"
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
      Aparecem nas perguntas do tipo <b>Ocupação</b> dos formulários do catálogo (o cargo vai para o
      campo Cargo do AD). O chamado guarda o nome escolhido: renomear ou desativar não muda pedidos
      já abertos. "Pede microárea" faz a seção da Saúde perguntar a microárea.
    </p>
    <el-table v-loading="loading" :data="paginados">
      <el-table-column label="Ocupação" min-width="300" prop="nome" />
      <el-table-column label="Código CBO" width="120" prop="codigo" />
      <el-table-column align="center" label="Pede microárea" width="130">
        <template #default="{ row }">{{ row.exigeMicroarea ? 'Sim' : 'Não' }}</template>
      </el-table-column>
      <el-table-column align="center" label="Ativa" width="80">
        <template #default="{ row }">{{ row.ativo ? 'Sim' : 'Não' }}</template>
      </el-table-column>
      <el-table-column align="center" label="Ações" width="150">
        <template #default="{ row }">
          <el-button v-hasPermi="['itsm:ocupacao:update']" link type="primary" @click="abrir(row)"
            >Editar</el-button
          >
          <el-button v-hasPermi="['itsm:ocupacao:delete']" link type="danger" @click="excluir(row)"
            >Excluir</el-button
          >
        </template>
      </el-table-column>
    </el-table>
    <Pagination
      v-model:limit="porPagina"
      v-model:page="pagina"
      :total="filtradas.length"
      @pagination="() => {}"
    />
  </ContentWrap>

  <Dialog v-model="dialogo" :title="form.id ? 'Editar ocupação' : 'Nova ocupação'" width="500px">
    <el-form ref="formRef" :model="form" :rules="regras" label-width="110px">
      <el-form-item label="Nome" prop="nome">
        <el-input v-model="form.nome" maxlength="200" />
      </el-form-item>
      <el-form-item label="Código CBO" prop="codigo">
        <el-input v-model="form.codigo" class="!w-160px" maxlength="10" placeholder="Opcional" />
      </el-form-item>
      <el-form-item label="Microárea">
        <el-checkbox v-model="form.exigeMicroarea">Pede a microárea</el-checkbox>
      </el-form-item>
      <el-form-item label="Ativa"><el-switch v-model="form.ativo" /></el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" @click="salvar">Salvar</el-button>
      <el-button @click="dialogo = false">Cancelar</el-button>
    </template>
  </Dialog>

  <ImportarPlanilha
    ref="importador"
    :analisar="ItsmApi.planilhaOcupacoes.analisar"
    :aplicar="ItsmApi.planilhaOcupacoes.aplicar"
    desativar
    nome-plural="ocupações"
    nome-singular="ocupação"
    @importado="carregar"
  />
</template>

<script lang="ts" setup>
import download from '@/utils/download'
import ImportarPlanilha from '@/components/ImportarPlanilha/index.vue'
import * as ItsmApi from '@/api/itsm'

defineOptions({ name: 'ItsmOcupacao' })
const message = useMessage()

const loading = ref(true)
const lista = ref<ItsmApi.Ocupacao[]>([])
const busca = ref('')
const soMicroarea = ref(false)
const pagina = ref(1)
const porPagina = ref(50)
const dialogo = ref(false)
const formRef = ref()
const vazio = (): ItsmApi.Ocupacao => ({ nome: '', codigo: '', exigeMicroarea: false, ativo: true })
const form = ref<ItsmApi.Ocupacao>(vazio())
const regras = {
  nome: [{ required: true, message: 'Informe o nome', trigger: 'blur' }],
  codigo: [
    {
      pattern: /^[0-9A-Za-z-]*$/,
      message: 'Só letras, números e hífen',
      trigger: 'blur'
    }
  ]
}
const importador = ref<InstanceType<typeof ImportarPlanilha>>()

const simples = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()

const filtradas = computed(() => {
  const t = simples(busca.value.trim())
  return lista.value.filter(
    (o) =>
      (!soMicroarea.value || o.exigeMicroarea) &&
      (!t || simples(o.nome).includes(t) || (o.codigo || '').startsWith(t))
  )
})
const paginados = computed(() =>
  filtradas.value.slice((pagina.value - 1) * porPagina.value, pagina.value * porPagina.value)
)
watch([busca, soMicroarea], () => (pagina.value = 1))

const exportar = async () =>
  download.excel(await ItsmApi.planilhaOcupacoes.exportar(), 'ocupacoes.xlsx')

const carregar = async () => {
  loading.value = true
  try {
    lista.value = await ItsmApi.getOcupacoes()
  } finally {
    loading.value = false
  }
}

const abrir = (o?: ItsmApi.Ocupacao) => {
  form.value = o ? { ...o } : vazio()
  dialogo.value = true
}

const salvar = async () => {
  if (!(await formRef.value.validate().catch(() => false))) return
  await ItsmApi.salvarOcupacao(form.value)
  message.success('Ocupação salva')
  dialogo.value = false
  await carregar()
}

const excluir = async (o: ItsmApi.Ocupacao) => {
  await message.delConfirm(
    `Excluir a ocupação "${o.nome}"? Ela some da lista dos formulários; chamados já abertos continuam com o nome.`
  )
  await ItsmApi.excluirOcupacao(o.id!)
  message.success('Excluída')
  await carregar()
}

onMounted(carregar)
</script>
