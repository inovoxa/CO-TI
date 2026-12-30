<!-- Aviso ao entrar para quem tem papel sensível (cofre, aprovação, NOC, SOC, gestão...) e ainda não
     cadastrou a verificação em duas etapas. Dentro do prazo (coti.seguranca.mfa.prazo-dias, contado do
     primeiro aviso) "Agora não" fecha, mas o aviso volta a cada entrada; passado o prazo ele não fecha
     mais: a pessoa cadastra ou sai. Os papéis e o prazo vêm do servidor. -->
<template>
  <el-dialog
    v-model="visivel"
    :close-on-click-modal="false"
    :close-on-press-escape="!travado"
    :show-close="!travado"
    append-to-body
    title="🔐 Cadastre a verificação em duas etapas"
    width="580px"
  >
    <el-alert
      :closable="false"
      class="mb-16px"
      show-icon
      :title="aviso"
      :type="travado ? 'error' : 'warning'"
    />
    <VerificacaoDuasEtapas @ativada="ativada" />
    <template #footer>
      <el-button v-if="travado" @click="sair">Sair</el-button>
      <el-button v-else @click="visivel = false">Agora não</el-button>
    </template>
  </el-dialog>
</template>

<script lang="ts" setup>
import * as IdentidadeApi from '@/api/identidade'
import { useUserStore } from '@/store/modules/user'
import VerificacaoDuasEtapas from '@/views/Profile/components/VerificacaoDuasEtapas.vue'

defineOptions({ name: 'MfaAoEntrar' })

const message = useMessage()
const userStore = useUserStore()
const visivel = ref(false)
const dias = ref(0)

const travado = computed(() => dias.value <= 0)

const aviso = computed(() => {
  const base =
    'Seu perfil dá acesso a informações sensíveis. Para proteger a conta, além da senha o CTI vai pedir um código do aplicativo autenticador do celular.'
  if (travado.value) return `${base} O prazo para adiar acabou: cadastre agora para continuar usando o sistema.`
  return `${base} Você ainda pode adiar por ${dias.value === 1 ? '1 dia' : `${dias.value} dias`}; depois o cadastro passa a ser obrigatório para entrar.`
})

const ativada = () => {
  visivel.value = false
  message.success('Verificação em duas etapas ativada. O aviso não aparece mais.')
}

const sair = async () => {
  try {
    await userStore.loginOut()
  } finally {
    // recarrega a página: encerra o chat e o monitoramento em tempo real da sessão que saiu
    window.location.href = '/login?redirect=/index'
  }
}

onMounted(async () => {
  try {
    const s = await IdentidadeApi.getMfaStatus()
    dias.value = s.diasParaAdiar ?? 0
    visivel.value = s.obrigatorio
  } catch {
    // sem resposta: não atrapalha a entrada
  }
})
</script>
