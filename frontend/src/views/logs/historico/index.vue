<!--
  Logs → Histórico do navegador: abre o arquivo History de um perfil do Chrome para consultar os links com horários,
  os sites mais visitados, um dia ou um período, e mostra o Relatório Executivo de Acessos em PDF na própria tela.
  O arquivo não fica guardado no sistema: a tela o envia de novo para exportar e gerar o PDF. Tudo fica na auditoria.
-->
<template>
  <div class="historico">
    <!-- arquivo e pessoa -->
    <ContentWrap v-if="!aberto">
      <el-alert :closable="false" class="mb-14px" show-icon type="info">
        <template #title>
          Envie o arquivo <b>History</b> (sem extensão) da pasta do perfil do Chrome:
          <code>C:\Users\&lt;usuário&gt;\AppData\Local\Google\Chrome\User Data\&lt;perfil&gt;\History</code>.
          Copie com o Chrome fechado. O Edge usa o mesmo formato, em
          <code>…\Microsoft\Edge\User Data</code>. O arquivo é lido e não fica guardado no sistema.
        </template>
      </el-alert>
      <el-form ref="formRef" :model="form" :rules="regras" class="formulario" label-width="150px">
        <el-form-item label="Arquivo History" prop="arquivo">
          <el-upload
            ref="uploadRef"
            :auto-upload="false"
            :limit="1"
            :on-change="escolhido"
            :on-exceed="trocar"
            :on-remove="() => (form.arquivo = undefined)"
            class="w-full"
            drag
          >
            <Icon :size="28" class="mb-4px" icon="ep:upload-filled" />
            <div class="text-13px">Arraste o arquivo aqui ou <em>clique para escolher</em></div>
            <template #tip><div class="nota">Até 50 MB.</div></template>
          </el-upload>
        </el-form-item>
        <el-form-item label="Pessoa" prop="usuarioId">
          <UsuarioSelect
            v-model="form.usuarioId"
            class="w-full"
            clearable
            placeholder="A quem pertence o histórico"
          />
        </el-form-item>
        <el-form-item label="Estação">
          <el-input v-model="form.estacao" maxlength="100" placeholder="IP ou nome da máquina" />
        </el-form-item>
        <el-form-item label="Perfil do Chrome">
          <el-input v-model="form.perfil" maxlength="60" placeholder="Default, Profile 3..." />
        </el-form-item>
        <el-form-item label="Sistemas do órgão">
          <el-input v-model="form.institucionais" placeholder="gov.br, 1doc.com.br" />
          <div class="nota">
            Domínios que contam como sistemas institucionais (vale também para os subdomínios).
          </div>
        </el-form-item>
        <el-form-item>
          <el-button :loading="abrindo" type="primary" @click="abrir">
            <Icon class="mr-4px" icon="ep:folder-opened" />Abrir histórico
          </el-button>
          <el-button v-hasRole="['super_admin']" plain @click="cabecalhoRef?.abrir()">
            <Icon class="mr-4px" icon="ep:picture" />Cabeçalho dos relatórios
          </el-button>
        </el-form-item>
      </el-form>
      <p class="nota">
        Abrir o histórico, exportar e gerar o relatório ficam registrados na auditoria, com quem fez,
        sobre quem e o SHA-256 do arquivo.
      </p>
    </ContentWrap>

    <template v-else>
      <!-- resumo do arquivo aberto e filtros -->
      <ContentWrap>
        <div class="resumo">
          <div>
            <b>{{ aberto.pessoa }}</b> <span class="nota">({{ aberto.login }})</span>
            <span v-if="form.estacao" class="nota"> · {{ form.estacao }}</span>
            <span v-if="form.perfil" class="nota"> · perfil "{{ form.perfil }}"</span>
            <div class="nota">
              {{ numero(aberto.visitas) }} visitas de {{ dataHora(aberto.primeira) }} a
              {{ dataHora(aberto.ultima) }} · SHA-256
              <span class="hash">{{ aberto.origem.sha256.slice(0, 16) }}…</span>
            </div>
          </div>
          <div class="flex-1"></div>
          <el-button v-hasRole="['super_admin']" plain @click="cabecalhoRef?.abrir()">
            <Icon class="mr-4px" icon="ep:picture" />Cabeçalho dos relatórios
          </el-button>
          <el-button plain @click="fechar"
            ><Icon class="mr-4px" icon="ep:refresh-left" />Abrir outro arquivo</el-button
          >
        </div>

        <div class="filtro">
          <el-radio-group v-model="f.modo" @change="pagina = 1">
            <el-radio-button value="tudo">Todo o histórico</el-radio-button>
            <el-radio-button value="dia">Um dia</el-radio-button>
            <el-radio-button value="periodo">Período</el-radio-button>
          </el-radio-group>
          <el-date-picker
            v-if="f.modo === 'dia'"
            v-model="f.dia"
            :clearable="false"
            :disabled-date="foraDoArquivo"
            class="!w-160px"
            format="DD/MM/YYYY"
            placeholder="Dia"
            type="date"
            value-format="YYYY-MM-DD"
            @change="pagina = 1"
          />
          <el-date-picker
            v-if="f.modo === 'periodo'"
            v-model="f.periodo"
            :clearable="false"
            :disabled-date="foraDoArquivo"
            class="!w-260px"
            end-placeholder="até"
            format="DD/MM/YYYY"
            range-separator="a"
            start-placeholder="de"
            type="daterange"
            value-format="YYYY-MM-DD"
            @change="pagina = 1"
          />
          <el-input
            v-model="f.texto"
            class="!w-260px"
            clearable
            placeholder="Palavra no título ou endereço"
            @input="pagina = 1"
          >
            <template #prefix><Icon icon="ep:search" /></template>
          </el-input>
          <el-checkbox v-model="f.redirecionamentos" @change="pagina = 1">
            Mostrar redirecionamentos
          </el-checkbox>
          <div class="flex-1"></div>
          <el-button
            v-hasRole="['super_admin']"
            :loading="exportando"
            plain
            @click="exportar"
          >
            <Icon class="mr-4px" icon="ep:download" />Exportar
          </el-button>
        </div>
        <div class="nota mt-6px">
          {{ numero(filtradas.length) }} visitas no filtro · tempo estimado
          {{ horas(tempoFiltro) }}
          <template v-if="!f.redirecionamentos && aberto.redirecionamentos">
            · {{ numero(aberto.redirecionamentos) }} etapas de redirecionamento escondidas
          </template>
        </div>
      </ContentWrap>

      <ContentWrap>
        <el-tabs v-model="aba">
          <!-- links com horários -->
          <el-tab-pane label="Links com horários" name="links">
            <el-table :data="paginaAtual" size="small">
              <el-table-column label="Data/hora" width="160">
                <template #default="{ row }">{{ dataHora(row.momento) }}</template>
              </el-table-column>
              <el-table-column label="Título" min-width="260" show-overflow-tooltip>
                <template #default="{ row }">
                  <span v-if="row.titulo">{{ row.titulo }}</span>
                  <span v-else class="nota">sem título</span>
                  <el-tag
                    v-if="row.redirecionamento"
                    class="ml-6px"
                    disable-transitions
                    size="small"
                    type="info"
                    >redirecionamento</el-tag
                  >
                </template>
              </el-table-column>
              <el-table-column label="Endereço" min-width="320">
                <template #default="{ row }">
                  <a
                    :href="seguro(row.url)"
                    class="url"
                    rel="noopener noreferrer"
                    target="_blank"
                    >{{ row.url }}</a
                  >
                </template>
              </el-table-column>
              <el-table-column label="Categoria" width="190">
                <template #default="{ row }">
                  <el-tag :type="corGrupo(row.grupo)" disable-transitions size="small">{{
                    row.categoria
                  }}</el-tag>
                </template>
              </el-table-column>
            </el-table>
            <Pagination
              v-model:limit="tamanho"
              v-model:page="pagina"
              :total="filtradas.length"
            />
          </el-tab-pane>

          <!-- sites mais visitados -->
          <el-tab-pane label="Sites mais visitados" name="sites">
            <el-table :data="sites" size="small">
              <el-table-column label="#" type="index" width="50" />
              <el-table-column label="Site" min-width="240">
                <template #default="{ row }">
                  <el-button link type="primary" @click="verSite(row.dominio)">{{
                    row.dominio
                  }}</el-button>
                </template>
              </el-table-column>
              <el-table-column label="Categoria" width="200">
                <template #default="{ row }">
                  <el-tag :type="corGrupo(row.grupo)" disable-transitions size="small">{{
                    row.categoria
                  }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column align="right" label="Tempo estimado" width="140">
                <template #default="{ row }">{{ horas(row.segundos) }}</template>
              </el-table-column>
              <el-table-column align="right" label="% do tempo" width="110">
                <template #default="{ row }">{{ pct(row.segundos) }}</template>
              </el-table-column>
              <el-table-column align="right" label="Visitas" width="100">
                <template #default="{ row }">{{ numero(row.visitas) }}</template>
              </el-table-column>
            </el-table>
            <div class="nota mt-6px">
              Ordenados pelo tempo estimado. O Google Maps registra uma visita a cada movimento do
              mapa, por isso "Visitas" não mede uso. Clique no site para ver os links dele.
            </div>
          </el-tab-pane>

          <!-- downloads -->
          <el-tab-pane :label="`Downloads (${downloadsFiltrados.length})`" name="downloads">
            <el-table :data="downloadsFiltrados" size="small">
              <el-table-column label="Data/hora" width="160">
                <template #default="{ row }">{{ dataHora(row.momento) }}</template>
              </el-table-column>
              <el-table-column label="Site de origem" min-width="220" prop="site" />
              <el-table-column label="Arquivo" min-width="260">
                <template #default="{ row }">
                  <span v-if="row.arquivo">{{ row.arquivo }}</span>
                  <span v-else class="nota">não informado (cancelado ou incompleto)</span>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>

          <!-- relatório em PDF -->
          <el-tab-pane label="Relatório PDF" name="relatorio">
            <div class="mb-10px flex flex-wrap items-center gap-12px">
              <span class="text-13px">
                Período do relatório: <b>{{ rotuloPeriodo }}</b>
                <span class="nota">(o mesmo do filtro acima)</span>
              </span>
              <el-checkbox v-model="detalhamento">
                Incluir locais do Maps e nomes de arquivos baixados
              </el-checkbox>
              <el-button :loading="gerando" type="primary" @click="gerarPdf">
                <Icon class="mr-4px" icon="ep:document" />{{ pdfUrl ? 'Gerar de novo' : 'Gerar relatório' }}
              </el-button>
              <el-button v-if="pdfUrl" plain @click="baixarPdf">
                <Icon class="mr-4px" icon="ep:download" />Baixar PDF
              </el-button>
            </div>
            <div class="nota mb-10px">
              A seção 8 traz todos os links do período com título e endereço (no todo o histórico,
              centenas de páginas). O detalhamento acrescenta o resumo dos locais do Maps e os nomes
              dos arquivos baixados.
            </div>
            <iframe v-if="pdfUrl" :src="pdfUrl" class="pdf" title="Relatório Executivo de Acessos"></iframe>
            <el-empty v-else description="Gere o relatório para vê-lo aqui" />
          </el-tab-pane>
        </el-tabs>
      </ContentWrap>
    </template>

    <CabecalhoRelatorio ref="cabecalhoRef" />
  </div>
</template>

<script lang="ts" setup>
import type { UploadFile, UploadInstance, UploadRawFile } from 'element-plus'
import * as Api from '@/api/logs'
import UsuarioSelect from '@/components/UsuarioSelect/index.vue'
import download from '@/utils/download'
import CabecalhoRelatorio from './CabecalhoRelatorio.vue'

defineOptions({ name: 'LogsHistoricoNavegador' })

const LIMITE = 50 * 1024 * 1024
/** Só a lista de domínios fica lembrada neste navegador; nada do histórico */
const CHAVE_INSTITUCIONAIS = 'coti.navegacao.institucionais'

const message = useMessage()
const formRef = ref()
const uploadRef = ref<UploadInstance>()
const cabecalhoRef = ref<InstanceType<typeof CabecalhoRelatorio>>()

const lembrar = (): string | null => {
  try {
    return localStorage.getItem(CHAVE_INSTITUCIONAIS)
  } catch {
    return null
  }
}

const form = ref({
  arquivo: undefined as File | undefined,
  usuarioId: undefined as number | undefined,
  estacao: '',
  perfil: '',
  institucionais: lembrar() ?? Api.INSTITUCIONAIS_PADRAO
})
const regras = {
  arquivo: [{ required: true, message: 'Escolha o arquivo History', trigger: 'change' }],
  usuarioId: [{ required: true, message: 'Escolha a pessoa', trigger: 'change' }]
}

const abrindo = ref(false)
const aberto = ref<Api.AberturaHistorico>()
const aba = ref('links')
const pagina = ref(1)
const tamanho = ref(50)
const f = ref({
  modo: 'tudo' as 'tudo' | 'dia' | 'periodo',
  dia: '',
  periodo: [] as string[],
  texto: '',
  redirecionamentos: false
})

// ---------------------------------------------------------------- arquivo

const escolhido = (u: UploadFile) => {
  if (u.raw && u.raw.size > LIMITE) {
    message.error('O arquivo passa de 50 MB.')
    uploadRef.value?.clearFiles()
    form.value.arquivo = undefined
    return
  }
  form.value.arquivo = u.raw
  formRef.value?.validateField('arquivo')
}

const trocar = (files: File[]) => {
  uploadRef.value?.clearFiles()
  const r = files[0] as UploadRawFile
  uploadRef.value?.handleStart(r)
  escolhido({ raw: r } as UploadFile)
}

const arquivo = (): Api.ArquivoHistorico => ({
  arquivo: form.value.arquivo!,
  usuarioId: form.value.usuarioId!,
  estacao: form.value.estacao.trim(),
  perfil: form.value.perfil.trim(),
  institucionais: form.value.institucionais.trim()
})

const abrir = async () => {
  if (!(await formRef.value.validate().catch(() => false))) return
  abrindo.value = true
  try {
    aberto.value = await Api.abrirHistorico(arquivo())
    try {
      localStorage.setItem(CHAVE_INSTITUCIONAIS, form.value.institucionais.trim())
    } catch {
      // navegador sem armazenamento: fica o padrão na próxima vez
    }
    const ultimoDia = aberto.value.ultima?.slice(0, 10) ?? ''
    f.value = { modo: 'tudo', dia: ultimoDia, periodo: [], texto: '', redirecionamentos: false }
    pagina.value = 1
    aba.value = 'links'
    limparPdf()
  } finally {
    abrindo.value = false
  }
}

/** Esquece o arquivo e as visitas desta tela */
const fechar = () => {
  aberto.value = undefined
  form.value.arquivo = undefined
  limparPdf()
}

// ---------------------------------------------------------------- filtro

/** Dia ou período do filtro; vazio = todo o histórico */
const intervalo = computed<{ de?: string; ate?: string }>(() => {
  if (f.value.modo === 'dia' && f.value.dia) return { de: f.value.dia, ate: f.value.dia }
  if (f.value.modo === 'periodo' && f.value.periodo?.length === 2)
    return { de: f.value.periodo[0], ate: f.value.periodo[1] }
  return {}
})

const foraDoArquivo = (d: Date) => {
  if (!aberto.value?.primeira || !aberto.value.ultima) return false
  const dia = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
  return dia < aberto.value.primeira.slice(0, 10) || dia > aberto.value.ultima.slice(0, 10)
}

const noIntervalo = (momento: string) => {
  const { de, ate } = intervalo.value
  const dia = momento.slice(0, 10)
  return (!de || dia >= de) && (!ate || dia <= ate)
}

/** Visitas do dia ou período, sem o texto: base dos sites e do tempo */
const doPeriodo = computed(() =>
  (aberto.value?.lista ?? []).filter(
    (v) => (f.value.redirecionamentos || !v.redirecionamento) && noIntervalo(v.momento)
  )
)

const filtradas = computed(() => {
  const t = f.value.texto.trim().toLowerCase()
  if (!t) return doPeriodo.value
  return doPeriodo.value.filter((v) => `${v.titulo ?? ''} ${v.url}`.toLowerCase().includes(t))
})

const paginaAtual = computed(() =>
  filtradas.value.slice((pagina.value - 1) * tamanho.value, pagina.value * tamanho.value)
)

const tempoFiltro = computed(() => filtradas.value.reduce((t, v) => t + v.segundos, 0))
const tempoPeriodo = computed(() => doPeriodo.value.reduce((t, v) => t + v.segundos, 0))

const sites = computed(() => {
  const m = new Map<string, { dominio: string; segundos: number; visitas: number; cats: Map<string, number>; grupo: string }>()
  for (const v of doPeriodo.value) {
    if (v.redirecionamento) continue
    const s = m.get(v.dominio) ?? { dominio: v.dominio, segundos: 0, visitas: 0, cats: new Map(), grupo: v.grupo }
    s.segundos += v.segundos
    s.visitas++
    s.cats.set(`${v.categoria}|${v.grupo}`, (s.cats.get(`${v.categoria}|${v.grupo}`) ?? 0) + v.segundos + 1)
    m.set(v.dominio, s)
  }
  return [...m.values()]
    .map((s) => {
      // google.com tem Maps e pesquisa: fica a categoria de mais tempo
      const [categoria, grupo] = [...s.cats.entries()].sort((a, b) => b[1] - a[1])[0][0].split('|')
      return { dominio: s.dominio, segundos: s.segundos, visitas: s.visitas, categoria, grupo }
    })
    .sort((a, b) => b.segundos - a.segundos || b.visitas - a.visitas)
    .slice(0, 100)
})

const downloadsFiltrados = computed(() =>
  (aberto.value?.downloads ?? []).filter((d) => noIntervalo(d.momento))
)

const verSite = (dominio: string) => {
  f.value.texto = dominio
  pagina.value = 1
  aba.value = 'links'
}

const rotuloPeriodo = computed(() => {
  const { de, ate } = intervalo.value
  if (!de) return 'todo o histórico'
  return de === ate ? dia(de) : `${dia(de)} a ${dia(ate!)}`
})

// ---------------------------------------------------------------- exportar e PDF

const exportando = ref(false)
const exportar = async () => {
  exportando.value = true
  try {
    download.excel(
      await Api.exportarHistorico(arquivo(), { ...intervalo.value, texto: f.value.texto.trim() }),
      `historico-${aberto.value!.login}.xlsx`
    )
  } finally {
    exportando.value = false
  }
}

const detalhamento = ref(false)
const gerando = ref(false)
const pdf = ref<Blob>()
const pdfUrl = ref('')
const limparPdf = () => {
  if (pdfUrl.value) URL.revokeObjectURL(pdfUrl.value)
  pdfUrl.value = ''
  pdf.value = undefined
}
const gerarPdf = async () => {
  gerando.value = true
  try {
    const b = await Api.relatorioHistorico(arquivo(), {
      ...intervalo.value,
      detalhamento: detalhamento.value
    })
    limparPdf()
    pdf.value = new Blob([b], { type: 'application/pdf' })
    pdfUrl.value = URL.createObjectURL(pdf.value)
  } finally {
    gerando.value = false
  }
}
const baixarPdf = () => {
  if (!pdf.value) return
  const hoje = new Date().toISOString().slice(0, 10).replace(/-/g, '')
  download.pdf(pdf.value, `Relatorio_Acessos_${aberto.value!.login}_${hoje}.pdf`)
}
onBeforeUnmount(limparPdf)

// ---------------------------------------------------------------- formatação

const numero = (n: number) => n.toLocaleString('pt-BR')
const dia = (iso: string) => iso.slice(0, 10).split('-').reverse().join('/')
const dataHora = (m?: string) => (m ? `${dia(m)} ${m.slice(11, 19)}` : '?')
const horas = (seg: number) => {
  const min = Math.round(seg / 60)
  return `${Math.floor(min / 60)}h${String(min % 60).padStart(2, '0')}`
}
const pct = (seg: number) =>
  tempoPeriodo.value ? `${((100 * seg) / tempoPeriodo.value).toFixed(1).replace('.', ',')}%` : '—'
const corGrupo = (g: string) => (g === 'trabalho' ? 'success' : g === 'alheio' ? 'primary' : 'info')
/** Só http(s) vira link clicável; chrome:// e javascript: não */
const seguro = (url: string) => (/^https?:\/\//i.test(url) ? url : undefined)
</script>

<style scoped>
.formulario {
  max-width: 720px;
}

.nota {
  font-size: 12px;
  line-height: 1.4;
  color: var(--el-text-color-secondary);
}

.hash {
  font-family: Consolas, monospace;
}

code {
  font-size: 12px;
  word-break: break-all;
}

.resumo {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  margin-bottom: 12px;
}

.filtro {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
}

.url {
  font-size: 12px;
  color: var(--el-color-primary);
  text-decoration: none;
  word-break: break-all;
}

.url:hover {
  text-decoration: underline;
}

.pdf {
  width: 100%;
  height: 78vh;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
}
</style>
