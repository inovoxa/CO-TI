<!--
  Conferência de patrimônio, feita na unidade pelo celular: ler (ou digitar) o patrimônio/série de cada equipamento,
  ou marcar à mão. O que é de outra unidade ou não está cadastrado entra na lista como "achado aqui".
-->
<template>
  <!-- ===== lista de conferências ===== -->
  <ContentWrap v-if="!atual">
    <div class="mb-12px flex flex-wrap items-center gap-8px">
      <el-select
        v-if="pode"
        v-model="novaUnidade"
        class="!w-280px max-w-full"
        filterable
        placeholder="Unidade a conferir"
      >
        <el-option v-for="u in unidades" :key="u.id" :label="u.nome" :value="u.deptId" />
      </el-select>
      <el-button
        v-if="pode"
        :disabled="!novaUnidade"
        :loading="iniciando"
        type="primary"
        @click="iniciar"
      >
        <Icon class="mr-4px" icon="ep:video-play" /> Iniciar conferência
      </el-button>
      <span class="flex-1"></span>
      <el-button :loading="carregando" @click="carregarLista">
        <Icon class="mr-4px" icon="ep:refresh" /> Atualizar
      </el-button>
    </div>
    <p class="dica mt-0">
      Vá até a unidade com o celular, inicie a conferência e leia (ou digite) o patrimônio ou a série
      de cada equipamento. O que não for encontrado fica registrado ao concluir. Se a unidade já tem
      uma conferência aberta, ela continua de onde parou.
    </p>
    <div v-loading="carregando" class="grid gap-10px md:grid-cols-2 xl:grid-cols-3">
      <div v-for="c in conferencias" :key="c.id" class="cartao clicavel" @click="abrir(c.id)">
        <div class="flex items-center justify-between gap-8px">
          <b class="truncate">{{ c.unidade }}</b>
          <el-tag :type="c.concluidaEm ? 'info' : 'primary'" disable-transitions size="small">
            {{ c.concluidaEm ? 'Concluída' : 'Em andamento' }}
          </el-tag>
        </div>
        <div class="dica">
          {{ c.concluidaEm ? `Concluída em ${data(c.concluidaEm)}` : `Iniciada em ${data(c.iniciadaEm)}` }}
          · {{ c.concluidaPor || c.iniciadaPor || '' }}
        </div>
        <el-progress
          class="mt-6px"
          :percentage="percentual(c.contagens)"
          :status="c.concluidaEm ? (c.contagens.nao_encontrado ? 'warning' : 'success') : undefined"
        />
        <div class="mt-4px flex flex-wrap gap-4px">
          <el-tag
            v-for="(n, r) in c.contagens"
            :key="r"
            :type="Inv.RESULTADOS_CONFERENCIA[r]?.cor"
            disable-transitions
            size="small"
            >{{ Inv.RESULTADOS_CONFERENCIA[r]?.rotulo ?? r }}: {{ n }}</el-tag
          >
        </div>
      </div>
    </div>
    <el-empty
      v-if="!carregando && !conferencias.length"
      :image-size="60"
      description="Nenhuma conferência ainda."
    />
  </ContentWrap>

  <!-- ===== uma conferência ===== -->
  <ContentWrap v-else>
    <div class="mb-10px flex flex-wrap items-center gap-8px">
      <el-button link @click="fechar"><Icon icon="ep:arrow-left" class="mr-4px" /> Voltar</el-button>
      <b class="text-16px">{{ atual.conferencia.unidade }}</b>
      <el-tag v-if="concluida" disable-transitions type="info" size="small">Concluída</el-tag>
      <span class="flex-1"></span>
      <el-button v-hasRole="['super_admin']" plain size="small" @click="exportar">
        <Icon class="mr-4px" icon="ep:download" /> Exportar
      </el-button>
    </div>
    <el-progress
      :percentage="percentual(atual.conferencia.contagens)"
      :stroke-width="14"
      text-inside
    />
    <div class="dica mb-10px mt-4px">
      {{ conta('encontrado') }} encontrado(s) de {{ esperados.length }} na unidade
      <template v-if="conta('nao_encontrado')"> · {{ conta('nao_encontrado') }} não encontrado(s)</template>
      <template v-if="extras.length"> · {{ extras.length }} achado(s) aqui sem ser da unidade</template>
    </div>

    <!-- leitura -->
    <div v-if="!concluida && pode" class="leitura mb-10px">
      <el-input
        ref="campoRef"
        v-model="codigo"
        clearable
        enterkeyhint="go"
        placeholder="Patrimônio, série ou nome"
        size="large"
        @keyup.enter="ler"
      >
        <template #append>
          <el-button :loading="lendo" @click="ler"><Icon icon="ep:check" /></el-button>
        </template>
      </el-input>
      <el-button v-if="temCamera" size="large" @click="fotoRef?.click()">
        <Icon class="mr-4px" icon="ep:camera" /> Ler código
      </el-button>
      <input
        ref="fotoRef"
        accept="image/*"
        capture="environment"
        class="hidden"
        type="file"
        @change="lerFoto"
      />
    </div>
    <el-alert
      v-if="ultima"
      :closable="true"
      :title="ultima.titulo"
      :type="ultima.tipo"
      class="mb-10px"
      show-icon
      @close="ultima = undefined"
    >
      <template v-if="ultima.texto">{{ ultima.texto }}</template>
    </el-alert>

    <!-- filtros -->
    <div class="mb-8px flex flex-wrap items-center gap-6px">
      <el-check-tag :checked="aba === 'pendente'" @change="aba = 'pendente'"
        >Pendentes ({{ conta('pendente') }})</el-check-tag
      >
      <el-check-tag :checked="aba === 'encontrado'" @change="aba = 'encontrado'"
        >Encontrados ({{ conta('encontrado') }})</el-check-tag
      >
      <el-check-tag :checked="aba === 'nao_encontrado'" @change="aba = 'nao_encontrado'"
        >Não encontrados ({{ conta('nao_encontrado') }})</el-check-tag
      >
      <el-check-tag :checked="aba === 'extras'" @change="aba = 'extras'"
        >Achados aqui ({{ extras.length }})</el-check-tag
      >
      <el-input v-model="filtro" class="!w-200px" clearable placeholder="Filtrar a lista" size="small" />
    </div>

    <div v-loading="carregando" class="flex flex-col gap-8px">
      <div v-for="i in visiveis" :key="i.id" class="cartao">
        <div class="flex items-start justify-between gap-8px">
          <div class="min-w-0">
            <div class="truncate font-600">{{ i.nome || i.lido }}</div>
            <div class="dica">
              <template v-if="i.patrimonio">Patrimônio {{ i.patrimonio }}</template>
              <template v-if="i.numeroSerie"> · Série {{ i.numeroSerie }}</template>
              <template v-if="i.tipo"> · {{ rotulo(Inv.TIPOS_ATIVO, i.tipo) }}</template>
              <template v-if="i.modelo"> · {{ i.modelo }}</template>
            </div>
            <div v-if="i.usuario || i.localizacao" class="dica">
              {{ [i.usuario, i.localizacao].filter(Boolean).join(' · ') }}
            </div>
            <div v-if="i.resultado === 'de_outra_unidade'" class="dica aviso">
              Cadastrado em {{ i.unidadeCadastrada || 'outra unidade' }}
            </div>
            <div v-if="i.resultado === 'nao_cadastrado'" class="dica aviso">
              "{{ i.lido }}" não está no inventário
            </div>
            <div v-if="i.observacao" class="dica">Obs.: {{ i.observacao }}</div>
            <div v-if="i.quem && i.resultado !== 'pendente'" class="dica">
              {{ i.quem }} · {{ data(i.quando) }}
            </div>
          </div>
          <el-tag
            :type="Inv.RESULTADOS_CONFERENCIA[i.resultado]?.cor"
            class="shrink-0"
            disable-transitions
            size="small"
            >{{ Inv.RESULTADOS_CONFERENCIA[i.resultado]?.rotulo }}</el-tag
          >
        </div>
        <div v-if="!concluida && pode" class="mt-8px flex flex-wrap gap-6px">
          <template v-if="i.esperado">
            <el-button
              v-if="i.resultado !== 'encontrado'"
              size="small"
              type="success"
              @click="marcar(i, 'encontrado')"
              >Encontrado</el-button
            >
            <el-button
              v-if="i.resultado !== 'nao_encontrado'"
              plain
              size="small"
              type="danger"
              @click="naoEncontrado(i)"
              >Não está aqui</el-button
            >
            <el-button v-if="i.resultado !== 'pendente'" size="small" @click="marcar(i, 'pendente')"
              >Desfazer</el-button
            >
          </template>
          <el-button v-else plain size="small" @click="remover(i)">Remover (lido por engano)</el-button>
        </div>
      </div>
      <el-empty v-if="!visiveis.length" :image-size="50" description="Nada nesta lista." />
    </div>

    <div v-if="!concluida && pode" class="mt-14px flex flex-wrap gap-8px">
      <el-button type="primary" @click="concluir">
        <Icon class="mr-4px" icon="ep:finished" /> Concluir conferência
      </el-button>
      <el-button plain type="danger" @click="desistir">Desistir</el-button>
    </div>
    <div v-if="concluida && atual.conferencia.observacao" class="dica mt-10px">
      Observação: {{ atual.conferencia.observacao }}
    </div>
  </ContentWrap>
</template>

<script lang="ts" setup>
import * as Inv from '@/api/inventario'
import { rotulo } from '@/api/inventario'
import download from '@/utils/download'
import { checkPermi } from '@/utils/permission'

defineOptions({ name: 'InventarioConferencia' })
const message = useMessage()
const route = useRoute()
const router = useRouter()
const pode = checkPermi(['inventario:ativo:update'])
/** Leitura de código de barras pela foto: só onde o navegador tem o BarcodeDetector (Chrome no Android) */
const temCamera = typeof window !== 'undefined' && 'BarcodeDetector' in window

const conferencias = ref<Inv.ConferenciaResumo[]>([])
const unidades = ref<Inv.UnidadeAtivo[]>([])
const novaUnidade = ref<number>()
const carregando = ref(false)
const iniciando = ref(false)
const lendo = ref(false)
const atual = ref<{ conferencia: Inv.ConferenciaResumo; itens: Inv.ConferenciaItem[] }>()
const aba = ref('pendente')
const filtro = ref('')
const codigo = ref('')
const campoRef = ref()
const fotoRef = ref<HTMLInputElement>()
const ultima = ref<{ tipo: 'success' | 'warning' | 'error' | 'info'; titulo: string; texto?: string }>()

const concluida = computed(() => !!atual.value?.conferencia.concluidaEm)
const esperados = computed(() => atual.value?.itens.filter((i) => i.esperado) ?? [])
const extras = computed(() => atual.value?.itens.filter((i) => !i.esperado) ?? [])
const conta = (r: string) => esperados.value.filter((i) => i.resultado === r).length
const visiveis = computed(() => {
  const base = aba.value === 'extras' ? extras.value : esperados.value.filter((i) => i.resultado === aba.value)
  const t = simples(filtro.value)
  if (!t) return base
  return base.filter((i) =>
    simples([i.nome, i.patrimonio, i.numeroSerie, i.modelo, i.usuario, i.localizacao, i.lido].join(' ')).includes(t)
  )
})

const simples = (s?: string) =>
  (s || '')
    .normalize('NFD')
    .replace(/\p{M}/gu, '')
    .toLowerCase()
    .trim()
const data = (d?: string) =>
  d ? new Date(d).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' }) : ''
/** Quanto dos equipamentos da unidade já foi conferido (encontrado ou não) */
const percentual = (c: Record<string, number>) => {
  const total = (c.pendente ?? 0) + (c.encontrado ?? 0) + (c.nao_encontrado ?? 0)
  return total ? Math.round((100 * ((c.encontrado ?? 0) + (c.nao_encontrado ?? 0))) / total) : 0
}

const carregarLista = async () => {
  carregando.value = true
  try {
    conferencias.value = await Inv.getConferencias()
  } finally {
    carregando.value = false
  }
}

const recarregar = async () => {
  if (!atual.value) return
  atual.value = await Inv.getConferencia(atual.value.conferencia.id)
}

const abrir = async (id: number) => {
  carregando.value = true
  try {
    atual.value = await Inv.getConferencia(id)
    aba.value = concluida.value ? 'nao_encontrado' : 'pendente'
    ultima.value = undefined
    filtro.value = ''
    if (route.query.id !== String(id)) router.replace({ query: { id: String(id) } })
    nextTick(() => campoRef.value?.focus())
  } finally {
    carregando.value = false
  }
}
const fechar = () => {
  atual.value = undefined
  router.replace({ query: {} })
  carregarLista()
}

const iniciar = async () => {
  if (!novaUnidade.value) return
  iniciando.value = true
  try {
    const id = await Inv.iniciarConferencia(novaUnidade.value)
    await abrir(id)
  } finally {
    iniciando.value = false
  }
}

const MENSAGENS: Record<string, { tipo: 'success' | 'warning' | 'error' | 'info'; titulo: string }> = {
  encontrado: { tipo: 'success', titulo: 'Encontrado' },
  ja_conferido: { tipo: 'info', titulo: 'Já estava conferido' },
  de_outra_unidade: { tipo: 'warning', titulo: 'Este equipamento é de outra unidade' },
  nao_cadastrado: { tipo: 'error', titulo: 'Não está no inventário' }
}
const ler = async () => {
  const c = codigo.value.trim()
  if (!c || !atual.value) return
  lendo.value = true
  try {
    const r = await Inv.lerConferencia(atual.value.conferencia.id, c)
    const m = MENSAGENS[r.situacao]
    const i = r.item
    ultima.value = {
      ...m,
      texto:
        r.situacao === 'nao_cadastrado'
          ? `"${c}" ficou registrado em "Achados aqui".`
          : [i?.nome, i?.patrimonio && `patrimônio ${i.patrimonio}`, r.situacao === 'de_outra_unidade' && `cadastrado em ${i?.unidadeCadastrada}`]
              .filter(Boolean)
              .join(' · ')
    }
    codigo.value = ''
    await recarregar()
  } finally {
    lendo.value = false
    nextTick(() => campoRef.value?.focus())
  }
}

/** Foto do código de barras ou QR: o navegador lê o código e confere como se tivesse sido digitado */
const lerFoto = async (e: Event) => {
  const arquivo = (e.target as HTMLInputElement).files?.[0]
  ;(e.target as HTMLInputElement).value = ''
  if (!arquivo) return
  try {
    const imagem = await createImageBitmap(arquivo)
    const detector = new (window as any).BarcodeDetector()
    const codigos: { rawValue: string }[] = await detector.detect(imagem)
    if (!codigos.length) {
      message.warning('Nenhum código encontrado na foto. Tente mais perto ou digite o número.')
      return
    }
    codigo.value = codigos[0].rawValue.trim()
    await ler()
  } catch {
    message.warning('Não foi possível ler o código. Digite o número.')
  }
}

const marcar = async (i: Inv.ConferenciaItem, resultado: string, observacao?: string) => {
  await Inv.marcarConferencia(i.id, resultado, observacao)
  await recarregar()
}
const naoEncontrado = async (i: Inv.ConferenciaItem) => {
  let obs: string | undefined
  try {
    const r = await message.prompt('Se souber, diga onde está (opcional).', 'Não está aqui')
    obs = (r as any)?.value || undefined
  } catch {
    return
  }
  await marcar(i, 'nao_encontrado', obs)
}
const remover = async (i: Inv.ConferenciaItem) => {
  await Inv.removerItemConferencia(i.id)
  await recarregar()
}

const concluir = async () => {
  if (!atual.value) return
  const pendentes = conta('pendente')
  let obs: string | undefined
  try {
    const r = await message.prompt(
      pendentes
        ? `${pendentes} equipamento(s) ainda pendente(s) vão ficar como "não encontrado". Observação (opcional):`
        : 'Observação (opcional):',
      'Concluir conferência'
    )
    obs = (r as any)?.value || undefined
  } catch {
    return
  }
  await Inv.concluirConferencia(atual.value.conferencia.id, obs)
  message.success('Conferência concluída')
  await recarregar()
  aba.value = 'nao_encontrado'
}
const desistir = async () => {
  if (!atual.value) return
  try {
    await message.delConfirm('Desistir desta conferência? O que já foi conferido será apagado.')
  } catch {
    return
  }
  await Inv.excluirConferencia(atual.value.conferencia.id)
  fechar()
}

const exportar = async () => {
  if (!atual.value) return
  download.excel(
    await Inv.exportarConferencia(atual.value.conferencia.id),
    `conferencia-${atual.value.conferencia.unidade}.xlsx`
  )
}

onMounted(async () => {
  Inv.getUnidadesAtivo().then((u) => (unidades.value = u.filter((x) => x.ativa)))
  if (route.query.id) await abrir(Number(route.query.id))
  else await carregarLista()
})
</script>

<style scoped>
.dica {
  font-size: 12px;
  line-height: 1.5;
  color: var(--el-text-color-secondary);
}
.aviso {
  color: var(--el-color-warning);
}
.cartao {
  padding: 10px 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}
.clicavel {
  cursor: pointer;
}
.leitura {
  display: flex;
  gap: 8px;
}
.leitura :deep(.el-input) {
  flex: 1;
}
/* no celular os botões ficam maiores para o dedo */
@media (max-width: 768px) {
  .cartao :deep(.el-button--small) {
    height: 34px;
    padding: 8px 14px;
  }
}
</style>
