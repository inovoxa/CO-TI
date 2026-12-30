<!-- Recados gerais de hoje que quem publica marcou "na tela de login" (Calendário): manutenção, AD fora do ar...
     A página é pública, então o servidor só manda título, texto e período. -->
<template>
  <div v-if="recados.length" class="recados-login">
    <div
      v-for="(r, i) in recados"
      :key="i"
      :style="{ borderLeftColor: r.cor || 'var(--el-color-warning)' }"
      class="recados-login__item"
    >
      <div class="recados-login__titulo">
        <Icon icon="ep:bell-filled" :size="14" /> {{ r.titulo }}
      </div>
      <div class="recados-login__texto">{{ r.texto }}</div>
    </div>
  </div>
</template>

<script lang="ts" setup>
import * as Api from '@/api/calendario'

defineOptions({ name: 'RecadosNoLogin' })

const recados = ref<Api.RecadoPublico[]>([])

onMounted(async () => {
  try {
    recados.value = (await Api.getRecadosTelaDeLogin()) || []
  } catch {
    // sem recado: a tela segue normal
  }
})
</script>

<style lang="scss" scoped>
.recados-login {
  display: flex;
  flex-direction: column;
  gap: 8px;
  width: 100%;
  margin-bottom: 18px;

  &__item {
    padding: 10px 12px;
    border: 1px solid var(--el-border-color-lighter);
    border-left: 4px solid var(--el-color-warning);
    border-radius: 6px;
    background: var(--el-color-warning-light-9);
  }

  &__titulo {
    display: flex;
    align-items: center;
    gap: 6px;
    font-weight: 600;
    color: var(--el-text-color-primary);
  }

  &__texto {
    max-height: 120px;
    margin-top: 4px;
    overflow-y: auto;
    font-size: 13px;
    line-height: 1.5;
    white-space: pre-line;
    color: var(--el-text-color-regular);
  }
}

.dark .recados-login__item {
  background: rgb(230 162 60 / 10%);
  border-color: rgb(230 162 60 / 25%);
  border-left-color: var(--el-color-warning);
}
</style>
