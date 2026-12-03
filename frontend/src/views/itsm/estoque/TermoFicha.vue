<!-- Um termo de responsabilidade, para a equipe do estoque: o texto, a assinatura, imprimir, lembrar ou cancelar -->
<template>
  <Dialog v-model="visivel" :title="termo ? `Termo nº ${termo.id}` : 'Termo'" width="760px">
    <div v-loading="carregando">
      <template v-if="termo">
        <div class="mb-10px flex flex-wrap items-center gap-8px">
          <el-tag :type="SITUACOES_TERMO[termo.situacao]?.tipo" disable-transitions>{{
            SITUACOES_TERMO[termo.situacao]?.rotulo
          }}</el-tag>
          <span class="text-12px text-[var(--el-text-color-secondary)]">
            Entregue em {{ dataHora(termo.criadoEm) }}
            <template v-if="termo.entreguePor"> por {{ termo.entreguePor }}</template>
            <template v-if="termo.situacao === 'pendente' && termo.avisadoEm">
              · último aviso {{ dataHora(termo.avisadoEm) }}</template
            >
          </span>
        </div>
        <el-alert
          v-if="termo.integro === false"
          :closable="false"
          class="mb-10px"
          show-icon
          title="O texto guardado não confere com o código de verificação: o registro foi alterado no banco."
          type="error"
        />
        <pre class="documento">{{ termo.documento }}</pre>
        <div v-if="termo.carimbo" class="carimbo">{{ termo.carimbo }}</div>
        <div v-if="termo.encerramento" class="mt-8px text-12px text-[var(--el-text-color-secondary)]">
          {{ termo.encerramento }}<template v-if="termo.encerradoEm">
            ({{ dataHora(termo.encerradoEm) }})</template
          >
        </div>
      </template>
    </div>
    <template #footer>
      <template v-if="termo?.situacao === 'pendente' && pode">
        <el-button :loading="ocupado" @click="lembrar">
          <Icon class="mr-5px" icon="ep:bell" /> Avisar de novo
        </el-button>
        <el-button :loading="ocupado" plain type="danger" @click="cancelar">Cancelar termo</el-button>
      </template>
      <el-button v-if="termo" @click="imprimirHtml(termoDigitalHtml(termo))">
        <Icon class="mr-5px" icon="ep:printer" /> Imprimir ou PDF
      </el-button>
      <el-button @click="visivel = false">Fechar</el-button>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
import * as Api from '@/api/itsm/termo'
import { SITUACOES_TERMO } from '@/api/itsm/termo'
import { checkPermi } from '@/utils/permission'
import { imprimirHtml, termoDigitalHtml } from './impressao'

const emit = defineEmits<{ mudou: [] }>()
const message = useMessage()
const pode = checkPermi(['itsm:estoque:update'])
const visivel = ref(false)
const carregando = ref(false)
const ocupado = ref(false)
const termo = ref<Api.Termo>()

const dataHora = (d?: string) =>
  d ? new Date(d).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' }) : ''

const abrir = async (id: number) => {
  visivel.value = true
  carregando.value = true
  termo.value = undefined
  try {
    termo.value = await Api.getTermo(id)
  } finally {
    carregando.value = false
  }
}

const lembrar = async () => {
  ocupado.value = true
  try {
    await Api.reavisar(termo.value!.id)
    message.success(`Aviso enviado para ${termo.value!.pessoa}`)
    termo.value = await Api.getTermo(termo.value!.id)
  } finally {
    ocupado.value = false
  }
}

const cancelar = async () => {
  const { value } = await message.prompt(
    'O termo deixa de valer e some da lista da pessoa. Motivo (ex.: entregue para a pessoa errada):',
    'Cancelar termo'
  )
  if (!value?.trim()) return
  ocupado.value = true
  try {
    await Api.cancelar(termo.value!.id, value.trim().slice(0, 150))
    message.success('Termo cancelado')
    termo.value = await Api.getTermo(termo.value!.id)
    emit('mudou')
  } finally {
    ocupado.value = false
  }
}

defineExpose({ abrir })
</script>

<style scoped>
.documento {
  max-height: 50vh;
  padding: 14px 16px;
  margin: 0;
  overflow: auto;
  font: 13px/1.6 var(--el-font-family);
  white-space: pre-wrap;
  background: var(--el-fill-color-lighter);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
}

.carimbo {
  padding: 10px 12px;
  margin-top: 10px;
  font-size: 12px;
  word-break: break-all;
  white-space: pre-wrap;
  background: var(--el-color-success-light-9);
  border: 1px solid var(--el-color-success-light-5);
  border-radius: 6px;
}
</style>
