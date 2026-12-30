<template>
  <div class="perfil">
    <div class="perfil__topo">
      <UserAvatar :img="perfil.avatar" />
      <div class="perfil__nome">{{ perfil.nickname }}</div>
      <div class="perfil__login">
        {{ perfil.username }}<span v-if="perfil.remark"> · {{ perfil.remark }}</span>
      </div>
      <div class="perfil__selos">
        <el-tooltip
          :content="
            perfil.contaDaRede
              ? 'Você entra com o usuário e a senha da rede (AD). Nome, e-mail e telefone vêm de lá.'
              : 'Conta criada no próprio CTI, com senha própria.'
          "
        >
          <el-tag :type="perfil.contaDaRede ? 'primary' : 'info'" effect="plain" round>
            <Icon :icon="perfil.contaDaRede ? 'ep:connection' : 'ep:key'" class="mr-4px" />
            {{ perfil.contaDaRede ? 'Conta da rede' : 'Conta local' }}
          </el-tag>
        </el-tooltip>
        <el-tag v-if="mfa" :type="mfa.ativo ? 'success' : mfa.obrigatorio ? 'danger' : 'warning'" effect="plain" round>
          <Icon :icon="mfa.ativo ? 'ep:lock' : 'ep:unlock'" class="mr-4px" />
          {{ mfa.ativo ? 'Duas etapas ativa' : 'Sem duas etapas' }}
        </el-tag>
      </div>
    </div>

    <dl class="perfil__lista">
      <div class="perfil__item">
        <dt><Icon icon="ep:message" /> E-mail</dt>
        <dd>{{ perfil.email || '—' }}</dd>
      </div>
      <div class="perfil__item">
        <dt><Icon icon="ep:phone" /> Telefone</dt>
        <dd>{{ perfil.mobile || '—' }}</dd>
      </div>
      <div class="perfil__item">
        <dt><Icon icon="carbon:tree-view-alt" /> Setor</dt>
        <dd>{{ perfil.dept?.name || '—' }}</dd>
      </div>
      <div v-if="perfil.posts?.length" class="perfil__item">
        <dt><Icon icon="ep:suitcase" /> Cargos</dt>
        <dd>{{ perfil.posts.map((p) => p.name).join(', ') }}</dd>
      </div>
      <div class="perfil__item perfil__item--bloco">
        <dt><Icon icon="icon-park-outline:peoples" /> Perfis de acesso</dt>
        <dd class="perfil__perfis">
          <el-tag v-for="r in perfil.roles" :key="r.id" size="small" type="info">{{ r.name }}</el-tag>
          <span v-if="!perfil.roles?.length">—</span>
        </dd>
      </div>
      <div class="perfil__item">
        <dt><Icon icon="ep:clock" /> Último acesso</dt>
        <dd>
          {{ perfil.loginDate ? formatDate(perfil.loginDate, 'DD/MM/YYYY HH:mm') : '—' }}
          <div v-if="perfil.loginIp" class="ajuda">de {{ perfil.loginIp }}</div>
        </dd>
      </div>
      <div class="perfil__item">
        <dt><Icon icon="ep:calendar" /> No CTI desde</dt>
        <dd>{{ formatDate(perfil.createTime, 'DD/MM/YYYY') }}</dd>
      </div>
      <div class="perfil__item perfil__item--bloco">
        <dt><Icon icon="ep:present" /> Data de nascimento</dt>
        <dd v-if="!editandoNascimento">
          <template v-if="nascimento.data">
            {{ dataBr(nascimento.data) }}
            <el-tag :type="nascimento.publico ? 'success' : 'info'" class="ml-4px" size="small">
              {{ nascimento.publico ? 'Pública' : 'Privada' }}
            </el-tag>
          </template>
          <span v-else class="ajuda">Não informada</span>
          <el-button class="ml-6px" link type="primary" @click="editarNascimento">
            <Icon icon="ep:edit" class="mr-2px" /> {{ nascimento.data ? 'Alterar' : 'Informar' }}
          </el-button>
        </dd>
        <dd v-else class="nascimento-edicao">
          <el-date-picker
            v-model="formNascimento.data"
            :disabled-date="(d: Date) => d.getTime() > Date.now()"
            class="!w-full"
            format="DD/MM/YYYY"
            placeholder="dd/mm/aaaa"
            type="date"
            value-format="YYYY-MM-DD"
          />
          <el-radio-group v-model="formNascimento.publico" class="mt-6px">
            <el-radio :value="true">Pública no calendário</el-radio>
            <el-radio :value="false">Privada</el-radio>
          </el-radio-group>
          <p class="ajuda">
            Pública: seu nome aparece nos aniversariantes do Calendário, só com dia e mês (o ano não
            aparece para ninguém). Privada: só você vê.
          </p>
          <div class="text-right">
            <el-button size="small" @click="editandoNascimento = false">Cancelar</el-button>
            <el-button
              :loading="salvandoNascimento"
              size="small"
              type="primary"
              @click="salvarNascimento"
              >Salvar</el-button
            >
          </div>
        </dd>
      </div>
    </dl>
  </div>
</template>
<script lang="ts" setup>
import { formatDate } from '@/utils/formatTime'
import UserAvatar from './UserAvatar.vue'
import type { ProfileVO } from '@/api/system/user/profile'
import type { MfaStatus } from '@/api/identidade'
import * as CalendarioApi from '@/api/calendario'

defineOptions({ name: 'ProfileUser' })

defineProps<{ perfil: ProfileVO; mfa?: MfaStatus }>()

const message = useMessage()

const nascimento = ref<CalendarioApi.Nascimento>({ data: null, publico: false })
const formNascimento = reactive<CalendarioApi.Nascimento>({ data: null, publico: false })
const editandoNascimento = ref(false)
const salvandoNascimento = ref(false)

const dataBr = (iso: string) => iso.split('-').reverse().join('/')

const editarNascimento = () => {
  formNascimento.data = nascimento.value.data
  formNascimento.publico = nascimento.value.publico
  editandoNascimento.value = true
}

const salvarNascimento = async () => {
  salvandoNascimento.value = true
  try {
    await CalendarioApi.salvarMeuNascimento({
      data: formNascimento.data || null,
      publico: formNascimento.publico
    })
    nascimento.value = { data: formNascimento.data || null, publico: formNascimento.publico }
    editandoNascimento.value = false
    message.success('Data de nascimento salva')
  } finally {
    salvandoNascimento.value = false
  }
}

onMounted(async () => {
  const nasc = await CalendarioApi.getMeuNascimento().catch(() => null)
  if (nasc) nascimento.value = nasc
})
</script>

<style lang="scss" scoped>
.perfil {
  &__topo {
    display: flex;
    padding-bottom: 18px;
    text-align: center;
    border-bottom: 1px solid var(--el-border-color-lighter);
    flex-direction: column;
    align-items: center;
  }

  &__nome {
    margin-top: 12px;
    font-size: 18px;
    font-weight: 600;
    line-height: 1.3;
    color: var(--el-text-color-primary);
  }

  &__login {
    margin-top: 2px;
    font-size: 13px;
    color: var(--el-text-color-secondary);
  }

  &__selos {
    display: flex;
    margin-top: 12px;
    flex-wrap: wrap;
    justify-content: center;
    gap: 6px;
  }

  &__lista {
    margin: 0;
  }

  &__item {
    display: flex;
    padding: 11px 0;
    font-size: 13px;
    border-bottom: 1px solid var(--el-border-color-lighter);
    justify-content: space-between;
    gap: 12px;

    &:last-child {
      border-bottom: 0;
    }

    dt {
      display: flex;
      color: var(--el-text-color-secondary);
      white-space: nowrap;
      align-items: center;
      gap: 6px;
    }

    dd {
      margin: 0;
      color: var(--el-text-color-primary);
      text-align: right;
      overflow-wrap: anywhere;
    }

    &--bloco {
      flex-direction: column;
      gap: 6px;

      dd {
        text-align: left;
      }
    }
  }

  &__perfis {
    display: flex;
    flex-wrap: wrap;
    gap: 4px;
  }
}

.nascimento-edicao {
  margin-top: 2px;
}

.ajuda {
  margin: 4px 0;
  font-size: 12px;
  line-height: 1.4;
  color: var(--el-text-color-secondary);
}
</style>
