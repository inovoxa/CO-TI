<!-- Lista de conversas: fixadas no topo, silenciadas com o sino cortado. Serve à tela do chat e à janela flutuante. -->
<template>
  <el-scrollbar class="flex-1">
    <div v-if="!conversas.length && carregadas" class="vazio">
      <span class="vazio-icone"><Icon icon="ep:chat-line-round" :size="compacto ? 26 : 32" /></span>
      <div class="vazio-titulo">{{
        vazio || (filtro ? 'Nenhuma conversa com esse nome' : 'Nenhuma conversa ainda')
      }}</div>
      <div v-if="!vazio && !filtro" class="vazio-dica">
        Procure o nome de alguém para começar a conversar.
      </div>
    </div>
    <div
      v-for="c in conversas"
      :key="c.id"
      class="item"
      :class="{ ativa: c.id === ativaId, compacto, naoLida: c.naoLidas > 0 }"
      role="button"
      tabindex="0"
      @click="$emit('abrir', c.id)"
      @keydown.enter="$emit('abrir', c.id)"
    >
      <span
        class="foto"
        :title="c.tipo === 'direta' && !c.desativado ? textoPresenca(c) : undefined"
      >
        <el-avatar
          :size="compacto ? 40 : 44"
          :src="c.avatar"
          :style="c.avatar ? undefined : { background: corDoAvatar(c.nome) }"
        >
          <Icon v-if="c.tipo === 'grupo'" icon="ep:user-filled" :size="18" />
          <template v-else>{{ iniciais(c.nome) }}</template>
        </el-avatar>
        <span
          v-if="c.tipo === 'direta' && (c.online || c.inativo)"
          class="status"
          :class="c.online ? 'online' : 'inativo'"
        ></span>
      </span>
      <div class="texto">
        <div class="linha">
          <span class="nome" :class="{ desativado: c.desativado }" :title="c.unidade || c.nome">
            {{ c.nome }}
          </span>
          <span class="quando">{{ quando(c.ultimaMensagemEm) }}</span>
        </div>
        <div class="linha">
          <span class="ultimo">
            <Icon v-if="c.tipo === 'grupo'" class="mr-2px" icon="ep:user" :size="11" />
            <template v-if="c.ultimoTexto">{{ c.ultimoTexto }}</template>
            <span v-else-if="c.unidade" class="unidade">{{ c.unidade }}</span>
            <i v-else>Sem mensagens</i>
          </span>
          <span class="marcas">
            <Icon v-if="c.silenciada" icon="fa:bell-slash-o" :size="12" title="Silenciada" />
            <Icon v-if="c.fixada" icon="fa:thumb-tack" :size="12" title="Fixada no topo" />
            <span v-if="c.naoLidas" class="contador" :class="{ silenciada: c.silenciada }">{{
              c.naoLidas > 99 ? '99+' : c.naoLidas
            }}</span>
          </span>
        </div>
      </div>
    </div>
  </el-scrollbar>
</template>

<script lang="ts" setup>
import type * as Api from '@/api/chat'
import { corDoAvatar, iniciais, quando, textoPresenca } from './aparencia'

defineProps<{
  conversas: Api.Conversa[]
  ativaId?: number | null
  carregadas?: boolean
  filtro?: string
  compacto?: boolean
  /** texto da lista vazia quando um filtro (não lidas, grupos) esvazia a lista */
  vazio?: string
}>()
defineEmits<{ abrir: [id: number] }>()
</script>

<style scoped>
.item {
  display: flex;
  padding: 0 0 0 12px;
  cursor: pointer;
  outline: none;
  align-items: center;
  gap: 12px;
  transition: background 0.12s;
}

.item:hover,
.item:focus-visible {
  background: var(--el-fill-color-light);
}

.item.ativa {
  background: var(--el-fill-color);
}

.foto {
  position: relative;
  flex-shrink: 0;
}

.foto :deep(.el-avatar) {
  font-size: 15px;
  font-weight: 600;
  color: #fff;
}

.status {
  position: absolute;
  right: 0;
  bottom: 1px;
  width: 11px;
  height: 11px;
  border: 2px solid var(--el-bg-color-overlay);
  border-radius: 50%;
}

.status.online {
  background: var(--el-color-success);
}

.status.inativo {
  background: var(--el-color-warning);
}

/* a linha divisória começa depois da foto, como no WhatsApp */
.texto {
  min-width: 0;
  padding: 11px 12px 11px 0;
  border-bottom: 1px solid var(--el-border-color-extra-light);
  flex: 1;
}

.compacto .texto {
  padding: 9px 12px 9px 0;
}

.item:last-child .texto {
  border-bottom-color: transparent;
}

.linha {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.linha + .linha {
  margin-top: 2px;
}

.nome {
  overflow: hidden;
  font-size: 15px;
  font-weight: 500;
  color: var(--el-text-color-primary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.compacto .nome {
  font-size: 14px;
}

.nome.desativado {
  color: var(--el-text-color-secondary);
  text-decoration: line-through;
}

.quando {
  flex-shrink: 0;
  font-size: 11px;
  color: var(--el-text-color-secondary);
}

.ultimo {
  display: flex;
  overflow: hidden;
  font-size: 13px;
  color: var(--el-text-color-secondary);
  text-overflow: ellipsis;
  white-space: nowrap;
  align-items: center;
}

.unidade {
  overflow: hidden;
  text-overflow: ellipsis;
}

.marcas {
  display: flex;
  color: var(--el-text-color-placeholder);
  flex-shrink: 0;
  align-items: center;
  gap: 6px;
}

.contador {
  display: inline-flex;
  min-width: 20px;
  height: 20px;
  padding: 0 6px;
  font-size: 11px;
  font-weight: 700;
  color: #fff;
  background: var(--el-color-primary);
  border-radius: 10px;
  align-items: center;
  justify-content: center;
}

.contador.silenciada {
  background: var(--el-text-color-placeholder);
}

/* não lida: nome e prévia mais fortes, horário na cor do sistema */
.naoLida .nome {
  font-weight: 700;
}

.naoLida .ultimo {
  color: var(--el-text-color-regular);
}

.naoLida .quando {
  font-weight: 600;
  color: var(--el-color-primary);
}

.vazio {
  display: flex;
  padding: 36px 24px;
  text-align: center;
  flex-direction: column;
  align-items: center;
  gap: 6px;
}

.vazio-icone {
  display: inline-flex;
  width: 56px;
  height: 56px;
  margin-bottom: 4px;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border-radius: 50%;
  align-items: center;
  justify-content: center;
}

.vazio-titulo {
  font-weight: 600;
  color: var(--el-text-color-regular);
}

.vazio-dica {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
