<template>
  <el-collapse v-if="temAlgo" v-model="aberto" class="analise mb-12px">
    <el-collapse-item name="a">
      <template #title>
        <span class="flex items-center gap-6px font-bold">
          <Icon icon="ep:magic-stick" />Assistente
          <span class="font-normal text-[var(--el-text-color-secondary)]">· {{ resumo }}</span>
        </span>
      </template>

      <!-- monitoramento: provável causa, vem primeiro -->
      <div v-if="a!.monitoramento.length" class="bloco">
        <div class="rotulo">No monitoramento da unidade</div>
        <div v-for="m in a!.monitoramento" :key="m.id" class="linha">
          <el-tag
            :type="m.agora ? 'danger' : 'warning'"
            disable-transitions
            effect="plain"
            size="small"
            >{{ m.agora ? m.estado : 'caiu' }}</el-tag
          >
          <el-link :href="`/monitoramento/monitores?id=${m.id}`" target="_blank" type="primary">{{
            m.nome
          }}</el-link>
          <span class="nota"
            >{{ m.agora ? 'desde' : 'às' }} {{ formatDate(m.momento, 'DD/MM HH:mm') }}</span
          >
          <span v-if="m.mensagem" class="nota truncate">· {{ m.mensagem }}</span>
        </div>
      </div>

      <div v-if="a!.problemas.length" class="bloco">
        <div class="rotulo">Problema em andamento na unidade</div>
        <div v-for="p in a!.problemas" :key="p.id" class="linha">
          <el-link :href="`/servicedesk/problemas?id=${p.id}`" target="_blank" type="primary"
            >#{{ p.id }} {{ p.titulo }}</el-link
          >
          <span class="nota">· {{ p.chamados }} chamado(s)</span>
          <el-tag v-if="p.ligado" disable-transitions size="small" type="success"
            >este chamado já está nele</el-tag
          >
        </div>
      </div>

      <div v-if="a!.artigos.length" class="bloco">
        <div class="rotulo">Na base de conhecimento</div>
        <div v-for="k in a!.artigos" :key="k.id" class="linha">
          <el-link :href="`/base-conhecimento?artigo=${k.id}`" target="_blank" type="primary">{{
            k.titulo
          }}</el-link>
          <span v-if="k.categoria" class="nota">· {{ k.categoria }}</span>
          <el-button
            v-if="podeSolucionar"
            link
            size="small"
            type="success"
            @click="usar(k.id, true)"
            >usar como solução</el-button
          >
          <el-button link size="small" @click="usar(k.id, false)">enviar ao solicitante</el-button>
        </div>
      </div>

      <div v-if="a!.parecidos.length" class="bloco">
        <div class="rotulo">Chamados parecidos já resolvidos</div>
        <div v-for="p in a!.parecidos" :key="p.id" class="mb-6px">
          <div class="linha">
            <el-link :href="`/servicedesk/chamados?id=${p.id}`" target="_blank" type="primary"
              >#{{ p.id }} {{ p.titulo }}</el-link
            >
            <span class="nota">· {{ formatDate(p.solucionadoEm, 'DD/MM/YYYY') }}</span>
          </div>
          <div v-if="p.solucao" class="solucao">{{ p.solucao }}</div>
        </div>
      </div>

      <div v-if="a!.solicitante" class="bloco">
        <div class="rotulo">Quem abriu</div>
        <div class="linha">
          <b>{{ a!.solicitante.nome }}</b>
          <span v-if="a!.solicitante.unidade" class="nota">· {{ a!.solicitante.unidade }}</span>
          <span v-if="a!.solicitante.celular" class="nota">· {{ a!.solicitante.celular }}</span>
          <span v-else class="nota">· sem celular no cadastro</span>
        </div>
        <div v-if="a!.solicitante.recentes.length" class="nota mt-2px">
          Outros chamados nos últimos 30 dias:
          <template v-for="(r, i) in a!.solicitante.recentes" :key="r.id">
            <span v-if="i">, </span>
            <el-link
              :href="`/servicedesk/chamados?id=${r.id}`"
              :title="r.titulo"
              target="_blank"
              type="primary"
              >#{{ r.id }}</el-link
            >
            <span> ({{ rotuloStatus(r.status) }})</span>
          </template>
        </div>
      </div>

      <div v-if="a!.equipamentos.length" class="bloco">
        <div class="rotulo">Equipamento</div>
        <div v-for="e in a!.equipamentos" :key="e.id" class="linha">
          <el-link :href="`/inventario/ativos?id=${e.id}`" target="_blank" type="primary">{{
            e.nome
          }}</el-link>
          <span v-if="e.sistema" class="nota">· {{ e.sistema }}</span>
          <span v-if="e.ip" class="nota">· {{ e.ip }}</span>
          <el-tag
            v-for="x in e.avisos"
            :key="x"
            disable-transitions
            effect="plain"
            size="small"
            type="warning"
            >{{ x }}</el-tag
          >
        </div>
      </div>
    </el-collapse-item>
  </el-collapse>
</template>

<script lang="ts" setup>
import * as ItsmApi from '@/api/itsm'
import { formatDate } from '@/utils/formatTime'

defineOptions({ name: 'AnaliseAssistente' })

const props = defineProps<{ chamadoId: number; podeSolucionar: boolean }>()
const emit = defineEmits<{ usar: [artigoId: number, comoSolucao: boolean] }>()

const a = ref<ItsmApi.AnaliseChamado>()
const aberto = ref(['a'])

const temAlgo = computed(
  () =>
    !!a.value &&
    (a.value.artigos.length > 0 ||
      a.value.parecidos.length > 0 ||
      !!a.value.solicitante ||
      a.value.equipamentos.length > 0 ||
      a.value.monitoramento.length > 0 ||
      a.value.problemas.length > 0)
)

/** Uma linha do que foi achado, para o painel fechado */
const resumo = computed(() => {
  if (!a.value) return ''
  const p: string[] = []
  const caidos = a.value.monitoramento.filter((m) => m.agora).length
  if (caidos) p.push(`${caidos} fora do ar na unidade`)
  else if (a.value.monitoramento.length) p.push('queda na unidade antes da abertura')
  if (a.value.problemas.some((x) => !x.ligado)) p.push('problema aberto na unidade')
  if (a.value.artigos.length) p.push(`${a.value.artigos.length} artigo(s)`)
  if (a.value.parecidos.length) p.push(`${a.value.parecidos.length} parecido(s) resolvido(s)`)
  return p.join(' · ') || 'quem abriu e equipamento'
})

const rotuloStatus = (s: number) => ItsmApi.STATUS.find((x) => x.valor === s)?.rotulo || s

const carregar = async () => {
  try {
    a.value = await ItsmApi.getAnaliseChamado(props.chamadoId)
  } catch {
    // o painel é ajuda; sem ele o chamado continua igual
    a.value = undefined
  }
}
const usar = (artigoId: number, comoSolucao: boolean) => emit('usar', artigoId, comoSolucao)

watch(() => props.chamadoId, carregar, { immediate: true })
defineExpose({ carregar })
</script>

<style scoped>
.analise {
  overflow: hidden;
  border: 1px solid var(--el-color-primary-light-7);
  border-radius: 6px;
}

.analise :deep(.el-collapse-item__header) {
  padding: 0 12px;
  background: var(--el-color-primary-light-9);
}

.analise :deep(.el-collapse-item__content) {
  padding: 8px 12px 4px;
}

.bloco {
  margin-bottom: 10px;
}

.rotulo {
  margin-bottom: 2px;
  font-size: 12px;
  font-weight: bold;
  color: var(--el-text-color-secondary);
}

.linha {
  display: flex;
  min-width: 0;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}

.nota {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.solucao {
  padding-left: 8px;
  font-size: 12px;
  color: var(--el-text-color-regular);
  white-space: pre-line;
  border-left: 2px solid var(--el-border-color);
}
</style>
