<!-- Uma célula da tabela de OIDs: o OID usado, se foi aprendido ou informado, e o botão de editar. -->
<template>
  <div class="flex items-start gap-6px">
    <div class="min-w-0 flex-1">
      <template v-if="campo?.oid">
        <div class="truncate font-mono text-12px" :title="campo.oid">{{ campo.oid }}</div>
        <div class="text-12px text-[var(--el-text-color-secondary)]">
          <el-tag v-if="campo.origem === 'manual'" disable-transitions size="small">informado</el-tag>
          <template v-else>
            <el-tag disable-transitions size="small" type="success">aprendido</el-tag>
            <span v-if="campo.aprendidoDe" class="ml-4px">de {{ campo.aprendidoDe }}</span>
            <span v-if="campo.confirmacoes" class="ml-4px">
              · confirmado {{ campo.confirmacoes }}×</span
            >
          </template>
        </div>
        <div
          v-if="campo.gravadoPor"
          class="truncate text-12px text-[var(--el-text-color-secondary)]"
          :title="gravado"
        >
          <Icon icon="ep:user" :size="11" class="mr-2px align-[-1px]" />{{ gravado }}
        </div>
      </template>
      <el-tooltip v-else :content="rotulo" placement="top">
        <span class="text-12px text-[var(--el-text-color-placeholder)]">aguardando aprender</span>
      </el-tooltip>
    </div>
    <el-button v-if="pode" link type="primary" title="Informar o OID" @click="$emit('editar')">
      <Icon icon="ep:edit" />
    </el-button>
  </div>
</template>

<script lang="ts" setup>
import type { CampoOid } from '@/api/inventario'

const props = defineProps<{ campo?: CampoOid; pode: boolean; rotulo: string }>()
defineEmits<{ editar: [] }>()

/** "Gravado por Maria em 28/12 15:40": no aprendido, quem digitou o valor no aparelho */
const gravado = computed(() => {
  const c = props.campo
  if (!c?.gravadoPor) return ''
  const quem = c.origem === 'manual' ? `Gravado por ${c.gravadoPor}` : `Valor digitado por ${c.gravadoPor}`
  if (!c.gravadoEm) return quem
  const d = new Date(c.gravadoEm)
  return `${quem} em ${d.toLocaleDateString('pt-BR', { day: '2-digit', month: '2-digit', year: '2-digit' })} ${d.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })}`
})
</script>
