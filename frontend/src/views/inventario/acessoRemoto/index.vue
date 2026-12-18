<!-- Perfis do botão "Acesso remoto" da ficha da máquina: programa, porta e qual senha do cofre usar -->
<template>
  <ContentWrap>
    <div class="topo">
      <div>
        <h3 class="m-0 text-16px">Acesso remoto</h3>
        <p class="m-0 mt-4px text-13px text-[var(--el-text-color-secondary)]">
          Cada perfil vira uma opção do botão <b>Acesso remoto</b> na ficha da máquina. A senha fica no
          <b>Cofre</b>: aqui só se escolhe qual usar. Com o lançador instalado, o programa abre já
          conectado; sem ele, o botão copia o IP.
        </p>
      </div>
      <div class="flex flex-wrap gap-8px">
        <el-button v-hasPermi="['inventario:acesso-remoto:update']" type="primary" @click="abrir()">
          <Icon class="mr-5px" icon="ep:plus" /> Novo perfil
        </el-button>
        <el-button plain @click="baixarLancador">
          <Icon class="mr-5px" icon="ep:download" /> Baixar o lançador
        </el-button>
        <el-button v-hasRole="['super_admin']" plain @click="exportar">
          <Icon class="mr-5px" icon="ep:download" /> Exportar
        </el-button>
        <el-button
          v-hasPermi="['inventario:acesso-remoto:update']"
          v-hasRole="['super_admin']"
          plain
          @click="importador?.abrir()"
        >
          <Icon class="mr-5px" icon="ep:upload" /> Importar
        </el-button>
      </div>
    </div>
  </ContentWrap>

  <ContentWrap>
    <el-table v-loading="loading" :data="lista" empty-text="Nenhum perfil. Crie o primeiro em Novo perfil.">
      <el-table-column label="Perfil" min-width="170">
        <template #default="{ row }">
          <b>{{ row.nome }}</b>
          <el-tag v-if="!row.ativo" class="ml-6px" size="small" type="info">desligado</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="Programa" min-width="170">
        <template #default="{ row }">
          {{ row.programaRotulo }}
          <span class="text-[var(--el-text-color-secondary)]"
            >· porta {{ row.porta || portaPadrao(row.programa) }}</span
          >
        </template>
      </el-table-column>
      <el-table-column label="Senha no cofre" min-width="190">
        <template #default="{ row }">
          <span v-if="row.segredoNome"><Icon class="mr-4px" icon="ep:lock" />{{ row.segredoNome }}</span>
          <span v-else-if="row.segredoId" class="text-[var(--el-color-danger)]">senha excluída do cofre</span>
          <span v-else class="text-[var(--el-text-color-secondary)]">o programa pede na tela</span>
          <div v-if="row.roteadorEndereco" class="text-12px text-[var(--el-text-color-secondary)]">
            roteador {{ row.roteadorEndereco }}:{{ row.roteadorPorta }}
            {{ row.roteadorSegredoNome ? '· ' + row.roteadorSegredoNome : '' }}
          </div>
        </template>
      </el-table-column>
      <el-table-column label="Sugerido para" min-width="200">
        <template #default="{ row }">
          <template v-if="row.faixas">
            <el-tag
              v-for="f in row.faixas.split('\n')"
              :key="f"
              class="mb-2px mr-4px"
              effect="plain"
              size="small"
              >{{ f }}</el-tag
            >
          </template>
          <span v-else class="text-[var(--el-text-color-secondary)]">—</span>
        </template>
      </el-table-column>
      <el-table-column align="center" label="Ordem" prop="ordem" width="80" />
      <el-table-column v-if="podeEditar" align="right" width="150">
        <template #default="{ row }">
          <el-button link type="primary" @click="abrir(row)">Editar</el-button>
          <el-button link type="danger" @click="excluir(row)">Excluir</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-collapse class="mt-16px">
      <el-collapse-item name="como" title="Como funciona e como instalar o lançador">
        <ol class="ajuda">
          <li>
            Guarde as senhas no <b>Cofre</b>, numa pasta em que só os técnicos certos estejam (ex.:
            "VNC Prefeitura", com a senha; "Aspia", com usuário e senha).
          </li>
          <li>
            Crie aqui um perfil para cada forma de acesso e escolha a senha do cofre. Em
            <b>Faixas de IP</b>, informe as redes em que o perfil é o mais provável (ex.:
            <code>10.30.0.0/16</code> para as escolas): na ficha da máquina ele já vem sugerido.
          </li>
          <li>
            Em cada computador de técnico, uma vez: <b>Baixar o lançador</b>, extrair, copiar para a
            pasta os programas (tvnviewer.exe, aspia_client.exe...) e executar
            <code>instalar.ps1</code> com o PowerShell. Não precisa ser administrador.
          </li>
          <li>
            Na ficha, <b>Acesso remoto</b> gera um pedido que vale uma vez por 60 segundos. O lançador
            troca o pedido pela conexão e abre o programa. Quem pediu, qual máquina e qual senha foi
            usada ficam na auditoria, no histórico da máquina e na trilha do cofre.
          </li>
        </ol>
        <p class="ajuda-nota">
          Para usar a senha, o técnico precisa da permissão do cofre e estar na pasta da senha. VNC e
          Aspia recebem a senha pela linha de comando, porque é assim que esses programas funcionam. RustDesk
          por IP exige "Permitir acesso direto por IP" ligado na máquina.
        </p>
      </el-collapse-item>
    </el-collapse>
  </ContentWrap>

  <el-dialog v-model="dialogo" :title="form.id ? 'Editar perfil' : 'Novo perfil'" width="620px">
    <el-form ref="formRef" :model="form" :rules="regras" label-position="top">
      <div class="grade">
        <el-form-item label="Nome" prop="nome">
          <el-input v-model="form.nome" maxlength="60" placeholder="Ex.: VNC Prefeitura" />
        </el-form-item>
        <el-form-item label="Programa" prop="programa">
          <el-select v-model="form.programa" class="w-full" @change="aoTrocarPrograma">
            <el-option v-for="p in programas" :key="p.chave" :label="p.rotulo" :value="p.chave" />
          </el-select>
        </el-form-item>
        <el-form-item label="Porta">
          <el-input-number
            v-model="form.porta"
            :max="65535"
            :min="1"
            :placeholder="String(portaPadrao(form.programa))"
            class="!w-full"
            controls-position="right"
          />
        </el-form-item>
        <el-form-item label="Senha no cofre">
          <el-select
            v-model="form.segredoId"
            class="w-full"
            clearable
            filterable
            placeholder="Nenhuma: o programa pede na tela"
          >
            <el-option v-for="s in segredos" :key="s.id" :label="rotuloSegredo(s)" :value="s.id" />
          </el-select>
        </el-form-item>
      </div>
      <p v-if="programaAtual && !programaAtual.aceitaSenha" class="dica">
        {{ programaAtual.rotulo }} não aceita senha vinda de fora: abre já conectando e pede a senha na
        tela. Para entrar sem digitar, use o TightVNC, que também conecta nos servidores VNC.
      </p>
      <p v-if="programaAtual?.pedeUsuario" class="dica">
        {{ programaAtual.rotulo }} usa usuário e senha: preencha os dois no segredo do cofre.
      </p>
      <p v-if="!segredos.length" class="dica">
        Você não vê nenhuma senha do cofre. Peça para entrar na pasta ou cadastre a senha lá primeiro.
      </p>

      <template v-if="form.programa === 'aspia'">
        <div class="secao">Roteador do Aspia (opcional)</div>
        <div class="grade">
          <el-form-item label="Endereço do roteador">
            <el-input v-model="form.roteadorEndereco" placeholder="Ex.: 10.0.100.80" />
          </el-form-item>
          <el-form-item label="Porta do roteador">
            <el-input-number
              v-model="form.roteadorPorta"
              :max="65535"
              :min="1"
              class="!w-full"
              controls-position="right"
              placeholder="8060"
            />
          </el-form-item>
          <el-form-item class="col-2" label="Senha do roteador no cofre">
            <el-select v-model="form.roteadorSegredoId" class="w-full" clearable filterable>
              <el-option v-for="s in segredos" :key="s.id" :label="rotuloSegredo(s)" :value="s.id" />
            </el-select>
          </el-form-item>
        </div>
      </template>

      <div class="secao">Quando sugerir</div>
      <el-form-item label="Faixas de IP (uma por linha)" prop="faixas">
        <el-input
          v-model="form.faixas"
          :rows="3"
          placeholder="10.30.0.0/16&#10;10.31.4.0/24"
          type="textarea"
        />
      </el-form-item>
      <div class="grade">
        <el-form-item label="Ordem na lista">
          <el-input-number v-model="form.ordem" :min="0" class="!w-full" controls-position="right" />
        </el-form-item>
        <el-form-item label="Situação">
          <el-switch v-model="form.ativo" active-text="Ligado" inactive-text="Desligado" />
        </el-form-item>
      </div>
    </el-form>
    <template #footer>
      <el-button @click="dialogo = false">Cancelar</el-button>
      <el-button :loading="salvando" type="primary" @click="salvar">Salvar</el-button>
    </template>
  </el-dialog>

  <ImportarPlanilha
    ref="importador"
    :analisar="Inv.planilhaAcessoRemoto.analisar"
    :aplicar="Inv.planilhaAcessoRemoto.aplicar"
    desativar
    nome-plural="perfis"
    nome-singular="perfil"
    @importado="carregar"
  />
</template>

<script lang="ts" setup>
import download from '@/utils/download'
import { ElMessageBox } from 'element-plus'
import ImportarPlanilha from '@/components/ImportarPlanilha/index.vue'
import * as Inv from '@/api/inventario'
import * as CofreApi from '@/api/cofre'
import { checkPermi } from '@/utils/permission'

defineOptions({ name: 'InventarioAcessoRemoto' })
const message = useMessage()
const podeEditar = checkPermi(['inventario:acesso-remoto:update'])

const loading = ref(true)
const lista = ref<Inv.AcessoRemotoPerfil[]>([])
const programas = ref<Inv.AcessoRemotoPrograma[]>([])
const segredos = ref<CofreApi.Segredo[]>([])
const importador = ref<InstanceType<typeof ImportarPlanilha>>()

const dialogo = ref(false)
const salvando = ref(false)
const formRef = ref()
const vazio = (): Inv.AcessoRemotoPerfil => ({ nome: '', programa: 'tightvnc', ordem: 0, ativo: true })
const form = ref<Inv.AcessoRemotoPerfil>(vazio())
const FAIXA = /^[0-9a-fA-F:.]+(\/\d{1,3})?$/
const regras = {
  nome: [{ required: true, message: 'Informe o nome', trigger: 'blur' }],
  programa: [{ required: true, message: 'Escolha o programa', trigger: 'change' }],
  faixas: [
    {
      validator: (_: unknown, v: string, cb: (e?: Error) => void) => {
        const ruim = (v || '').split(/[\s,;]+/).find((f) => f && !FAIXA.test(f))
        cb(ruim ? new Error(`"${ruim}" não é faixa. Use o formato 10.20.0.0/16`) : undefined)
      },
      trigger: 'blur'
    }
  ]
}

const programaAtual = computed(() => programas.value.find((p) => p.chave === form.value.programa))
const portaPadrao = (chave?: string) => programas.value.find((p) => p.chave === chave)?.portaPadrao ?? ''
const rotuloSegredo = (s: CofreApi.Segredo) =>
  `${s.nome}${s.usuario ? ` (${s.usuario})` : ''} · ${s.pasta}`

const aoTrocarPrograma = () => {
  if (form.value.programa !== 'aspia') {
    form.value.roteadorEndereco = undefined
    form.value.roteadorPorta = undefined
    form.value.roteadorSegredoId = undefined
  }
}

const carregar = async () => {
  loading.value = true
  try {
    lista.value = await Inv.getAcessoRemotoPerfis()
  } finally {
    loading.value = false
  }
}

const carregarSegredos = async () => {
  if (!checkPermi(['cofre:segredo:usar'])) return
  try {
    segredos.value = await CofreApi.getSegredos({})
  } catch {
    segredos.value = []
  }
}

const abrir = (p?: Inv.AcessoRemotoPerfil) => {
  form.value = p ? { ...p } : vazio()
  dialogo.value = true
  formRef.value?.clearValidate()
}

const salvar = async () => {
  if (!(await formRef.value.validate().catch(() => false))) return
  salvando.value = true
  try {
    await Inv.salvarAcessoRemotoPerfil(form.value)
    message.success('Perfil salvo')
    dialogo.value = false
    await carregar()
  } finally {
    salvando.value = false
  }
}

const excluir = async (p: Inv.AcessoRemotoPerfil) => {
  await message.delConfirm(`Excluir o perfil "${p.nome}"? A senha continua no cofre.`)
  await Inv.excluirAcessoRemotoPerfil(p.id!)
  message.success('Excluído')
  await carregar()
}

const exportar = async () =>
  download.excel(await Inv.planilhaAcessoRemoto.exportar(), 'acesso-remoto.xlsx')

const baixarLancador = async () => {
  download.zip(await Inv.baixarLancadorAcessoRemoto(window.location.origin), 'cti-acesso.zip')
  ElMessageBox.alert(
    'Extraia o .zip, copie para a pasta os programas que você usa (tvnviewer.exe, aspia_client.exe...) e execute instalar.ps1 com o PowerShell. É uma vez por computador e não precisa ser administrador.',
    'Lançador de acesso remoto'
  )
}

onMounted(async () => {
  programas.value = await Inv.getAcessoRemotoProgramas()
  await Promise.all([carregar(), carregarSegredos()])
})
</script>

<style scoped>
.topo {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: flex-start;
  justify-content: space-between;
}

.topo > div:first-child {
  max-width: 720px;
}

.grade {
  display: grid;
  grid-template-columns: 1fr 1fr;
  column-gap: 14px;
}

.grade .col-2 {
  grid-column: span 2;
}

.secao {
  padding-top: 10px;
  margin: 6px 0 10px;
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-regular);
  border-top: 1px solid var(--el-border-color-lighter);
}

.dica {
  margin: -8px 0 12px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.ajuda {
  padding-left: 18px;
  margin: 0;
  line-height: 1.6;
}

.ajuda-nota {
  margin: 10px 0 0;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
