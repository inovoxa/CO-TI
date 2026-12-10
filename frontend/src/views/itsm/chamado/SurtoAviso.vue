<template>
  <div v-if="grupos.length" class="mb-12px flex flex-col gap-8px">
    <el-alert v-for="g in grupos" :key="chave(g)" :closable="false" show-icon type="warning">
      <template #title>
        <span class="font-600">Parece o mesmo problema em {{ g.unidade || 'uma unidade' }}</span>
        · {{ g.chamados.length }} chamados {{ periodo(g) }}
      </template>
      <div class="mt-4px flex flex-col gap-2px">
        <div v-for="c in g.chamados" :key="c.id" class="flex items-center gap-6px">
          <el-link type="primary" @click="emit('abrir', c.id)">#{{ c.id }}</el-link>
          <span class="truncate">{{ c.titulo }}</span>
          <span class="nota">{{
            c.abertoEm ? formatDate(new Date(c.abertoEm), 'HH:mm') : ''
          }}</span>
          <el-tag v-if="c.problemaId" disable-transitions size="small" type="info">
            problema #{{ c.problemaId }}
          </el-tag>
        </div>
      </div>
      <div v-if="podeAgrupar" class="mt-8px flex flex-wrap items-center gap-8px">
        <el-button
          :loading="agrupando === chave(g)"
          size="small"
          type="warning"
          @click="agrupar(g)"
        >
          <Icon class="mr-4px" icon="ep:connection" />
          <template v-if="g.problemaId">
            Ligar {{ g.soltos }} ao problema #{{ g.problemaId }}
          </template>
          <template v-else>Juntar num problema</template>
        </el-button>
        <span class="nota">
          <template v-if="g.problemaId">{{ g.problema }} · </template>
          a solução do problema chega a todos os chamados ligados
        </span>
      </div>
    </el-alert>
  </div>
</template>

<script lang="ts" setup>
import { formatDate } from '@/utils/formatTime'
import { checkPermi } from '@/utils/permission'
import * as ItsmApi from '@/api/itsm'

defineOptions({ name: 'SurtoAviso' })

const emit = defineEmits<{ abrir: [id: number]; alterado: [] }>()
const message = useMessage()

const grupos = ref<ItsmApi.SurtoGrupo[]>([])
const agrupando = ref<string>()
const podeAgrupar = checkPermi(['itsm:problema:update'])

const chave = (g: ItsmApi.SurtoGrupo) => `${g.unidadeId}-${g.chamados[0]?.id}`

const periodo = (g: ItsmApi.SurtoGrupo) => {
  const t = g.chamados
    .map((c) => (c.abertoEm ? new Date(c.abertoEm).getTime() : NaN))
    .filter((n) => !isNaN(n))
  if (t.length < 2) return ''
  const min = Math.max(1, Math.round((Math.max(...t) - Math.min(...t)) / 60000))
  return min < 60 ? `em ${min} min` : `em ${Math.round(min / 60)} h`
}

const carregar = async () => {
  try {
    grupos.value = await ItsmApi.getSurtos()
  } catch {
    grupos.value = []
  }
}

const agrupar = async (g: ItsmApi.SurtoGrupo) => {
  agrupando.value = chave(g)
  try {
    const ids = g.chamados
      .filter((c) => c.problemaId !== g.problemaId || !g.problemaId)
      .map((c) => c.id)
    const id = await ItsmApi.agruparSurto({ chamadoIds: ids, problemaId: g.problemaId })
    message.success(
      g.problemaId
        ? `Chamados ligados ao problema #${id}`
        : `Problema #${id} criado com ${ids.length} chamados; trate-o em Problemas`
    )
    await carregar()
    emit('alterado')
  } catch {
    // o aviso do erro já aparece pela camada de requisição
  } finally {
    agrupando.value = undefined
  }
}

defineExpose({ carregar })
onMounted(carregar)
</script>

<style scoped>
.nota {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
