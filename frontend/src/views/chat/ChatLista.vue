<!-- Lista de conversas: fixadas no topo, silenciadas com o sino cortado. Serve à tela do chat e à janela flutuante. -->
<template>
  <el-scrollbar class="flex-1">
    <el-empty
      v-if="!conversas.length && carregadas"
      :image-size="compacto ? 60 : undefined"
      :description="filtro ? 'Nenhuma conversa com esse nome' : 'Nenhuma conversa ainda'"
    />
    <div
      v-for="c in conversas"
      :key="c.id"
      class="item"
      :class="{ ativa: c.id === ativaId, compacto }"
      @click="$emit('abrir', c.id)"
    >
      <el-badge
        :hidden="c.tipo !== 'direta' || (!c.online && !c.inativo)"
        is-dot
        :type="c.online ? 'success' : 'warning'"
      >
        <el-avatar :size="compacto ? 32 : 36" :src="c.avatar">
          <Icon v-if="c.tipo === 'grupo'" icon="ep:user-filled" />
          <template v-else>{{ c.nome?.charAt(0) }}</template>
        </el-avatar>
      </el-badge>
      <div class="min-w-0 flex-1">
        <div class="flex justify-between gap-6px">
          <span class="nome" :class="{ desativado: c.desativado }" :title="c.unidade || c.nome">
            <Icon v-if="c.fixada" class="mr-2px" icon="fa:thumb-tack" :size="11" />{{ c.nome }}
          </span>
          <span class="quando">{{ quando(c.ultimaMensagemEm) }}</span>
        </div>
        <div class="flex items-center justify-between gap-6px">
          <span class="ultimo"
            ><span v-if="c.unidade" class="unidade">{{ c.unidade }}</span
            ><template v-if="c.unidade && c.ultimoTexto"> · </template>{{ c.ultimoTexto }}</span
          >
          <span class="flex shrink-0 items-center gap-4px">
            <Icon
              v-if="c.silenciada"
              icon="fa:bell-slash-o"
              :size="11"
              class="text-[var(--el-text-color-secondary)]"
            />
            <el-badge
              v-if="c.naoLidas"
              :max="99"
              :type="c.silenciada ? 'info' : 'danger'"
              :value="c.naoLidas"
            />
          </span>
        </div>
      </div>
    </div>
  </el-scrollbar>
</template>

<script lang="ts" setup>
import type * as Api from '@/api/chat'

defineProps<{
  conversas: Api.Conversa[]
  ativaId?: number | null
  carregadas?: boolean
  filtro?: string
  compacto?: boolean
}>()
defineEmits<{ abrir: [id: number] }>()

const quando = (t?: number) => {
  if (!t) return ''
  const d = new Date(t)
  return d.toDateString() === new Date().toDateString()
    ? d.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })
    : d.toLocaleDateString('pt-BR', { day: '2-digit', month: '2-digit' })
}
</script>

<style scoped>
.item {
  display: flex;
  padding: 8px 10px;
  cursor: pointer;
  align-items: center;
  gap: 10px;
}

.item.compacto {
  padding: 6px 10px;
}

.item:hover {
  background: var(--el-fill-color-light);
}

.item.ativa {
  background: var(--el-color-primary-light-9);
}

.nome {
  display: flex;
  overflow: hidden;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
  align-items: center;
}

.nome.desativado {
  color: var(--el-text-color-secondary);
  text-decoration: line-through;
}

.ultimo {
  overflow: hidden;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.unidade {
  font-weight: 500;
  color: var(--el-text-color-regular);
}

.quando {
  flex-shrink: 0;
  font-size: 11px;
  color: var(--el-text-color-secondary);
}
</style>
