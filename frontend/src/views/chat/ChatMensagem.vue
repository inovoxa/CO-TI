<template>
  <div v-if="m.tipo === 'sistema'" class="sistema">{{ m.conteudo }}</div>
  <div v-else class="linha" :class="{ minha }" :data-seq="m.seq">
    <el-avatar v-if="!minha" :size="30" :src="m.avatar">{{ inicial }}</el-avatar>
    <div class="balao" :class="{ falhou: m.falhou }">
      <div v-if="m.tipo === 'auto'" class="automatica"
        ><Icon class="mr-2px" icon="ep:timer" />Resposta automática</div
      >
      <div v-else-if="!minha && grupo" class="autor">
        {{ m.remetente }}<span v-if="m.unidade" class="autor-unidade"> · {{ m.unidade }}</span>
      </div>
      <div v-if="m.encaminhada" class="automatica"
        ><Icon class="mr-2px" icon="ep:share" />Encaminhada</div
      >
      <div v-if="m.resposta" class="citacao">
        <b>{{ m.resposta.remetente }}</b>
        <div>{{ m.resposta.trecho }}</div>
      </div>
      <i v-if="m.apagada" class="apagada">Mensagem apagada</i>
      <template v-else>
        <div v-if="m.conteudo" class="texto">
          <template v-for="(p, i) in partes" :key="i">
            <a v-if="p.tipo === 'link'" :href="p.texto" rel="noopener noreferrer" target="_blank">{{
              p.texto
            }}</a>
            <b v-else-if="p.tipo === 'mencao'" class="mencao">{{ p.texto }}</b>
            <a
              v-else-if="p.tipo === 'chamado'"
              class="chamado"
              :href="`/servicedesk/chamados?id=${p.texto.slice(1)}`"
              :title="`Abrir o chamado ${p.texto}`"
              @click.prevent="abrirChamado(p.texto.slice(1))"
              >{{ p.texto }}</a
            >
            <template v-else>{{ p.texto }}</template>
          </template>
        </div>
        <div v-for="a in m.anexos" :key="a.id" class="anexo">
          <span v-if="a.expirado" class="expirado">
            <Icon class="mr-4px" icon="ep:document-delete" />{{ a.nome }}: anexo expirado
          </span>
          <ChatAudio v-else-if="ehAudio(a.nome)" :anexo="a" />
          <img
            v-else-if="a.imagem && imagens[a.id]"
            :alt="a.nome"
            :src="imagens[a.id]"
            class="imagem"
            @click="baixar(a)"
          />
          <el-link v-else @click="baixar(a)">
            <Icon class="mr-4px" icon="ep:document" />{{ a.nome }} ({{ tamanho(a.tamanho) }})
          </el-link>
        </div>
      </template>
      <div v-if="m.reacoes?.length && !m.apagada" class="reacoes">
        <el-tooltip
          v-for="r in m.reacoes"
          :key="r.emoji"
          :content="r.pessoas.map((p: any) => p.nome).join(', ')"
          placement="top"
        >
          <button
            class="reacao"
            :class="{ eu: r.pessoas.some((p: any) => p.id === meuId) }"
            type="button"
            @click="$emit('reagir', m, r.emoji)"
          >
            {{ r.emoji }} <span>{{ r.pessoas.length }}</span>
          </button>
        </el-tooltip>
      </div>
      <div class="rodape">
        <span v-if="m.falhou" class="erro">Não enviada.</span>
        <el-link v-if="m.falhou" type="danger" @click="$emit('reenviar', m)"
          >Tentar de novo</el-link
        >
        <span v-else-if="m.enviando">Enviando…</span>
        <template v-else>
          <span v-if="m.editada && !m.apagada">editada · </span>{{ hora(m.criadaEm) }}
          <el-tooltip v-if="leitura && !m.apagada" :content="textoLeitura" placement="top">
            <span class="visto" :class="{ lida: leitura.lidos.length > 0 }">
              <Icon
                :icon="leitura.lidos.length ? 'fa-solid:check-double' : 'ep:check'"
                :size="14"
              />
              <template v-if="leitura.total > 1"
                >{{ leitura.lidos.length }}/{{ leitura.total }}</template
              >
            </span>
          </el-tooltip>
        </template>
      </div>
    </div>
    <div v-if="m.tipo === 'texto' && !m.apagada && !m.enviando && !m.falhou" class="acoes">
      <el-popover placement="top" trigger="click" :width="'auto'">
        <template #reference>
          <el-button link title="Reagir"><Icon icon="fa:smile-o" /></el-button>
        </template>
        <div class="flex gap-2px">
          <button
            v-for="e in REACOES"
            :key="e"
            class="escolha"
            type="button"
            @click="$emit('reagir', m, e)"
            >{{ e }}</button
          >
        </div>
      </el-popover>
      <el-dropdown trigger="click" @command="(c: string) => $emit(c as any, m)">
        <el-button link title="Mais opções"><Icon icon="ep:more-filled" /></el-button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="responder">Responder</el-dropdown-item>
            <el-dropdown-item command="encaminhar">Encaminhar</el-dropdown-item>
            <el-dropdown-item v-if="minha && m.conteudo" command="editar">Editar</el-dropdown-item>
            <el-dropdown-item v-if="podeChamado" command="chamado">Abrir chamado</el-dropdown-item>
            <el-dropdown-item v-if="minha || admin" command="apagar" divided
              >Apagar para todos</el-dropdown-item
            >
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>
  </div>
</template>

<script lang="ts" setup>
import download from '@/utils/download'
import ChatAudio from './ChatAudio.vue'
import { ehAudio } from './aparencia'
import * as Api from '@/api/chat'

/** Tudo vira texto escapado pelo Vue, sem v-html: mensagem não executa nada na tela de quem lê. */
const props = defineProps<{
  m: any
  minha: boolean
  grupo: boolean
  admin: boolean
  meuId: number
  /** Mensagem minha: quem dos outros membros já leu */
  leitura?: { lidos: string[]; total: number }
  /** A pessoa pode abrir chamado no Service Desk */
  podeChamado?: boolean
}>()
defineEmits(['responder', 'encaminhar', 'editar', 'apagar', 'reenviar', 'reagir', 'chamado'])
const router = useRouter()
const REACOES = Api.REACOES

const inicial = computed(() => (props.m.remetente || '?').charAt(0).toUpperCase())
const textoLeitura = computed(() => {
  const l = props.leitura
  if (!l) return ''
  if (!l.lidos.length) return 'Enviada, ainda não lida'
  return l.total === 1 ? 'Lida' : `Lida por ${l.lidos.join(', ')}`
})
const abrirChamado = (id: string) => router.push({ path: '/servicedesk/chamados', query: { id } })
const hora = (t: number) =>
  new Date(t).toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })
const tamanho = (b: number) =>
  b < 1024 * 1024 ? `${Math.max(1, Math.round(b / 1024))} KB` : `${(b / 1024 / 1024).toFixed(1)} MB`

const escaparRegex = (s: string) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
const partes = computed(() => {
  const texto: string = props.m.conteudo || ''
  const nomes = (props.m.mencoes || [])
    .filter((p: any) => p.nome)
    .map((p: any) => `@${escaparRegex(p.nome)}`)
  // link primeiro (um #123 dentro de endereço é do endereço); depois "#123" solto, que é número de chamado
  const padrao = new RegExp(
    `(https?://[^\\s<>"]+)|((?<![\\w&/#])#\\d{1,9}(?!\\w))${nomes.length ? '|(' + nomes.join('|') + ')' : ''}`,
    'g'
  )
  const r: { tipo: string; texto: string }[] = []
  let ult = 0
  for (const a of texto.matchAll(padrao)) {
    if (a.index! > ult) r.push({ tipo: 'texto', texto: texto.slice(ult, a.index) })
    r.push({ tipo: a[1] ? 'link' : a[2] ? 'chamado' : 'mencao', texto: a[0] })
    ult = a.index! + a[0].length
  }
  if (ult < texto.length) r.push({ tipo: 'texto', texto: texto.slice(ult) })
  return r
})

// a imagem precisa do login: vem pela API e vira um endereço local do navegador
const imagens = reactive<Record<number, string>>({})
const carregar = async () => {
  for (const a of props.m.anexos || []) {
    if (a.imagem && !a.expirado && !imagens[a.id] && a.tamanho < 10 * 1024 * 1024) {
      const b: any = await Api.baixarAnexo(a.id).catch(() => null)
      const blob = b instanceof Blob ? b : b?.data
      if (blob) imagens[a.id] = URL.createObjectURL(new Blob([blob], { type: tipoImagem(a.nome) }))
    }
  }
}
const tipoImagem = (nome: string) => {
  const e = nome.split('.').pop()?.toLowerCase()
  return e === 'png'
    ? 'image/png'
    : e === 'gif'
      ? 'image/gif'
      : e === 'webp'
        ? 'image/webp'
        : 'image/jpeg'
}
watch(() => props.m.anexos, carregar, { immediate: true })
onBeforeUnmount(() => Object.values(imagens).forEach((u) => URL.revokeObjectURL(u)))

const baixar = async (a: Api.Anexo) => {
  const b: any = await Api.baixarAnexo(a.id)
  const blob = b instanceof Blob ? b : b?.data
  download.excel(blob, a.nome)
}
</script>

<style scoped>
.linha {
  display: flex;
  margin: 6px 0;
  align-items: flex-end;
  gap: 8px;
}

.linha.minha {
  flex-direction: row-reverse;
}

.balao {
  max-width: min(70%, 640px);
  padding: 6px 10px;
  background: var(--el-fill-color);
  border-radius: 10px;
}

.minha .balao {
  background: var(--el-color-primary-light-8);
}

.balao.falhou {
  outline: 1px solid var(--el-color-danger);
}

.automatica {
  margin-bottom: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.autor {
  margin-bottom: 2px;
  font-size: 12px;
  font-weight: 600;
  color: var(--el-color-primary);
}

.autor-unidade {
  font-weight: 400;
  color: var(--el-text-color-secondary);
}

.texto {
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}

.mencao {
  color: var(--el-color-primary);
}

.citacao {
  padding: 2px 8px;
  margin-bottom: 4px;
  font-size: 12px;
  border-left: 3px solid var(--el-color-primary);
  opacity: 0.85;
}

.apagada {
  color: var(--el-text-color-secondary);
}

.rodape {
  margin-top: 2px;
  font-size: 11px;
  color: var(--el-text-color-secondary);
  text-align: right;
}

.erro {
  margin-right: 4px;
  color: var(--el-color-danger);
}

.imagem {
  display: block;
  max-width: min(280px, 100%);
  max-height: 280px;
  margin-top: 4px;
  cursor: pointer;
  border-radius: 6px;
}

.acoes {
  display: flex;
  visibility: hidden;
  align-items: center;
  gap: 2px;
}

.chamado {
  font-weight: 600;
  color: var(--el-color-primary);
}

.reacoes {
  display: flex;
  margin-top: 4px;
  flex-wrap: wrap;
  gap: 4px;
}

.reacao {
  padding: 0 6px;
  font-size: 13px;
  line-height: 20px;
  cursor: pointer;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px;
}

.reacao.eu {
  background: var(--el-color-primary-light-9);
  border-color: var(--el-color-primary-light-5);
}

.reacao span {
  font-size: 11px;
  color: var(--el-text-color-secondary);
}

.escolha {
  padding: 2px 4px;
  font-size: 20px;
  cursor: pointer;
  background: none;
  border: 0;
  border-radius: 6px;
}

.escolha:hover {
  background: var(--el-fill-color);
}

.visto {
  display: inline-flex;
  margin-left: 4px;
  vertical-align: middle;
  align-items: center;
  gap: 2px;
}

.visto.lida {
  color: var(--el-color-primary);
}

.linha:hover .acoes {
  visibility: visible;
}

.sistema {
  margin: 8px 0;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  text-align: center;
}

.expirado {
  display: inline-flex;
  align-items: center;
  font-size: 13px;
  font-style: italic;
  color: var(--el-text-color-secondary);
}
</style>
