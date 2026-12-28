<!-- Uma conversa aberta: topo, mensagens e caixa de escrever. Serve à tela do chat e à janela flutuante (compacto). -->
<template>
  <div
    class="painel"
    :class="{ compacto, arrastando }"
    @dragenter.prevent="aoArrastar"
    @dragover.prevent="aoArrastar"
    @dragleave="aoSairArrasto"
    @drop.prevent="aoSoltar"
  >
    <el-empty
      v-if="!atual"
      :description="carregandoConversa ? 'Carregando…' : 'Conversa não encontrada'"
    />
    <template v-else>
      <header class="topo">
        <div class="flex min-w-0 items-center gap-6px">
          <el-button
            v-if="compacto && !solta"
            link
            title="Voltar para a lista"
            @click="$emit('voltar')"
          >
            <Icon icon="ep:arrow-left" />
          </el-button>
          <span class="foto-topo">
            <el-avatar
              :size="compacto ? 30 : 36"
              :src="atual.tipo === 'direta' ? atual.avatar : undefined"
              :style="
                atual.tipo === 'direta' && atual.avatar
                  ? undefined
                  : { background: corDoAvatar(atual.nome) }
              "
            >
              <Icon v-if="atual.tipo === 'grupo'" icon="ep:user-filled" :size="16" />
              <template v-else>{{ iniciais(atual.nome) }}</template>
            </el-avatar>
            <i
              v-if="atual.tipo === 'direta' && !atual.desativado && (atual.online || atual.inativo)"
              class="presenca"
              :class="atual.online ? 'online' : 'inativo'"
              :title="presenca(atual)"
            ></i>
          </span>
          <div class="min-w-0">
            <div class="nome-conversa">
              <Icon v-if="atual.fixada" class="mr-2px" icon="fa:thumb-tack" :size="12" />
              {{ atual.nome }}
              <Icon
                v-if="atual.silenciada"
                class="ml-2px"
                icon="fa:bell-slash-o"
                :size="12"
                title="Silenciada"
              />
            </div>
            <div class="sub">
              <template v-if="digitandoAgora">
                <span class="digitando">{{ digitandoAgora }}</span>
              </template>
              <template v-else-if="atual.tipo === 'direta'">
                <span v-if="atual.unidade" class="unidade" :title="atual.unidade"
                  ><Icon class="mr-2px" icon="ep:office-building" :size="11" />{{ atual.unidade }} ·
                </span>
                {{ atual.desativado ? 'Desativada no sistema' : presenca(atual) }}
                <el-tag v-if="atual.ausente" class="ml-4px" size="small" type="warning">
                  Ausente{{ atual.ausenteAte ? ` até ${dataBr(atual.ausenteAte)}` : '' }}
                </el-tag>
              </template>
              <template v-else>{{ atual.membros?.length }} pessoas</template>
            </div>
          </div>
        </div>
        <div class="flex shrink-0 items-center">
          <el-tooltip content="Procurar nesta conversa" placement="bottom">
            <el-button link @click="alternarProcura">
              <Icon icon="ep:search" />
            </el-button>
          </el-tooltip>
          <template v-if="!compacto">
            <el-tooltip content="Arquivos trocados nesta conversa" placement="bottom">
              <el-button link @click="abrirArquivos">
                <Icon icon="ep:folder-opened" />
              </el-button>
            </el-tooltip>
            <el-tooltip
              :content="atual.fixada ? 'Desafixar' : 'Fixar no topo da lista'"
              placement="bottom"
            >
              <el-button link @click="alternar('fixada')">
                <Icon icon="fa:thumb-tack" :class="{ 'opacity-40': !atual.fixada }" />
              </el-button>
            </el-tooltip>
            <el-tooltip
              :content="
                atual.silenciada
                  ? 'Voltar a avisar'
                  : 'Silenciar: sem aviso e sem janela (menção ainda avisa)'
              "
              placement="bottom"
            >
              <el-button link @click="alternar('silenciada')">
                <Icon :icon="atual.silenciada ? 'fa:bell-slash-o' : 'fa:bell-o'" />
              </el-button>
            </el-tooltip>
            <el-button v-if="atual.tipo === 'grupo'" link title="Grupo" @click="abrirGrupo">
              <Icon icon="ep:setting" /><span class="ml-4px">Grupo</span>
            </el-button>
          </template>
          <!-- janela pequena: o resto num menu, para o nome da pessoa caber -->
          <el-dropdown v-else trigger="click" @command="aoComando">
            <el-button link title="Mais opções"><Icon icon="ep:more-filled" /></el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="arquivos">
                  <Icon class="mr-6px" icon="ep:folder-opened" />Arquivos da conversa
                </el-dropdown-item>
                <el-dropdown-item command="fixada">
                  <Icon class="mr-6px" icon="fa:thumb-tack" />{{
                    atual.fixada ? 'Desafixar' : 'Fixar no topo da lista'
                  }}
                </el-dropdown-item>
                <el-dropdown-item command="silenciada">
                  <Icon class="mr-6px" :icon="atual.silenciada ? 'fa:bell-o' : 'fa:bell-slash-o'" />{{
                    atual.silenciada ? 'Voltar a avisar' : 'Silenciar'
                  }}
                </el-dropdown-item>
                <el-dropdown-item v-if="atual.tipo === 'grupo'" command="grupo">
                  <Icon class="mr-6px" icon="ep:setting" />Grupo
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
          <!-- janela solta: minimizar e fechar -->
          <slot name="acoes"></slot>
        </div>
      </header>

      <div v-if="desconectado" class="aviso">Sem conexão em tempo real. Tentando reconectar…</div>

      <div v-if="procura.aberta" class="procura-conversa">
        <el-input
          ref="campoProcura"
          v-model="procura.texto"
          clearable
          placeholder="Procurar nesta conversa"
          size="small"
          @input="procurarNaConversa"
          @keydown.esc="fecharProcura"
        >
          <template #prefix><Icon icon="ep:search" /></template>
        </el-input>
        <el-button link title="Fechar a procura" @click="fecharProcura">
          <Icon icon="ep:close" />
        </el-button>
      </div>

      <div class="area-mensagens">
        <div v-if="procura.aberta && procura.texto.trim().length >= 2" class="achados">
          <div v-if="procura.buscando" class="dica">Procurando…</div>
          <div v-else-if="!procura.achados.length" class="dica">Nada encontrado nesta conversa</div>
          <div
            v-for="a in procura.achados"
            :key="a.mensagem.id"
            class="achado"
            role="button"
            tabindex="0"
            @click="irAoAchado(a)"
            @keydown.enter="irAoAchado(a)"
          >
            <div class="achado-topo">
              <b>{{ a.mensagem.remetente }}</b><span>{{ dataHora(a.mensagem.criadaEm) }}</span>
            </div>
            <div class="achado-texto">{{ a.mensagem.conteudo }}</div>
          </div>
        </div>
        <div ref="rolagem" class="mensagens" @scroll.passive="aoRolar">
          <div v-if="temMais" class="text-center">
            <el-button link :loading="carregandoMais" @click="carregarAntigas"
              >Mensagens anteriores</el-button
            >
          </div>
          <template v-for="m in mensagens" :key="m.clienteId || m.id">
            <div v-if="seqNovas && m.seq === seqNovas" class="divisor-novas">
              <span>Novas mensagens</span>
            </div>
            <ChatMensagem
              :admin="atual.papel === 'admin'"
              :grupo="atual.tipo === 'grupo'"
              :leitura="leitura(m)"
              :m="m"
              :meu-id="meuId"
              :minha="m.remetenteId === meuId"
              :pode-chamado="podeChamado"
              @apagar="apagar"
              @chamado="abrirChamado"
              @editar="iniciarEdicao"
              @encaminhar="abrirEncaminhar"
              @reagir="reagir"
              @reenviar="reenviar"
              @responder="(x: any) => responder(x)"
            />
          </template>
        </div>
        <transition name="ir-fim">
          <button
            v-if="longeDoFim"
            class="ir-fim"
            :class="{ com: novasAbaixo > 0 }"
            :title="
              novasAbaixo
                ? `${novasAbaixo} mensage${novasAbaixo > 1 ? 'ns novas' : 'm nova'}`
                : 'Ir para a última mensagem'
            "
            type="button"
            @click="irAoFim"
          >
            <span v-if="novasAbaixo" class="ir-fim-num">{{
              novasAbaixo > 99 ? '99+' : novasAbaixo
            }}</span>
            <Icon icon="ep:arrow-down" :size="18" />
          </button>
        </transition>
      </div>

      <footer class="compor">
        <div v-if="atual.desativado" class="contexto">
          <span>Esta pessoa foi desativada no sistema e não recebe mais mensagens.</span>
        </div>
        <template v-else>
          <div v-if="respondendo" class="contexto">
            <span class="truncate"
              >Respondendo a <b>{{ respondendo.remetente }}</b
              >: {{ resumoDe(respondendo).slice(0, 80) }}</span
            >
            <el-button link @click="respondendo = null"><Icon icon="ep:close" /></el-button>
          </div>
          <div v-if="editando" class="contexto">
            <span>Editando a mensagem</span>
            <el-button link @click="cancelarEdicao"><Icon icon="ep:close" /></el-button>
          </div>
          <div v-if="anexos.length || subindo" class="contexto flex-wrap">
            <el-tag
              v-for="a in anexos"
              :key="a.id"
              closable
              @close="anexos.splice(anexos.indexOf(a), 1)"
              >{{ a.nome }}</el-tag
            >
            <span v-if="subindo" class="text-[var(--el-text-color-secondary)]">
              <Icon class="is-loading mr-4px" icon="ep:loading" />Enviando arquivo…
            </span>
          </div>
          <div v-if="sugestoes.length" class="sugestoes">
            <div
              v-for="s in sugestoes"
              :key="s.id"
              class="sugestao"
              @mousedown.prevent="escolherMencao(s)"
              >{{ s.nome }}</div
            >
          </div>
          <!-- no jeito do WhatsApp: campo em pílula com emoji e clipe, e botão redondo de enviar -->
          <div class="linha-escrever">
            <div v-if="gravando" class="caixa gravacao">
              <el-button title="Descartar o áudio" @click="cancelarGravacao">
                <Icon icon="ep:delete" :size="18" />
              </el-button>
              <span class="ponto"></span>
              <span class="tempo">{{ relogioGravacao }}</span>
              <span class="ondas" aria-hidden="true">
                <i v-for="n in 18" :key="n" :style="{ animationDelay: `${(n * 137) % 900}ms` }"></i>
              </span>
              <span class="dica-gravacao">{{
                segundosGravados >= MAX_GRAVACAO - 15 ? 'Quase no limite' : 'Gravando'
              }}</span>
            </div>
            <div v-else class="caixa">
              <ChatEmojis @escolher="inserirEmoji" />
              <el-input
                ref="campo"
                v-model="texto"
                :autosize="{ minRows: 1, maxRows: compacto ? 5 : 7 }"
                class="campo"
                maxlength="10000"
                :placeholder="
                  compacto ? 'Mensagem' : 'Digite uma mensagem (@ menciona, Ctrl+V cola um print)'
                "
                type="textarea"
                @input="aoDigitar"
                @keydown.enter="aoEnter"
                @keydown.up="aoSetaCima"
                @paste="aoColar"
              />
              <el-upload
                v-if="config.anexosLigados"
                :auto-upload="false"
                :disabled="!!editando"
                :on-change="(f: any) => subir(f.raw)"
                :show-file-list="false"
                multiple
              >
                <el-button
                  :disabled="!!editando"
                  :loading="subindo"
                  :title="`Anexar ou colar um print (até ${config.anexoMaxMb} MB${config.anexosHoras ? `, apagado depois de ${config.anexosHoras} horas` : ''})`"
                  ><Icon icon="ep:paperclip" :size="18"
                /></el-button>
              </el-upload>
              <slot name="botoes"></slot>
            </div>
            <button
              v-if="gravando"
              class="enviar"
              title="Enviar o áudio"
              type="button"
              @click="concluirGravacao"
            >
              <Icon icon="ep:promotion" :size="18" />
            </button>
            <button
              v-else-if="podeGravar && !podeEnviar && !editando"
              class="enviar"
              :disabled="subindo"
              title="Gravar mensagem de voz"
              type="button"
              @click="comecarGravacao"
            >
              <Icon icon="ep:microphone" :size="20" />
            </button>
            <button
              v-else
              class="enviar"
              :disabled="!podeEnviar"
              :title="
                editando ? 'Salvar a edição (Enter)' : 'Enviar (Enter). Shift+Enter quebra a linha'
              "
              type="button"
              @click="enviar"
            >
              <Icon :icon="editando ? 'ep:check' : 'ep:promotion'" :size="18" />
            </button>
          </div>
        </template>
      </footer>
      <div v-if="arrastando" class="soltar">
        <Icon icon="ep:upload-filled" :size="32" />
        <div>Solte para anexar</div>
      </div>
    </template>

    <Dialog v-model="grupo.visivel" :title="atual?.nome" width="480px">
      <template v-if="atual?.papel === 'admin'">
        <div class="mb-10px flex gap-6px">
          <el-input v-model="grupo.nome" maxlength="100" placeholder="Novo nome do grupo" />
          <el-button :disabled="!grupo.nome.trim()" @click="renomear">Renomear</el-button>
        </div>
        <el-select
          v-model="grupo.novo"
          class="mb-10px w-full"
          :filter-method="procurarParaGrupo"
          filterable
          placeholder="Adicionar pessoa"
          @change="adicionar"
        >
          <el-option v-for="p in grupo.pessoas" :key="p.id" :label="p.nome" :value="p.id" />
        </el-select>
        <div class="mb-8px text-12px text-[var(--el-text-color-secondary)]">
          Quem entra agora só vê as mensagens a partir de agora.
        </div>
      </template>
      <el-scrollbar max-height="300px">
        <div v-for="p in atual?.membros" :key="p.id" class="pessoa">
          <el-badge
            :hidden="!p.online && !p.inativo"
            is-dot
            :type="p.online ? 'success' : 'warning'"
          >
            <el-avatar :size="28" :src="p.avatar">{{ p.nome.charAt(0) }}</el-avatar>
          </el-badge>
          <div class="min-w-0 flex-1">
            <div>{{ p.nome }} <el-tag v-if="p.papel === 'admin'" size="small">admin</el-tag></div>
            <div v-if="p.unidade" class="truncate text-12px text-[var(--el-text-color-secondary)]">
              {{ p.unidade }}
            </div>
          </div>
          <el-button
            v-if="atual?.papel === 'admin' && p.id !== meuId"
            link
            type="danger"
            @click="remover(p)"
            >Remover</el-button
          >
        </div>
      </el-scrollbar>
      <template #footer>
        <el-button plain type="danger" @click="sair">Sair do grupo</el-button>
      </template>
    </Dialog>

    <Dialog v-model="enc.visivel" title="Encaminhar mensagem" width="440px">
      <div v-if="enc.mensagem" class="contexto mb-10px">
        <span class="truncate"
          ><b>{{ enc.mensagem.remetente }}</b
          >: {{ resumoDe(enc.mensagem).slice(0, 120) }}</span
        >
      </div>
      <el-input v-model="enc.busca" class="mb-8px" clearable placeholder="Procurar conversa">
        <template #prefix><Icon icon="ep:search" /></template>
      </el-input>
      <el-scrollbar max-height="300px">
        <el-checkbox-group v-model="enc.ids" class="destinos">
          <el-checkbox
            v-for="c in destinos"
            :key="c.id"
            :disabled="!enc.ids.includes(c.id) && enc.ids.length >= 10"
            :value="c.id"
          >
            {{ c.nome }}
            <span v-if="c.tipo === 'grupo'" class="text-[var(--el-text-color-secondary)]">
              · grupo</span
            >
          </el-checkbox>
        </el-checkbox-group>
        <div v-if="!destinos.length" class="py-10px text-center text-12px">
          Nenhuma conversa com esse nome
        </div>
      </el-scrollbar>
      <div class="mt-6px text-12px text-[var(--el-text-color-secondary)]">
        Até 10 conversas. O texto e os anexos vão como uma mensagem nova, marcada como encaminhada.
      </div>
      <template #footer>
        <el-button
          :disabled="!enc.ids.length"
          :loading="enc.enviando"
          type="primary"
          @click="confirmarEncaminhar"
          >Encaminhar{{ enc.ids.length > 1 ? ` para ${enc.ids.length}` : '' }}</el-button
        >
        <el-button @click="enc.visivel = false">Cancelar</el-button>
      </template>
    </Dialog>

    <Dialog v-model="arquivos.visivel" title="Arquivos da conversa" width="520px">
      <div v-if="arquivos.carregando" class="py-20px text-center">
        <Icon class="is-loading mr-4px" icon="ep:loading" />Carregando…
      </div>
      <el-empty
        v-else-if="!arquivos.lista.length"
        description="Nenhum arquivo trocado nesta conversa"
        :image-size="60"
      />
      <el-scrollbar v-else max-height="420px">
        <div v-for="x in arquivos.lista" :key="x.anexo.id" class="arquivo">
          <Icon class="shrink-0" :icon="iconeDoArquivo(x.anexo)" :size="20" />
          <div class="min-w-0 flex-1">
            <div class="truncate font-medium">{{ x.anexo.nome }}</div>
            <div class="text-12px text-[var(--el-text-color-secondary)]">
              {{ x.remetente }} · {{ dataHora(x.enviadoEm) }} · {{ tamanho(x.anexo.tamanho) }}
            </div>
          </div>
          <el-button link title="Ver na conversa" @click="irAoArquivo(x)">
            <Icon icon="ep:position" />
          </el-button>
          <el-tag v-if="x.anexo.expirado" size="small" type="info">expirado</el-tag>
          <el-button v-else link title="Baixar" @click="baixarArquivo(x.anexo)">
            <Icon icon="ep:download" />
          </el-button>
        </div>
      </el-scrollbar>
    </Dialog>

    <ChamadoForm v-if="podeChamado" ref="chamadoRef" @success="chamadoAberto" />
  </div>
</template>

<script lang="ts" setup>
import * as Api from '@/api/chat'
import { checkPermi } from '@/utils/permission'
import { useUserStore } from '@/store/modules/user'
import { useMonitorSocket } from '@/hooks/web/useMonitorSocket'
import ChamadoForm from '@/views/itsm/chamado/ChamadoForm.vue'
import type { UserVO } from '@/api/system/user'
import { lembrarUsuarios } from '@/hooks/web/useUsuarios'
import {
  atualizarNaoLidas,
  carregarConversas,
  quemDigita,
  registrarAberta,
  useChat
} from './useChat'
import ChatMensagem from './ChatMensagem.vue'
import ChatEmojis from './ChatEmojis.vue'
import download from '@/utils/download'
import { corDoAvatar, ehAudio, iniciais, nomeDaGravacao } from './aparencia'

/** O painel confia no número sequencial: a mensagem nova entra pelo WebSocket e, se faltar alguma, ela é buscada. */
const props = defineProps<{
  conversaId: number
  /** Janela flutuante: topo com "voltar" e menos texto */
  compacto?: boolean
  /** Janela solta, uma por conversa, ao lado da principal: sem "voltar para a lista" */
  solta?: boolean
  /** O painel está à vista: conta como conversa aberta (sem aviso, marca como lida) */
  ativo?: boolean
  /** Ir direto para esta mensagem ao abrir (busca) */
  irParaSeq?: number
}>()
const emit = defineEmits(['voltar', 'saiu'])
const message = useMessage()
const meuId = useUserStore().getUser.id
const { ouvir, aoReconectar, conversas } = useChat()
const { status } = useMonitorSocket()
const podeChamado = checkPermi(['itsm:chamado:create'])

const atual = ref<Api.Conversa | null>(null)
const carregandoConversa = ref(false)
const mensagens = ref<any[]>([])
const temMais = ref(false)
const carregandoMais = ref(false)
const rolagem = ref<HTMLElement>()
const campo = ref()
const texto = ref('')
const anexos = ref<Api.Anexo[]>([])
const subindo = ref(false)
const respondendo = ref<any>(null)
const editando = ref<any>(null)
const mencoes = ref<Api.Membro[]>([])
const sugestoes = ref<Api.Membro[]>([])
const arrastando = ref(false)
const desconectado = computed(() => status.value !== 'OPEN')
const podeEnviar = computed(() => !!texto.value.trim() || anexos.value.length > 0)
const config = reactive<Api.ConfigChat>({ anexosLigados: true, anexoMaxMb: 5, anexosHoras: 0 })

const dataBr = (d: string) => d.split('-').reverse().join('/')
const presenca = (c: { online?: boolean; inativo?: boolean }) =>
  c.online ? 'Online' : c.inativo ? 'Inativo (portal aberto em segundo plano)' : 'Fora do chat'
const digitandoAgora = computed(() => {
  const nomes = quemDigita(props.conversaId)
  if (!nomes.length) return ''
  if (atual.value?.tipo === 'direta') return 'digitando…'
  return nomes.length === 1
    ? `${nomes[0]} está digitando…`
    : `${nomes.length} pessoas estão digitando…`
})

// ------------------------------------------------------------------ visto por
/** Mensagem minha, já gravada: quem dos outros membros leu até ela */
const leitura = (m: any) => {
  if (m.remetenteId !== meuId || !m.seq || m.tipo !== 'texto' || !atual.value?.membros)
    return undefined
  const outros = atual.value.membros.filter((p) => p.id !== meuId)
  if (!outros.length) return undefined
  return {
    lidos: outros.filter((p) => (p.ultimaLidaSeq || 0) >= m.seq).map((p) => p.nome),
    total: outros.length
  }
}

// ------------------------------------------------------------------ rolagem e leitura
const noFim = () => {
  const r = rolagem.value
  return !r || r.scrollHeight - r.scrollTop - r.clientHeight < 80
}
const rolarFim = () =>
  nextTick(() => rolagem.value && (rolagem.value.scrollTop = rolagem.value.scrollHeight))
const ultimaSeq = () => mensagens.value.reduce((s, m) => (m.seq && m.seq > s ? m.seq : s), 0)

const marcarLida = () => {
  const c = atual.value
  const seq = ultimaSeq()
  if (!c || !seq || !props.ativo || document.visibilityState !== 'visible' || !noFim()) return
  if (seq <= (c.ultimaLidaSeq || 0)) return
  c.ultimaLidaSeq = seq
  Api.marcarLida(c.id, seq)
    .then(atualizarNaoLidas)
    .catch(() => {})
}

/** Primeira mensagem não lida ao abrir: a linha "Novas mensagens" fica antes dela */
const seqNovas = ref<number>()
/** Lendo mensagens antigas: o botão de ir ao fim aparece, com as que chegaram desde então */
const longeDoFim = ref(false)
const novasAbaixo = ref(0)
const irAoFim = async () => {
  novasAbaixo.value = 0
  await rolarFim()
  marcarLida()
}

const carregar = async () => {
  const id = props.conversaId
  carregandoConversa.value = true
  respondendo.value = null
  cancelarEdicao()
  anexos.value = []
  fecharProcura()
  novasAbaixo.value = 0
  seqNovas.value = undefined
  try {
    const [c, lista] = await Promise.all([
      Api.getConversa(id),
      Api.getMensagens({ conversaId: id, limite: 50 })
    ])
    if (props.conversaId !== id) return
    atual.value = c
    mensagens.value = lista
    temMais.value = lista.length === 50
    const lidaAte = c.ultimaLidaSeq || 0
    seqNovas.value = lista.find(
      (m) => m.seq > lidaAte && m.remetenteId !== meuId && m.tipo !== 'sistema'
    )?.seq
    await rolarFim()
    if (props.irParaSeq) await irParaMensagem(props.irParaSeq)
    else if (seqNovas.value) {
      // muitas não lidas: começa pela primeira delas, e não pela última
      await nextTick()
      rolagem.value?.querySelector('.divisor-novas')?.scrollIntoView({ block: 'start' })
    }
    marcarLida()
    if (props.ativo && !props.compacto) campo.value?.focus()
  } catch {
    atual.value = null
  } finally {
    carregandoConversa.value = false
  }
}

const irParaMensagem = async (seq: number) => {
  // busca para trás até a mensagem estar na tela, sem limite por ser conversa que a pessoa já lê
  while (temMais.value && !mensagens.value.some((m) => m.seq === seq)) await carregarAntigas()
  await nextTick()
  const el = rolagem.value?.querySelector(`[data-seq="${seq}"]`)
  if (!el) return
  el.scrollIntoView({ block: 'center' })
  // destaca por um instante, para o olho achar a mensagem
  el.classList.remove('destaque')
  void (el as HTMLElement).offsetWidth
  el.classList.add('destaque')
  setTimeout(() => el.classList.remove('destaque'), 2200)
}

const carregarAntigas = async () => {
  if (!atual.value || carregandoMais.value) return
  const primeira = mensagens.value.find((m) => m.seq)
  if (!primeira) return
  carregandoMais.value = true
  const r = rolagem.value
  const altura = r?.scrollHeight || 0
  try {
    const l = await Api.getMensagens({
      conversaId: atual.value.id,
      antesDe: primeira.seq,
      limite: 50
    })
    mensagens.value = [...l, ...mensagens.value]
    temMais.value = l.length === 50
    await nextTick()
    if (r) r.scrollTop += r.scrollHeight - altura
  } finally {
    carregandoMais.value = false
  }
}
const aoRolar = () => {
  if (rolagem.value && rolagem.value.scrollTop < 60 && temMais.value) carregarAntigas()
  longeDoFim.value = !noFim()
  if (!longeDoFim.value) {
    novasAbaixo.value = 0
    marcarLida()
  }
}

/** Une sem duplicar: a mesma mensagem pode chegar pelo envio e pelo WebSocket. */
const receber = (m: any) => {
  const lista = mensagens.value
  const i = lista.findIndex((x) => x.id === m.id || (m.clienteId && x.clienteId === m.clienteId))
  if (i >= 0) {
    lista[i] = { ...m }
    return
  }
  // chegou fora de ordem ou depois de um buraco: busca o que faltou
  const ult = ultimaSeq()
  if (ult && m.seq > ult + 1) completar()
  const pendentes = lista.findIndex((x) => !x.seq)
  if (pendentes >= 0) lista.splice(pendentes, 0, m)
  else lista.push(m)
}

const completar = async () => {
  const c = atual.value
  if (!c) return
  for (let i = 0; i < 20; i++) {
    const l = await Api.getMensagens({ conversaId: c.id, depoisDe: ultimaSeq(), limite: 100 })
    if (atual.value?.id !== c.id) return
    l.forEach(receber)
    if (l.length < 100) break
  }
  marcarLida()
}

// ------------------------------------------------------------------ enviar
const gerarId = () =>
  (crypto.randomUUID ? crypto.randomUUID() : `${Date.now()}-${Math.random()}`).slice(0, 40)

const enviar = async () => {
  if (!podeEnviar.value || !atual.value) return
  if (editando.value) return salvarEdicao()
  const nomes = mencoes.value.filter((p) => texto.value.includes(`@${p.nome}`))
  const r = respondendo.value
  const provisoria = novaProvisoria(texto.value.trim(), nomes, [...anexos.value], r)
  mensagens.value.push(provisoria)
  texto.value = ''
  anexos.value = []
  respondendo.value = null
  mencoes.value = []
  sugestoes.value = []
  ultimoDigitando = 0
  rolarFim()
  await transmitir(provisoria)
}

const novaProvisoria = (conteudo: string, nomes: Api.Membro[], comAnexos: Api.Anexo[], r: any) => ({
  clienteId: gerarId(),
  conversaId: atual.value!.id,
  remetenteId: meuId,
  tipo: 'texto',
  conteudo,
  apagada: false,
  editada: false,
  mencoes: nomes.map((p) => ({ id: p.id, nome: p.nome })),
  anexos: comAnexos,
  resposta: r ? { id: r.id, remetente: r.remetente, trecho: resumoDe(r).slice(0, 120) } : undefined,
  criadaEm: Date.now(),
  enviando: true,
  falhou: false
})

const transmitir = async (p: any) => {
  try {
    const r = await Api.enviar({
      conversaId: p.conversaId,
      clienteId: p.clienteId,
      conteudo: p.conteudo,
      respostaId: p.resposta?.id,
      mencoes: p.mencoes.map((x: any) => x.id),
      anexoIds: p.anexos.map((a: any) => a.id)
    })
    receber(r)
    carregarConversas()
  } catch {
    // o mesmo número da tentativa garante que reenviar não duplica, mesmo se o servidor chegou a gravar
    const i = mensagens.value.findIndex((x) => x.clienteId === p.clienteId)
    if (i >= 0) mensagens.value[i] = { ...mensagens.value[i], enviando: false, falhou: true }
  }
}
const reenviar = (m: any) => {
  const i = mensagens.value.findIndex((x) => x.clienteId === m.clienteId)
  if (i >= 0) mensagens.value[i] = { ...m, enviando: true, falhou: false }
  transmitir(m)
}
const aoEnter = (e: KeyboardEvent) => {
  if (e.shiftKey || e.isComposing) return
  e.preventDefault()
  enviar()
}
const responder = (m: any) => {
  respondendo.value = m
  campo.value?.focus()
}
/** Seta para cima com a caixa vazia: edita a última mensagem que eu mandei (como no Teams e no Slack) */
const aoSetaCima = (e: KeyboardEvent) => {
  if (texto.value || editando.value || gravando.value) return
  const m = [...mensagens.value]
    .reverse()
    .find(
      (x) => x.remetenteId === meuId && x.id && x.tipo === 'texto' && !x.apagada && x.conteudo
    )
  if (!m) return
  e.preventDefault()
  iniciarEdicao(m)
}

const iniciarEdicao = (m: any) => {
  editando.value = m
  texto.value = m.conteudo
  mencoes.value = (m.mencoes || []).map((p: any) => ({ ...p, papel: 'membro' }))
  respondendo.value = null
  campo.value?.focus()
}
const cancelarEdicao = () => {
  if (editando.value) texto.value = ''
  editando.value = null
}
const salvarEdicao = async () => {
  const nomes = mencoes.value.filter((p) => texto.value.includes(`@${p.nome}`))
  await Api.editar({
    mensagemId: editando.value.id,
    conteudo: texto.value,
    mencoes: nomes.map((p) => p.id)
  })
  editando.value = null
  texto.value = ''
  mencoes.value = []
}
const apagar = async (m: any) => {
  await message.confirm(
    'Apagar esta mensagem para todos? Quem administra o sistema ainda pode consultá-la em uma apuração.'
  )
  await Api.apagar(m.id)
}
const reagir = (m: any, emoji: string) => Api.reagir(m.id, emoji).catch(() => {})

// ------------------------------------------------------------------ anexos: clipe, colar e arrastar
const subir = async (arquivo: File) => {
  if (!atual.value || editando.value || !arquivo) return
  if (!config.anexosLigados) {
    message.warning('O envio de arquivos no chat está desligado')
    return
  }
  if (arquivo.size > config.anexoMaxMb * 1024 * 1024) {
    message.warning(`${arquivo.name} passa de ${config.anexoMaxMb} MB, o limite do chat`)
    return
  }
  subindo.value = true
  try {
    anexos.value.push(await Api.anexar(atual.value.id, arquivo))
  } finally {
    subindo.value = false
  }
}

// ------------------------------------------------------------------ mensagem de voz
/** Mensagem sem texto: diz se é áudio ou outro anexo. */
const resumoDe = (m: any): string =>
  m?.conteudo || (m?.anexos?.some((a: any) => ehAudio(a.nome)) ? '🎤 Mensagem de voz' : 'Anexo')

/** Cinco minutos: em Opus a 32 kbps dá pouco mais de 1 MB, abaixo de qualquer limite de anexo. */
const MAX_GRAVACAO = 300
const podeGravar = computed(
  () =>
    config.anexosLigados &&
    typeof MediaRecorder !== 'undefined' &&
    !!navigator.mediaDevices?.getUserMedia
)
const gravando = ref(false)
const segundosGravados = ref(0)
const relogioGravacao = computed(() => {
  const t = Math.floor(segundosGravados.value)
  return `${Math.floor(t / 60)}:${String(t % 60).padStart(2, '0')}`
})
let gravador: MediaRecorder | null = null
let fluxo: MediaStream | null = null
let pedacos: Blob[] = []
let inicioGravacao = 0
let cronometro: ReturnType<typeof setInterval> | undefined

const comecarGravacao = async () => {
  if (gravando.value || !atual.value) return
  try {
    fluxo = await navigator.mediaDevices.getUserMedia({ audio: true })
  } catch {
    message.warning('Sem acesso ao microfone. Libere o microfone para este site no navegador.')
    return
  }
  const tipo = ['audio/webm;codecs=opus', 'audio/ogg;codecs=opus', 'audio/mp4'].find((t) =>
    MediaRecorder.isTypeSupported(t)
  )
  gravador = new MediaRecorder(
    fluxo,
    tipo ? { mimeType: tipo, audioBitsPerSecond: 32000 } : undefined
  )
  pedacos = []
  gravador.ondataavailable = (e) => e.data.size && pedacos.push(e.data)
  gravador.start(250)
  inicioGravacao = Date.now()
  segundosGravados.value = 0
  gravando.value = true
  cronometro = setInterval(() => {
    segundosGravados.value = (Date.now() - inicioGravacao) / 1000
    if (segundosGravados.value >= MAX_GRAVACAO) concluirGravacao()
  }, 200)
}

const pararGravador = () =>
  new Promise<Blob | null>((resolve) => {
    const g = gravador
    if (!g) return resolve(null)
    const juntar = () => resolve(new Blob(pedacos, { type: g.mimeType || 'audio/webm' }))
    if (g.state === 'inactive') return juntar()
    g.onstop = juntar
    g.stop()
  })

const soltarMicrofone = () => {
  clearInterval(cronometro)
  fluxo?.getTracks().forEach((t) => t.stop())
  fluxo = null
  gravador = null
  gravando.value = false
}

const cancelarGravacao = async () => {
  clearInterval(cronometro)
  await pararGravador()
  soltarMicrofone()
}

const concluirGravacao = async () => {
  if (!gravando.value) return
  clearInterval(cronometro)
  const duracao = (Date.now() - inicioGravacao) / 1000
  const blob = await pararGravador()
  soltarMicrofone()
  if (!blob || !blob.size || duracao < 1) {
    message.info('Áudio curto demais: grave pelo menos 1 segundo')
    return
  }
  const tipo = blob.type.split(';')[0]
  const arquivo = new File([blob], nomeDaGravacao(duracao, tipo), { type: tipo })
  const antes = anexos.value.length
  await subir(arquivo).catch(() => {})
  if (anexos.value.length > antes) enviar()
}

/** Print colado vem como "image.png": ganha nome com data e hora, para não virar vários "image.png" iguais. */
const nomearPrint = (f: File) => {
  if (!/^image\.(png|jpe?g|gif|webp)$/i.test(f.name)) return f
  const d = new Date()
  const p = (n: number) => String(n).padStart(2, '0')
  const ext = f.name.split('.').pop()
  const nome = `print-${d.getFullYear()}${p(d.getMonth() + 1)}${p(d.getDate())}-${p(d.getHours())}${p(d.getMinutes())}${p(d.getSeconds())}.${ext}`
  return new File([f], nome, { type: f.type })
}

const aoColar = async (e: ClipboardEvent) => {
  const arquivos = [...(e.clipboardData?.files || [])]
  if (!arquivos.length) return
  // texto copiado do Office também traz uma imagem: com texto junto, fica o texto
  if (e.clipboardData?.getData('text/plain')) return
  e.preventDefault()
  for (const f of arquivos) await subir(nomearPrint(f))
}

let profundidade = 0
const temArquivo = (e: DragEvent) => !!e.dataTransfer?.types?.includes('Files')
const aoArrastar = (e: DragEvent) => {
  if (!temArquivo(e) || !atual.value || atual.value.desativado || editando.value) return
  if (e.type === 'dragenter') profundidade++
  arrastando.value = true
}
const aoSairArrasto = () => {
  profundidade = Math.max(0, profundidade - 1)
  if (!profundidade) arrastando.value = false
}
const aoSoltar = async (e: DragEvent) => {
  profundidade = 0
  arrastando.value = false
  if (!atual.value || atual.value.desativado) return
  for (const f of [...(e.dataTransfer?.files || [])]) await subir(f)
}

// ------------------------------------------------------------------ escrever: emoji, menção, digitando
/** Entra onde o cursor está, não no fim do texto. */
const inserirEmoji = (e: string) => {
  const area: HTMLTextAreaElement | undefined = campo.value?.textarea
  const ini = area?.selectionStart ?? texto.value.length
  const fim = area?.selectionEnd ?? texto.value.length
  texto.value = texto.value.slice(0, ini) + e + texto.value.slice(fim)
  nextTick(() => {
    area?.focus()
    area?.setSelectionRange(ini + e.length, ini + e.length)
  })
}

let ultimoDigitando = 0
const aoDigitar = () => {
  // avisa no máximo a cada 4 segundos, e só quando há texto
  if (texto.value.trim() && !editando.value && Date.now() - ultimoDigitando > 4000 && atual.value) {
    ultimoDigitando = Date.now()
    Api.digitando(atual.value.id).catch(() => {})
  }
  const m = texto.value.match(/@([^\s@]*)$/)
  if (!m || atual.value?.tipo !== 'grupo') {
    sugestoes.value = []
    return
  }
  const t = m[1].toLowerCase()
  sugestoes.value = (atual.value.membros || [])
    .filter((p) => p.id !== meuId && p.nome.toLowerCase().includes(t))
    .slice(0, 6)
}
const escolherMencao = (p: Api.Membro) => {
  texto.value = texto.value.replace(/@([^\s@]*)$/, `@${p.nome} `)
  if (!mencoes.value.some((x) => x.id === p.id)) mencoes.value.push(p)
  sugestoes.value = []
  campo.value?.focus()
}

// ------------------------------------------------------------------ procurar nesta conversa
const campoProcura = ref()
const procura = reactive<{
  aberta: boolean
  texto: string
  achados: Api.Achado[]
  buscando: boolean
}>({ aberta: false, texto: '', achados: [], buscando: false })
let atrasoProcura: ReturnType<typeof setTimeout> | undefined
const alternarProcura = () => {
  if (procura.aberta) return fecharProcura()
  procura.aberta = true
  nextTick(() => campoProcura.value?.focus())
}
const fecharProcura = () => {
  clearTimeout(atrasoProcura)
  Object.assign(procura, { aberta: false, texto: '', achados: [], buscando: false })
}
const procurarNaConversa = () => {
  clearTimeout(atrasoProcura)
  const t = procura.texto.trim()
  if (t.length < 2) {
    procura.achados = []
    procura.buscando = false
    return
  }
  procura.buscando = true
  atrasoProcura = setTimeout(async () => {
    const achados = await Api.buscar(t, props.conversaId).catch(() => [])
    if (procura.texto.trim() !== t) return
    procura.achados = achados
    procura.buscando = false
  }, 300)
}
const irAoAchado = async (a: Api.Achado) => {
  const seq = a.mensagem.seq
  fecharProcura()
  await irParaMensagem(seq)
}
const dataHora = (t: number | string) =>
  new Date(t).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' })

// ------------------------------------------------------------------ encaminhar
const enc = reactive<{
  visivel: boolean
  mensagem: any
  busca: string
  ids: number[]
  enviando: boolean
}>({ visivel: false, mensagem: null, busca: '', ids: [], enviando: false })
const destinos = computed(() => {
  const t = enc.busca.trim().toLowerCase()
  return conversas.value.filter(
    (c) => !c.desativado && (!t || (c.nome || '').toLowerCase().includes(t))
  )
})
const abrirEncaminhar = (m: any) => {
  Object.assign(enc, { visivel: true, mensagem: m, busca: '', ids: [], enviando: false })
  carregarConversas()
}
const confirmarEncaminhar = async () => {
  if (!enc.mensagem || !enc.ids.length) return
  enc.enviando = true
  try {
    const n = await Api.encaminhar(enc.mensagem.id, enc.ids)
    message.success(n > 1 ? `Encaminhada para ${n} conversas` : 'Mensagem encaminhada')
    enc.visivel = false
    carregarConversas()
  } finally {
    enc.enviando = false
  }
}

// ------------------------------------------------------------------ arquivos da conversa
const arquivos = reactive<{ visivel: boolean; carregando: boolean; lista: Api.AnexoDaConversa[] }>(
  { visivel: false, carregando: false, lista: [] }
)
const abrirArquivos = async () => {
  if (!atual.value) return
  arquivos.visivel = true
  arquivos.carregando = true
  try {
    arquivos.lista = await Api.getAnexosDaConversa(atual.value.id)
  } finally {
    arquivos.carregando = false
  }
}
const irAoArquivo = async (x: Api.AnexoDaConversa) => {
  arquivos.visivel = false
  await irParaMensagem(x.seq)
}
const baixarArquivo = async (a: Api.Anexo) => {
  const b: any = await Api.baixarAnexo(a.id)
  download.excel(b instanceof Blob ? b : b?.data, a.nome)
}
const iconeDoArquivo = (a: Api.Anexo) =>
  ehAudio(a.nome) ? 'ep:microphone' : a.imagem ? 'ep:picture' : 'ep:document'
const tamanho = (b: number) =>
  b < 1024 * 1024 ? `${Math.max(1, Math.round(b / 1024))} KB` : `${(b / 1024 / 1024).toFixed(1)} MB`

/** Menu "mais opções" da janela pequena */
const aoComando = (c: string) => {
  if (c === 'arquivos') abrirArquivos()
  else if (c === 'grupo') abrirGrupo()
  else alternar(c as 'silenciada' | 'fixada')
}

// ------------------------------------------------------------------ silenciar e fixar
const alternar = async (campoPref: 'silenciada' | 'fixada') => {
  if (!atual.value) return
  const valor = !atual.value[campoPref]
  await Api.preferencia({ conversaId: atual.value.id, [campoPref]: valor })
  atual.value[campoPref] = valor
  await carregarConversas(true)
  atualizarNaoLidas()
}

// ------------------------------------------------------------------ chamado a partir da mensagem
const chamadoRef = ref()
let mensagemDoChamado: any = null
const escaparHtml = (s: string) =>
  s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')
const abrirChamado = (m: any) => {
  mensagemDoChamado = m
  // o campo de solicitante mostra o nome já na abertura, sem esperar a busca pelo número
  if (m.remetenteId !== meuId)
    lembrarUsuarios([{ id: m.remetenteId, nickname: m.remetente } as UserVO])
  const conteudo: string = m.conteudo || ''
  const primeira = conteudo.split('\n').find((l: string) => l.trim()) || 'Pedido feito pelo chat'
  const quando = new Date(m.criadaEm).toLocaleString('pt-BR', {
    dateStyle: 'short',
    timeStyle: 'short'
  })
  const anexosTexto = (m.anexos || []).map((a: any) => escaparHtml(a.nome)).join(', ')
  const descricao =
    `<p>${escaparHtml(conteudo).replace(/\n/g, '<br>')}</p>` +
    (anexosTexto ? `<p>Anexos, que continuam no chat: ${anexosTexto}</p>` : '') +
    `<p><em>Mensagem de ${escaparHtml(m.remetente || '')} no chat interno (${escaparHtml(atual.value?.nome || '')}), em ${quando}.</em></p>`
  chamadoRef.value?.open(
    {
      titulo: primeira.trim().slice(0, 100),
      descricao,
      solicitanteIds: m.remetenteId !== meuId ? [m.remetenteId] : []
    },
    'Chat interno'
  )
}
/** Responde a mensagem com o número do chamado, que vira link para quem lê. */
const chamadoAberto = async (id: number) => {
  const m = mensagemDoChamado
  mensagemDoChamado = null
  if (!m || !atual.value || atual.value.desativado) return
  const p = novaProvisoria(`Abri o chamado #${id} para isto.`, [], [], m)
  mensagens.value.push(p)
  rolarFim()
  await transmitir(p)
}

// ------------------------------------------------------------------ grupo
const grupo = reactive<{ visivel: boolean; nome: string; novo?: number; pessoas: Api.Pessoa[] }>({
  visivel: false,
  nome: '',
  pessoas: []
})
const abrirGrupo = () => {
  grupo.nome = ''
  grupo.visivel = true
}
const recarregarAtual = async () => {
  if (atual.value) atual.value = await Api.getConversa(atual.value.id)
}
const renomear = async () => {
  await Api.renomearGrupo({ conversaId: atual.value!.id, nome: grupo.nome })
  grupo.nome = ''
}
const procurarParaGrupo = async (t: string) => {
  grupo.pessoas = await Api.getPessoas(t)
}
const adicionar = async (id: number) => {
  await Api.adicionarMembros({ conversaId: atual.value!.id, userIds: [id] })
  grupo.novo = undefined
}
const remover = async (p: Api.Membro) => {
  await message.confirm(`Remover ${p.nome} do grupo?`)
  await Api.removerMembro(atual.value!.id, p.id)
}
const sair = async () => {
  await message.confirm('Sair deste grupo? Você deixa de ver as mensagens.')
  await Api.sairDoGrupo(atual.value!.id)
  grupo.visivel = false
  await carregarConversas(true)
  emit('saiu')
}

// ------------------------------------------------------------------ tempo real
const desligar = [
  ouvir(async (tipo, c) => {
    if (c?.conversaId !== props.conversaId) return
    if (tipo === 'chat-mensagem') {
      const fim = noFim() || c.remetenteId === meuId
      receber(c)
      if (fim) await rolarFim()
      else if (c.tipo !== 'sistema') novasAbaixo.value++
      marcarLida()
    } else if (tipo === 'chat-atualizada') {
      const i = mensagens.value.findIndex((m) => m.id === c.id)
      if (i >= 0) mensagens.value[i] = { ...mensagens.value[i], ...c }
    } else if (tipo === 'chat-conversa') {
      await carregarConversas(true)
      if (conversas.value.some((x) => x.id === c.conversaId)) await recarregarAtual()
      else emit('saiu') // a pessoa foi removida do grupo
    } else if (tipo === 'chat-lida' && c.userId && c.userId !== meuId) {
      const p = atual.value?.membros?.find((x) => x.id === c.userId)
      if (p) p.ultimaLidaSeq = Math.max(p.ultimaLidaSeq || 0, c.seq)
    }
  }),
  aoReconectar(() => {
    recarregarAtual()
    completar()
  })
]

// conta como aberta só enquanto está à vista
let soltar: (() => void) | null = null
const registrar = () => {
  soltar?.()
  soltar = props.ativo ? registrarAberta(props.conversaId) : null
}
watch(
  () => props.conversaId,
  () => {
    registrar()
    carregar()
  }
)
// busca na lista ou nos arquivos com a conversa já aberta: vai até a mensagem
watch(
  () => props.irParaSeq,
  (seq) => seq && atual.value && irParaMensagem(seq)
)
watch(
  () => props.ativo,
  (v) => {
    registrar()
    if (v) {
      marcarLida()
      nextTick(() => campo.value?.focus())
    }
  }
)
const aoVoltarATela = () => {
  if (document.visibilityState === 'visible') marcarLida()
}

onMounted(() => {
  registrar()
  carregar()
  Api.getConfig()
    .then((c) => Object.assign(config, c))
    .catch(() => {})
  document.addEventListener('visibilitychange', aoVoltarATela)
})
onBeforeUnmount(() => {
  // trocou de conversa ou fechou a janela no meio da gravação: descarta e solta o microfone
  if (gravando.value) cancelarGravacao()
  soltar?.()
  document.removeEventListener('visibilitychange', aoVoltarATela)
  desligar.forEach((off) => off())
})

defineExpose({ irParaMensagem })
</script>

<style scoped>
.painel {
  position: relative;
  display: flex;
  min-width: 0;
  min-height: 0;
  flex: 1;
  flex-direction: column;
  justify-content: center;
}

.topo {
  display: flex;
  padding: 10px 14px;
  border-bottom: 1px solid var(--el-border-color-lighter);
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.compacto .topo {
  padding: 6px 10px;
}

.nome-conversa {
  display: flex;
  overflow: hidden;
  font-weight: 700;
  text-overflow: ellipsis;
  white-space: nowrap;
  align-items: center;
}

.sub {
  overflow: hidden;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.unidade {
  color: var(--el-text-color-regular);
}

.digitando {
  font-style: italic;
  color: var(--el-color-primary);
}

.aviso {
  padding: 4px 14px;
  font-size: 12px;
  color: var(--el-color-warning);
  background: var(--el-color-warning-light-9);
}

.area-mensagens {
  position: relative;
  display: flex;
  min-height: 0;
  flex: 1;
  flex-direction: column;
}

.mensagens {
  min-height: 0;
  padding: 10px 14px;
  overflow-y: auto;
  flex: 1;
}

/* foto no topo, com a bolinha de presença */
.foto-topo {
  position: relative;
  display: inline-flex;
  flex-shrink: 0;
}

.foto-topo :deep(.el-avatar) {
  font-size: 13px;
  font-weight: 600;
  color: #fff;
}

.presenca {
  position: absolute;
  right: -1px;
  bottom: -1px;
  width: 11px;
  height: 11px;
  border: 2px solid var(--el-bg-color-overlay);
  border-radius: 50%;
}

.presenca.online {
  background: var(--el-color-success);
}

.presenca.inativo {
  background: var(--el-color-warning);
}

/* procurar nesta conversa */
.procura-conversa {
  display: flex;
  padding: 6px 10px;
  border-bottom: 1px solid var(--el-border-color-lighter);
  align-items: center;
  gap: 6px;
}

.achados {
  position: absolute;
  inset: 0 0 auto;
  z-index: 6;
  max-height: 60%;
  overflow-y: auto;
  background: var(--el-bg-color-overlay);
  border-bottom: 1px solid var(--el-border-color);
  box-shadow: var(--el-box-shadow-light);
}

.achados .dica {
  padding: 10px 14px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.achado {
  padding: 7px 14px;
  cursor: pointer;
  border-bottom: 1px solid var(--el-border-color-extra-light);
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
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

/* linha das novas mensagens */
.divisor-novas {
  display: flex;
  margin: 10px 0;
  font-size: 12px;
  font-weight: 600;
  color: var(--el-color-primary);
  align-items: center;
  gap: 8px;
}

.divisor-novas::before,
.divisor-novas::after {
  height: 1px;
  background: var(--el-color-primary-light-5);
  content: '';
  flex: 1;
}

.divisor-novas span {
  padding: 2px 10px;
  background: var(--el-color-primary-light-9);
  border-radius: 10px;
}

/* mensagem achada pela busca: pisca por um instante */
.mensagens :deep(.linha.destaque .balao) {
  animation: destaque 2.2s ease-out;
}

@keyframes destaque {
  0%,
  40% {
    box-shadow: 0 0 0 3px var(--el-color-warning-light-5);
  }

  100% {
    box-shadow: 0 0 0 0 transparent;
  }
}

/* ir para a última mensagem */
.ir-fim {
  position: absolute;
  right: 14px;
  bottom: 12px;
  z-index: 4;
  display: flex;
  width: 38px;
  height: 38px;
  color: var(--el-text-color-regular);
  cursor: pointer;
  background: var(--el-bg-color-overlay);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 50%;
  box-shadow: var(--el-box-shadow-light);
  align-items: center;
  justify-content: center;
}

.ir-fim:hover {
  color: var(--el-color-primary);
}

.ir-fim.com {
  color: #fff;
  background: var(--el-color-primary);
  border-color: var(--el-color-primary);
}

.ir-fim-num {
  position: absolute;
  top: -6px;
  right: -4px;
  min-width: 18px;
  padding: 0 5px;
  font-size: 11px;
  font-weight: 600;
  line-height: 18px;
  color: #fff;
  text-align: center;
  background: var(--el-color-danger);
  border-radius: 9px;
}

.ir-fim-enter-active,
.ir-fim-leave-active {
  transition:
    opacity 0.15s,
    transform 0.15s;
}

.ir-fim-enter-from,
.ir-fim-leave-to {
  opacity: 0;
  transform: translateY(6px);
}

/* encaminhar: uma conversa por linha */
.destinos {
  display: flex;
  flex-direction: column;
}

.destinos :deep(.el-checkbox) {
  height: 32px;
  margin-right: 0;
}

.arquivo {
  display: flex;
  padding: 8px 4px;
  border-bottom: 1px solid var(--el-border-color-extra-light);
  align-items: center;
  gap: 10px;
}

.compacto .mensagens {
  padding: 8px 10px;
}

/* caixa de escrever no jeito do WhatsApp: faixa clara, campo em pílula e botão redondo de enviar */
.compor {
  position: relative;
  padding: 8px 12px;
  background: #f0f2f5;
  border-top: 1px solid var(--el-border-color-lighter);
}

html.dark .compor {
  background: #1f2328;
}

.compacto .compor {
  padding: 6px 8px;
}

.linha-escrever {
  display: flex;
  align-items: flex-end;
  gap: 8px;
}

.caixa {
  display: flex;
  min-width: 0;
  min-height: 42px;
  padding: 3px 6px;
  background: var(--el-bg-color);
  border-radius: 21px;
  box-shadow: 0 1px 1px rgb(0 0 0 / 6%);
  flex: 1;
  align-items: flex-end;
  gap: 2px;
  transition: box-shadow 0.15s;
}

html.dark .caixa {
  background: #2b3036;
  box-shadow: none;
}

.caixa:focus-within {
  box-shadow: 0 0 0 1px var(--el-color-primary-light-5);
}

.caixa :deep(.el-button) {
  width: 36px;
  height: 36px;
  padding: 0;
  margin: 0;
  font-size: 18px;
  color: var(--el-text-color-secondary);
  background: transparent;
  border: 0;
  border-radius: 50%;
  flex-shrink: 0;
}

.caixa :deep(.el-button:hover:not(.is-disabled)) {
  color: var(--el-text-color-primary);
  background: var(--el-fill-color-light);
}

.caixa :deep(.el-button--warning) {
  color: var(--el-color-warning);
}

.caixa :deep(.el-upload) {
  display: flex;
}

.campo {
  min-width: 0;
  flex: 1;
}

.campo :deep(.el-textarea__inner) {
  min-height: 36px !important;
  padding: 8px 4px;
  font-size: 14px;
  line-height: 20px;
  background: transparent;
  border: 0;
  box-shadow: none;
  resize: none;
}

.campo :deep(.el-input__count) {
  display: none;
}

.enviar {
  display: flex;
  width: 42px;
  height: 42px;
  color: #fff;
  cursor: pointer;
  background: var(--el-color-primary);
  border: 0;
  border-radius: 50%;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  transition:
    transform 0.12s,
    background 0.15s,
    opacity 0.15s;
}

.enviar:hover:not(:disabled) {
  background: var(--el-color-primary-dark-2);
}

.enviar:active:not(:disabled) {
  transform: scale(0.92);
}

.enviar:disabled {
  cursor: default;
  opacity: 0.45;
}

.gravacao {
  align-items: center;
  gap: 8px;
}

.ponto {
  width: 10px;
  height: 10px;
  background: var(--el-color-danger);
  border-radius: 50%;
  flex-shrink: 0;
  animation: piscar 1s ease-in-out infinite;
}

.tempo {
  min-width: 36px;
  font-size: 14px;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary);
}

.ondas {
  display: flex;
  height: 22px;
  overflow: hidden;
  flex: 1;
  align-items: center;
  gap: 3px;
}

.ondas i {
  width: 3px;
  height: 100%;
  background: var(--el-color-primary);
  border-radius: 2px;
  opacity: 0.7;
  flex-shrink: 0;
  animation: onda 0.9s ease-in-out infinite;
}

.dica-gravacao {
  padding-right: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.compacto .dica-gravacao {
  display: none;
}

@keyframes piscar {
  50% {
    opacity: 0.25;
  }
}

@keyframes onda {
  0%,
  100% {
    transform: scaleY(0.25);
  }

  50% {
    transform: scaleY(1);
  }
}

.compacto .caixa {
  min-height: 38px;
  border-radius: 19px;
}

.compacto .enviar {
  width: 38px;
  height: 38px;
}

.compacto .caixa :deep(.el-button) {
  width: 32px;
  height: 32px;
}

.compacto .campo :deep(.el-textarea__inner) {
  min-height: 32px !important;
  padding: 6px 4px;
}

.contexto {
  display: flex;
  padding: 6px 10px;
  margin-bottom: 6px;
  font-size: 12px;
  background: var(--el-bg-color);
  border-left: 3px solid var(--el-color-primary);
  border-radius: 8px;
  justify-content: space-between;
  align-items: center;
  gap: 6px;
}

.sugestoes {
  position: absolute;
  bottom: 100%;
  left: 60px;
  z-index: 5;
  min-width: 220px;
  background: var(--el-bg-color-overlay);
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
}

.sugestao {
  padding: 6px 10px;
  cursor: pointer;
}

.sugestao:hover {
  background: var(--el-fill-color);
}

.pessoa {
  display: flex;
  padding: 6px 8px;
  border-radius: 4px;
  align-items: center;
  gap: 8px;
}

.soltar {
  position: absolute;
  inset: 0;
  z-index: 10;
  display: flex;
  font-weight: 600;
  color: var(--el-color-primary);
  pointer-events: none;
  background: rgb(255 255 255 / 85%);
  border: 2px dashed var(--el-color-primary);
  border-radius: 8px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
}

html.dark .soltar {
  background: rgb(20 20 20 / 85%);
}
</style>
