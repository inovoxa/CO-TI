<!-- Aviso ao entrar para quem tem papel sensível (cofre, aprovação, NOC, SOC, gestão...) e ainda não
     cadastrou a verificação em duas etapas. "Agora não" fecha, mas o aviso volta a cada entrada ou
     recarga da página até a verificação ficar ativa. Os papéis vêm do servidor (coti.seguranca.mfa). -->
<template>
  <el-dialog
    v-model="visivel"
    :close-on-click-modal="false"
    append-to-body
    title="🔐 Cadastre a verificação em duas etapas"
    width="580px"
  >
    <el-alert
      :closable="false"
      class="mb-16px"
      show-icon
      title="Seu perfil dá acesso a informações sensíveis. Para proteger a conta, além da senha o CTI vai pedir um código do aplicativo autenticador do celular."
      type="warning"
    />
    <VerificacaoDuasEtapas @ativada="ativada" />
    <template #footer>
      <el-button @click="visivel = false">Agora não</el-button>
    </template>
  </el-dialog>
</template>

<script lang="ts" setup>
import * as IdentidadeApi from '@/api/identidade'
import VerificacaoDuasEtapas from '@/views/Profile/components/VerificacaoDuasEtapas.vue'

defineOptions({ name: 'MfaAoEntrar' })

const message = useMessage()
const visivel = ref(false)

const ativada = () => {
  visivel.value = false
  message.success('Verificação em duas etapas ativada. O aviso não aparece mais.')
}

onMounted(async () => {
  try {
    const s = await IdentidadeApi.getMfaStatus()
    visivel.value = s.obrigatorio
  } catch {
    // sem resposta: não atrapalha a entrada
  }
})
</script>
