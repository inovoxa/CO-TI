<!--
  Problemas que se repetem nos chamados resolvidos (últimos 90 dias): o que vale virar artigo. A IA escreve um
  rascunho juntando os chamados do grupo; ele fica como rascunho para a equipe revisar antes de publicar.
-->
<template>
  <Dialog v-model="visivel" title="Sugestões de artigos a partir dos chamados" width="980px">
    <p class="dica mt-0">
      Chamados solucionados nos últimos 90 dias, agrupados pela categoria e pelas palavras principais do título. Grupos
      com 3 ou mais costumam valer um artigo. "Gerar rascunho" pede à IA um artigo com sintomas, causa e solução a
      partir de até 10 chamados do grupo. E-mails, telefones, IPs e CPFs são retirados antes do envio à IA. O artigo
      fica como rascunho, ligado aos chamados, até alguém revisar e publicar.
    </p>
    <el-table v-loading="carregando" :data="grupos" max-height="480" size="small">
      <el-table-column align="right" label="Chamados" prop="quantidade" sortable width="100" />
      <el-table-column label="Problema" min-width="260" show-overflow-tooltip>
        <template #default="{ row }">
          <div class="font-600">{{ row.exemplo }}</div>
          <div class="dica">{{ row.categoria }} · último em {{ data(row.ultimo) }}</div>
        </template>
      </el-table-column>
      <el-table-column label="Na base" min-width="200" show-overflow-tooltip>
        <template #default="{ row }">
          <el-link v-if="row.artigoId" type="primary" @click="emit('abrir', row.artigoId)">{{
            row.artigoTitulo || `Artigo #${row.artigoId}`
          }}</el-link>
          <span v-else class="dica">nenhum artigo ainda</span>
        </template>
      </el-table-column>
      <el-table-column label="" width="190">
        <template #default="{ row }">
          <el-button
            :loading="gerando === row.chave"
            :disabled="!!gerando && gerando !== row.chave"
            :plain="!!row.artigoId"
            size="small"
            type="primary"
            @click="gerar(row)"
          >
            <Icon class="mr-4px" icon="ep:magic-stick" />
            {{ row.artigoId ? 'Gerar outro rascunho' : 'Gerar rascunho' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-empty
      v-if="!carregando && !grupos.length"
      :image-size="60"
      description="Nenhum problema se repetiu 3 vezes ou mais nos últimos 90 dias."
    />
  </Dialog>
</template>

<script lang="ts" setup>
import * as ItsmApi from '@/api/itsm'

const emit = defineEmits<{ abrir: [id: number]; gerado: [id: number] }>()
const message = useMessage()
const visivel = ref(false)
const carregando = ref(false)
const gerando = ref<string>()
const grupos = ref<ItsmApi.GrupoChamados[]>([])

const data = (d?: string | number) => (d ? new Date(d).toLocaleDateString('pt-BR') : '')

const carregar = async () => {
  carregando.value = true
  try {
    grupos.value = await ItsmApi.sugestoesKbDosChamados()
  } finally {
    carregando.value = false
  }
}

const gerar = async (g: ItsmApi.GrupoChamados) => {
  gerando.value = g.chave
  try {
    const id = await ItsmApi.gerarKbDosChamados(g.chamados.slice(0, 10))
    message.success('Rascunho criado. Revise e publique quando estiver certo.')
    visivel.value = false
    emit('gerado', id)
  } finally {
    gerando.value = undefined
  }
}

const abrir = () => {
  visivel.value = true
  carregar()
}

defineExpose({ abrir })
</script>

<style scoped>
.dica {
  font-size: 12px;
  line-height: 1.5;
  color: var(--el-text-color-secondary);
}
</style>
