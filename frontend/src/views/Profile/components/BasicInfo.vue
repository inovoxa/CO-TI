<!-- Dados que a pessoa pode mudar. Conta da rede: nome, e-mail e telefone vêm do AD e o login regrava,
     então aparecem só para conferir (o servidor também ignora a mudança). -->
<template>
  <div class="dados">
    <el-alert
      v-if="perfil.contaDaRede"
      :closable="false"
      class="mb-18px"
      show-icon
      title="Nome, e-mail e telefone vêm da rede (AD) e são atualizados a cada entrada. Se algo estiver errado, peça à TI para corrigir no AD."
      type="info"
    />
    <el-form ref="formRef" :model="form" :rules="regras" label-position="top">
      <el-form-item label="Nome" prop="nickname">
        <el-input v-model="form.nickname" :disabled="perfil.contaDaRede" maxlength="100" />
      </el-form-item>
      <el-row :gutter="16">
        <el-col :sm="14" :xs="24">
          <el-form-item label="E-mail" prop="email">
            <el-input v-model="form.email" :disabled="perfil.contaDaRede" maxlength="128" />
          </el-form-item>
        </el-col>
        <el-col :sm="10" :xs="24">
          <el-form-item label="Telefone" prop="mobile">
            <el-input
              v-model="form.mobile"
              :disabled="perfil.contaDaRede"
              maxlength="32"
              placeholder="(16) 3301-5000"
            />
          </el-form-item>
        </el-col>
      </el-row>
      <el-form-item label="Sexo">
        <el-radio-group v-model="form.sex">
          <el-radio :value="1">{{ t('profile.user.man') }}</el-radio>
          <el-radio :value="2">{{ t('profile.user.woman') }}</el-radio>
          <el-radio :value="0">Prefiro não informar</el-radio>
        </el-radio-group>
      </el-form-item>
      <div class="dados__acoes">
        <el-button :disabled="!mudou" @click="preencher">Desfazer</el-button>
        <el-button :disabled="!mudou" :loading="salvando" type="primary" @click="salvar"
          >Salvar</el-button
        >
      </div>
    </el-form>
  </div>
</template>
<script lang="ts" setup>
import type { FormInstance, FormRules } from 'element-plus'
import { updateUserProfile, type ProfileVO } from '@/api/system/user/profile'
import { useUserStore } from '@/store/modules/user'

defineOptions({ name: 'BasicInfo' })

const props = defineProps<{ perfil: ProfileVO }>()
const emit = defineEmits<{ (e: 'success'): void }>()

const { t } = useI18n()
const message = useMessage()
const userStore = useUserStore()
const formRef = ref<FormInstance>()
const salvando = ref(false)
const form = reactive({ nickname: '', email: '', mobile: '', sex: 0 })

const regras = computed<FormRules>(() =>
  props.perfil.contaDaRede
    ? {}
    : {
        nickname: [{ required: true, whitespace: true, message: t('profile.rules.nickname'), trigger: 'blur' }],
        email: [{ type: 'email', message: t('profile.rules.truemail'), trigger: ['blur', 'change'] }],
        mobile: [
          { pattern: /^\+?[0-9][0-9 ()-]{6,22}[0-9]$/, message: 'Telefone inválido', trigger: 'blur' }
        ]
      }
)

const preencher = () => {
  form.nickname = props.perfil.nickname || ''
  form.email = props.perfil.email || ''
  form.mobile = props.perfil.mobile || ''
  form.sex = props.perfil.sex ?? 0
  formRef.value?.clearValidate()
}
watch(() => props.perfil, preencher, { immediate: true })

const mudou = computed(
  () =>
    form.nickname !== (props.perfil.nickname || '') ||
    form.email !== (props.perfil.email || '') ||
    form.mobile !== (props.perfil.mobile || '') ||
    form.sex !== (props.perfil.sex ?? 0)
)

const salvar = async () => {
  if (!(await formRef.value?.validate().catch(() => false))) return
  salvando.value = true
  try {
    // conta da rede: só o sexo é do portal (o servidor ignora o resto de qualquer forma)
    await updateUserProfile(
      props.perfil.contaDaRede
        ? { sex: form.sex }
        : { nickname: form.nickname.trim(), email: form.email.trim(), mobile: form.mobile.trim(), sex: form.sex }
    )
    message.success('Dados salvos')
    if (!props.perfil.contaDaRede) await userStore.setUserNicknameAction(form.nickname.trim())
    emit('success')
  } finally {
    salvando.value = false
  }
}
</script>
<style lang="scss" scoped>
.dados {
  max-width: 620px;

  &__acoes {
    display: flex;
    justify-content: flex-end;
    gap: 8px;
  }
}
</style>
