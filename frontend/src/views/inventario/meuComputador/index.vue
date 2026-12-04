<!-- Meu computador: o servidor vê no portal os equipamentos ligados a ele, com avisos em linguagem simples -->
<template>
  <ContentWrap>
    <div class="mb-12px flex flex-wrap items-center gap-8px">
      <h3 class="m-0 text-16px">Meu computador</h3>
      <span class="flex-1"></span>
      <el-button :loading="carregando" @click="carregar">
        <Icon class="mr-5px" icon="ep:refresh" /> Atualizar
      </el-button>
      <el-button v-if="temCatalogo" type="primary" @click="router.push({ name: 'ItsmCatalogo' })">
        <Icon class="mr-5px" icon="ep:plus" /> Abrir chamado
      </el-button>
    </div>
    <div v-loading="carregando">
      <el-empty
        v-if="!carregando && !lista.length"
        description="Nenhum computador está ligado a você no inventário. Se você usa um, informe o patrimônio à equipe de TI num chamado."
      />
      <el-card v-for="c in lista" :key="c.id" class="mb-12px" shadow="never">
        <template #header>
          <div class="flex flex-wrap items-center gap-8px">
            <Icon :icon="c.tipo === 'notebook' ? 'ep:notebook' : 'ep:monitor'" />
            <b>{{ c.nome }}</b>
            <el-tag v-if="c.patrimonio" disable-transitions size="small" type="info"
              >Patrimônio {{ c.patrimonio }}</el-tag
            >
            <el-tag v-if="c.chamadosAbertos" disable-transitions size="small" type="warning">
              {{ c.chamadosAbertos }} chamado(s) em aberto
            </el-tag>
          </div>
        </template>
        <el-alert
          v-for="(a, i) in c.avisos"
          :key="i"
          :closable="false"
          :type="a.nivel === 'perigo' ? 'error' : a.nivel === 'atencao' ? 'warning' : 'info'"
          class="mb-8px"
          show-icon
          :title="a.texto"
        />
        <el-alert
          v-if="!c.avisos.length"
          :closable="false"
          class="mb-8px"
          show-icon
          title="Nenhum problema conhecido neste computador."
          type="success"
        />
        <el-descriptions :column="largura < 700 ? 1 : 2" border size="small">
          <el-descriptions-item label="Fabricante e modelo">{{
            [c.fabricante, c.modelo].filter(Boolean).join(' ') || '—'
          }}</el-descriptions-item>
          <el-descriptions-item label="Número de série">{{ c.numeroSerie || '—' }}</el-descriptions-item>
          <el-descriptions-item label="Sistema">{{ c.sistema || '—' }}</el-descriptions-item>
          <el-descriptions-item label="Processador">{{ c.processador || '—' }}</el-descriptions-item>
          <el-descriptions-item label="Memória">{{
            c.memoriaMb ? `${Math.round(c.memoriaMb / 1024)} GB` : '—'
          }}</el-descriptions-item>
          <el-descriptions-item label="Disco">
            <template v-if="c.discoTotalMb">
              {{ Math.round(c.discoTotalMb / 1024) }} GB{{ c.discoTipo ? ` (${c.discoTipo})` : '' }}
              <template v-if="c.discoLivreMb != null">
                · {{ Math.round(c.discoLivreMb / 1024) }} GB livres</template
              >
            </template>
            <template v-else>—</template>
          </el-descriptions-item>
          <el-descriptions-item label="Unidade">{{ c.unidade || '—' }}</el-descriptions-item>
          <el-descriptions-item label="Endereço (IP)">{{ c.ip || '—' }}</el-descriptions-item>
        </el-descriptions>
      </el-card>
      <div v-if="lista.length" class="text-12px text-[var(--el-text-color-secondary)]">
        Dados do inventário automático da TI. Ao abrir um chamado, informe o nome do computador
        ({{ lista[0].nome }}) para agilizar o atendimento. Equipamentos que você recebeu do estoque estão em
        "Meus termos".
      </div>
    </div>
  </ContentWrap>
</template>

<script lang="ts" setup>
import * as Inv from '@/api/inventario'

defineOptions({ name: 'InventarioMeuComputador' })
const router = useRouter()
const temCatalogo = router.hasRoute('ItsmCatalogo')
const largura = window.innerWidth

const carregando = ref(true)
const lista = ref<Inv.MeuComputador[]>([])
const carregar = async () => {
  carregando.value = true
  try {
    lista.value = await Inv.getMeuComputador()
  } finally {
    carregando.value = false
  }
}
onMounted(carregar)
</script>
