<!-- OIDs do número, da série, do modelo exato e do firmware por modelo de telefone: o CTI aprende sozinho num
     aparelho com o valor já conhecido; aqui a equipe vê o que foi aprendido, informa um OID à mão ou esquece para
     aprender de novo. -->
<template>
  <Dialog v-model="visivel" title="OIDs por modelo de telefone" width="1280px">
    <el-alert :closable="false" class="mb-12px" show-icon type="info">
      <template #title>
        Cada fabricante guarda o número do telefone num OID diferente. O CTI aprende sozinho: na
        varredura SNMP, num aparelho cujo ramal já se sabe (digitado ou da planilha da central),
        procura o OID que devolve esse número, e passa a ler todos os aparelhos do mesmo modelo por
        ele. Basta preencher o ramal de um telefone de cada modelo. Com a série, o modelo exato e o
        firmware é igual: digite o de um aparelho e o CTI preenche os outros.
      </template>
    </el-alert>
    <div class="mb-8px flex flex-wrap items-center gap-8px">
      <el-button :loading="carregando" @click="carregar">
        <Icon class="mr-5px" icon="ep:refresh" /> Atualizar
      </el-button>
      <el-button :loading="exportando" @click="exportar">
        <Icon class="mr-5px" icon="ep:download" /> Exportar
      </el-button>
      <el-button v-if="podeEditar" plain @click="importador?.abrir()">
        <Icon class="mr-5px" icon="ep:upload" /> Importar
      </el-button>
    </div>
    <el-table v-loading="carregando" :data="lista" max-height="480" size="small">
      <el-table-column label="Modelo" min-width="190" prop="modelo" sortable>
        <template #default="{ row }">
          <div class="font-medium">{{ row.modelo }}</div>
          <div v-if="row.fabricante" class="text-12px text-[var(--el-text-color-secondary)]">
            {{ row.fabricante }}
          </div>
          <div v-if="row.exatos" class="text-12px text-[var(--el-text-color-secondary)]">
            Exatos: {{ row.exatos }}
          </div>
        </template>
      </el-table-column>
      <el-table-column align="right" label="Telefones" prop="telefones" sortable width="105" />
      <el-table-column label="Número (ramal)" min-width="260">
        <template #default="{ row }">
          <CampoOidCelula
            :campo="row.numero"
            :pode="podeEditar"
            :rotulo="dicaNumero(row)"
            @editar="editar(row, 'numero')"
          />
        </template>
      </el-table-column>
      <el-table-column label="Nº de série" min-width="220">
        <template #default="{ row }">
          <CampoOidCelula
            :campo="row.serie"
            :pode="podeEditar"
            rotulo="Só quando a MIB padrão não traz a série: aprende de um aparelho com a série cadastrada"
            @editar="editar(row, 'serie')"
          />
        </template>
      </el-table-column>
      <el-table-column label="Modelo exato" min-width="220">
        <template #default="{ row }">
          <CampoOidCelula
            :campo="row.modeloExato"
            :pode="podeEditar"
            rotulo="Digite o modelo exato (ex.: 9608G) num telefone deste modelo para o CTI aprender o OID"
            @editar="editar(row, 'modelo')"
          />
        </template>
      </el-table-column>
      <el-table-column label="Firmware" min-width="220">
        <template #default="{ row }">
          <CampoOidCelula
            :campo="row.firmware"
            :pode="podeEditar"
            rotulo="Só quando a MIB padrão não traz o firmware: digite o de um telefone deste modelo"
            @editar="editar(row, 'firmware')"
          />
        </template>
      </el-table-column>
    </el-table>
    <div class="mt-6px text-12px text-[var(--el-text-color-secondary)]">
      O aprendizado acontece na varredura SNMP (automática ou pelo "Varrer agora" da tela SNMP).
    </div>
  </Dialog>

  <Dialog v-model="form.visivel" :title="`OID do ${NOMES[form.campo]}`" width="560px">
    <p class="mt-0 text-13px">
      Modelo <b>{{ form.modelo }}</b>. Deixe vazio para esquecer o OID e o CTI aprender de novo.
    </p>
    <el-input v-model="form.oid" clearable placeholder="1.3.6.1.4.1.…" @keyup.enter="salvar" />
    <template v-if="form.candidatos.length > 1">
      <div class="mb-4px mt-10px text-12px text-[var(--el-text-color-secondary)]">
        Outros OIDs que deram o mesmo valor:
      </div>
      <el-tag
        v-for="c in form.candidatos"
        :key="c"
        class="mb-4px mr-4px cursor-pointer font-mono"
        :effect="c === form.oid ? 'dark' : 'plain'"
        size="small"
        @click="form.oid = c"
        >{{ c }}</el-tag
      >
    </template>
    <template #footer>
      <el-button :loading="salvando" type="primary" @click="salvar">Salvar</el-button>
      <el-button @click="form.visivel = false">Cancelar</el-button>
    </template>
  </Dialog>

  <ImportarPlanilha
    ref="importador"
    :analisar="Inv.analisarImportacaoOidsTelefone"
    :aplicar="Inv.importarOidsTelefone"
    nome-plural="OIDs"
    nome-singular="OID"
    @importado="aoImportar"
  />
</template>

<script lang="ts" setup>
import * as Inv from '@/api/inventario'
import ImportarPlanilha from '@/components/ImportarPlanilha/index.vue'
import download from '@/utils/download'
import { checkPermi } from '@/utils/permission'
import CampoOidCelula from './CampoOidCelula.vue'

const emit = defineEmits<{ alterado: [] }>()
const message = useMessage()
const podeEditar = checkPermi(['inventario:snmp:update'])

const visivel = ref(false)
const carregando = ref(false)
const lista = ref<Inv.ModeloTelefone[]>([])
const importador = ref<InstanceType<typeof ImportarPlanilha>>()

const carregar = async () => {
  carregando.value = true
  try {
    lista.value = await Inv.getOidsTelefone()
  } finally {
    carregando.value = false
  }
}
const abrir = () => {
  visivel.value = true
  carregar()
}
defineExpose({ abrir })

const dicaNumero = (m: Inv.ModeloTelefone) =>
  m.numeroConhecido
    ? `${m.numeroConhecido} aparelho(s) com ramal digitado ou da planilha: o OID é aprendido deles na próxima varredura`
    : 'Preencha o ramal de um telefone deste modelo para o CTI aprender o OID'

const exportando = ref(false)
const exportar = async () => {
  exportando.value = true
  try {
    download.excel(await Inv.exportarOidsTelefone(), 'telefones-oids.xlsx')
  } finally {
    exportando.value = false
  }
}
const aoImportar = () => {
  carregar()
  emit('alterado')
}

const NOMES: Record<Inv.CampoOidTelefone, string> = {
  numero: 'número',
  serie: 'nº de série',
  modelo: 'modelo exato',
  firmware: 'firmware'
}
const salvando = ref(false)
const form = reactive({
  visivel: false,
  modelo: '',
  campo: 'numero' as Inv.CampoOidTelefone,
  oid: '',
  candidatos: [] as string[]
})
const editar = (m: Inv.ModeloTelefone, campo: Inv.CampoOidTelefone) => {
  const c = { numero: m.numero, serie: m.serie, modelo: m.modeloExato, firmware: m.firmware }[campo]
  Object.assign(form, {
    visivel: true,
    modelo: m.modelo,
    campo,
    oid: c?.oid ?? '',
    candidatos: c?.candidatos ?? []
  })
}
const salvar = async () => {
  salvando.value = true
  try {
    await Inv.salvarOidTelefone({ modelo: form.modelo, campo: form.campo, oid: form.oid.trim() })
    message.success(form.oid.trim() ? 'OID salvo: vale a partir da próxima varredura' : 'OID esquecido: o CTI aprende de novo')
    form.visivel = false
    await carregar()
    emit('alterado')
  } finally {
    salvando.value = false
  }
}
</script>
