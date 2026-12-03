<!--
  Higiene do AD: o que a auditoria costuma cobrar nas contas da rede. Só leitura no AD: a varredura roda todo dia de
  manhã (ou em "Varrer agora") e as correções continuam com a equipe, no próprio AD.
-->
<template>
  <div v-loading="carregando">
    <ContentWrap>
      <el-alert
        v-if="r && !r.adLigado"
        :closable="false"
        class="mb-12px"
        show-icon
        title="O login pelo AD está desligado (Infraestrutura → Diretório LDAP). Sem ele não há o que varrer."
        type="info"
      />
      <div class="mb-12px flex flex-wrap items-center gap-8px">
        <span class="text-13px">Sem login há mais de</span>
        <el-select v-model="diasSemLogin" class="!w-110px" @change="carregar">
          <el-option v-for="d in [30, 60, 90, 180, 365]" :key="d" :label="`${d} dias`" :value="d" />
        </el-select>
        <span class="text-13px">· senha sem troca há mais de</span>
        <el-select v-model="diasSenha" class="!w-110px" @change="carregar">
          <el-option v-for="d in [90, 180, 365, 730]" :key="d" :label="`${d} dias`" :value="d" />
        </el-select>
        <span class="flex-1"></span>
        <span v-if="r?.ultimaVarredura" class="ajuda">Varredura de {{ dataHora(r.ultimaVarredura) }}</span>
        <el-button v-if="podeVarrer && r?.adLigado" :loading="varrendo" @click="varrer">
          <Icon class="mr-4px" icon="ep:refresh" /> Varrer agora
        </el-button>
        <el-button v-hasRole="['super_admin']" plain :loading="exportando" @click="exportar">
          <Icon class="mr-4px" icon="ep:download" /> Exportar
        </el-button>
      </div>

      <template v-if="r?.ultimaVarredura">
        <div class="cartoes mb-12px">
          <div
            v-for="(a, k) in Inv.ACHADOS_AD"
            :key="k"
            class="cartao"
            :class="{ ativo: filtro === k, alerta: k === 'desativado_no_coti' && r.contagens[k] }"
            @click="filtro = filtro === k ? '' : String(k)"
          >
            <div class="numero">{{ r.contagens[k] ?? 0 }}</div>
            <div class="rotulo">{{ a.rotulo }}</div>
          </div>
        </div>
        <p class="ajuda mt-0">
          {{ r.ativas }} contas ativas de {{ r.contas }} lidas.
          {{ filtro ? Inv.ACHADOS_AD[filtro].ajuda : 'Clique num número para ver só aquele achado.' }}
          O último login vem do lastLogonTimestamp, que o AD atualiza com até 14 dias de atraso.
        </p>

        <el-input v-model="busca" class="mb-8px !w-280px" clearable placeholder="Login, nome ou pessoa" />
        <el-table :data="visiveis" max-height="560" size="small">
          <el-table-column label="Conta" min-width="190" show-overflow-tooltip>
            <template #default="{ row }">
              <div class="font-600">{{ row.login }}</div>
              <div class="ajuda">{{ row.nome }}</div>
            </template>
          </el-table-column>
          <el-table-column label="Achados" min-width="250">
            <template #default="{ row }">
              <el-tag
                v-for="a in row.achados"
                :key="a"
                :type="Inv.ACHADOS_AD[a]?.cor"
                class="mb-2px mr-4px"
                disable-transitions
                size="small"
                >{{ Inv.ACHADOS_AD[a]?.rotulo ?? a }}</el-tag
              >
              <el-tag v-if="row.bloqueada" class="mb-2px" disable-transitions size="small" type="info"
                >bloqueada</el-tag
              >
            </template>
          </el-table-column>
          <el-table-column label="Último login" width="110">
            <template #default="{ row }">{{ row.ultimoLogin ? data(row.ultimoLogin) : 'nunca' }}</template>
          </el-table-column>
          <el-table-column label="Senha trocada" width="110">
            <template #default="{ row }">{{ row.senhaTrocadaEm ? data(row.senhaTrocadaEm) : '—' }}</template>
          </el-table-column>
          <el-table-column label="Administradores" min-width="160" prop="gruposPrivilegiados" show-overflow-tooltip />
          <el-table-column label="No CO-TI" min-width="150" show-overflow-tooltip>
            <template #default="{ row }">
              <template v-if="row.pessoa"
                >{{ row.pessoa }}
                <el-tag v-if="row.statusNoCoti === 1" disable-transitions size="small" type="danger"
                  >desativada</el-tag
                ></template
              >
              <span v-else class="ajuda">sem vínculo</span>
            </template>
          </el-table-column>
          <el-table-column label="Descrição" min-width="160" prop="descricao" show-overflow-tooltip />
        </el-table>
        <div class="ajuda mt-6px">
          {{ visiveis.length }} conta(s)<template v-if="r.cortado">
            · a tela mostra as 500 mais graves; a planilha leva todas</template
          >
        </div>
      </template>
      <el-empty
        v-else-if="r?.adLigado && !carregando"
        :image-size="60"
        description="O AD ainda não foi varrido. A varredura roda todo dia de manhã, ou use Varrer agora."
      />
    </ContentWrap>
  </div>
</template>

<script lang="ts" setup>
import * as Inv from '@/api/infra/infraestrutura'
import download from '@/utils/download'
import { checkPermi } from '@/utils/permission'

defineOptions({ name: 'InfraHigieneAd' })
const message = useMessage()
const podeVarrer = checkPermi(['infra:ad:update'])
const carregando = ref(false)
const varrendo = ref(false)
const exportando = ref(false)
const diasSemLogin = ref(90)
const diasSenha = ref(180)
const filtro = ref('')
const busca = ref('')
const r = ref<Inv.HigieneAd>()

const simples = (s?: string) =>
  (s || '')
    .normalize('NFD')
    .replace(/\p{M}/gu, '')
    .toLowerCase()
const visiveis = computed(() => {
  const t = simples(busca.value).trim()
  return (r.value?.lista ?? []).filter(
    (c) =>
      (!filtro.value || c.achados.includes(filtro.value)) &&
      (!t || simples([c.login, c.nome, c.pessoa].join(' ')).includes(t))
  )
})
const data = (d: string) => new Date(d).toLocaleDateString('pt-BR')
const dataHora = (d: string) =>
  new Date(d).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' })

const carregar = async () => {
  carregando.value = true
  try {
    r.value = await Inv.getHigieneAd({ diasSemLogin: diasSemLogin.value, diasSenha: diasSenha.value })
  } finally {
    carregando.value = false
  }
}

const varrer = async () => {
  varrendo.value = true
  try {
    const n = await Inv.varrerHigieneAd()
    message.success(`${n} contas lidas do AD`)
    await carregar()
  } finally {
    varrendo.value = false
  }
}

const exportar = async () => {
  exportando.value = true
  try {
    download.excel(
      await Inv.exportarHigieneAd({ diasSemLogin: diasSemLogin.value, diasSenha: diasSenha.value }),
      'higiene-ad.xlsx'
    )
  } finally {
    exportando.value = false
  }
}

onMounted(carregar)
</script>

<style scoped>
.ajuda {
  font-size: 12px;
  line-height: 1.5;
  color: var(--el-text-color-secondary);
}
.cartoes {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(170px, 1fr));
  gap: 8px;
}
.cartao {
  padding: 10px 12px;
  cursor: pointer;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
}
.cartao.ativo {
  border-color: var(--el-color-primary);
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
</style>
