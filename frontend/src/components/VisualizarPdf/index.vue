<!-- Mostra um PDF gerado pelo sistema numa janela, com o botão de baixar. Quem chama passa a função que gera o PDF. -->
<template>
  <Dialog v-model="visivel" :title="titulo" fullscreen>
    <div v-loading="gerando" class="area" element-loading-text="Gerando o relatório...">
      <iframe v-if="url" :src="url" :title="titulo" class="pdf"></iframe>
    </div>
    <template #footer>
      <el-button :disabled="!pdf" type="primary" @click="baixar">
        <Icon class="mr-4px" icon="ep:download" />Baixar PDF
      </el-button>
      <el-button @click="visivel = false">Fechar</el-button>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
import download from '@/utils/download'

defineOptions({ name: 'VisualizarPdf' })

const props = defineProps<{ titulo: string; arquivo: string }>()

const visivel = ref(false)
const gerando = ref(false)
const pdf = ref<Blob>()
const url = ref('')

const limpar = () => {
  if (url.value) URL.revokeObjectURL(url.value)
  url.value = ''
  pdf.value = undefined
}

/** Abre a janela e mostra o PDF que {@code gerar} devolver */
const abrir = async (gerar: () => Promise<Blob>) => {
  limpar()
  visivel.value = true
  gerando.value = true
  try {
    pdf.value = new Blob([await gerar()], { type: 'application/pdf' })
    url.value = URL.createObjectURL(pdf.value)
  } catch (e) {
    visivel.value = false
    throw e
  } finally {
    gerando.value = false
  }
}

const baixar = () => pdf.value && download.pdf(pdf.value, props.arquivo)

watch(visivel, (v) => !v && limpar())
onBeforeUnmount(limpar)

defineExpose({ abrir })
</script>

<style scoped>
.area {
  height: calc(100vh - 170px);
}

.pdf {
  width: 100%;
  height: 100%;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
}
</style>
