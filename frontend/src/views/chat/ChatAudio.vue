<!-- Tocador da mensagem de voz, no jeito do WhatsApp: botão redondo, barra de progresso e duração. -->
<template>
  <div class="audio">
    <button
      class="tocar"
      :disabled="!url && carregando"
      :title="tocando ? 'Pausar' : 'Ouvir'"
      type="button"
      @click="alternar"
    >
      <Icon v-if="carregando && !url" class="is-loading" icon="ep:loading" :size="16" />
      <Icon v-else :icon="tocando ? 'fa:pause' : 'fa:play'" :size="14" />
    </button>
    <div class="trilha">
      <input
        aria-label="Posição do áudio"
        class="barra"
        :max="duracao || 1"
        min="0"
        :step="0.1"
        :style="{ '--feito': `${duracao ? (atual / duracao) * 100 : 0}%` }"
        type="range"
        :value="atual"
        @input="pular"
      />
      <div class="tempos">
        <span>{{ tocando || atual ? relogio(atual) : relogio(duracao) }}</span>
        <button class="velocidade" title="Velocidade" type="button" @click="trocarVelocidade">
          {{ velocidade }}×
        </button>
      </div>
    </div>
    <span class="microfone"><Icon icon="ep:microphone" :size="16" /></span>
  </div>
</template>

<script lang="ts" setup>
import * as Api from '@/api/chat'
import { duracaoNoNome, tipoDoAudio } from './aparencia'

const props = defineProps<{ anexo: Api.Anexo }>()

const url = ref('')
const carregando = ref(false)
const tocando = ref(false)
const atual = ref(0)
const duracao = ref(duracaoNoNome(props.anexo.nome))
const velocidade = ref(1)
let audio: HTMLAudioElement | null = null

/** O áudio precisa do login: só baixa quando a pessoa aperta play. */
const preparar = async () => {
  if (audio) return audio
  carregando.value = true
  try {
    const b: any = await Api.baixarAnexo(props.anexo.id)
    const blob = b instanceof Blob ? b : b?.data
    url.value = URL.createObjectURL(new Blob([blob], { type: tipoDoAudio(props.anexo.nome) }))
    audio = new Audio(url.value)
    audio.playbackRate = velocidade.value
    audio.addEventListener('timeupdate', () => (atual.value = audio!.currentTime))
    audio.addEventListener('loadedmetadata', () => {
      // o webm gravado no Chrome não traz a duração; o nome do arquivo traz
      if (Number.isFinite(audio!.duration)) duracao.value = audio!.duration
    })
    audio.addEventListener('ended', () => {
      tocando.value = false
      atual.value = 0
    })
    audio.addEventListener('pause', () => (tocando.value = false))
    audio.addEventListener('play', () => {
      // um áudio por vez, como no WhatsApp
      window.dispatchEvent(new CustomEvent('chat-audio', { detail: props.anexo.id }))
      tocando.value = true
    })
    return audio
  } finally {
    carregando.value = false
  }
}

const alternar = async () => {
  const a = await preparar().catch(() => null)
  if (!a) return
  if (a.paused) a.play().catch(() => {})
  else a.pause()
}

const pular = async (e: Event) => {
  const v = Number((e.target as HTMLInputElement).value)
  atual.value = v
  const a = await preparar().catch(() => null)
  if (a) a.currentTime = v
}

const trocarVelocidade = () => {
  velocidade.value = velocidade.value === 1 ? 1.5 : velocidade.value === 1.5 ? 2 : 1
  if (audio) audio.playbackRate = velocidade.value
}

const relogio = (s: number) => {
  const t = Math.max(0, Math.round(s || 0))
  return `${Math.floor(t / 60)}:${String(t % 60).padStart(2, '0')}`
}

const outroTocou = (e: Event) => {
  if ((e as CustomEvent).detail !== props.anexo.id) audio?.pause()
}
onMounted(() => window.addEventListener('chat-audio', outroTocou))
onBeforeUnmount(() => {
  window.removeEventListener('chat-audio', outroTocou)
  audio?.pause()
  if (url.value) URL.revokeObjectURL(url.value)
})
</script>

<style scoped>
.audio {
  display: flex;
  width: 250px;
  max-width: 100%;
  padding: 4px 0;
  align-items: center;
  gap: 10px;
}

.tocar {
  display: flex;
  width: 36px;
  height: 36px;
  color: #fff;
  cursor: pointer;
  background: var(--el-color-primary);
  border: 0;
  border-radius: 50%;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  transition: transform 0.12s;
}

.tocar:active {
  transform: scale(0.92);
}

.trilha {
  min-width: 0;
  flex: 1;
}

.barra {
  width: 100%;
  height: 4px;
  margin: 8px 0 4px;
  cursor: pointer;
  background: linear-gradient(
    to right,
    var(--el-color-primary) var(--feito),
    var(--el-border-color) var(--feito)
  );
  border-radius: 2px;
  outline: none;
  appearance: none;
}

.barra::-webkit-slider-thumb {
  width: 12px;
  height: 12px;
  background: var(--el-color-primary);
  border-radius: 50%;
  appearance: none;
}

.barra::-moz-range-thumb {
  width: 12px;
  height: 12px;
  background: var(--el-color-primary);
  border: 0;
  border-radius: 50%;
}

.tempos {
  display: flex;
  font-size: 11px;
  color: var(--el-text-color-secondary);
  justify-content: space-between;
}

.velocidade {
  padding: 0 6px;
  font-size: 10px;
  font-weight: 700;
  color: var(--el-text-color-secondary);
  cursor: pointer;
  background: var(--el-fill-color);
  border: 0;
  border-radius: 8px;
}

.microfone {
  display: flex;
  width: 28px;
  height: 28px;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border-radius: 50%;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
}
</style>
