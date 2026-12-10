<template>
  <div v-loading="carregando">
    <ContentWrap v-if="tela">
      <div class="situacao">
        <el-tag :type="COR_MODO[tela.modoEmUso] || 'info'" size="large">
          Automação no AD: {{ ROTULO_MODO[tela.modoEmUso] || tela.modoEmUso }}
        </el-tag>
        <span class="ajuda">
          <template v-if="tela.origem === 'ambiente'">
            Valendo as variáveis de ambiente (CO_TI_AD_EXECUCAO e CO_TI_AD_SSH_*). Ao salvar, passa
            a valer esta tela.
          </template>
          <template v-else>Alterado {{ quando(tela.atualizadoEm) }}</template>
        </span>
        <div class="flex-1"></div>
        <router-link v-hasPermi="['itsm:execucao:query']" to="/servicedesk/execucoes-ad">
          <el-button link type="primary">Ver execuções no AD</el-button>
        </router-link>
      </div>
      <el-alert
        v-if="tela.erroConfiguracao"
        :closable="false"
        :title="`A automação está parada: ${tela.erroConfiguracao}`"
        class="mt-12px"
        show-icon
        type="error"
      />
      <p class="ajuda mt-12px">
        Depois da aprovação, os pedidos do catálogo (criar usuário, resetar senha, desativar, acesso
        a pasta, criar e-mail...) rodam no AD pelo script <code>Executar_AD_Automatico.ps1</code>. O
        CO-TI entra por SSH num servidor Windows com o módulo ActiveDirectory e chama o script lá. O
        passo a passo da instalação está em <code>deploy/ad/README.md</code>.
      </p>
    </ContentWrap>

    <el-form v-if="form" :disabled="!podeAlterar" :model="form" label-position="top">
      <ContentWrap title="Como rodar">
        <el-radio-group v-model="form.modo" class="modos">
          <el-radio value="ssh" border>
            <b>Pelo SSH</b>
            <span class="ajuda">As operações aprovadas rodam no AD sozinhas.</span>
          </el-radio>
          <el-radio value="desligado" border>
            <b>Desligada</b>
            <span class="ajuda">Os pedidos ficam esperando um técnico fazer à mão.</span>
          </el-radio>
          <el-radio value="simulado" border>
            <b>Simulada</b>
            <span class="ajuda">Para demonstração: finge que deu certo e não toca no AD.</span>
          </el-radio>
        </el-radio-group>
        <el-alert
          v-if="form.modo === 'simulado'"
          :closable="false"
          class="mt-12px"
          show-icon
          title="Simulada, as operações aparecem como feitas, mas nada acontece no AD. Não use em produção."
          type="warning"
        />
      </ContentWrap>

      <template v-if="form.modo === 'ssh'">
        <ContentWrap title="Servidor">
          <el-row :gutter="16">
            <el-col :md="12" :xs="24">
              <el-form-item label="Servidor">
                <el-input v-model="form.host" placeholder="10.0.0.5 ou dc-automacao.pma.local" />
                <div class="ajuda"
                  >Windows com OpenSSH Server e o módulo ActiveDirectory (pode ser um DC ou um
                  servidor com RSAT).</div
                >
              </el-form-item>
            </el-col>
            <el-col :md="6" :xs="12">
              <el-form-item label="Porta">
                <el-input-number
                  v-model="form.porta"
                  :max="65535"
                  :min="1"
                  controls-position="right"
                />
              </el-form-item>
            </el-col>
          </el-row>
          <el-form-item label="Impressão digital do servidor">
            <el-input v-model="form.impressaoDigital" class="mono" placeholder="SHA256:..." />
            <div class="linha-botoes">
              <el-button :loading="buscandoImpressao" @click="buscarImpressao"
                >Buscar impressão digital</el-button
              >
              <span class="ajuda">
                Obrigatória. Garante que o CO-TI fala com o servidor certo, e não com alguém no meio
                do caminho.
              </span>
            </div>
          </el-form-item>
        </ContentWrap>

        <ContentWrap title="Conta de serviço">
          <el-row :gutter="16">
            <el-col :md="12" :xs="24">
              <el-form-item label="Usuário">
                <el-input v-model="form.usuario" placeholder="svc-coti-ad" />
                <div class="ajuda">
                  Conta do AD com delegação só nas OUs que o CO-TI pode alterar. Pode ser
                  <code>svc-coti-ad</code> ou <code>PMA\svc-coti-ad</code>.
                </div>
              </el-form-item>
            </el-col>
            <el-col :md="12" :xs="24">
              <el-form-item label="Entrar com">
                <el-radio-group v-model="form.autenticacao">
                  <el-radio-button value="chave">Chave (recomendado)</el-radio-button>
                  <el-radio-button value="senha">Senha</el-radio-button>
                </el-radio-group>
              </el-form-item>
            </el-col>
          </el-row>

          <template v-if="form.autenticacao === 'chave'">
            <el-form-item label="Chave pública (vai no servidor)">
              <template v-if="chavePublica">
                <el-input
                  :model-value="chavePublica"
                  :rows="2"
                  class="mono"
                  readonly
                  type="textarea"
                />
                <el-alert
                  v-if="chaveNova"
                  :closable="false"
                  class="mt-8px"
                  show-icon
                  title="Chave nova, ainda não salva. Autorize no servidor, teste e salve."
                  type="warning"
                />
                <div class="passos">
                  <p class="ajuda">
                    No servidor Windows, num PowerShell como administrador, autorize a chave para a
                    conta
                    <b>{{ form.usuario || 'de serviço' }}</b
                    >:
                  </p>
                  <el-input
                    :model-value="comandoAutorizar"
                    :rows="3"
                    class="mono"
                    readonly
                    type="textarea"
                  />
                  <div class="linha-botoes">
                    <el-button size="small" @click="copiar(comandoAutorizar)"
                      >Copiar comando</el-button
                    >
                    <el-button size="small" @click="copiar(chavePublica!)"
                      >Copiar só a chave</el-button
                    >
                    <span class="ajuda">
                      A pasta do perfil só existe depois que a conta entra uma vez no servidor. Se a
                      conta for administradora do servidor, o OpenSSH do Windows lê
                      <code>C:\ProgramData\ssh\administrators_authorized_keys</code>.
                    </span>
                  </div>
                </div>
              </template>
              <div v-else class="ajuda">
                {{
                  tela?.chaveArquivo
                    ? `Usando a chave do arquivo ${tela.chaveArquivo}, que não pôde ser lida.`
                    : 'Nenhuma chave ainda. Gere uma aqui ou cole a que você já tem.'
                }}
              </div>
              <div class="linha-botoes">
                <el-button :loading="gerando" @click="gerarChave">
                  {{ chavePublica ? 'Gerar outra chave' : 'Gerar chave' }}
                </el-button>
                <el-button @click="colandoChave = !colandoChave">Colar chave existente</el-button>
                <span v-if="tela?.chaveArquivo && !chaveNova" class="ajuda"
                  >Vinda de {{ tela.chaveArquivo }}.</span
                >
              </div>
            </el-form-item>
            <el-form-item v-if="colandoChave" label="Chave privada">
              <el-input
                v-model="chavePrivada"
                :rows="5"
                class="mono"
                placeholder="-----BEGIN OPENSSH PRIVATE KEY-----  (sem senha)"
                type="textarea"
                @input="chaveGerada = ''"
              />
              <div class="ajuda"
                >Fica cifrada no banco e nunca volta para a tela. Chaves protegidas por senha não
                são aceitas.</div
              >
            </el-form-item>
          </template>

          <el-form-item v-else label="Senha">
            <el-input
              v-model="senha"
              :placeholder="
                tela?.senhaSalva
                  ? 'Senha salva. Deixe em branco para manter'
                  : 'Senha da conta de serviço'
              "
              autocomplete="new-password"
              show-password
              type="password"
            />
            <div class="ajuda"
              >Fica cifrada no banco. Com chave é mais seguro: a senha da conta não precisa existir
              em lugar nenhum.</div
            >
          </el-form-item>
        </ContentWrap>

        <ContentWrap title="Script">
          <el-row :gutter="16">
            <el-col :md="12" :xs="24">
              <el-form-item label="Caminho no servidor">
                <el-input
                  v-model="form.script"
                  class="mono"
                  placeholder="C:\Scripts\Executar_AD_Automatico.ps1"
                />
                <div class="ajuda">O <code>coti-ad.config.json</code> fica na mesma pasta.</div>
              </el-form-item>
            </el-col>
            <el-col :md="6" :xs="12">
              <el-form-item label="Tempo limite (segundos)">
                <el-input-number
                  v-model="form.tempoLimiteSeg"
                  :max="3600"
                  :min="10"
                  controls-position="right"
                />
              </el-form-item>
            </el-col>
            <el-col :md="6" :xs="12">
              <el-form-item label="Tentativas em falha de rede">
                <el-input-number
                  v-model="form.tentativas"
                  :max="10"
                  :min="1"
                  controls-position="right"
                />
              </el-form-item>
            </el-col>
          </el-row>
          <p class="ajuda">
            Falha de rede ou SSH é repetida em 1, 5 e 15 minutos até esgotar as tentativas. Erro do
            script (usuário que não existe, pasta fora da lista) não é repetido.
          </p>
        </ContentWrap>
      </template>
    </el-form>

    <div v-if="form && podeAlterar" class="acoes">
      <el-button :disabled="form.modo !== 'ssh'" @click="testar">Testar conexão</el-button>
      <el-button :loading="salvando" type="primary" @click="salvar">Salvar</el-button>
    </div>

    <el-dialog v-model="testeAberto" title="Testar conexão" width="600px">
      <p class="ajuda mb-12px">
        Testa o que está na tela, sem salvar. Conecta, entra com a conta e confere no servidor o
        script, o
        <code>coti-ad.config.json</code> e o módulo ActiveDirectory. Nada é alterado no AD.
      </p>
      <div v-loading="testando" class="resultado">
        <div v-if="testando" class="etapa">Testando...</div>
        <template v-else-if="resultado">
          <div v-for="(e, i) in resultado.etapas" :key="i" class="etapa ok">✓ {{ e }}</div>
          <div v-if="resultado.erro" class="etapa erro">✗ {{ resultado.erro }}</div>
          <div v-else class="etapa ok"><b>Tudo certo.</b> Salve para valer.</div>
        </template>
      </div>
      <template #footer>
        <el-button @click="testeAberto = false">Fechar</el-button>
        <el-button :loading="testando" type="primary" @click="testar">Testar de novo</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="impressaoAberta" title="Chave apresentada pelo servidor" width="620px">
      <template v-if="impressao">
        <p
          ><b>{{ impressao.algoritmo }}</b></p
        >
        <p class="mono destaque">{{ impressao.impressao }}</p>
        <p class="ajuda mt-12px">
          Antes de confiar, confira no próprio servidor (PowerShell). A linha do mesmo tipo deve
          mostrar a mesma impressão:
        </p>
        <el-input :model-value="comandoConferir" class="mono" readonly />
        <div class="linha-botoes">
          <el-button size="small" @click="copiar(comandoConferir)">Copiar comando</el-button>
        </div>
      </template>
      <template #footer>
        <el-button @click="impressaoAberta = false">Cancelar</el-button>
        <el-button type="primary" @click="confiar">Confere, usar esta</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script lang="ts" setup>
import { useClipboard } from '@vueuse/core'
import * as ItsmApi from '@/api/itsm'
import { checkPermi } from '@/utils/permission'

defineOptions({ name: 'ItsmConexaoAd' })

const ROTULO_MODO: Record<string, string> = {
  desligado: 'desligada',
  simulado: 'simulada',
  ssh: 'ligada (SSH)'
}
const COR_MODO: Record<string, 'success' | 'warning' | 'info'> = {
  ssh: 'success',
  simulado: 'warning',
  desligado: 'info'
}

const message = useMessage()
const { copy } = useClipboard({ legacy: true })
const podeAlterar = checkPermi(['itsm:conexao-ad:update'])
const carregando = ref(false)
const salvando = ref(false)
const tela = ref<ItsmApi.TelaConexaoAd>()
const form = ref<ItsmApi.DadosConexaoAd>()

// segredos: só o que foi mudado nesta tela vai para o servidor
const senha = ref('')
const chavePrivada = ref('')
const chaveGerada = ref('')
const chavePublicaGerada = ref('')
const colandoChave = ref(false)
const gerando = ref(false)

const testeAberto = ref(false)
const testando = ref(false)
const resultado = ref<ItsmApi.TesteConexaoAd>()

const impressaoAberta = ref(false)
const buscandoImpressao = ref(false)
const impressao = ref<{ algoritmo: string; impressao: string }>()

const quando = (d: string | null) => (d ? new Date(d).toLocaleString('pt-BR') : '')

const chaveNova = computed(() => !!chaveGerada.value)
const chavePublica = computed(() =>
  chaveGerada.value ? chavePublicaGerada.value : tela.value?.chavePublica || ''
)

/** Sem o domínio na frente: a pasta do perfil no Windows tem só o nome da conta. */
const contaSemDominio = computed(() =>
  (form.value?.usuario || 'svc-coti-ad').replace(/^.*\\/, '').replace(/@.*$/, '')
)
const comandoAutorizar = computed(() => {
  const pasta = `C:\\Users\\${contaSemDominio.value}\\.ssh`
  return (
    `New-Item -ItemType Directory -Force '${pasta}' | Out-Null; ` +
    `Add-Content -Encoding ascii -Path '${pasta}\\authorized_keys' -Value '${chavePublica.value}'; ` +
    // SYSTEM e Administradores pelo SID: os nomes mudam com o idioma do Windows
    `icacls '${pasta}\\authorized_keys' /inheritance:r /grant '${form.value?.usuario || contaSemDominio.value}:R' /grant '*S-1-5-18:F' /grant '*S-1-5-32-544:F'`
  )
})
const comandoConferir =
  'Get-ChildItem C:\\ProgramData\\ssh\\ssh_host_*_key.pub | ForEach-Object { ssh-keygen -lf $_.FullName }'

const segredos = (): ItsmApi.SegredosConexaoAd => {
  if (form.value?.autenticacao === 'senha') return { senha: senha.value || undefined }
  if (chaveGerada.value) return { chaveGerada: chaveGerada.value }
  return { chavePrivada: chavePrivada.value.trim() || undefined }
}

const carregar = async () => {
  carregando.value = true
  try {
    const t = await ItsmApi.getConexaoAd()
    tela.value = t
    form.value = { ...t.dados }
    senha.value = ''
    chavePrivada.value = ''
    chaveGerada.value = ''
    chavePublicaGerada.value = ''
    colandoChave.value = false
  } finally {
    carregando.value = false
  }
}

const copiar = async (texto: string) => {
  await copy(texto)
  message.success('Copiado')
}

const gerarChave = async () => {
  if (tela.value?.chaveSalva && !chaveGerada.value) {
    await message.confirm(
      'Gerar outra chave? Ao salvar, a chave atual deixa de ser usada e a nova precisa estar autorizada no servidor.'
    )
  }
  gerando.value = true
  try {
    const r = await ItsmApi.gerarChaveConexaoAd()
    chaveGerada.value = r.chaveGerada
    chavePublicaGerada.value = r.chavePublica
    chavePrivada.value = ''
    colandoChave.value = false
    message.success('Chave gerada. Autorize no servidor, teste e salve.')
  } finally {
    gerando.value = false
  }
}

const buscarImpressao = async () => {
  if (!form.value?.host?.trim()) {
    message.warning('Informe o servidor primeiro')
    return
  }
  buscandoImpressao.value = true
  try {
    impressao.value = await ItsmApi.chaveServidorAd(form.value.host, form.value.porta)
    impressaoAberta.value = true
  } finally {
    buscandoImpressao.value = false
  }
}

const confiar = () => {
  form.value!.impressaoDigital = impressao.value!.impressao
  impressaoAberta.value = false
  message.success('Impressão digital colocada na tela. Teste e salve.')
}

const testar = async () => {
  testeAberto.value = true
  testando.value = true
  resultado.value = undefined
  try {
    resultado.value = await ItsmApi.testarConexaoAd(form.value!, segredos())
  } finally {
    testando.value = false
  }
}

const salvar = async () => {
  const d = form.value!
  if (d.modo === 'ssh' && tela.value?.modoEmUso !== 'ssh') {
    await message.confirm(
      'Ligar a automação no AD? As operações aprovadas passam a rodar sozinhas. Teste a conexão antes, se ainda não testou.'
    )
  }
  if (d.modo === 'simulado') {
    await message.confirm(
      'Salvar como simulada? As operações vão aparecer como feitas sem nada acontecer no AD.'
    )
  }
  salvando.value = true
  try {
    await ItsmApi.salvarConexaoAd(d, segredos())
    message.success('Salvo e aplicado')
    await carregar()
  } finally {
    salvando.value = false
  }
}

onMounted(carregar)
</script>

<style lang="scss" scoped>
.situacao {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 12px;
  align-items: center;
}

.ajuda {
  font-size: 12px;
  line-height: 1.5;
  color: var(--el-text-color-secondary);
}

.modos {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;

  :deep(.el-radio) {
    height: auto;
    padding: 10px 14px;
    margin-right: 0;
  }

  :deep(.el-radio__label) {
    display: flex;
    flex-direction: column;
    gap: 2px;
    white-space: normal;
  }
}

.linha-botoes {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 12px;
  align-items: center;
  margin-top: 8px;
}

.passos {
  width: 100%;
  margin-top: 12px;
}

.mono :deep(input),
.mono :deep(textarea),
.mono {
  font-family: monospace;
}

.destaque {
  padding: 8px 10px;
  word-break: break-all;
  background: var(--el-fill-color-light);
  border-radius: 6px;
}

.acoes {
  position: sticky;
  bottom: 0;
  z-index: 2;
  display: flex;
  justify-content: flex-end;
  gap: 8px;

  /* à direita fica o botão flutuante de voltar ao topo */
  padding: 12px 72px 12px 16px;
  background: var(--el-bg-color);
  border-top: 1px solid var(--el-border-color-lighter);
}

.resultado {
  min-height: 48px;
  padding: 12px;
  background: var(--el-fill-color-light);
  border-radius: 6px;
}

.etapa {
  margin: 4px 0;
  font-size: 13px;

  &.ok {
    color: var(--el-color-success);
  }

  &.erro {
    color: var(--el-color-danger);
  }
}

code {
  padding: 0 4px;
  background: var(--el-fill-color);
  border-radius: 3px;
}
</style>
