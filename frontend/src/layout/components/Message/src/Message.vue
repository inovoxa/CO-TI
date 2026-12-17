<script lang="ts" setup>
import dayjs from 'dayjs'
import * as NotifyMessageApi from '@/api/system/notify/message'
import { useUserStoreWithOut } from '@/store/modules/user'
import { propTypes } from '@/utils/propTypes'
import { useMonitorSocket } from '@/hooks/web/useMonitorSocket'

defineOptions({ name: 'Message' })

defineProps({
  color: propTypes.string.def('')
})

const { push } = useRouter()
const message = useMessage()
const userStore = useUserStoreWithOut()
const TODAS = 'todas'
const unreadCount = ref(0)
const list = ref<any[]>([])
const categorias = ref<NotifyMessageApi.NotifyCategoria[]>([])
const aba = ref(TODAS)
const carregando = ref(false)
/** Engrenagem: troca a lista pelas opções de ligar e desligar cada categoria */
const configurando = ref(false)
let unreadCountTimer: ReturnType<typeof setInterval> | undefined

const abertura = ref(false)

const ativas = computed(() => categorias.value.filter((c) => c.ativa))
const abas = computed(() => [
  {
    id: TODAS,
    nome: 'Todas',
    icone: 'ep:bell',
    naoLidas: ativas.value.reduce((t, c) => t + c.naoLidas, 0)
  },
  ...ativas.value
])

/** Mesma regra do servidor (prefixo do modelo), para o ícone de cada aviso na aba Todas */
const PREFIXOS: [string, string][] = [
  ['coti_chamado_', 'servicedesk'],
  ['coti_execucao_ad_', 'servicedesk'],
  ['coti_monitor_', 'monitoramento'],
  ['coti_infra_', 'monitoramento'],
  ['coti_termo_', 'inventario'],
  ['coti_inventario_', 'inventario'],
  ['coti_estoque_', 'inventario'],
  ['coti_agenda_', 'agenda']
]
const categoriaDe = (code?: string) =>
  PREFIXOS.find(([p]) => (code || '').startsWith(p))?.[1] || 'outros'
const iconeDe = (item: any) =>
  categorias.value.find((c) => c.id === categoriaDe(item.templateCode))?.icone || 'ep:bell'

/** Hoje: a hora; ontem: "Ontem"; antes: a data */
const quando = (t: number | string) => {
  const d = dayjs(t)
  if (d.isSame(dayjs(), 'day')) return d.format('HH:mm')
  if (d.isSame(dayjs().subtract(1, 'day'), 'day')) return 'Ontem'
  return d.format('DD/MM')
}

const carregarCategorias = async () => {
  categorias.value = await NotifyMessageApi.getNotifyCategorias()
  if (aba.value !== TODAS && !ativas.value.some((c) => c.id === aba.value)) aba.value = TODAS
}

// mensagens não lidas da aba; o contador só muda quando a pessoa lê
const getList = async () => {
  carregando.value = true
  try {
    list.value = await NotifyMessageApi.getUnreadNotifyMessageList(
      aba.value === TODAS ? undefined : aba.value
    )
  } finally {
    carregando.value = false
  }
}

const abrirSino = async () => {
  configurando.value = false
  await carregarCategorias()
  await getList()
}

const trocarAba = (id: string) => {
  if (aba.value === id) return
  aba.value = id
  getList()
}

/** Papel gravado no aviso: técnico abre a fila, aprovador as aprovações e os demais os próprios chamados. */
const destino = (item: any) => {
  const p = item.templateParams || {}
  // como texto: em { path } o vue-router descarta o ?id= do link
  if (typeof p.link === 'string' && p.link.startsWith('/')) return p.link
  if (!p.chamado) return null
  if (p.papel === 'tecnico')
    return { path: '/servicedesk/chamados', query: { id: String(p.chamado) } }
  if (p.papel === 'aprovador') return { path: '/aprovacoes' }
  return { path: '/meus-chamados', query: { chamado: String(p.chamado) } }
}

const abrirAviso = async (item: any) => {
  abertura.value = false
  await NotifyMessageApi.updateNotifyMessageRead([item.id]).catch(() => {})
  list.value = list.value.filter((x) => x.id !== item.id)
  getUnreadCount()
  const d = destino(item)
  if (d) push(d)
}

const lerTodas = async () => {
  await NotifyMessageApi.updateAllNotifyMessageRead(aba.value === TODAS ? undefined : aba.value)
  list.value = []
  await Promise.all([getUnreadCount(), carregarCategorias()])
}

const alterarCategoria = async (c: NotifyMessageApi.NotifyCategoria, ativa: boolean) => {
  try {
    await NotifyMessageApi.alterarNotifyCategoria(c.id, ativa)
    c.ativa = ativa
    if (!ativa) c.naoLidas = 0
    message.success(ativa ? `${c.nome}: avisos ligados` : `${c.nome}: avisos desligados`)
    await getUnreadCount()
  } catch {
    // o aviso de erro já vem da requisição
  }
}

const fecharConfiguracao = async () => {
  configurando.value = false
  await carregarCategorias()
  await getList()
}

const getUnreadCount = async () => {
  unreadCount.value = await NotifyMessageApi.getUnreadNotifyMessageCount()
}

const goMyList = () => {
  abertura.value = false
  push({ name: 'MyNotifyMessage' })
}

const { on } = useMonitorSocket()
on('sino', () => getUnreadCount())

onMounted(() => {
  getUnreadCount()
  unreadCountTimer = setInterval(
    () => {
      if (userStore.getIsSetUser) {
        getUnreadCount()
      } else {
        unreadCount.value = 0
      }
    },
    1000 * 60 * 2
  )
})

onBeforeUnmount(() => {
  if (unreadCountTimer) {
    clearInterval(unreadCountTimer)
    unreadCountTimer = undefined
  }
})
</script>
<template>
  <div class="message">
    <ElPopover
      v-model:visible="abertura"
      :width="430"
      placement="bottom"
      popper-class="sino-popover"
      trigger="click"
    >
      <template #reference>
        <ElBadge :hidden="!unreadCount" :max="99" :value="unreadCount" class="item">
          <Icon
            :size="18"
            class="cursor-pointer"
            icon="ep:bell"
            :color="color"
            @click="abrirSino"
          />
        </ElBadge>
      </template>

      <div class="sino">
        <div class="sino-topo">
          <template v-if="configurando">
            <button
              aria-label="Voltar"
              class="sino-botao"
              type="button"
              @click="fecharConfiguracao"
            >
              <Icon :size="18" icon="ep:arrow-left" />
            </button>
            <span class="sino-titulo">Configurar notificações</span>
            <span class="w-26px"></span>
          </template>
          <template v-else>
            <span class="sino-titulo">Notificações</span>
            <el-tooltip content="Escolher as categorias" placement="left">
              <button
                aria-label="Configurar notificações"
                class="sino-botao"
                type="button"
                @click="configurando = true"
              >
                <Icon :size="18" icon="ep:setting" />
              </button>
            </el-tooltip>
          </template>
        </div>

        <!-- configuração: uma chave por categoria -->
        <div v-if="configurando" class="sino-config">
          <p class="sino-dica">
            Desligada, a categoria some do sino e deixa de gerar avisos nele (as que estavam sem ler
            são marcadas como lidas). E-mail e WhatsApp seguem as regras de cada um.
          </p>
          <div v-for="c in categorias" :key="c.id" class="sino-config-item">
            <span class="sino-config-icone"><Icon :size="20" :icon="c.icone" /></span>
            <span class="flex-1">{{ c.nome }}</span>
            <el-switch
              :aria-label="`Avisos de ${c.nome}`"
              :model-value="c.ativa"
              @update:model-value="(v) => alterarCategoria(c, !!v)"
            />
          </div>
        </div>

        <template v-else>
          <div class="sino-abas" role="tablist">
            <button
              v-for="a in abas"
              :key="a.id"
              :aria-selected="aba === a.id"
              :class="{ ativa: aba === a.id }"
              class="sino-aba"
              role="tab"
              type="button"
              @click="trocarAba(a.id)"
            >
              <ElBadge :hidden="!a.naoLidas" :max="99" :value="a.naoLidas">
                <span class="sino-aba-icone"><Icon :size="22" :icon="a.icone" /></span>
              </ElBadge>
              <span class="sino-aba-nome">{{ a.nome }}</span>
            </button>
          </div>

          <div v-loading="carregando" class="sino-lista">
            <el-empty
              v-if="!list.length && !carregando"
              :image-size="70"
              description="Nenhum aviso novo"
            />
            <el-scrollbar v-else max-height="380px">
              <div
                v-for="item in list"
                :key="item.id"
                class="sino-item"
                role="button"
                tabindex="0"
                @click="abrirAviso(item)"
                @keyup.enter="abrirAviso(item)"
              >
                <span class="sino-item-icone"><Icon :size="22" :icon="iconeDe(item)" /></span>
                <div class="sino-item-corpo">
                  <div class="sino-item-linha">
                    <span class="sino-item-titulo">{{ item.templateNickname }}</span>
                    <span class="sino-item-quando">{{ quando(item.createTime) }}</span>
                  </div>
                  <div class="sino-item-texto">{{ item.templateContent }}</div>
                </div>
              </div>
            </el-scrollbar>
          </div>

          <div class="sino-rodape">
            <el-button v-if="list.length" link type="primary" @click="lerTodas">
              Marcar {{ aba === TODAS ? 'todas' : 'estas' }} como lidas
            </el-button>
            <span v-else></span>
            <el-button link type="primary" @click="goMyList">
              <Icon class="mr-1px" icon="ep:view" /> Ver todas
            </el-button>
          </div>
        </template>
      </div>
    </ElPopover>
  </div>
</template>
<style lang="scss" scoped>
// sino alinhado ao centro, como os outros ícones da barra (ElBadge é inline-block e alinharia pela linha de base)
.message {
  display: flex;
  align-items: center;
  height: 100%;

  :deep(.el-badge) {
    display: flex;
    align-items: center;
  }
}

.sino-topo {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 8px;
}

.sino-titulo {
  font-size: 16px;
  font-weight: 600;
}

.sino-botao {
  display: inline-flex;
  padding: 4px;
  color: var(--el-text-color-regular);
  cursor: pointer;
  background: none;
  border: none;
  border-radius: 6px;

  &:hover,
  &:focus-visible {
    color: var(--el-color-primary);
    background: var(--el-fill-color-light);
    outline: none;
  }
}

.sino-abas {
  display: flex;
  border-bottom: 1px solid var(--el-border-color-light);
}

.sino-aba {
  display: flex;
  min-width: 0;
  padding: 6px 2px 8px;
  color: var(--el-text-color-regular);
  cursor: pointer;
  background: none;
  border: none;
  border-bottom: 3px solid transparent;
  flex: 1;
  flex-direction: column;
  align-items: center;
  gap: 4px;

  &:hover,
  &:focus-visible {
    color: var(--el-color-primary);
    outline: none;
  }

  &.ativa {
    color: var(--el-color-primary);
    border-bottom-color: var(--el-color-primary);
  }

  :deep(.el-badge__content) {
    transform: translate(60%, -30%);
  }
}

.sino-aba-icone {
  display: inline-flex;
  width: 36px;
  height: 36px;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border-radius: 10px;
  align-items: center;
  justify-content: center;
}

.sino-aba-nome {
  max-width: 100%;
  overflow: hidden;
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sino-lista {
  min-height: 160px;
}

.sino-item {
  display: flex;
  padding: 12px 4px;
  cursor: pointer;
  border-bottom: 1px solid var(--el-border-color-lighter);
  gap: 12px;

  &:last-child {
    border-bottom: none;
  }

  &:hover,
  &:focus-visible {
    background: var(--el-fill-color-light);
    outline: none;
  }
}

.sino-item-icone {
  display: inline-flex;
  width: 44px;
  height: 44px;
  color: var(--el-color-primary);
  border: 1px solid var(--el-border-color-light);
  border-radius: 8px;
  flex: none;
  align-items: center;
  justify-content: center;
}

.sino-item-corpo {
  min-width: 0;
  flex: 1;
}

.sino-item-linha {
  display: flex;
  gap: 8px;
  align-items: baseline;
}

.sino-item-titulo {
  overflow: hidden;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
  flex: 1;
}

.sino-item-quando {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  flex: none;
}

.sino-item-texto {
  display: -webkit-box;
  margin-top: 2px;
  overflow: hidden;
  font-size: 13px;
  line-height: 1.4;
  color: var(--el-text-color-regular);
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.sino-rodape {
  display: flex;
  padding-top: 8px;
  border-top: 1px solid var(--el-border-color-lighter);
  justify-content: space-between;
}

.sino-dica {
  margin: 0 0 8px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--el-text-color-secondary);
}

.sino-config-item {
  display: flex;
  padding: 10px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
  align-items: center;
  gap: 12px;

  &:last-child {
    border-bottom: none;
  }
}

.sino-config-icone {
  display: inline-flex;
  width: 32px;
  height: 32px;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  border-radius: 8px;
  align-items: center;
  justify-content: center;
}
</style>
