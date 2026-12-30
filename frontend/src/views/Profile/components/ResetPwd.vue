<!-- Conta da rede: a senha é a do AD (a local nunca é usada), então explica onde trocar.
     Conta local (contingência): troca aqui. -->
<template>
  <div class="senha">
    <template v-if="perfil.contaDaRede">
      <div class="senha__rede">
        <div class="senha__icone"><Icon icon="ep:connection" :size="22" /></div>
        <div>
          <div class="senha__titulo">Sua senha é a da rede</div>
          <p>
            É a mesma do computador e do e-mail da rede, por isso não é trocada aqui. Uma troca aqui
            não teria efeito.
          </p>
          <ul>
            <li>
              <b>Para trocar:</b> num computador da rede, aperte <kbd>Ctrl</kbd> + <kbd>Alt</kbd> +
              <kbd>Del</kbd> e escolha <b>Alterar uma senha</b>.
            </li>
            <li>
              <b>Esqueceu ou venceu:</b> peça uma nova em <b>Esqueci minha senha</b>, na tela de
              entrada do CTI.
            </li>
          </ul>
        </div>
      </div>
    </template>
    <el-form v-else ref="formRef" :model="password" :rules="rules" label-position="top">
      <el-alert
        :closable="false"
        class="mb-18px"
        show-icon
        title="Conta local do CTI (não é a da rede). Use uma senha longa, que você não usa em outro lugar."
        type="info"
      />
      <el-form-item :label="t('profile.password.oldPassword')" prop="oldPassword">
        <InputPassword v-model="password.oldPassword" autocomplete="current-password" />
      </el-form-item>
      <el-form-item :label="t('profile.password.newPassword')" prop="newPassword">
        <InputPassword v-model="password.newPassword" autocomplete="new-password" strength />
      </el-form-item>
      <el-form-item :label="t('profile.password.confirmPassword')" prop="confirmPassword">
        <InputPassword v-model="password.confirmPassword" autocomplete="new-password" />
      </el-form-item>
      <div class="flex justify-end gap-8px">
        <el-button @click="formRef?.resetFields()">Limpar</el-button>
        <el-button :loading="salvando" type="primary" @click="submit">Trocar senha</el-button>
      </div>
    </el-form>
  </div>
</template>
<script lang="ts" setup>
import type { FormInstance, FormRules } from 'element-plus'

import { InputPassword } from '@/components/InputPassword'
import { updateUserPassword, type ProfileVO } from '@/api/system/user/profile'

defineOptions({ name: 'ResetPwd' })

defineProps<{ perfil: ProfileVO }>()

const { t } = useI18n()
const message = useMessage()
const formRef = ref<FormInstance>()
const salvando = ref(false)
const password = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

const igualANova = (_rule, value) =>
  password.newPassword !== value ? Promise.reject(new Error(t('profile.password.diffPwd'))) : Promise.resolve()

const rules = reactive<FormRules>({
  oldPassword: [{ required: true, message: t('profile.password.oldPwdMsg'), trigger: 'blur' }],
  newPassword: [
    { required: true, message: t('profile.password.newPwdMsg'), trigger: 'blur' },
    { min: 8, max: 64, message: 'A nova senha deve ter de 8 a 64 caracteres', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: t('profile.password.cfPwdMsg'), trigger: 'blur' },
    { validator: igualANova, trigger: 'blur' }
  ]
})

const submit = async () => {
  if (!(await formRef.value?.validate().catch(() => false))) return
  salvando.value = true
  try {
    await updateUserPassword(password.oldPassword, password.newPassword)
    message.success('Senha trocada')
    formRef.value?.resetFields()
  } finally {
    salvando.value = false
  }
}
</script>
<style lang="scss" scoped>
.senha {
  max-width: 560px;

  &__rede {
    display: flex;
    padding: 18px;
    font-size: 14px;
    line-height: 1.6;
    color: var(--el-text-color-regular);
    background: var(--el-fill-color-light);
    border: 1px solid var(--el-border-color-lighter);
    border-radius: 10px;
    gap: 14px;

    p {
      margin: 4px 0 8px;
    }

    ul {
      padding-left: 18px;
      margin: 0;
    }

    kbd {
      padding: 0 5px;
      font-family: inherit;
      font-size: 12px;
      background: var(--el-bg-color);
      border: 1px solid var(--el-border-color);
      border-radius: 4px;
    }
  }

  &__icone {
    display: flex;
    width: 40px;
    height: 40px;
    color: var(--el-color-primary);
    background: var(--el-color-primary-light-9);
    border-radius: 50%;
    flex-shrink: 0;
    align-items: center;
    justify-content: center;
  }

  &__titulo {
    font-size: 15px;
    font-weight: 600;
    color: var(--el-text-color-primary);
  }
}
</style>
