<!-- Campo Pessoa do movimento do estoque: busca usuários do CO-TI e do AD enquanto se digita. Escolher um liga o movimento
     ao usuário (pessoaId) e avisa o pai para preencher o setor ou unidade; digitar outro nome desfaz a ligação, para quem
     não tem cadastro (terceirizado, visitante). -->
<template>
  <div class="w-full">
    <el-autocomplete
      :model-value="nome"
      :debounce="300"
      :fetch-suggestions="sugerir"
      :trigger-on-focus="false"
      class="w-full"
      clearable
      maxlength="150"
      :placeholder="placeholder"
      value-key="nome"
      @select="escolher"
      @update:model-value="digitou"
    >
      <template #suffix>
        <el-tooltip v-if="pessoaId" content="Ligado ao cadastro do usuário" placement="top">
          <Icon class="text-[var(--el-color-success)]" icon="ep:user-filled" />
        </el-tooltip>
      </template>
      <template #default="{ item }">
        <div class="pessoa">
          <span>{{ item.nome }}</span>
          <el-tag :type="item.origem === 'local' ? 'info' : 'primary'" size="small">
            {{ item.origem === 'local' ? 'Local' : 'AD' }}
          </el-tag>
        </div>
        <div class="detalhe">
          {{ [item.login, item.unidade || item.setor].filter(Boolean).join(' · ') }}
          <template v-if="item.origem === 'ad-externo'"> · ainda sem cadastro no CO-TI</template>
        </div>
      </template>
    </el-autocomplete>
    <div v-if="nome && !pessoaId" class="detalhe mt-2px">
      Sem ligação com um usuário: escolha na lista para aparecer na ficha da pessoa.
    </div>
  </div>
</template>

<script lang="ts" setup>
import * as Api from '@/api/itsm/estoque'

const props = withDefaults(
  defineProps<{ nome?: string; pessoaId?: number; placeholder?: string }>(),
  { placeholder: 'Nome ou login (usuários do CO-TI e do AD)' }
)
const emit = defineEmits<{
  'update:nome': [v: string]
  'update:pessoaId': [v: number | undefined]
  escolher: [p: Api.PessoaEstoque]
}>()

const sugerir = (texto: string, responder: (l: Api.PessoaEstoque[]) => void) => {
  const t = (texto ?? '').trim()
  if (t.length < 2) {
    responder([])
    return
  }
  Api.buscarPessoas(t)
    .then(responder)
    .catch(() => responder([]))
}
const digitou = (v: string) => {
  emit('update:nome', v ?? '')
  if (props.pessoaId) emit('update:pessoaId', undefined)
}
const escolher = (item: Record<string, any>) => {
  const p = item as Api.PessoaEstoque
  emit('update:nome', p.nome)
  emit('update:pessoaId', p.usuarioId ?? undefined)
  emit('escolher', p)
}
</script>

<style scoped>
.pessoa {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.detalhe {
  font-size: 12px;
  line-height: 1.4;
  color: var(--el-text-color-secondary);
}
</style>
