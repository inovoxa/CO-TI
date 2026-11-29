<template>
  <ContentWrap>
    <el-button v-hasPermi="['itsm:equipe:create']" plain type="primary" @click="abrir()">
      <Icon class="mr-5px" icon="ep:plus" /> Nova equipe
    </el-button>
    <el-button v-hasRole="['super_admin']" plain @click="exportar">
      <Icon class="mr-5px" icon="ep:download" /> Exportar
    </el-button>
    <el-button
      v-hasPermi="['itsm:equipe:create', 'itsm:equipe:update']"
      v-hasRole="['super_admin']"
      plain
      @click="importador?.abrir()"
    >
      <Icon class="mr-5px" icon="ep:upload" /> Importar
    </el-button>
  </ContentWrap>

  <ContentWrap>
    <el-table v-loading="loading" :data="lista">
      <el-table-column label="Equipe" min-width="180" prop="nome" />
      <el-table-column label="Membros" min-width="320">
        <template #default="{ row }">
          <el-tag
            v-for="m in row.membros"
            :key="m.userId"
            :type="m.supervisor ? 'warning' : 'info'"
            class="mb-2px mr-4px"
            disable-transitions
            size="small"
          >
            {{ m.nome }}<span v-if="m.supervisor"> (supervisor)</span>
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="Distribuição" width="140">
        <template #default="{ row }">
          <el-tag
            v-if="row.distribuicao && row.distribuicao !== 'nenhuma'"
            disable-transitions
            size="small"
            type="success"
            >{{ rotuloDistribuicao(row.distribuicao) }}</el-tag
          >
          <span v-else class="text-[var(--el-text-color-placeholder)]">nenhuma</span>
        </template>
      </el-table-column>
      <el-table-column label="E-mail" prop="email" width="200" />
      <el-table-column label="Grupo do AD" prop="grupoAd" show-overflow-tooltip width="200" />
      <el-table-column align="center" label="Ativa" width="80">
        <template #default="{ row }">{{ row.ativo ? 'Sim' : 'Não' }}</template>
      </el-table-column>
      <el-table-column align="center" label="Ações" width="150">
        <template #default="{ row }">
          <el-button v-hasPermi="['itsm:equipe:update']" link type="primary" @click="abrir(row)"
            >Editar</el-button
          >
          <el-button v-hasPermi="['itsm:equipe:delete']" link type="danger" @click="excluir(row)"
            >Excluir</el-button
          >
        </template>
      </el-table-column>
    </el-table>
  </ContentWrap>

  <Dialog v-model="dialogo" :title="form.id ? 'Editar equipe' : 'Nova equipe'" width="620px">
    <el-form ref="formRef" :model="form" :rules="regras" label-width="110px">
      <el-form-item label="Nome" prop="nome"
        ><el-input v-model="form.nome" maxlength="100"
      /></el-form-item>
      <el-form-item label="Descrição"
        ><el-input v-model="form.descricao" maxlength="500" type="textarea"
      /></el-form-item>
      <el-form-item label="E-mail" prop="email"
        ><el-input v-model="form.email" maxlength="128"
      /></el-form-item>
      <el-form-item label="Grupo do AD">
        <el-input v-model="form.grupoAd" maxlength="255" placeholder="Opcional, ex.: GG-TI-N1" />
      </el-form-item>
      <el-form-item label="Membros">
        <UsuarioSelect
          v-model="selecionados"
          class="w-full"
          filterable
          multiple
          placeholder="Pessoas da equipe"
        />
      </el-form-item>
      <el-form-item v-if="selecionados.length" label="Supervisores">
        <el-checkbox-group v-model="supervisores">
          <el-checkbox v-for="id in selecionados" :key="id" :value="id">
            {{ nomeUsuario(id) }}
          </el-checkbox>
        </el-checkbox-group>
      </el-form-item>
      <el-form-item label="Distribuição">
        <el-radio-group v-model="form.distribuicao">
          <el-radio-button v-for="d in ItsmApi.DISTRIBUICOES" :key="d.valor" :value="d.valor">
            {{ d.rotulo }}
          </el-radio-button>
        </el-radio-group>
        <div class="w-full text-12px leading-snug text-[var(--el-text-color-secondary)]">
          {{ ItsmApi.DISTRIBUICOES.find((d) => d.valor === form.distribuicao)?.ajuda }}
          <template v-if="form.distribuicao !== 'nenhuma'">
            Recebe quem é membro, está ativo e pode atender; o supervisor só recebe se for o único.
          </template>
        </div>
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
    :analisar="ItsmApi.planilhaEquipes.analisar"
    :aplicar="ItsmApi.planilhaEquipes.aplicar"
    desativar
    nome-plural="equipes"
    nome-singular="equipe"
    @importado="carregar"
  />
</template>

<script lang="ts" setup>
import UsuarioSelect from '@/components/UsuarioSelect/index.vue'
import { nomeUsuario } from '@/hooks/web/useUsuarios'
import download from '@/utils/download'
import ImportarPlanilha from '@/components/ImportarPlanilha/index.vue'
import * as ItsmApi from '@/api/itsm'

defineOptions({ name: 'ItsmEquipe' })
const message = useMessage()

const importador = ref<InstanceType<typeof ImportarPlanilha>>()
const rotuloDistribuicao = (d: string) =>
  ItsmApi.DISTRIBUICOES.find((x) => x.valor === d)?.rotulo || d
const exportar = async () =>
  download.excel(await ItsmApi.planilhaEquipes.exportar(), 'equipes.xlsx')

const loading = ref(true)
const lista = ref<ItsmApi.Equipe[]>([])
const dialogo = ref(false)
const formRef = ref()
const selecionados = ref<number[]>([])
const supervisores = ref<number[]>([])
const vazio = (): ItsmApi.Equipe => ({
  nome: '',
  descricao: '',
  email: '',
  grupoAd: '',
  ativo: true,
  distribuicao: 'nenhuma',
  membros: []
})
const form = ref<ItsmApi.Equipe>(vazio())
const regras = {
  nome: [{ required: true, message: 'Informe o nome', trigger: 'blur' }],
  email: [{ type: 'email', message: 'E-mail inválido', trigger: 'blur' }]
}

const carregar = async () => {
  loading.value = true
  try {
    lista.value = await ItsmApi.getEquipes()
  } finally {
    loading.value = false
  }
}

const abrir = (e?: ItsmApi.Equipe) => {
  form.value = e ? { ...e } : vazio()
  selecionados.value = (e?.membros || []).map((m) => m.userId)
  supervisores.value = (e?.membros || []).filter((m) => m.supervisor).map((m) => m.userId)
  dialogo.value = true
}

const salvar = async () => {
  if (!(await formRef.value.validate().catch(() => false))) return
  form.value.membros = selecionados.value.map((userId) => ({
    userId,
    supervisor: supervisores.value.includes(userId)
  }))
  await ItsmApi.salvarEquipe(form.value)
  message.success('Equipe salva')
  dialogo.value = false
  await carregar()
}

const excluir = async (e: ItsmApi.Equipe) => {
  await message.delConfirm(`Excluir a equipe "${e.nome}"?`)
  await ItsmApi.excluirEquipe(e.id!)
  message.success('Excluída')
  await carregar()
}

onMounted(async () => {
  await carregar()
})
</script>
