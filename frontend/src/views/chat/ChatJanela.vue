<!-- Chat interno em janela flutuante (canto inferior direito), como a do assistente. Abre pelo ícone do cabeçalho ou
     sozinha quando chega mensagem; não tira a pessoa da conversa em que está: a nova aparece como aviso no topo. -->
<template>
  <ChatJanelaSolta
    v-for="s in soltasVisiveis"
    :key="s.id"
    :conversa-id="s.id"
    :direita="s.direita"
    :minimizada="s.minimizada"
    :seq="s.seq"
  />
  <transition name="chat-janela">
    <div
      v-show="janela.aberta"
      class="chat-janela"
      :style="{ right: `${base}px` }"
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
        <div class="acoes">
          <el-tooltip v-if="!janela.conversaId" content="Nova conversa" placement="bottom">
            <el-button link @click="novaConversa"><Icon icon="ep:edit-pen" /></el-button>
          </el-tooltip>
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
          <el-tooltip
            :content="
              somLigado
                ? 'Som de mensagem nova ligado: clique para desligar'
                : 'Sem som de mensagem nova: clique para ligar'
            "
            placement="bottom"
          >
            <el-button link @click="somLigado = !somLigado">
              <Icon :icon="somLigado ? 'fa:volume-up' : 'fa:volume-off'" />
            </el-button>
          </el-tooltip>
          <el-tooltip
            v-if="janela.conversaId && cabem"
            content="Abrir em janela separada (para conversar com outra pessoa ao mesmo tempo)"
            placement="bottom"
          >
            <el-button link @click="abrirSolta(janela.conversaId!, base)"
              ><Icon icon="ep:copy-document"
            /></el-button>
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
        <Icon class="shrink-0" icon="ep:bell-filled" :size="13" />
        <span class="shrink-0">Nova mensagem de</span>
        <button
          v-for="n in novas"
          :key="n.id"
          class="nova"
          type="button"
          @click="mostrarConversa(n.id, base)"
        >
          {{ n.nome }}
          <Icon
            icon="ep:close"
            :size="11"
            title="Dispensar"
            @click.stop="janela.novas = janela.novas.filter((x) => x !== n.id)"
          />
        </button>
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
            ref="campoBusca"
            v-model="busca"
            clearable
            placeholder="Procurar conversa ou pessoa"
            @input="procurar"
          >
            <template #prefix><Icon icon="ep:search" /></template>
          </el-input>
          <div v-if="!busca && conversas.length" class="filtros">
            <button
              v-for="f in FILTROS"
              :key="f.id"
              class="filtro"
              :class="{ ativo: filtro === f.id }"
              type="button"
              @click="filtro = f.id"
            >
              {{ f.nome }}
              <span v-if="f.id === 'naoLidas' && naoLidas" class="filtro-num">{{ naoLidas }}</span>
            </button>
          </div>
        </div>
        <ChatLista
          :carregadas="conversasCarregadas"
          compacto
          :conversas="listaVisivel"
          :filtro="busca"
          :vazio="vazioDoFiltro"
          @abrir="(id: number) => mostrarConversa(id, base)"
        />
        <div v-if="busca.trim().length >= 2" class="comecar">
          <div class="rotulo">Começar conversa com</div>
          <div v-if="procurando" class="dica">Procurando…</div>
          <div v-else-if="!pessoas.length" class="dica">Ninguém mais com esse nome</div>
          <div class="pessoas">
            <div
              v-for="p in pessoas"
              :key="p.id"
              class="pessoa"
              role="button"
              tabindex="0"
              @click="conversarCom(p)"
              @keydown.enter="conversarCom(p)"
            >
              <span class="foto">
                <el-avatar
                  :size="36"
                  :src="p.avatar"
                  :style="p.avatar ? undefined : { background: corDoAvatar(p.nome) }"
                  >{{ iniciais(p.nome) }}</el-avatar
                >
                <span
                  v-if="p.online || p.inativo"
                  class="status"
                  :class="p.online ? 'online' : 'inativo'"
                ></span>
              </span>
              <div class="min-w-0 flex-1">
                <div class="truncate font-500">{{ p.nome }}</div>
                <div class="truncate text-12px text-[var(--el-text-color-secondary)]">{{
                  p.unidade || 'Sem unidade'
                }}</div>
              </div>
              <Icon class="seta" icon="ep:chat-line-round" :size="16" />
            </div>
          </div>
        </div>
        <!-- o texto procurado também nas mensagens: abre a conversa já na mensagem -->
        <div
          v-if="busca.trim().length >= 3 && (achados.length || procurandoMensagens)"
          class="comecar"
        >
          <div class="rotulo">Mensagens</div>
          <div v-if="procurandoMensagens && !achados.length" class="dica">Procurando…</div>
          <div
            v-for="a in achados"
            :key="a.mensagem.id"
            class="achado"
            role="button"
            tabindex="0"
            @click="abrirAchado(a)"
            @keydown.enter="abrirAchado(a)"
          >
            <div class="achado-topo">
              <b class="truncate">{{ a.conversa }}</b>
              <span>{{ quando(a.mensagem.criadaEm) }}</span>
            </div>
            <div class="achado-texto">
              <span class="quem">{{ a.mensagem.remetente }}:</span> {{ a.mensagem.conteudo }}
            </div>
          </div>
        </div>
      </template>
    </div>
  </transition>
</template>

<script lang="ts" setup>
import * as Api from '@/api/chat'
import { assistenteAberto } from '@/components/AssistenteFlutuante/estado'
import {
  abrirSolta,
  cabemSoltas,
  carregarConversas,
  fecharJanela,
  iniciarChat,
  LARGURA_PRINCIPAL,
  LARGURA_SOLTA,
  mostrarConversa,
  useChat,
  VAO
} from './useChat'
import ChatJanelaSolta from './ChatJanelaSolta.vue'
import ChatLista from './ChatLista.vue'
import ChatPainel from './ChatPainel.vue'
import { corDoAvatar, iniciais, quando } from './aparencia'

const router = useRouter()
const {
  janela,
  soltas,
  conversas,
  conversasCarregadas,
  abrirAoReceber,
  somLigado,
  naoLidas,
  nomeDaConversa
} = useChat()

const largura = ref(window.innerWidth)
const aoRedimensionar = () => (largura.value = window.innerWidth)
const estreita = computed(() => largura.value <= 900)
/** Distância da borda direita: abre espaço para o assistente quando ele está aberto */
const base = computed(() => (assistenteAberto.value && !estreita.value ? 440 : 20))

// ------------------------------------------------------------------ janelas soltas
const LARGURA_MINIMIZADA = 240
const cabem = computed(() => {
  void largura.value // recalcula ao redimensionar
  return cabemSoltas(base.value)
})
/** As mais novas que cabem, da principal para a esquerda; minimizadas ocupam menos */
const soltasVisiveis = computed(() => {
  let direita = base.value + (janela.aberta ? LARGURA_PRINCIPAL + VAO : 0)
  return (cabem.value ? soltas.slice(-cabem.value) : [])
    .reverse()
    .map((s) => {
      const r = { ...s, direita }
      direita += (s.minimizada ? LARGURA_MINIMIZADA : LARGURA_SOLTA) + VAO
      return r
    })
})

const subtitulo = computed(() =>
  naoLidas.value
    ? `${naoLidas.value} não lida${naoLidas.value > 1 ? 's' : ''}`
    : 'Conversas com a equipe'
)
const novas = computed(() => janela.novas.map((id) => ({ id, nome: nomeDaConversa(id) })))

// ------------------------------------------------------------------ lista e procura
const busca = ref('')
const campoBusca = ref()
const pessoas = ref<Api.Pessoa[]>([])
const procurando = ref(false)

const FILTROS = [
  { id: 'todas', nome: 'Todas' },
  { id: 'naoLidas', nome: 'Não lidas' },
  { id: 'grupos', nome: 'Grupos' }
] as const
type Filtro = (typeof FILTROS)[number]['id']
const filtro = ref<Filtro>('todas')

const listaVisivel = computed(() => {
  const f = busca.value.trim().toLowerCase()
  // procurando por nome, o filtro de cima não atrapalha
  if (f) return conversas.value.filter((c) => c.nome?.toLowerCase().includes(f))
  if (filtro.value === 'naoLidas') return conversas.value.filter((c) => c.naoLidas > 0)
  if (filtro.value === 'grupos') return conversas.value.filter((c) => c.tipo === 'grupo')
  return conversas.value
})
const vazioDoFiltro = computed(() => {
  if (busca.value.trim() || !conversas.value.length) return undefined
  if (filtro.value === 'naoLidas') return 'Tudo lido por aqui'
  if (filtro.value === 'grupos') return 'Você não está em nenhum grupo'
  return undefined
})

/** Mensagens com o texto procurado (a partir de 3 letras), as mais recentes */
const achados = ref<Api.Achado[]>([])
const procurandoMensagens = ref(false)
const abrirAchado = (a: Api.Achado) =>
  mostrarConversa(a.mensagem.conversaId, base.value, a.mensagem.seq)

let atraso: ReturnType<typeof setTimeout> | undefined
const procurar = () => {
  clearTimeout(atraso)
  const t = busca.value.trim()
  if (t.length < 3) {
    achados.value = []
    procurandoMensagens.value = false
  } else {
    procurandoMensagens.value = true
  }
  if (t.length < 2) {
    pessoas.value = []
    procurando.value = false
    return
  }
  procurando.value = true
  atraso = setTimeout(async () => {
    const achadas: Api.Pessoa[] = await Api.getPessoas(t).catch(() => [])
    if (busca.value.trim() !== t) return // já digitou outra coisa
    // quem já tem conversa direta aparece na lista de cima
    const comConversa = new Set(
      conversas.value.filter((c) => c.tipo === 'direta').map((c) => c.outroId)
    )
    pessoas.value = achadas.filter((p) => !comConversa.has(p.id)).slice(0, 8)
    procurando.value = false
    if (t.length >= 3) {
      const msgs = await Api.buscar(t).catch(() => [])
      if (busca.value.trim() !== t) return
      achados.value = msgs.slice(0, 8)
      procurandoMensagens.value = false
    }
  }, 250)
}
/** Nova conversa começa pela procura: põe o cursor no campo. */
const novaConversa = () => {
  filtro.value = 'todas'
  nextTick(() => campoBusca.value?.focus())
}
const conversarCom = async (p: Api.Pessoa) => {
  const id = await Api.abrirDireta(p.id)
  busca.value = ''
  pessoas.value = []
  await carregarConversas(true)
  mostrarConversa(id, base.value)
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
  padding: 10px 8px 10px 14px;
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

.acoes {
  display: flex;
  align-items: center;
  gap: 2px;
}

.acoes :deep(.el-button) {
  width: 30px;
  height: 30px;
  margin: 0;
  font-size: 16px;
  color: var(--el-text-color-secondary);
  border-radius: 50%;
}

.acoes :deep(.el-button:hover) {
  color: var(--el-text-color-primary);
  background: var(--el-fill-color-light);
}

.novas {
  display: flex;
  padding: 7px 12px;
  font-size: 12px;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border-bottom: 1px solid var(--el-color-primary-light-7);
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.nova {
  display: inline-flex;
  padding: 2px 8px;
  font-size: 12px;
  font-weight: 600;
  color: #fff;
  cursor: pointer;
  background: var(--el-color-primary);
  border: 0;
  border-radius: 10px;
  align-items: center;
  gap: 4px;
}

.nova:hover {
  background: var(--el-color-primary-dark-2);
}

.procura {
  padding: 10px 12px 8px;
}

/* busca em pílula, como a caixa de escrever */
.procura :deep(.el-input__wrapper) {
  padding: 0 12px;
  background: var(--el-fill-color-light);
  border-radius: 18px;
  box-shadow: none;
}

.procura :deep(.el-input__wrapper.is-focus) {
  background: var(--el-bg-color);
  box-shadow: 0 0 0 1px var(--el-color-primary-light-5);
}

.procura :deep(.el-input__inner) {
  height: 34px;
}

.filtros {
  display: flex;
  margin-top: 8px;
  gap: 6px;
}

.filtro {
  display: inline-flex;
  padding: 4px 12px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  cursor: pointer;
  background: var(--el-fill-color-light);
  border: 0;
  border-radius: 14px;
  align-items: center;
  gap: 5px;
  transition:
    background 0.12s,
    color 0.12s;
}

.filtro:hover {
  background: var(--el-fill-color);
}

.filtro.ativo {
  font-weight: 600;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}

.filtro-num {
  min-width: 16px;
  padding: 0 4px;
  font-size: 10px;
  line-height: 16px;
  color: #fff;
  background: var(--el-color-primary);
  border-radius: 8px;
}

.comecar {
  border-top: 1px solid var(--el-border-color-lighter);
}

.rotulo {
  padding: 10px 12px 4px;
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.04em;
  color: var(--el-color-primary);
  text-transform: uppercase;
}

.dica {
  padding: 4px 12px 10px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.achado {
  padding: 7px 12px;
  cursor: pointer;
  border-radius: 8px;
}

.achado:hover,
.achado:focus-visible {
  background: var(--el-fill-color-light);
  outline: none;
}

.achado-topo {
  display: flex;
  font-size: 12px;
  justify-content: space-between;
  gap: 8px;
}

.achado-topo span {
  color: var(--el-text-color-secondary);
  flex-shrink: 0;
}

.achado-texto {
  display: -webkit-box;
  overflow: hidden;
  font-size: 13px;
  color: var(--el-text-color-regular);
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.achado-texto .quem {
  color: var(--el-text-color-secondary);
}

.pessoas {
  max-height: 200px;
  overflow-y: auto;
}

.pessoa {
  display: flex;
  padding: 8px 12px;
  cursor: pointer;
  outline: none;
  align-items: center;
  gap: 12px;
}

.pessoa:hover,
.pessoa:focus-visible {
  background: var(--el-fill-color-light);
}

.pessoa .seta {
  color: var(--el-text-color-placeholder);
  opacity: 0;
  transition: opacity 0.12s;
}

.pessoa:hover .seta {
  color: var(--el-color-primary);
  opacity: 1;
}

.foto {
  position: relative;
  flex-shrink: 0;
}

.foto :deep(.el-avatar) {
  font-size: 13px;
  font-weight: 600;
  color: #fff;
}

.status {
  position: absolute;
  right: 0;
  bottom: 0;
  width: 10px;
  height: 10px;
  border: 2px solid var(--el-bg-color-overlay);
  border-radius: 50%;
}

.status.online {
  background: var(--el-color-success);
}

.status.inativo {
  background: var(--el-color-warning);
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
