<!-- Painel de uma unidade: o que o inventário sabe dela numa página só. Os números levam à lista já filtrada. -->
<template>
  <el-drawer v-model="visivel" size="640px" title="Painel da unidade">
    <el-select
      v-model="deptId"
      class="mb-12px !w-full"
      filterable
      placeholder="Escolha a unidade"
      @change="carregar"
    >
      <el-option v-for="u in unidades" :key="u.id" :label="u.nome" :value="u.deptId" />
    </el-select>
    <div v-loading="carregando">
      <el-empty v-if="!p && !carregando" :image-size="60" description="Escolha uma unidade" />
      <template v-if="p">
        <div class="mb-12px grid grid-cols-3 gap-8px">
          <div class="cartao clicavel" @click="filtrar({ tipo: 'computador', situacao: 'em_uso' })">
            <div class="numero">{{ p.computadores }}</div>
            <div class="rotulo">computadores em uso</div>
          </div>
          <div class="cartao" :class="{ alerta: p.renovacaoSubstituir }" @click="emit('renovacao', p.deptId)">
            <div class="numero">{{ p.renovacaoSubstituir }}</div>
            <div class="rotulo">para substituir · {{ p.renovacaoMelhorar }} melhorar</div>
          </div>
          <div class="cartao" :class="{ alerta: p.alertasAbertos }">
            <div class="numero">{{ p.alertasAbertos }}</div>
            <div class="rotulo">alertas abertos</div>
          </div>
        </div>

        <div class="titulo">Problemas nos computadores em uso</div>
        <div class="mb-12px flex flex-wrap gap-6px">
          <el-check-tag :checked="false" @change="filtrar({ alerta: 'sem_suporte' })"
            >Sistema sem suporte: {{ p.semSuporte }}</el-check-tag
          >
          <el-check-tag :checked="false" @change="filtrar({ alerta: 'antivirus' })"
            >Antivírus com problema: {{ p.antivirus }}</el-check-tag
          >
          <el-check-tag :checked="false" @change="filtrar({ alerta: 'sem_contato' })"
            >Sem comunicação: {{ p.semContato }}</el-check-tag
          >
          <el-check-tag :checked="false">Sem patrimônio: {{ p.semPatrimonio }}</el-check-tag>
        </div>

        <div class="titulo">Discos dos computadores em uso</div>
        <div v-if="p.computadores" class="mb-12px">
          <div class="barra">
            <div
              v-for="(n, d) in p.discos"
              :key="d"
              :class="`disco-${classe(String(d))}`"
              :style="{ width: `${(100 * n) / p.computadores}%` }"
              :title="`${DISCOS[d] ?? d}: ${n}`"
            ></div>
          </div>
          <div class="mt-4px flex flex-wrap gap-10px text-12px">
            <span v-for="(n, d) in p.discos" :key="d" class="clicavel" @click="filtrarDisco(String(d))">
              <i :class="`ponto disco-${classe(String(d))}`"></i>{{ DISCOS[d] ?? d }}: {{ n }} ({{
                Math.round((100 * n) / p.computadores)
              }}%)
            </span>
          </div>
        </div>
        <div v-else class="dica mb-12px">Nenhum computador em uso.</div>

        <div class="titulo">Equipamentos (fora os baixados)</div>
        <div class="mb-12px flex flex-wrap gap-6px">
          <el-tag v-for="(n, t) in p.porTipo" :key="t" disable-transitions type="info"
            >{{ rotulo(Inv.TIPOS_ATIVO, String(t)) }}: {{ n }}</el-tag
          >
          <el-tag v-if="p.estoque" disable-transitions>Em estoque: {{ p.estoque }}</el-tag>
          <el-tag v-if="p.manutencao" disable-transitions type="warning"
            >Em manutenção: {{ p.manutencao }}</el-tag
          >
          <el-tag v-if="p.telefonesSemRamal" disable-transitions type="warning"
            >Telefones sem ramal: {{ p.telefonesSemRamal }}</el-tag
          >
        </div>

        <div class="titulo">Faixas de IP</div>
        <div class="mb-12px">
          <el-tag v-for="f in p.faixas" :key="f" class="mr-4px" disable-transitions size="small">{{
            f
          }}</el-tag>
          <span v-if="!p.faixas.length" class="text-12px text-[var(--el-color-warning)]"
            >Nenhuma faixa: máquina nova só entra nesta unidade se escolhida à mão.</span
          >
        </div>

        <div class="titulo">Alertas abertos</div>
        <div class="mb-12px">
          <div v-for="a in p.alertas" :key="a.id" class="linha">{{ a.titulo }}</div>
          <span v-if="!p.alertas.length" class="dica">Nenhum.</span>
          <span v-else-if="p.alertasAbertos > p.alertas.length" class="dica"
            >… e mais {{ p.alertasAbertos - p.alertas.length }}</span
          >
        </div>

        <div class="titulo">Chamados abertos ligados aos equipamentos</div>
        <div class="mb-12px">
          <div v-for="c in p.chamados" :key="c.id" class="linha">
            <el-link
              type="primary"
              @click="router.push({ path: '/servicedesk/chamados', query: { id: c.id } })"
              >#{{ c.id }}</el-link
            >
            {{ c.titulo }}
          </div>
          <span v-if="!p.chamados.length" class="dica">Nenhum.</span>
        </div>

        <div class="flex flex-wrap gap-8px">
          <el-button @click="emit('movimentacoes', p.unidade)">
            <Icon class="mr-4px" icon="ep:switch" /> Movimentações ({{ p.movimentacoes30Dias }} em 30
            dias)
          </el-button>
          <el-button @click="emit('renovacao', p.deptId)">
            <Icon class="mr-4px" icon="ep:refresh-right" /> Plano de renovação
          </el-button>
        </div>
      </template>
    </div>
  </el-drawer>
</template>

<script lang="ts" setup>
import * as Inv from '@/api/inventario'
import { rotulo } from '@/api/inventario'

const emit = defineEmits<{
  /** Filtra a lista de ativos nesta unidade, com os filtros dados */
  filtrar: [filtros: Record<string, string | number>]
  renovacao: [deptId: number]
  movimentacoes: [unidade: string]
}>()
const router = useRouter()
const DISCOS: Record<string, string> = {
  ssd: 'SSD',
  misto: 'SSD + HD',
  hdd: 'Só HD',
  desconhecido: 'Não identificado',
  '(sem informação)': 'Sem informação'
}
/** Classe da cor de cada fatia: SSD, SSD + HD e só HD têm cor própria; o resto fica cinza */
const classe = (d: string) => (['ssd', 'misto', 'hdd'].includes(d) ? d : 'outro')
const visivel = ref(false)
const carregando = ref(false)
const deptId = ref<number>()
const unidades = ref<Inv.UnidadeAtivo[]>([])
const p = ref<Inv.PainelUnidade>()

const carregar = async () => {
  if (!deptId.value) return
  carregando.value = true
  try {
    p.value = await Inv.getPainelUnidade(deptId.value)
  } finally {
    carregando.value = false
  }
}

const filtrar = (f: Record<string, string | number>) => {
  if (!p.value) return
  emit('filtrar', { deptId: p.value.deptId, ...f })
  visivel.value = false
}
const filtrarDisco = (d: string) => {
  // "com_ssd" na lista é SSD ou SSD + HD; aqui cada fatia vai exata
  if (d === '(sem informação)') return
  filtrar({ tipo: 'computador', situacao: 'em_uso', discoTipo: d })
}

/** Abre já numa unidade (departamento), se vier */
const abrir = async (unidade?: number) => {
  visivel.value = true
  if (!unidades.value.length) unidades.value = await Inv.getUnidadesAtivo()
  if (unidade) deptId.value = unidade
  p.value = undefined
  carregar()
}

defineExpose({ abrir })
</script>

<style scoped>
.titulo {
  margin-bottom: 6px;
  font-weight: 600;
}
.dica {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.cartao {
  padding: 10px 12px;
  cursor: pointer;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
}
.cartao.alerta .numero {
  color: var(--el-color-danger);
}
.numero {
  font-size: 24px;
  font-weight: 600;
  line-height: 1.2;
}
.rotulo {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.clicavel {
  cursor: pointer;
}
.linha {
  padding: 2px 0;
  font-size: 13px;
}
.barra {
  display: flex;
  height: 12px;
  overflow: hidden;
  border-radius: 6px;
  background: var(--el-fill-color);
}
.ponto {
  display: inline-block;
  width: 8px;
  height: 8px;
  margin-right: 4px;
  border-radius: 50%;
}
.disco-ssd {
  background: var(--el-color-success);
}
.disco-misto {
  background: var(--el-color-primary);
}
.disco-hdd {
  background: var(--el-color-warning);
}
.disco-outro {
  background: var(--el-color-info);
}
</style>
