<!-- Uma conversa numa janela só dela, ao lado da janela principal do chat: dá para falar com várias pessoas ao mesmo
     tempo. Minimizada vira uma barra com o nome e as não lidas; o painel continua montado (não perde o que se digitou). -->
<template>
  <div
    class="solta"
    :class="{ minimizada, 'com-novas': minimizada && naoLidas > 0 }"
    :style="{ right: `${direita}px` }"
    role="dialog"
    :aria-label="`Conversa com ${nome}`"
  >
    <div
      v-if="minimizada"
      class="barra"
      role="button"
      tabindex="0"
      title="Abrir a conversa"
      @click="alternarMinimizada(conversaId)"
      @keydown.enter="alternarMinimizada(conversaId)"
    >
      <Icon v-if="naoLidas" class="sino" icon="ep:bell-filled" :size="14" />
      <span class="nome">{{ nome }}</span>
      <span v-if="naoLidas" class="num">{{ naoLidas > 99 ? '99+' : naoLidas }}</span>
      <el-button link title="Fechar" @click.stop="fecharSolta(conversaId)">
        <Icon icon="ep:close" />
      </el-button>
    </div>
    <ChatPainel
      v-show="!minimizada"
      :ativo="!minimizada"
      compacto
      :conversa-id="conversaId"
      :ir-para-seq="seq"
      solta
      @saiu="fecharSolta(conversaId)"
    >
      <template #acoes>
        <el-button link title="Minimizar" @click="alternarMinimizada(conversaId)">
          <Icon icon="ep:minus" />
        </el-button>
        <el-button link title="Fechar" @click="fecharSolta(conversaId)">
          <Icon icon="ep:close" />
        </el-button>
      </template>
    </ChatPainel>
  </div>
</template>

<script lang="ts" setup>
import { alternarMinimizada, fecharSolta, useChat } from './useChat'
import ChatPainel from './ChatPainel.vue'

const props = defineProps<{
  conversaId: number
  minimizada: boolean
  direita: number
  /** Ir até esta mensagem (busca) */
  seq?: number
}>()

const { conversas, nomeDaConversa } = useChat()
const nome = computed(() => nomeDaConversa(props.conversaId))
const naoLidas = computed(
  () => conversas.value.find((c) => c.id === props.conversaId)?.naoLidas || 0
)
</script>

<style lang="scss" scoped>
.solta {
  position: fixed;
  bottom: 20px;
  z-index: 2000;
  display: flex;
  width: 320px;
  height: min(520px, calc(100vh - 90px));
  overflow: hidden;
  background: var(--el-bg-color-overlay);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 14px;
  box-shadow: var(--el-box-shadow-dark);
  transition: right 0.2s ease;
  flex-direction: column;
}

.solta.minimizada {
  width: 240px;
  height: auto;
  border-radius: 12px;
}

.barra {
  display: flex;
  padding: 8px 6px 8px 14px;
  cursor: pointer;
  align-items: center;
  gap: 8px;
}

.barra:hover {
  background: var(--el-fill-color-light);
}

.nome {
  min-width: 0;
  overflow: hidden;
  font-weight: 700;
  text-overflow: ellipsis;
  white-space: nowrap;
  flex: 1;
}

.num {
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

.barra :deep(.el-button) {
  color: var(--el-text-color-secondary);
}

/* minimizada com mensagem nova: chama a atenção até a pessoa abrir */
.solta.com-novas {
  border-color: var(--el-color-primary);
  animation: chamar 1.6s ease-in-out 3;
}

.solta.com-novas .barra {
  background: var(--el-color-primary-light-9);
}

.sino {
  color: var(--el-color-primary);
  flex-shrink: 0;
  animation: balancar 1.6s ease-in-out infinite;
}

@keyframes chamar {
  50% {
    box-shadow:
      var(--el-box-shadow-dark),
      0 0 0 4px var(--el-color-primary-light-7);
  }
}

@keyframes balancar {
  0%,
  60%,
  100% {
    transform: rotate(0);
  }

  70% {
    transform: rotate(14deg);
  }

  80% {
    transform: rotate(-12deg);
  }

  90% {
    transform: rotate(6deg);
  }
}

@media (prefers-reduced-motion: reduce) {
  .solta.com-novas,
  .sino {
    animation: none;
  }
}
</style>
