<!-- Nota de segurança dos computadores em uso (0 a 100), por unidade e por máquina, juntando antivírus, sistema sem
     suporte, softwares suspeitos, sem suporte ou desatualizados e máquinas sem comunicação -->
<template>
  <ContentWrap>
    <div class="flex flex-wrap items-center gap-8px">
      <el-select
        v-model="deptId"
        class="!w-240px"
        clearable
        filterable
        placeholder="Todas as unidades"
        @change="carregar"
      >
        <el-option v-for="u in unidades" :key="u.id" :label="u.nome" :value="u.deptId" />
      </el-select>
      <span class="flex-1"></span>
      <el-button :loading="carregando" @click="carregar">
        <Icon class="mr-5px" icon="ep:refresh" /> Atualizar
      </el-button>
      <el-button v-hasRole="['super_admin']" plain @click="baixar">
        <Icon class="mr-4px" icon="ep:download" /> Excel
      </el-button>
    </div>
  </ContentWrap>

  <ContentWrap v-loading="carregando">
    <div v-if="r" class="resumo">
      <div class="cartao">
        <div class="text-12px text-[var(--el-text-color-secondary)]">Nota média</div>
        <div :class="['nota', faixa(r.media)]">{{ r.media }}</div>
        <div class="text-12px text-[var(--el-text-color-secondary)]">{{ r.computadores }} computadores em uso</div>
      </div>
      <div class="cartao">
        <div class="text-12px text-[var(--el-text-color-secondary)]">Críticos (abaixo de 50)</div>
        <div class="nota critica">{{ r.criticas }}</div>
      </div>
      <div class="cartao">
        <div class="text-12px text-[var(--el-text-color-secondary)]">Em atenção (50 a 79)</div>
        <div class="nota atencao">{{ r.atencao }}</div>
      </div>
      <div class="cartao">
        <div class="text-12px text-[var(--el-text-color-secondary)]">Bons (80 ou mais)</div>
        <div class="nota boa">{{ r.boas }}</div>
      </div>
      <div class="cartao cartao--largo">
        <div class="mb-4px text-12px text-[var(--el-text-color-secondary)]">O que mais pesa</div>
        <div v-for="(n, risco) in r.riscos" :key="risco" class="flex justify-between text-13px">
          <span>{{ risco }}</span><b>{{ n }}</b>
        </div>
        <div v-if="!Object.keys(r.riscos).length" class="text-13px">Nenhum risco conhecido</div>
      </div>
    </div>

    <el-tabs v-model="aba" class="mt-12px">
      <el-tab-pane label="Por unidade" name="unidades">
        <el-table :data="r?.unidades ?? []" max-height="520" size="small">
          <el-table-column label="Unidade" min-width="200" prop="unidade" show-overflow-tooltip />
          <el-table-column align="right" label="Computadores" prop="computadores" width="120" />
          <el-table-column align="center" label="Nota média" width="110">
            <template #default="{ row }">
              <el-tag :type="corTag(row.media)" disable-transitions>{{ row.media }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column align="right" label="Críticos" prop="criticas" width="90" />
          <el-table-column align="right" label="Em atenção" prop="atencao" width="100" />
          <el-table-column label="Riscos" min-width="300">
            <template #default="{ row }">
              <el-tag
                v-for="(n, risco) in row.riscos"
                :key="risco"
                class="mb-2px mr-4px"
                disable-transitions
                size="small"
                type="info"
                >{{ risco }}: {{ n }}</el-tag
              >
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
      <el-tab-pane label="Por computador" name="maquinas">
        <el-table
          :data="r?.maquinas ?? []"
          class="cursor-pointer"
          max-height="520"
          size="small"
          @row-click="(m) => fichaRef?.abrir(m.ativoId)"
        >
          <el-table-column label="Computador" min-width="150" prop="nome" show-overflow-tooltip />
          <el-table-column label="Unidade" min-width="150" show-overflow-tooltip>
            <template #default="{ row }">{{ row.unidade || '—' }}</template>
          </el-table-column>
          <el-table-column label="Usuário" min-width="120" show-overflow-tooltip>
            <template #default="{ row }">{{ row.usuario || '—' }}</template>
          </el-table-column>
          <el-table-column align="center" label="Nota" width="80">
            <template #default="{ row }">
              <el-tag :type="corTag(row.nota)" disable-transitions>{{ row.nota }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="Riscos" min-width="300">
            <template #default="{ row }">
              <span v-if="!row.riscos.length" class="text-[var(--el-text-color-placeholder)]">—</span>
              <div>{{ row.riscos.join('; ') }}</div>
              <div v-if="row.softwares.length" class="text-12px text-[var(--el-text-color-secondary)]">
                {{ row.softwares.join(', ') }}
              </div>
            </template>
          </el-table-column>
        </el-table>
        <div v-if="r?.cortado" class="mt-4px text-12px text-[var(--el-text-color-secondary)]">
          Mostrando os {{ r.maquinas.length }} piores; o Excel leva todos.
        </div>
      </el-tab-pane>
    </el-tabs>
    <div class="mt-8px text-12px text-[var(--el-text-color-secondary)]">
      A nota começa em 100 e perde pontos por risco (cada um conta uma vez): antivírus ausente −30 ou
      desatualizado −20; sistema sem suporte −25; software suspeito −30; software sem suporte −15; software
      desatualizado −10; sem comunicação há mais de 30 dias −10. Problemas aceitos por exceção não contam.
      Detalhes em Inventário → Softwares e em Alertas.
    </div>
  </ContentWrap>

  <FichaAtivo ref="fichaRef" />
</template>

<script lang="ts" setup>
import download from '@/utils/download'
import * as Inv from '@/api/inventario'
import FichaAtivo from '../ativo/FichaAtivo.vue'

defineOptions({ name: 'InventarioSeguranca' })

const carregando = ref(true)
const r = ref<Inv.Seguranca>()
const unidades = ref<Inv.UnidadeAtivo[]>([])
const deptId = ref<number>()
const aba = ref('unidades')
const fichaRef = ref<InstanceType<typeof FichaAtivo>>()

const faixa = (n: number) => (n >= 80 ? 'boa' : n >= 50 ? 'atencao' : 'critica')
const corTag = (n: number) => (n >= 80 ? 'success' : n >= 50 ? 'warning' : 'danger')

const carregar = async () => {
  carregando.value = true
  try {
    r.value = await Inv.getSeguranca(deptId.value)
  } finally {
    carregando.value = false
  }
}
const baixar = async () =>
  download.excel(await Inv.exportarSeguranca(deptId.value), 'seguranca-dos-computadores.xlsx')

onMounted(() => {
  Inv.getUnidadesAtivo().then((u) => (unidades.value = u))
  carregar()
})
</script>

<style scoped>
.resumo {
  display: grid;
  gap: 10px;
  grid-template-columns: repeat(auto-fill, minmax(170px, 1fr));
}

.cartao {
  padding: 10px 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
}

.cartao--largo {
  grid-column: span 2;
}

.nota {
  font-size: 28px;
  font-weight: 700;
  line-height: 1.3;
}

.nota.boa {
  color: var(--el-color-success);
}

.nota.atencao {
  color: var(--el-color-warning);
}

.nota.critica {
  color: var(--el-color-danger);
}
</style>
