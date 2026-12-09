<template>
  <el-alert
    v-if="resumo && !resumo.podeRevelar"
    class="mb-12px"
    :closable="false"
    show-icon
    title="Para ver senhas, ative a verificação em duas etapas em Meu perfil."
    type="warning"
  />

  <ContentWrap>
    <div class="flex flex-wrap items-center gap-10px">
      <span class="font-500">Unidade</span>
      <el-select
        v-model="unidadeId"
        class="!w-280px"
        filterable
        placeholder="Todas as unidades"
        @change="trocarUnidade"
      >
        <el-option :value="TODAS" label="Todas as unidades" />
        <el-option v-for="u in unidades" :key="u.id" :label="u.nome" :value="u.id" />
        <el-option v-if="temSemUnidade" :value="SEM_UNIDADE" label="Sem unidade (geral)" />
      </el-select>
      <span class="nota">Mostra só as pastas daquela unidade em que você é membro.</span>

      <div
        v-if="resumo?.exigeCodigo && resumo.podeRevelar"
        class="ml-auto flex items-center gap-8px"
      >
        <template v-if="restanteAberto > 0">
          <el-tag type="success">
            <Icon class="mr-4px" icon="ep:unlock" />Cofre aberto · fecha em
            {{ tempo(restanteAberto) }}
          </el-tag>
          <el-button size="small" @click="fechar">Fechar agora</el-button>
        </template>
        <template v-else>
          <el-tag type="info"><Icon class="mr-4px" icon="ep:lock" />Cofre fechado</el-tag>
          <el-button size="small" type="primary" @click="pedirCodigo()">Abrir com código</el-button>
        </template>
      </div>
    </div>
  </ContentWrap>

  <el-row :gutter="12">
    <el-col :lg="7" :span="24">
      <ContentWrap>
        <div class="mb-10px flex items-center justify-between">
          <span class="font-600">Pastas</span>
          <el-button link type="primary" @click="abrirPasta()">
            <Icon class="mr-4px" icon="ep:plus" /> Nova pasta
          </el-button>
        </div>
        <el-empty
          v-if="resumo && !pastasVisiveis.length"
          :image-size="60"
          :description="
            resumo.pastas.length
              ? 'Nenhuma pasta desta unidade'
              : 'Você ainda não está em nenhuma pasta'
          "
        />
        <div
          v-for="p in pastasVisiveis"
          :key="p.id"
          :class="['pasta', { ativa: pastaId === p.id }]"
          @click="escolherPasta(p)"
        >
          <div class="min-w-0 flex-1">
            <div class="truncate font-500">{{ p.nome }}</div>
            <div v-if="p.unidade && unidadeId === TODAS" class="nota truncate">
              <Icon class="mr-2px" icon="ep:office-building" :size="11" />{{ p.unidade }}
            </div>
            <div class="nota truncate">
              {{
                p.meuPapel
                  ? `${p.totalSegredos} senha(s) · ${papel(p.meuPapel)}`
                  : 'Você não é membro'
              }}
            </div>
          </div>
          <el-button v-if="p.podeGerenciar" link @click.stop="abrirMembros(p)" title="Membros">
            <Icon icon="ep:user" />
          </el-button>
          <el-button v-if="p.podeGerenciar" link @click.stop="abrirPasta(p)" title="Editar pasta">
            <Icon icon="ep:edit" />
          </el-button>
          <el-button v-if="p.podeGerenciar" link @click.stop="apagarPasta(p)" title="Excluir pasta">
            <Icon icon="ep:delete" />
          </el-button>
        </div>
      </ContentWrap>
    </el-col>

    <el-col :lg="17" :span="24">
      <ContentWrap>
        <div class="mb-12px flex flex-wrap items-center gap-8px">
          <el-input
            v-model="busca"
            class="!w-280px"
            clearable
            placeholder="Buscar por nome, usuário ou endereço"
            @clear="carregarSegredos"
            @keyup.enter="carregarSegredos"
          >
            <template #prefix><Icon icon="ep:search" /></template>
          </el-input>
          <el-button @click="carregarSegredos">Buscar</el-button>
          <el-button v-if="pastaId" link @click="escolherPasta()">Ver todas as pastas</el-button>
          <el-button
            class="ml-auto"
            :disabled="!podeCadastrar"
            plain
            type="primary"
            @click="abrirSegredo()"
          >
            <Icon class="mr-4px" icon="ep:plus" /> Nova senha
          </el-button>
        </div>

        <el-empty
          v-if="!loading && !segredos.length"
          :image-size="60"
          description="Nenhuma senha encontrada"
        />
        <el-table v-else v-loading="loading" :data="segredos">
          <el-table-column label="Nome" min-width="190">
            <template #default="{ row }">
              <div class="flex items-center gap-4px">
                <span class="truncate" :title="row.nome">{{ row.nome }}</span>
                <el-tooltip
                  v-if="row.trocarPorSaida > 0"
                  :content="`${row.trocarPorSaida} pessoa(s) que não têm mais acesso viram esta senha depois da última troca. Troque a senha.`"
                >
                  <el-tag class="shrink-0" size="small" type="warning">Trocar</el-tag>
                </el-tooltip>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="Usuário" min-width="140" show-overflow-tooltip>
            <template #default="{ row }">
              <span v-if="row.usuario">{{ row.usuario }}</span>
              <el-button v-if="row.usuario" link @click="copiar(row.usuario, 'Usuário copiado')">
                <Icon icon="ep:copy-document" />
              </el-button>
            </template>
          </el-table-column>
          <el-table-column label="Endereço" min-width="150" show-overflow-tooltip>
            <template #default="{ row }">
              <a v-if="ehLink(row.url)" :href="row.url" rel="noopener noreferrer" target="_blank">
                {{ row.url }}
              </a>
              <span v-else>{{ row.url }}</span>
            </template>
          </el-table-column>
          <el-table-column v-if="!pastaId" label="Pasta" min-width="140">
            <template #default="{ row }">
              <div class="truncate" :title="row.pasta">{{ row.pasta }}</div>
              <div
                v-if="unidadeId === TODAS && row.unidade"
                class="nota truncate"
                :title="row.unidade"
              >
                {{ row.unidade }}
              </div>
            </template>
          </el-table-column>
          <el-table-column label="Senha trocada em" width="150">
            <template #default="{ row }">{{
              formatDate(row.senhaAlteradaEm, 'DD/MM/YYYY HH:mm')
            }}</template>
          </el-table-column>
          <el-table-column align="right" fixed="right" label="" width="190">
            <template #default="{ row }">
              <el-button link type="primary" @click="ver(row)">Ver</el-button>
              <el-button v-if="row.podeEditar" link @click="abrirSegredo(row)">Editar</el-button>
              <el-button
                v-if="row.podeEditar"
                link
                title="Histórico: quem viu e alterou"
                @click="abrirHistorico(row)"
              >
                <Icon icon="ep:clock" />
              </el-button>
              <el-button
                v-if="row.podeEditar"
                link
                title="Excluir"
                type="danger"
                @click="apagarSegredo(row)"
              >
                <Icon icon="ep:delete" />
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </ContentWrap>
    </el-col>
  </el-row>

  <el-dialog
    v-model="codigo.visivel"
    title="Abrir o cofre"
    width="min(380px, 94vw)"
    @closed="codigo.valor = ''"
    @opened="codigoRef?.focus()"
  >
    <p class="mb-10px">
      Digite o código de 6 dígitos do seu autenticador. O cofre fica aberto por alguns minutos e
      depois pede de novo.
    </p>
    <el-input
      ref="codigoRef"
      v-model="codigo.valor"
      autocomplete="one-time-code"
      inputmode="numeric"
      maxlength="7"
      placeholder="000000"
      size="large"
      @keyup.enter="confirmarCodigo"
    />
    <template #footer>
      <el-button @click="codigo.visivel = false">Cancelar</el-button>
      <el-button :loading="codigo.enviando" type="primary" @click="confirmarCodigo"
        >Abrir</el-button
      >
    </template>
  </el-dialog>

  <el-dialog
    v-model="historico.visivel"
    :title="`Histórico: ${historico.nome}`"
    width="min(760px, 94vw)"
  >
    <p class="nota mb-8px">
      Lido da trilha de auditoria. Quem aparece como "sem acesso hoje" saiu da pasta ou foi
      desativado: se viu a senha depois da última troca, troque a senha.
    </p>
    <el-table
      v-loading="historico.carregando"
      :data="historico.lista"
      max-height="420"
      size="small"
    >
      <el-table-column label="Quando" width="160">
        <template #default="{ row }">{{ formatDate(row.momento) }}</template>
      </el-table-column>
      <el-table-column label="O quê" width="90">
        <template #default="{ row }">{{ ACOES[row.acao] ?? row.acao }}</template>
      </el-table-column>
      <el-table-column label="Pessoa" min-width="160">
        <template #default="{ row }">
          {{ row.pessoa }}
          <el-tag v-if="row.userId && !row.temAcesso" class="ml-4px" size="small" type="danger">
            sem acesso hoje
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="Unidade" min-width="130" prop="unidade" show-overflow-tooltip />
      <el-table-column label="IP" prop="ip" width="120" />
    </el-table>
  </el-dialog>

  <!-- senha aberta: some sozinha e não fica na memória da tela -->
  <el-dialog
    v-model="aberto.visivel"
    :title="aberto.nome"
    width="min(520px, 94vw)"
    @closed="esquecer"
  >
    <p class="nota mb-8px">Esta consulta fica registrada na trilha de auditoria.</p>
    <el-input :model-value="aberto.senha" readonly>
      <template #append>
        <el-button
          @click="
            copiar(aberto.senha, 'Senha copiada. A área de transferência será limpa em 30 s', true)
          "
        >
          <Icon icon="ep:copy-document" />
        </el-button>
      </template>
    </el-input>
    <template v-if="aberto.notas">
      <div class="mb-4px mt-12px font-500">Notas</div>
      <el-input :model-value="aberto.notas" :rows="4" readonly type="textarea" />
    </template>
    <p class="nota mt-8px">Esta janela fecha sozinha em {{ aberto.restante }} s.</p>
  </el-dialog>

  <el-dialog
    v-model="formSegredo.visivel"
    :title="formSegredo.d.id ? 'Editar senha' : 'Nova senha'"
    width="min(560px, 94vw)"
  >
    <el-form ref="segredoRef" :model="formSegredo.d" :rules="regrasSegredo" label-position="top">
      <el-form-item label="Pasta" prop="pastaId">
        <el-select v-model="formSegredo.d.pastaId" class="w-full">
          <el-option v-for="p in pastasEditaveis" :key="p.id" :label="p.nome" :value="p.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="Nome" prop="nome">
        <el-input
          v-model="formSegredo.d.nome"
          maxlength="200"
          placeholder="Ex.: Firewall da sede"
        />
      </el-form-item>
      <el-form-item label="Usuário">
        <el-input v-model="formSegredo.d.usuario" autocomplete="off" maxlength="200" />
      </el-form-item>
      <el-form-item label="Endereço">
        <el-input v-model="formSegredo.d.url" maxlength="500" placeholder="https://..." />
      </el-form-item>
      <el-form-item :label="formSegredo.d.id ? 'Nova senha (vazia mantém a atual)' : 'Senha'">
        <el-input
          v-model="formSegredo.d.senha"
          autocomplete="new-password"
          maxlength="4096"
          show-password
          type="password"
        >
          <template #append>
            <el-button @click="formSegredo.d.senha = CofreApi.gerarSenha()">Gerar</el-button>
          </template>
        </el-input>
      </el-form-item>
      <el-form-item v-if="!formSegredo.d.id" label="Notas (cifradas)">
        <el-input v-model="formSegredo.d.notas" :rows="3" maxlength="8000" type="textarea" />
      </el-form-item>
      <el-form-item v-else label="Notas (cifradas)">
        <el-checkbox v-model="formSegredo.trocarNotas">Substituir as notas atuais</el-checkbox>
        <el-input
          v-if="formSegredo.trocarNotas"
          v-model="formSegredo.d.notas"
          :rows="3"
          maxlength="8000"
          placeholder="Vazio apaga as notas"
          type="textarea"
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="formSegredo.visivel = false">Cancelar</el-button>
      <el-button :loading="salvando" type="primary" @click="gravarSegredo">Salvar</el-button>
    </template>
  </el-dialog>

  <el-dialog
    v-model="formPasta.visivel"
    :title="formPasta.id ? 'Editar pasta' : 'Nova pasta'"
    width="min(460px, 94vw)"
  >
    <el-form label-position="top">
      <el-form-item label="Nome" required>
        <el-input v-model="formPasta.nome" maxlength="120" />
      </el-form-item>
      <el-form-item label="Descrição">
        <el-input v-model="formPasta.descricao" maxlength="500" />
      </el-form-item>
      <el-form-item label="Unidade">
        <el-tree-select
          v-model="formPasta.unidadeId"
          :data="arvoreUnidades"
          :props="defaultProps"
          check-strictly
          class="w-full"
          clearable
          filterable
          node-key="id"
          placeholder="Geral (sem unidade)"
        />
        <div class="nota"
          >Serve para filtrar. Quem vê as senhas continua sendo só quem é membro da pasta.</div
        >
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="formPasta.visivel = false">Cancelar</el-button>
      <el-button
        :disabled="!formPasta.nome.trim()"
        :loading="salvando"
        type="primary"
        @click="gravarPasta"
      >
        Salvar
      </el-button>
    </template>
  </el-dialog>

  <el-dialog
    v-model="painelMembros.visivel"
    :title="`Membros: ${painelMembros.pasta?.nome ?? ''}`"
    width="min(620px, 94vw)"
  >
    <div class="mb-12px flex flex-wrap gap-8px">
      <UsuarioSelect v-model="painelMembros.novoUserId" class="!w-260px" />
      <el-select v-model="painelMembros.novoPapel" class="!w-180px">
        <el-option v-for="o in CofreApi.PAPEIS" :key="o.valor" :label="o.rotulo" :value="o.valor" />
      </el-select>
      <el-button :disabled="!painelMembros.novoUserId" type="primary" @click="incluirMembro"
        >Incluir</el-button
      >
    </div>
    <el-table :data="painelMembros.lista" size="small">
      <el-table-column label="Pessoa" min-width="180" prop="nome" />
      <el-table-column label="Papel" width="200">
        <template #default="{ row }">
          <el-select :model-value="row.papel" size="small" @change="(v) => mudarPapel(row, v)">
            <el-option
              v-for="o in CofreApi.PAPEIS"
              :key="o.valor"
              :label="o.rotulo"
              :value="o.valor"
            />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column align="right" label="" width="90">
        <template #default="{ row }">
          <el-button link type="danger" @click="tirarMembro(row)">Tirar</el-button>
        </template>
      </el-table-column>
    </el-table>
    <p class="nota mt-10px">
      Ao tirar alguém da pasta, troque as senhas que essa pessoa conhecia. A trilha de auditoria
      mostra quais ela viu.
    </p>
  </el-dialog>
</template>

<script lang="ts" setup>
import UsuarioSelect from '@/components/UsuarioSelect/index.vue'
import * as CofreApi from '@/api/cofre'
import { formatDate } from '@/utils/formatTime'
import * as DeptApi from '@/api/system/dept'
import { defaultProps, handleTree } from '@/utils/tree'

defineOptions({ name: 'CofreSenhas' })

const message = useMessage()
const SEGUNDOS_ABERTA = 60
const SEGUNDOS_AREA_TRANSFERENCIA = 30

const resumo = ref<CofreApi.Resumo>()
const pastaId = ref<number>()

// ------------------------------------------------------------ unidade escolhida

const TODAS = -1
const SEM_UNIDADE = 0
const CHAVE_UNIDADE = 'coti.cofre.unidade'
const unidadeId = ref<number>(Number(localStorage.getItem(CHAVE_UNIDADE) ?? TODAS))

// só as unidades das pastas que a pessoa vê; o nome vem do cadastro de unidades
const unidades = computed(() => {
  const m = new Map<number, string>()
  for (const p of resumo.value?.pastas ?? [])
    if (p.unidadeId) m.set(p.unidadeId, p.unidade || `#${p.unidadeId}`)
  return [...m].map(([id, nome]) => ({ id, nome })).sort((a, b) => a.nome.localeCompare(b.nome))
})
const temSemUnidade = computed(() => (resumo.value?.pastas ?? []).some((p) => !p.unidadeId))
const daUnidade = (p: { unidadeId?: number }) =>
  unidadeId.value === TODAS ||
  (unidadeId.value === SEM_UNIDADE ? !p.unidadeId : p.unidadeId === unidadeId.value)
const pastasVisiveis = computed(() => (resumo.value?.pastas ?? []).filter(daUnidade))

const trocarUnidade = () => {
  localStorage.setItem(CHAVE_UNIDADE, String(unidadeId.value))
  if (pastaId.value && !pastasVisiveis.value.some((p) => p.id === pastaId.value))
    pastaId.value = undefined
  carregarSegredos()
}

// unidade guardada que não existe mais entre as pastas: volta para todas
const conferirUnidade = () => {
  const v = unidadeId.value
  const existe =
    v === TODAS ||
    (v === SEM_UNIDADE ? temSemUnidade.value : unidades.value.some((u) => u.id === v))
  if (!existe) unidadeId.value = TODAS
}

const arvoreUnidades = ref<any[]>([])
const carregarArvoreUnidades = async () => {
  if (!arvoreUnidades.value.length)
    arvoreUnidades.value = handleTree(await DeptApi.getSimpleDeptList())
}

// ------------------------------------------------------------ cofre aberto com código

const restanteAberto = ref(0)
let relogioCofre: ReturnType<typeof setInterval> | undefined
const tempo = (s: number) => `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`

const contarAberto = (segundos?: number | null) => {
  restanteAberto.value = segundos ?? 0
  if (relogioCofre) clearInterval(relogioCofre)
  relogioCofre = undefined
  if (restanteAberto.value > 0) {
    relogioCofre = setInterval(() => {
      restanteAberto.value--
      if (restanteAberto.value <= 0) {
        clearInterval(relogioCofre)
        relogioCofre = undefined
        esquecer()
      }
    }, 1000)
  }
}

const cofreAberto = () => !resumo.value?.exigeCodigo || restanteAberto.value > 0

const codigoRef = ref()
const codigo = reactive({ visivel: false, valor: '', enviando: false })
let depoisDeAbrir: (() => void) | undefined

const pedirCodigo = (depois?: () => void) => {
  depoisDeAbrir = depois
  codigo.visivel = true
}

const confirmarCodigo = async () => {
  const v = codigo.valor.replace(/\s/g, '')
  if (!/^\d{6}$/.test(v)) {
    message.warning('O código tem 6 dígitos')
    return
  }
  codigo.enviando = true
  try {
    contarAberto(await CofreApi.abrirCofre(v))
    codigo.visivel = false
    const depois = depoisDeAbrir
    depoisDeAbrir = undefined
    depois?.()
  } catch {
    // o aviso do servidor (código errado, muitas tentativas) já apareceu; a janela segue pedindo o código
  } finally {
    codigo.enviando = false
    codigo.valor = ''
  }
}

const fechar = async () => {
  await CofreApi.fecharCofre()
  contarAberto(0)
  esquecer()
}

// ------------------------------------------------------------ histórico

const ACOES: Record<string, string> = { vista: 'Viu', criada: 'Criou', alterada: 'Alterou' }
const historico = reactive({
  visivel: false,
  nome: '',
  carregando: false,
  lista: [] as CofreApi.Evento[]
})

const abrirHistorico = async (s: CofreApi.Segredo) => {
  historico.nome = s.nome
  historico.lista = []
  historico.visivel = true
  historico.carregando = true
  try {
    historico.lista = await CofreApi.getHistorico(s.id)
  } finally {
    historico.carregando = false
  }
}
const busca = ref('')
const segredos = ref<CofreApi.Segredo[]>([])
const loading = ref(false)
const salvando = ref(false)
const segredoRef = ref()

const papel = (v?: number) => CofreApi.PAPEIS.find((o) => o.valor === v)?.rotulo ?? ''
// endereço digitado por alguém: só vira link se for http(s), para nunca abrir javascript:
const ehLink = (url?: string) => !!url && /^https?:\/\//i.test(url)
const pastasEditaveis = computed(() =>
  (resumo.value?.pastas ?? []).filter((p) => (p.meuPapel ?? 0) >= 2)
)
const podeCadastrar = computed(() => pastasEditaveis.value.length > 0)

const carregarResumo = async () => {
  resumo.value = await CofreApi.getResumo()
  contarAberto(resumo.value.segundosAberto)
  conferirUnidade()
}

const carregarSegredos = async () => {
  loading.value = true
  try {
    segredos.value = await CofreApi.getSegredos({
      pastaId: pastaId.value,
      unidadeId: pastaId.value || unidadeId.value === TODAS ? undefined : unidadeId.value,
      busca: busca.value || undefined
    })
  } finally {
    loading.value = false
  }
}

const escolherPasta = (p?: CofreApi.Pasta) => {
  if (p && !p.meuPapel) {
    message.warning(
      'Você administra o cofre, mas não é membro desta pasta. Inclua-se em Membros para ver as senhas.'
    )
    return
  }
  pastaId.value = p?.id
  carregarSegredos()
}

// ------------------------------------------------------------ ver e copiar

const aberto = reactive({ visivel: false, nome: '', senha: '', notas: '', restante: 0 })
let relogio: ReturnType<typeof setInterval> | undefined

const esquecer = () => {
  if (relogio) clearInterval(relogio)
  relogio = undefined
  aberto.visivel = false
  aberto.senha = ''
  aberto.notas = ''
}

const ver = async (s: CofreApi.Segredo) => {
  if (!cofreAberto()) {
    pedirCodigo(() => ver(s))
    return
  }
  let r: { senha: string; notas?: string }
  try {
    r = await CofreApi.revelarSegredo(s.id)
  } catch {
    // o aviso do servidor já apareceu; o cofre pode ter fechado (tempo esgotado ou fechado em outra aba)
    await carregarResumo()
    return
  }
  aberto.nome = s.nome
  aberto.senha = r.senha
  aberto.notas = r.notas ?? ''
  aberto.restante = SEGUNDOS_ABERTA
  aberto.visivel = true
  if (relogio) clearInterval(relogio)
  relogio = setInterval(() => {
    aberto.restante--
    if (aberto.restante <= 0) esquecer()
  }, 1000)
}

const copiar = async (texto: string, aviso: string, limpar = false) => {
  try {
    await navigator.clipboard.writeText(texto)
  } catch {
    message.error('O navegador não deixou copiar. Selecione o texto e copie à mão.')
    return
  }
  message.success(aviso)
  if (limpar) {
    setTimeout(() => {
      // o navegador recusa quando a aba está sem foco
      navigator.clipboard
        .writeText('')
        .catch(() =>
          message.warning(
            'Não deu para limpar a área de transferência: copie outro texto por cima da senha.'
          )
        )
    }, SEGUNDOS_AREA_TRANSFERENCIA * 1000)
  }
}

onDeactivated(esquecer)
onBeforeUnmount(() => {
  esquecer()
  if (relogioCofre) clearInterval(relogioCofre)
})
// ao voltar para a tela, o tempo do cofre pode ter mudado (fechado em outra aba)
onActivated(() => {
  if (resumo.value) carregarResumo()
})

// ------------------------------------------------------------ senhas

const formVazio = (): CofreApi.SegredoReq => ({
  nome: '',
  usuario: '',
  url: '',
  senha: '',
  notas: ''
})
const formSegredo = reactive({ visivel: false, trocarNotas: false, d: formVazio() })
const regrasSegredo = {
  pastaId: [{ required: true, message: 'Escolha a pasta', trigger: 'change' }],
  nome: [{ required: true, message: 'Informe o nome', trigger: 'blur' }]
}

const abrirSegredo = (s?: CofreApi.Segredo) => {
  formSegredo.trocarNotas = false
  formSegredo.d = s
    ? {
        id: s.id,
        pastaId: s.pastaId,
        nome: s.nome,
        usuario: s.usuario,
        url: s.url,
        senha: '',
        notas: ''
      }
    : {
        ...formVazio(),
        pastaId: pastasEditaveis.value.some((p) => p.id === pastaId.value)
          ? pastaId.value
          : pastasEditaveis.value[0]?.id
      }
  formSegredo.visivel = true
}

const gravarSegredo = async () => {
  await segredoRef.value.validate()
  const d = { ...formSegredo.d }
  if (d.id && !formSegredo.trocarNotas) delete d.notas
  salvando.value = true
  try {
    await CofreApi.salvarSegredo(d)
    message.success('Senha salva')
    formSegredo.visivel = false
    formSegredo.d = formVazio()
    await Promise.all([carregarResumo(), carregarSegredos()])
  } finally {
    salvando.value = false
  }
}

const apagarSegredo = async (s: CofreApi.Segredo) => {
  await message.confirm(`Excluir a senha "${s.nome}"? Não dá para desfazer.`)
  await CofreApi.excluirSegredo(s.id)
  message.success('Senha excluída')
  await Promise.all([carregarResumo(), carregarSegredos()])
}

// ------------------------------------------------------------ pastas e membros

const formPasta = reactive({
  visivel: false,
  id: undefined as number | undefined,
  nome: '',
  descricao: '',
  unidadeId: undefined as number | undefined
})

const abrirPasta = (p?: CofreApi.Pasta) => {
  formPasta.id = p?.id
  formPasta.nome = p?.nome ?? ''
  formPasta.descricao = p?.descricao ?? ''
  // pasta nova já vem na unidade escolhida no topo
  formPasta.unidadeId = p ? p.unidadeId : unidadeId.value > 0 ? unidadeId.value : undefined
  formPasta.visivel = true
  carregarArvoreUnidades()
}

const gravarPasta = async () => {
  salvando.value = true
  try {
    await CofreApi.salvarPasta({
      id: formPasta.id,
      nome: formPasta.nome,
      descricao: formPasta.descricao,
      unidadeId: formPasta.unidadeId
    })
    formPasta.visivel = false
    await carregarResumo()
  } finally {
    salvando.value = false
  }
}

const apagarPasta = async (p: CofreApi.Pasta) => {
  await message.confirm(`Excluir a pasta "${p.nome}"? Ela precisa estar vazia.`)
  await CofreApi.excluirPasta(p.id)
  if (pastaId.value === p.id) pastaId.value = undefined
  await Promise.all([carregarResumo(), carregarSegredos()])
}

const painelMembros = reactive({
  visivel: false,
  pasta: undefined as CofreApi.Pasta | undefined,
  lista: [] as CofreApi.Membro[],
  novoUserId: undefined as number | undefined,
  novoPapel: 1
})

const carregarMembros = async () => {
  painelMembros.lista = await CofreApi.getMembros(painelMembros.pasta!.id)
}

const abrirMembros = async (p: CofreApi.Pasta) => {
  painelMembros.pasta = p
  painelMembros.novoUserId = undefined
  painelMembros.novoPapel = 1
  await carregarMembros()
  painelMembros.visivel = true
}

const aposMudarMembros = async () => {
  await Promise.all([carregarMembros(), carregarResumo()])
}

const incluirMembro = async () => {
  await CofreApi.salvarMembro({
    pastaId: painelMembros.pasta!.id,
    userId: painelMembros.novoUserId!,
    papel: painelMembros.novoPapel
  })
  painelMembros.novoUserId = undefined
  await aposMudarMembros()
}

const mudarPapel = async (m: CofreApi.Membro, novo: number) => {
  await CofreApi.salvarMembro({ pastaId: painelMembros.pasta!.id, userId: m.userId, papel: novo })
  await aposMudarMembros()
}

const tirarMembro = async (m: CofreApi.Membro) => {
  await message.confirm(
    `Tirar ${m.nome} da pasta? Depois, troque as senhas que essa pessoa conhecia.`
  )
  await CofreApi.removerMembro(painelMembros.pasta!.id, m.userId)
  await aposMudarMembros()
}

onMounted(async () => {
  await carregarResumo()
  await carregarSegredos()
})
</script>

<style scoped>
.pasta {
  display: flex;
  padding: 8px 10px;
  cursor: pointer;
  border-radius: 6px;
  align-items: center;
  gap: 4px;
}

.pasta:hover {
  background: var(--el-fill-color-light);
}

.pasta.ativa {
  background: var(--el-color-primary-light-9);
}

.nota {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
