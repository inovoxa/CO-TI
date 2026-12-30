<!-- O que a unidade tem e o que falta para o mapa dela: monitores, switches (do inventário e do Kuma, pelas faixas de
     IP), inventário por tipo e uma lista do que fazer. Aparece no lugar do mapa quando ele não tem nada para desenhar,
     e embaixo do mapa (recolhida) quando tem. -->
<template>
  <div class="flex flex-col gap-16px">
    <div v-if="vazio" class="aviso">
      <div class="text-15px font-600">Ainda não dá para desenhar a ligação dos equipamentos desta unidade</div>
      <div class="mt-4px text-13px text-[var(--el-text-color-regular)]">
        O desenho sai das portas dos switches lidas pelo SNMP. Enquanto isso, veja abaixo o que já se sabe da unidade
        e o que falta.
      </div>
    </div>

    <section v-if="faltas.length">
      <h3 class="titulo">O que falta para o mapa desta unidade</h3>
      <ol class="faltas">
        <li v-for="(f, i) in faltas" :key="i">
          <Icon class="mr-6px flex-none" color="var(--el-color-warning)" icon="ep:warning-filled" />
          <span class="flex-1">{{ f.texto }}</span>
          <el-button v-if="f.ir" link size="small" type="primary" @click="router.push(f.ir)">{{
            f.botao
          }}</el-button>
        </li>
      </ol>
    </section>

    <section>
      <h3 class="titulo">
        Monitoramento da unidade
        <span class="contagem">{{ monitores.length }}</span>
      </h3>
      <div v-if="monitores.length" class="cartoes">
        <div v-for="m in monitores" :key="m.nome + m.alvo" :class="['cartao', classe(m.estado)]">
          <span :style="{ background: cor(m.estado) }" class="ponto"></span>
          <div class="min-w-0 flex-1">
            <div class="truncate text-13px font-600" :title="m.nome">{{ m.nome }}</div>
            <div class="truncate text-12px text-[var(--el-text-color-secondary)]">
              {{ texto(m.estado) }}<template v-if="m.alvo"> · {{ m.alvo }}</template
              ><template v-if="m.papel === 'principal'"> · link principal</template>
            </div>
          </div>
        </div>
      </div>
      <div v-else class="nada">
        Nenhum monitor ligado a esta unidade em Monitoramento → Monitores.
      </div>
    </section>

    <section>
      <h3 class="titulo">
        Switches da unidade
        <span class="contagem">{{ s.switches.length }}</span>
      </h3>
      <el-table v-if="s.switches.length" :data="s.switches" size="small">
        <el-table-column label="Switch" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">
            <el-link v-if="row.ativoId" type="primary" @click="emit('abrir', row.ativoId)">{{
              row.nome || row.ip
            }}</el-link>
            <span v-else>{{ row.nome || row.ip }}</span>
            <div class="text-12px text-[var(--el-text-color-secondary)]">
              {{ row.ip }} · {{ row.origem }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="No ar?" width="120">
          <template #default="{ row }">
            <span v-if="row.estado !== null && row.estado !== undefined" class="inline-flex items-center gap-6px">
              <span :style="{ background: cor(row.estado) }" class="ponto"></span>{{ texto(row.estado) }}
            </span>
            <span v-else class="text-[var(--el-text-color-secondary)]">sem monitor</span>
          </template>
        </el-table-column>
        <el-table-column label="No inventário" min-width="170">
          <template #default="{ row }">
            <Passo :ok="!!row.ativoId && !row.outraUnidade">
              {{
                !row.ativoId
                  ? 'não cadastrado'
                  : row.outraUnidade
                    ? `em outra unidade (${row.unidadeDoAtivo || 'sem unidade'})`
                    : 'cadastrado'
              }}
            </Passo>
          </template>
        </el-table-column>
        <el-table-column label="SNMP do CTI" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">
            <Passo :ok="!!row.respondeu">
              {{
                row.respondeu
                  ? 'responde'
                  : row.respondeu === false
                    ? row.erro
                      ? `não responde: ${row.erro}`
                      : 'não responde'
                    : 'ainda não tentado'
              }}
            </Passo>
          </template>
        </el-table-column>
        <el-table-column label="Portas lidas" width="120">
          <template #default="{ row }">
            <Passo :ok="(row.portas ?? 0) > 0">{{ row.portas ? `${row.portas} linhas` : 'nenhuma' }}</Passo>
          </template>
        </el-table-column>
      </el-table>
      <div v-else class="nada">
        {{
          s.faixas.length
            ? `Nenhum equipamento de rede cadastrado na unidade, e nenhum switch do Kuma nas faixas ${s.faixas.join(', ')}.`
            : 'Nenhum equipamento de rede cadastrado na unidade, e ela não tem faixa de IP para achar os switches do Kuma.'
        }}
      </div>
    </section>

    <section>
      <h3 class="titulo">
        Inventário da unidade
        <span class="contagem">{{ s.ativos }}</span>
        <el-button
          v-if="s.ativos"
          class="ml-auto"
          link
          size="small"
          type="primary"
          @click="router.push({ path: '/inventario/ativos', query: { deptId } })"
          >Ver no inventário</el-button
        >
      </h3>
      <div v-if="s.ativos" class="flex flex-wrap gap-8px">
        <span v-for="(qtd, tipo) in s.porTipo" :key="tipo" class="tipo">
          <Icon :icon="icone(String(tipo))" class="mr-4px" />{{ qtd }} {{ rotulo(String(tipo), qtd) }}
        </span>
      </div>
      <div v-else class="nada">Nenhum equipamento desta unidade no inventário.</div>
      <div v-if="s.faixas.length" class="mt-8px text-12px text-[var(--el-text-color-secondary)]">
        Faixas de IP da unidade: {{ s.faixas.join(', ') }}
      </div>
    </section>
  </div>
</template>

<script lang="ts" setup>
import type { RouteLocationRaw } from 'vue-router'
import * as Inv from '@/api/inventario'
import { TIPOS_ATIVO } from '@/api/inventario'

const props = defineProps<{
  deptId: number
  situacao: Inv.SituacaoUnidade
  monitores: Inv.MonitorUnidade[]
  /** Sem nada para desenhar: mostra o aviso no topo */
  vazio?: boolean
}>()
const emit = defineEmits<{ abrir: [id: number] }>()
const router = useRouter()

const s = computed(() => props.situacao)

const Passo = (p: { ok: boolean }, { slots }: { slots: any }) =>
  h('span', { class: 'inline-flex items-center gap-4px' }, [
    h(resolveComponent('Icon'), {
      icon: p.ok ? 'ep:circle-check-filled' : 'ep:remove-filled',
      color: p.ok ? 'var(--el-color-success)' : 'var(--el-color-warning)'
    }),
    h('span', slots.default?.())
  ])

const CORES = ['#dc3c3d', '#0aac23', '#fbb315', '#6b7fa3']
const cor = (e?: number | null) => (e === null || e === undefined ? '#a8abb2' : (CORES[e] ?? '#a8abb2'))
const texto = (e?: number | null) =>
  e === null || e === undefined ? 'sem verificação' : (['fora do ar', 'no ar', 'pendente', 'manutenção'][e] ?? '—')
const classe = (e?: number | null) => (e === 0 ? 'fora' : '')

const icone = (tipo: string) => TIPOS_ATIVO.find((x) => x.valor === tipo)?.icone ?? 'ep:box'
const PLURAL: Record<string, [string, string]> = {
  desktop: ['desktop', 'desktops'],
  notebook: ['notebook', 'notebooks'],
  servidor: ['servidor', 'servidores'],
  virtual: ['máquina virtual', 'máquinas virtuais'],
  impressora: ['impressora', 'impressoras'],
  monitor: ['monitor', 'monitores'],
  rede: ['equipamento de rede', 'equipamentos de rede'],
  telefone: ['telefone', 'telefones'],
  outro: ['outro', 'outros']
}
const rotulo = (tipo: string, n: number) => (PLURAL[tipo] ?? [tipo, tipo])[n === 1 ? 0 : 1]

/** O que falta, do mais básico para o mais avançado; cada item com onde resolver */
const faltas = computed(() => {
  const l: { texto: string; ir?: RouteLocationRaw; botao?: string }[] = []
  const sw = s.value.switches
  if (!s.value.faixas.length) {
    l.push({
      texto: 'A unidade não tem faixa de IP cadastrada: sem ela o CTI não sabe quais switches do Kuma são daqui.',
      ir: '/inventario/rede',
      botao: 'Cadastrar faixa'
    })
  }
  if (!sw.length) {
    l.push({
      texto: 'Nenhum switch conhecido nesta unidade: cadastre o switch no inventário (tipo Equipamento de rede) ou acompanhe-o no Kuma por SNMP.',
      ir: '/inventario/ativos',
      botao: 'Abrir inventário'
    })
    return l
  }
  const naoCadastrados = sw.filter((x) => !x.ativoId)
  if (naoCadastrados.length) {
    const um = naoCadastrados.length === 1
    l.push({
      texto: `Fora do inventário: ${naoCadastrados.map((x) => x.nome || x.ip).join(', ')}. ${
        um ? 'Ele entra sozinho' : 'Eles entram sozinhos'
      } quando o SNMP do CTI conseguir ler.`
    })
  }
  const outra = sw.filter((x) => x.ativoId && x.outraUnidade)
  if (outra.length) {
    l.push({
      texto: `${outra.map((x) => `${x.nome || x.ip} está cadastrado em ${x.unidadeDoAtivo || 'nenhuma unidade'}`).join('; ')}: corrija a unidade na ficha.`
    })
  }
  const mudos = sw.filter((x) => !x.respondeu)
  if (mudos.length) {
    l.push({
      texto: `${mudos.length === sw.length ? 'Nenhum switch da unidade responde' : `${mudos.length} de ${sw.length} switches não respondem`} ao SNMP do servidor do CTI. Se o Kuma lê e o CTI não, é bloqueio de rede (ACL ou firewall) para o servidor do CTI na porta 161/UDP.`,
      ir: '/inventario/snmp',
      botao: 'Abrir SNMP'
    })
  }
  const semPortas = sw.filter((x) => x.respondeu && !x.portas)
  if (semPortas.length) {
    l.push({
      texto: `${semPortas.map((x) => x.nome || x.ip).join(', ')} ${semPortas.length === 1 ? 'responde' : 'respondem'}, mas a tabela de portas veio vazia: o switch precisa responder a BRIDGE-MIB ou Q-BRIDGE-MIB.`
    })
  }
  if (!s.value.ativos) {
    l.push({
      texto: 'Nenhum computador, impressora ou telefone desta unidade está no inventário: sem eles o mapa só mostra os switches.',
      ir: '/inventario/ativos',
      botao: 'Abrir inventário'
    })
  }
  return l
})
</script>

<style scoped>
.aviso {
  padding: 14px 16px;
  border-radius: 8px;
  background: var(--el-fill-color-light);
}
.titulo {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0 0 10px;
  font-size: 14px;
  font-weight: 600;
}
.contagem {
  padding: 0 8px;
  border-radius: 10px;
  background: var(--el-fill-color);
  font-size: 12px;
  font-weight: 500;
  color: var(--el-text-color-regular);
}
.faltas {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin: 0;
  padding: 0;
  list-style: none;
}
.faltas li {
  display: flex;
  align-items: flex-start;
  gap: 4px;
  padding: 8px 12px;
  border: 1px solid var(--el-color-warning-light-7);
  border-radius: 6px;
  background: var(--el-color-warning-light-9);
  font-size: 13px;
  line-height: 1.45;
}
.faltas li svg {
  margin-top: 2px;
}
.cartoes {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 8px;
}
.cartao {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  padding: 10px 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-bg-color);
}
.cartao.fora {
  border-color: var(--el-color-danger-light-5);
  background: var(--el-color-danger-light-9);
}
.ponto {
  display: inline-block;
  flex: none;
  width: 10px;
  height: 10px;
  border-radius: 50%;
}
.nada {
  padding: 10px 12px;
  border-radius: 6px;
  background: var(--el-fill-color-lighter);
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.tipo {
  display: inline-flex;
  align-items: center;
  padding: 4px 10px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 14px;
  font-size: 13px;
}
</style>
