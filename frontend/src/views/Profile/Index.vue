<!-- Meu perfil: quem sou no CTI (à esquerda) e o que posso mudar (à direita). Para conta da rede, nome, e-mail,
     telefone e senha vêm do AD: a tela mostra de onde vêm em vez de deixar editar algo que o próximo login desfaz. -->
<template>
  <div v-loading="!perfil" class="meu-perfil">
    <el-row v-if="perfil" :gutter="16">
      <el-col :lg="8" :md="10" :xs="24" class="mb-16px">
        <el-card class="h-full" shadow="never">
          <ProfileUser :perfil="perfil" :mfa="mfa" @atualizado="carregar" />
        </el-card>
      </el-col>
      <el-col :lg="16" :md="14" :xs="24">
        <el-card class="h-full" shadow="never">
          <el-tabs v-model="aba" class="meu-perfil__abas">
            <el-tab-pane label="Meus dados" name="dados">
              <BasicInfo :perfil="perfil" @success="carregar" />
            </el-tab-pane>
            <el-tab-pane label="Senha" name="senha">
              <ResetPwd :perfil="perfil" />
            </el-tab-pane>
            <el-tab-pane name="mfa">
              <template #label>
                <span class="inline-flex items-center gap-6px">
                  {{ t('coti.mfa.titulo') }}
                  <el-badge v-if="mfa && !mfa.ativo && mfa.obrigatorio" is-dot type="danger" />
                </span>
              </template>
              <VerificacaoDuasEtapas @ativada="carregarMfa" @desativada="carregarMfa" />
            </el-tab-pane>
          </el-tabs>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>
<script lang="ts" setup>
import { getUserProfile, type ProfileVO } from '@/api/system/user/profile'
import * as IdentidadeApi from '@/api/identidade'
import { useUserStore } from '@/store/modules/user'
import { BasicInfo, ProfileUser, ResetPwd, VerificacaoDuasEtapas } from './components'

defineOptions({ name: 'Profile' })

const { t } = useI18n()
const route = useRoute()
// /user/profile?aba=mfa abre direto na verificação em duas etapas
const aba = ref(['dados', 'senha', 'mfa'].includes(String(route.query.aba)) ? String(route.query.aba) : 'dados')
const perfil = ref<ProfileVO>()
const mfa = ref<IdentidadeApi.MfaStatus>()

const carregar = async () => {
  perfil.value = await getUserProfile()
}
const carregarMfa = async () => {
  mfa.value = await IdentidadeApi.getMfaStatus().catch(() => undefined)
}

// a foto nova chega pelo store (UserAvatar): a apresentação acompanha sem recarregar
const userStore = useUserStore()
watch(
  () => userStore.getUser.avatar,
  (foto) => {
    if (foto && perfil.value) perfil.value.avatar = foto
  }
)

onMounted(() => Promise.all([carregar(), carregarMfa()]))
</script>
<style lang="scss" scoped>
.meu-perfil {
  min-height: 300px;

  :deep(.el-card__body) {
    padding: 20px 24px;
  }

  &__abas :deep(.el-tabs__content) {
    padding: 8px 4px 4px;
  }
}
</style>
