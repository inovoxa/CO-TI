<template>
  <div class="chat">
    <aside class="lista">
      <div class="p-10px">
        <el-input v-model="filtro" clearable placeholder="Procurar conversa">
          <template #prefix><Icon icon="ep:search" /></template>
        </el-input>
        <div class="mt-8px flex gap-6px">
          <el-button class="flex-1" plain size="small" type="primary" @click="abrirNova('direta')"
            >Nova conversa</el-button
          >
          <el-button class="flex-1" plain size="small" @click="abrirNova('grupo')"
            >Novo grupo</el-button
          >
          <el-button plain size="small" title="Buscar nas mensagens" @click="busca.visivel = true">
            <Icon icon="ep:search" />
          </el-button>
        </div>
        <div class="mt-6px flex flex-wrap items-center justify-between gap-6px">
          <el-checkbox v-model="abrirAoReceber" size="small"
            >Abrir janela ao receber mensagem</el-checkbox
          >
          <el-link v-if="podeAtivarAvisos" class="!text-12px" type="primary" @click="ativarAvisos"
            >Ativar avisos no navegador</el-link
          >
        </div>
      </div>
      <ChatLista
        :ativa-id="atualId"
        :carregadas="conversasCarregadas"
        :conversas="conversasVisiveis"
        :filtro="filtro"
        @abrir="(id: number) => abrir(id)"
      />
    </aside>

    <main class="principal">
      <el-empty v-if="!atualId" description="Escolha uma conversa ou comece uma nova" />
      <ChatPainel
        v-else
        ref="painelRef"
        :key="atualId"
        :ativo="paginaAtiva"
        :conversa-id="atualId"
        :ir-para-seq="irParaSeq"
        @saiu="fecharConversa"
      >
        <template #botoes>
          <el-button
            :plain="ausencia.dados.ativa"
            title="Resposta automática (férias ou ausência)"
            :type="ausencia.dados.ativa ? 'warning' : undefined"
            @click="abrirAusencia"
          >
            <Icon icon="ep:timer" />
          </el-button>
        </template>
      </ChatPainel>
    </main>

    <Dialog
      v-model="nova.visivel"
      :title="nova.tipo === 'grupo' ? 'Novo grupo' : 'Nova conversa'"
      width="480px"
    >
      <el-input
        v-if="nova.tipo === 'grupo'"
        v-model="nova.nome"
        class="mb-10px"
        maxlength="100"
        placeholder="Nome do grupo"
      />
      <el-input
        v-model="nova.busca"
        clearable
        placeholder="Procurar pessoa pelo nome ou login"
        @input="procurarPessoas"
      >
        <template #prefix><Icon icon="ep:search" /></template>
      </el-input>
      <div
        v-if="nova.tipo === 'grupo' && nova.escolhidos.length"
        class="my-8px flex flex-wrap gap-4px"
      >
        <el-tag v-for="p in nova.escolhidos" :key="p.id" closable @close="alternarPessoa(p)">{{
          p.nome
        }}</el-tag>
      </div>
      <el-scrollbar class="mt-8px" max-height="300px">
        <div v-for="p in nova.pessoas" :key="p.id" class="pessoa" @click="escolherPessoa(p)">
          <el-badge
            :hidden="!p.online && !p.inativo"
            is-dot
            :type="p.online ? 'success' : 'warning'"
            ><el-avatar :size="30" :src="p.avatar">{{ p.nome.charAt(0) }}</el-avatar></el-badge
          >
          <div class="min-w-0 flex-1">
            <div>{{ p.nome }}</div>
            <div class="text-12px text-[var(--el-text-color-secondary)]">{{ p.unidade }}</div>
          </div>
          <Icon v-if="nova.escolhidos.some((x) => x.id === p.id)" icon="ep:check" />
        </div>
      </el-scrollbar>
      <template v-if="nova.tipo === 'grupo'" #footer>
        <el-button
          :disabled="!nova.nome.trim() || !nova.escolhidos.length"
          type="primary"
          @click="criarGrupo"
          >Criar grupo</el-button
        >
      </template>
    </Dialog>

    <Dialog v-model="ausencia.visivel" title="Resposta automática" width="480px">
      <el-form label-position="top">
        <el-form-item label="Responder automaticamente">
          <el-switch v-model="ausencia.dados.ativa" />
        </el-form-item>
        <el-form-item label="Mensagem">
          <el-input
            v-model="ausencia.dados.mensagem"
            maxlength="500"
            placeholder="Ex.: Estou de férias até 20/11. Para assuntos urgentes, fale com a equipe do Service Desk."
            show-word-limit
            type="textarea"
          />
        </el-form-item>
        <div class="flex gap-10px">
          <el-form-item class="flex-1" label="De (opcional)">
            <el-date-picker
              v-model="ausencia.dados.inicio"
              class="!w-full"
              format="DD/MM/YYYY"
              type="date"
              value-format="YYYY-MM-DD"
            />
          </el-form-item>
          <el-form-item class="flex-1" label="Até (opcional)">
            <el-date-picker
              v-model="ausencia.dados.fim"
              class="!w-full"
              format="DD/MM/YYYY"
              type="date"
              value-format="YYYY-MM-DD"
            />
          </el-form-item>
        </div>
        <div class="text-12px text-[var(--el-text-color-secondary)]">
          Vale em conversas diretas, com no máximo uma resposta a cada 24 horas por conversa. Com
          data final, desliga sozinha.
        </div>
      </el-form>
      <template #footer>
        <el-button type="primary" @click="salvarAusencia">Salvar</el-button>
        <el-button @click="ausencia.visivel = false">Cancelar</el-button>
      </template>
    </Dialog>

    <Dialog v-model="busca.visivel" title="Buscar nas mensagens" width="600px">
      <el-input
        v-model="busca.texto"
        clearable
        placeholder="Digite ao menos 2 letras e tecle Enter"
        @keyup.enter="buscarMensagens"
      >
        <template #prefix><Icon icon="ep:search" /></template>
      </el-input>
      <el-empty v-if="busca.feita && !busca.achados.length" description="Nada encontrado" />
      <el-scrollbar class="mt-8px" max-height="400px">
        <div v-for="a in busca.achados" :key="a.mensagem.id" class="pessoa" @click="irPara(a)">
          <div class="min-w-0 flex-1">
            <div class="text-12px text-[var(--el-text-color-secondary)]">
              {{ a.conversa }} · {{ a.mensagem.remetente }} · {{ quando(a.mensagem.criadaEm) }}
            </div>
            <div class="truncate">{{ a.mensagem.conteudo }}</div>
          </div>
        </div>
      </el-scrollbar>
    </Dialog>
  </div>
</template>

<script lang="ts" setup>
import * as Api from '@/api/chat'
import { carregarConversas, iniciarChat, useChat } from './useChat'
import ChatLista from './ChatLista.vue'
import ChatPainel from './ChatPainel.vue'

/** Tela inteira do chat: a lista à esquerda e a conversa aberta à direita. */
defineOptions({ name: 'Chat' })
const message = useMessage()
const route = useRoute()
const { conversas, conversasCarregadas, abrirAoReceber, telaChatVisivel } = useChat()

const filtro = ref('')
const atualId = ref<number | null>(null)
const irParaSeq = ref<number>()
const painelRef = ref<InstanceType<typeof ChatPainel>>()
const paginaAtiva = ref(true)
const permissao = ref(typeof Notification === 'undefined' ? 'granted' : Notification.permission)
const podeAtivarAvisos = computed(() => permissao.value === 'default')

const conversasVisiveis = computed(() => {
  const f = filtro.value.trim().toLowerCase()
  return f ? conversas.value.filter((c) => c.nome?.toLowerCase().includes(f)) : conversas.value
})

const quando = (t?: number) => {
  if (!t) return ''
  const d = new Date(t)
  return d.toDateString() === new Date().toDateString()
    ? d.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })
    : d.toLocaleDateString('pt-BR', { day: '2-digit', month: '2-digit' })
}
const ativarAvisos = async () => {
  permissao.value = await Notification.requestPermission()
}

const abrir = async (id: number, seq?: number) => {
  if (atualId.value === id && seq) {
    await painelRef.value?.irParaMensagem(seq)
    return
  }
  irParaSeq.value = seq
  atualId.value = id
}
const fecharConversa = () => {
  atualId.value = null
}

const ausencia = reactive<{ visivel: boolean; dados: Api.Ausencia }>({
  visivel: false,
  dados: { ativa: false }
})
const abrirAusencia = async () => {
  ausencia.dados = await Api.getAusencia()
  ausencia.visivel = true
}
const salvarAusencia = async () => {
  await Api.salvarAusencia(ausencia.dados)
  ausencia.visivel = false
  message.success(
    ausencia.dados.ativa ? 'Resposta automática ligada' : 'Resposta automática desligada'
  )
}

const nova = reactive<{
  visivel: boolean
  tipo: string
  nome: string
  busca: string
  pessoas: Api.Pessoa[]
  escolhidos: Api.Pessoa[]
}>({
  visivel: false,
  tipo: 'direta',
  nome: '',
  busca: '',
  pessoas: [],
  escolhidos: []
})
const abrirNova = async (tipo: string) => {
  Object.assign(nova, { visivel: true, tipo, nome: '', busca: '', escolhidos: [] })
  nova.pessoas = await Api.getPessoas('')
}
let atraso: any
const procurarPessoas = () => {
  clearTimeout(atraso)
  atraso = setTimeout(async () => (nova.pessoas = await Api.getPessoas(nova.busca)), 250)
}
const alternarPessoa = (p: Api.Pessoa) => {
  const i = nova.escolhidos.findIndex((x) => x.id === p.id)
  if (i >= 0) nova.escolhidos.splice(i, 1)
  else nova.escolhidos.push(p)
}
const escolherPessoa = async (p: Api.Pessoa) => {
  if (nova.tipo === 'grupo') return alternarPessoa(p)
  const id = await Api.abrirDireta(p.id)
  nova.visivel = false
  await carregarConversas(true)
  await abrir(id)
}
const criarGrupo = async () => {
  const id = await Api.criarGrupo({ nome: nova.nome, membros: nova.escolhidos.map((p) => p.id) })
  nova.visivel = false
  await carregarConversas(true)
  await abrir(id)
}

const busca = reactive<{ visivel: boolean; texto: string; feita: boolean; achados: Api.Achado[] }>({
  visivel: false,
  texto: '',
  feita: false,
  achados: []
})
const buscarMensagens = async () => {
  busca.achados = await Api.buscar(busca.texto)
  busca.feita = true
}
const irPara = async (a: Api.Achado) => {
  busca.visivel = false
  await abrir(a.mensagem.conversaId, a.mensagem.seq)
}

// link direto: /chat?conversa=123 (o "abrir na tela inteira" da janela)
watch(
  () => route.query.conversa,
  (v) => v && route.path === '/chat' && abrir(Number(v)),
  { immediate: true }
)

const mostrar = (v: boolean) => {
  paginaAtiva.value = v
  telaChatVisivel.value = v
}
onMounted(() => {
  iniciarChat()
  mostrar(true)
  Api.getAusencia()
    .then((a) => (ausencia.dados = a))
    .catch(() => {})
  carregarConversas(true)
})
onActivated(() => mostrar(true))
onDeactivated(() => mostrar(false))
onBeforeUnmount(() => mostrar(false))
</script>

<style scoped>
.chat {
  display: flex;
  height: calc(100vh - 110px);
  min-height: 420px;
  overflow: hidden;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
}

.lista {
  display: flex;
  width: 300px;
  flex-direction: column;
  flex-shrink: 0;
  border-right: 1px solid var(--el-border-color-lighter);
}

.principal {
  display: flex;
  min-width: 0;
  flex: 1;
  flex-direction: column;
  justify-content: center;
}

.pessoa {
  display: flex;
  padding: 6px 8px;
  cursor: pointer;
  border-radius: 4px;
  align-items: center;
  gap: 8px;
}

.pessoa:hover {
  background: var(--el-fill-color-light);
}

@media (width <= 768px) {
  .lista {
    width: 40%;
    min-width: 150px;
  }
}
</style>
