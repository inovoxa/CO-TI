<!-- Chat interno em janela flutuante (canto inferior direito), como a do assistente. Abre pelo ícone do cabeçalho ou
     sozinha quando chega mensagem; não tira a pessoa da conversa em que está: a nova aparece como aviso no topo. -->
<template>
  <transition name="chat-janela">
    <div
      v-show="janela.aberta"
      class="chat-janela"
      :style="{ right: assistenteAberto && !estreita ? '440px' : '20px' }"
      role="dialog"
      aria-label="Chat interno"
    >
      <div class="barra">
        <div class="titulo">
          <span class="avatar"><Icon icon="ep:chat-dot-round" :size="16" /></span>
          <div class="min-w-0">
            <div class="font-bold leading-18px">Chat interno</div>
            <div class="sub">{{ subtitulo }}</div>
          </div>
        </div>
        <div class="flex items-center gap-2px">
          <el-tooltip
            :content="
              abrirAoReceber
                ? 'Abre sozinha ao chegar mensagem: clique para desligar'
                : 'Não abre sozinha: clique para abrir ao chegar mensagem'
            "
            placement="bottom"
          >
            <el-button link @click="abrirAoReceber = !abrirAoReceber">
              <Icon :icon="abrirAoReceber ? 'fa:bell-o' : 'fa:bell-slash-o'" />
            </el-button>
          </el-tooltip>
          <el-tooltip content="Abrir na tela inteira" placement="bottom">
            <el-button link @click="telaInteira"><Icon icon="ep:full-screen" /></el-button>
          </el-tooltip>
          <el-tooltip content="Fechar" placement="bottom">
            <el-button link @click="fecharJanela"><Icon icon="ep:close" /></el-button>
          </el-tooltip>
        </div>
      </div>

      <div v-if="novas.length" class="novas">
        <span class="mr-4px">Nova mensagem:</span>
        <el-tag
          v-for="n in novas"
          :key="n.id"
          class="cursor-pointer"
          closable
          size="small"
          type="danger"
          @click="abrirJanela(n.id)"
          @close="janela.novas = janela.novas.filter((x) => x !== n.id)"
          >{{ n.nome }}</el-tag
        >
      </div>

      <ChatPainel
        v-if="janela.conversaId"
        :key="janela.conversaId"
        :ativo="janela.aberta"
        compacto
        :conversa-id="janela.conversaId"
        @saiu="janela.conversaId = null"
        @voltar="janela.conversaId = null"
      />
      <template v-else>
        <div class="procura">
          <el-input
            v-model="busca"
            clearable
            placeholder="Procurar conversa ou pessoa"
            size="small"
            @input="procurar"
          >
            <template #prefix><Icon icon="ep:search" /></template>
          </el-input>
        </div>
        <ChatLista
          :carregadas="conversasCarregadas"
          compacto
          :conversas="listaVisivel"
          :filtro="busca"
          @abrir="(id: number) => abrirJanela(id)"
        />
        <template v-if="pessoas.length">
          <div class="rotulo">Começar conversa com</div>
          <div class="pessoas">
            <div v-for="p in pessoas" :key="p.id" class="pessoa" @click="conversarCom(p)">
              <el-badge
                :hidden="!p.online && !p.inativo"
                is-dot
                :type="p.online ? 'success' : 'warning'"
              >
                <el-avatar :size="26" :src="p.avatar">{{ p.nome.charAt(0) }}</el-avatar>
              </el-badge>
              <div class="min-w-0 flex-1">
                <div class="truncate">{{ p.nome }}</div>
                <div class="truncate text-11px text-[var(--el-text-color-secondary)]">{{
                  p.unidade
                }}</div>
              </div>
            </div>
          </div>
        </template>
      </template>
    </div>
  </transition>
</template>

<script lang="ts" setup>
import * as Api from '@/api/chat'
import { assistenteAberto } from '@/components/AssistenteFlutuante/estado'
import { abrirJanela, carregarConversas, fecharJanela, iniciarChat, useChat } from './useChat'
import ChatLista from './ChatLista.vue'
import ChatPainel from './ChatPainel.vue'

const router = useRouter()
const { janela, conversas, conversasCarregadas, abrirAoReceber, naoLidas, nomeDaConversa } =
  useChat()

const estreita = ref(window.innerWidth <= 900)
const aoRedimensionar = () => (estreita.value = window.innerWidth <= 900)

const subtitulo = computed(() =>
  naoLidas.value
    ? `${naoLidas.value} não lida${naoLidas.value > 1 ? 's' : ''}`
    : 'Conversas com a equipe'
)
const novas = computed(() => janela.novas.map((id) => ({ id, nome: nomeDaConversa(id) })))

// ------------------------------------------------------------------ lista e procura
const busca = ref('')
const pessoas = ref<Api.Pessoa[]>([])
const listaVisivel = computed(() => {
  const f = busca.value.trim().toLowerCase()
  return f ? conversas.value.filter((c) => c.nome?.toLowerCase().includes(f)) : conversas.value
})
let atraso: ReturnType<typeof setTimeout> | undefined
const procurar = () => {
  clearTimeout(atraso)
  const t = busca.value.trim()
  if (t.length < 2) {
    pessoas.value = []
    return
  }
  atraso = setTimeout(async () => {
    const achadas: Api.Pessoa[] = await Api.getPessoas(t).catch(() => [])
    // quem já tem conversa direta aparece na lista de cima
    const comConversa = new Set(
      conversas.value.filter((c) => c.tipo === 'direta').map((c) => c.outroId)
    )
    pessoas.value = achadas.filter((p) => !comConversa.has(p.id)).slice(0, 8)
  }, 250)
}
const conversarCom = async (p: Api.Pessoa) => {
  const id = await Api.abrirDireta(p.id)
  busca.value = ''
  pessoas.value = []
  await carregarConversas(true)
  abrirJanela(id)
}

const telaInteira = () => {
  const id = janela.conversaId
  fecharJanela()
  router.push({ path: '/chat', query: id ? { conversa: String(id) } : {} })
}

watch(
  () => janela.aberta,
  (aberta) => aberta && carregarConversas()
)

onMounted(() => {
  iniciarChat()
  window.addEventListener('resize', aoRedimensionar)
})
onBeforeUnmount(() => window.removeEventListener('resize', aoRedimensionar))
</script>

<style lang="scss" scoped>
.chat-janela {
  position: fixed;
  bottom: 20px;
  z-index: 2000;
  display: flex;
  width: 380px;
  height: min(600px, calc(100vh - 90px));
  overflow: hidden;
  background: var(--el-bg-color-overlay);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 14px;
  box-shadow: var(--el-box-shadow-dark);
  transition: right 0.2s ease;
  flex-direction: column;
}

@media (width <= 520px) {
  .chat-janela {
    right: 12px !important;
    bottom: 12px;
    width: calc(100vw - 24px);
    height: calc(100vh - 80px);
  }
}

.barra {
  display: flex;
  padding: 10px 10px 8px 14px;
  border-bottom: 1px solid var(--el-border-color-lighter);
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.titulo {
  display: flex;
  min-width: 0;
  align-items: center;
  gap: 10px;
}

.avatar {
  display: inline-flex;
  width: 32px;
  height: 32px;
  color: #fff;
  background: var(--el-color-primary);
  border-radius: 50%;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
}

.sub {
  overflow: hidden;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.novas {
  display: flex;
  padding: 6px 10px;
  font-size: 12px;
  background: var(--el-color-danger-light-9);
  flex-wrap: wrap;
  align-items: center;
  gap: 4px;
}

.procura {
  padding: 8px 10px;
}

.rotulo {
  padding: 6px 10px 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  border-top: 1px solid var(--el-border-color-lighter);
}

.pessoas {
  max-height: 180px;
  overflow-y: auto;
}

.pessoa {
  display: flex;
  padding: 6px 10px;
  cursor: pointer;
  align-items: center;
  gap: 8px;
}

.pessoa:hover {
  background: var(--el-fill-color-light);
}

.chat-janela-enter-active,
.chat-janela-leave-active {
  transition:
    opacity 0.18s ease,
    transform 0.18s ease;
}

.chat-janela-enter-from,
.chat-janela-leave-to {
  opacity: 0;
  transform: translateY(12px);
}
</style>
