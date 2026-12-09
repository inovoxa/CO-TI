<template>
  <el-badge :hidden="!naoLidas" :max="99" :value="naoLidas" class="chat-botao">
    <div :title="janela.aberta ? 'Fechar o chat' : 'Chat'" @click="alternarJanela">
      <Icon color="var(--top-header-text-color)" icon="ep:chat-dot-round" :size="18" />
    </div>
  </el-badge>
</template>

<script lang="ts" setup>
import { alternarJanela, iniciarChat, useChat } from './useChat'

/** Botão do cabeçalho: abre e fecha a janela do chat e mantém o contador e os avisos em qualquer tela. */
const { naoLidas, janela } = useChat()
onMounted(iniciarChat)
</script>

<style scoped>
.chat-botao {
  display: flex;
  height: 100%;
  cursor: pointer;
  align-items: center;
}

.chat-botao :deep(.el-badge__content) {
  top: 12px;
}
</style>
