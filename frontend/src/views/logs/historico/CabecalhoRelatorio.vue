<!-- Cabeçalho dos relatórios em PDF: logo, nome do órgão, setor e endereço (só o perfil Administrador edita) -->
<template>
  <Dialog v-model="visivel" title="Cabeçalho dos relatórios" width="600px">
    <div v-loading="carregando">
      <div class="previa">
        <img v-if="c.logo" :src="c.logo" alt="Logo" class="logo" />
        <div class="min-w-0 flex-1">
          <div class="orgao">{{ c.orgao || 'Nome do órgão' }}</div>
          <div class="setor">{{ c.setor || 'Setor' }}</div>
          <div class="endereco">{{ c.endereco || 'Endereço' }}</div>
        </div>
        <div class="restrito">DOCUMENTO RESTRITO</div>
      </div>
      <p class="nota">Assim o topo da primeira página do relatório vai aparecer.</p>

      <el-form label-width="120px">
        <el-form-item label="Logo">
          <div class="flex flex-wrap items-center gap-8px">
            <el-upload
              :auto-upload="false"
              :show-file-list="false"
              accept="image/png,image/jpeg"
              :on-change="trocarLogo"
            >
              <el-button :loading="enviando" plain>
                <Icon class="mr-4px" icon="ep:upload" />{{ c.logo ? 'Trocar logo' : 'Enviar logo' }}
              </el-button>
            </el-upload>
            <el-button v-if="c.logo" link type="danger" @click="tirarLogo">Tirar logo</el-button>
          </div>
          <div class="nota w-full">PNG ou JPEG, até 900 KB. Fundo transparente fica melhor.</div>
        </el-form-item>
        <el-form-item label="Órgão">
          <el-input v-model="c.orgao" maxlength="150" placeholder="Prefeitura Municipal de..." />
        </el-form-item>
        <el-form-item label="Setor">
          <el-input
            v-model="c.setor"
            maxlength="150"
            placeholder="Coordenadoria de Tecnologia da Informação"
          />
        </el-form-item>
        <el-form-item label="Endereço">
          <el-input v-model="c.endereco" maxlength="250" placeholder="Rua, número, cidade, telefone" />
        </el-form-item>
      </el-form>
    </div>
    <template #footer>
      <el-button :loading="salvando" type="primary" @click="salvar">Salvar</el-button>
      <el-button @click="visivel = false">Fechar</el-button>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
import type { UploadFile } from 'element-plus'
import * as Api from '@/api/logs'

defineOptions({ name: 'CabecalhoRelatorio' })

const message = useMessage()
const visivel = ref(false)
const carregando = ref(false)
const salvando = ref(false)
const enviando = ref(false)
const c = ref<Api.CabecalhoRelatorio>({})

const carregar = async () => {
  carregando.value = true
  try {
    c.value = await Api.getCabecalhoRelatorio()
  } finally {
    carregando.value = false
  }
}

const abrir = async () => {
  visivel.value = true
  await carregar()
}

const salvar = async () => {
  salvando.value = true
  try {
    await Api.salvarCabecalhoRelatorio(c.value)
    message.success('Cabeçalho salvo. Vale para os próximos relatórios.')
    visivel.value = false
  } finally {
    salvando.value = false
  }
}

const trocarLogo = async (u: UploadFile) => {
  if (!u.raw) return
  if (u.raw.size > 900 * 1024) {
    message.error('O logo pode ter até 900 KB.')
    return
  }
  enviando.value = true
  try {
    // guarda os textos digitados antes de recarregar com o logo novo
    const textos = { orgao: c.value.orgao, setor: c.value.setor, endereco: c.value.endereco }
    await Api.enviarLogoRelatorio(u.raw)
    await carregar()
    Object.assign(c.value, textos)
  } finally {
    enviando.value = false
  }
}

const tirarLogo = async () => {
  await message.confirm('Tirar o logo do cabeçalho dos relatórios?')
  await Api.tirarLogoRelatorio()
  c.value.logo = undefined
}

defineExpose({ abrir })
</script>

<style scoped>
.previa {
  display: flex;
  gap: 12px;
  align-items: center;
  padding: 10px 12px;
  border: 1px solid var(--el-border-color);
  border-bottom: 3px solid #1f4e79;
  border-radius: 4px;
}

.logo {
  max-width: 140px;
  max-height: 52px;
}

.orgao {
  font-size: 15px;
  font-weight: 600;
}

.setor {
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.endereco,
.nota {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.restrito {
  font-size: 10px;
  font-weight: 700;
  color: #9b2c2c;
  text-align: right;
}
</style>
