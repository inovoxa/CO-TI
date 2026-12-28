<template>
  <el-drawer v-model="detalhe.visivel" :size="largura" destroy-on-close>
    <template #header>
      <div v-if="detalhe.d" class="min-w-0">
        <div class="truncate text-17px font-bold">
          <Icon :icon="icone(detalhe.d.ativo.tipo)" class="mr-6px align-middle" />{{
            detalhe.d.ativo.nome
          }}
        </div>
        <div class="mt-6px flex flex-wrap gap-6px">
          <el-tag :type="cor(SITUACOES_ATIVO, detalhe.d.ativo.situacao)" disable-transitions>{{
            rotulo(SITUACOES_ATIVO, detalhe.d.ativo.situacao)
          }}</el-tag>
          <el-tag disable-transitions type="info">{{
            rotulo(TIPOS_ATIVO, detalhe.d.ativo.tipo)
          }}</el-tag>
          <el-tag disable-transitions type="info">{{ ORIGENS[detalhe.d.ativo.origem] }}</el-tag>
          <el-tag v-if="detalhe.d.ativo.soSemSuporte" disable-transitions type="danger"
            >Sistema sem suporte do fabricante</el-tag
          >
          <el-tag v-if="detalhe.d.ativo.semContato" disable-transitions type="danger"
            >Sem comunicação</el-tag
          >
        </div>
      </div>
    </template>
    <template v-if="detalhe.d">
      <div v-if="pode" class="mb-12px flex flex-wrap gap-8px">
        <el-button @click="emit('editar', detalhe.d.ativo)"
          ><Icon class="mr-4px" icon="ep:edit" />Editar</el-button
        >
        <el-dropdown
          v-if="detalhe.d.ativo.ip"
          split-button
          trigger="click"
          type="primary"
          :disabled="remoto.abrindo"
          @click="acessar(detalhe.d.ativo, sugerido?.id)"
          @command="(c: number | string) => escolher(detalhe.d!.ativo, c)"
        >
          <span
            :title="
              sugerido
                ? `Abre ${sugerido.nome} (${sugerido.programaRotulo}) pelo lançador e copia o IP ${detalhe.d.ativo.ip}`
                : `Copia o IP ${detalhe.d.ativo.ip}. Fica registrado no histórico.`
            "
            ><Icon class="mr-4px" icon="ep:monitor" />Acesso remoto<template v-if="sugerido">
              · {{ sugerido.nome }}</template
            ></span
          >
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item v-for="o in remoto.opcoes" :key="o.id" :command="o.id">
                <div class="opcao-remoto">
                  <span>
                    {{ o.nome }}
                    <el-tag v-if="o.sugerido" class="ml-4px" round size="small" type="success"
                      >sugerido</el-tag
                    >
                  </span>
                  <small>
                    {{ o.programaRotulo }}{{ o.semCredencial ? ' · pede a senha na tela' : '' }}
                  </small>
                </div>
              </el-dropdown-item>
              <el-dropdown-item :divided="remoto.opcoes.length > 0" command="ip">
                <Icon class="mr-6px" icon="ep:document-copy" />Só copiar o IP
              </el-dropdown-item>
              <el-dropdown-item command="lancador">
                <Icon class="mr-6px" icon="ep:download" />Baixar o lançador
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
      <el-alert
        v-for="al in detalhe.d.alertas"
        :key="al.id"
        :closable="false"
        class="mb-8px"
        show-icon
        type="warning"
      >
        <template #title>
          {{ al.titulo }}
          <span v-if="al.chamadoId"> · chamado #{{ al.chamadoId }}</span>
        </template>
        <span v-if="al.detalhe">{{ al.detalhe }}</span>
      </el-alert>
      <el-descriptions :column="2" border size="small">
        <el-descriptions-item label="Patrimônio">{{ a.patrimonio || '—' }}</el-descriptions-item>
        <el-descriptions-item label="TAG">{{ a.tag || '—' }}</el-descriptions-item>
        <el-descriptions-item label="Número de série">{{
          a.numeroSerie || '—'
        }}</el-descriptions-item>
        <el-descriptions-item label="Fabricante">{{ a.fabricante || '—' }}</el-descriptions-item>
        <el-descriptions-item label="Modelo">{{ a.modelo || '—' }}</el-descriptions-item>
        <el-descriptions-item v-if="computador || a.soNome" label="Sistema">
          {{ a.soNome || '—' }}
          <span v-if="a.soVersao" class="text-12px"> ({{ a.soVersao }})</span>
          <span v-if="a.soArquitetura" class="text-12px"> · {{ a.soArquitetura }}</span>
        </el-descriptions-item>
        <el-descriptions-item v-if="computador || a.cpu" label="Processador">
          {{ a.cpu || '—' }}<span v-if="a.cpuNucleos"> · {{ a.cpuNucleos }} núcleos</span>
        </el-descriptions-item>
        <el-descriptions-item v-if="computador || a.memoriaMb" label="Memória">{{
          gb(a.memoriaMb)
        }}</el-descriptions-item>
        <el-descriptions-item v-if="computador || a.discoTotalMb || a.discoTipo" label="Disco">
          {{ gb(a.discoTotalMb) }}
          <span v-if="a.discoLivreMb !== undefined && a.discoLivreMb !== null">
            · {{ gb(a.discoLivreMb) }} livres</span
          >
          <el-tag
            v-if="a.discoTipo"
            :type="cor(DISCOS, a.discoTipo)"
            class="ml-6px"
            disable-transitions
            size="small"
            >{{ rotulo(DISCOS, a.discoTipo) }}</el-tag
          >
        </el-descriptions-item>
        <el-descriptions-item label="IP / MAC"
          >{{ a.ip || '—' }}<span v-if="a.mac"> · {{ a.mac }}</span></el-descriptions-item
        >
        <el-descriptions-item v-if="a.tipo === 'telefone' || a.ramal" label="Número">
          {{ a.ramal || '—' }}
          <span v-if="a.ramal" class="text-12px text-[var(--el-text-color-secondary)]">
            {{ a.ramalOrigem === 'snmp' ? '(lido do aparelho)' : '(digitado ou da planilha)' }}</span
          >
        </el-descriptions-item>
        <el-descriptions-item v-if="a.tipo === 'telefone'" label="Gateway">
          {{ a.gateway || '—' }}
          <span v-if="a.gateway" class="text-12px text-[var(--el-text-color-secondary)]">
            {{
              a.gatewayOrigem === 'aparelho'
                ? '(informado pelo telefone)'
                : '(o das máquinas da mesma sub-rede: o telefone não informa)'
            }}</span
          >
        </el-descriptions-item>
        <el-descriptions-item v-if="conexao?.conectadoEm" :span="2" label="Conectado em">
          <el-link
            type="primary"
            @click="abrir(conexao.conectadoEm.switchId)"
            >{{ conexao.conectadoEm.switchNome }}</el-link
          >
          <span v-if="conexao.conectadoEm.switchIp"> ({{ conexao.conectadoEm.switchIp }})</span>
          · porta <b>{{ conexao.conectadoEm.porta }}</b>
          <span v-if="conexao.conectadoEm.vlan"> · VLAN {{ conexao.conectadoEm.vlan }}</span>
          <span class="ml-4px text-12px text-[var(--el-text-color-secondary)]"
            >visto em {{ quando(conexao.conectadoEm.vistoEm) }}</span
          >
          <el-tag
            v-if="conexao.conectadoEm.subida"
            class="ml-4px"
            disable-transitions
            size="small"
            type="warning"
            >porta com {{ conexao.conectadoEm.macsNaPorta }} equipamentos: o switch da ponta não
            responde SNMP</el-tag
          >
        </el-descriptions-item>
        <el-descriptions-item v-if="computador || a.dominio" label="Domínio">{{
          a.dominio || '—'
        }}</el-descriptions-item>
        <el-descriptions-item label="Usuário">
          {{ a.usuarioNome || '—' }}
          <span v-if="a.usuarioLogin" class="text-12px text-[var(--el-text-color-secondary)]">
            ({{ a.usuarioLogin }})</span
          >
        </el-descriptions-item>
        <el-descriptions-item label="Unidade">
          {{ a.deptNome || '—' }}
          <span v-if="a.deptManual" class="text-12px text-[var(--el-text-color-secondary)]">
            (escolhida à mão)</span
          >
          <span v-else class="text-12px text-[var(--el-text-color-secondary)]">
            {{ a.deptNome ? '(pela faixa de IP)' : a.deptId ? '(o setor não fica dentro de nenhuma unidade)' : '(nenhum IP numa faixa)' }}</span
          >
        </el-descriptions-item>
        <el-descriptions-item v-if="a.ips" label="IPs">{{
          a.ips.split(',').join(', ')
        }}</el-descriptions-item>
        <el-descriptions-item v-if="AGENTES.includes(a.origem)" label="Antivírus">
          <el-tag :type="cor(ANTIVIRUS, a.antivirus)" disable-transitions size="small">{{
            rotulo(ANTIVIRUS, a.antivirus)
          }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item v-if="a.origem !== 'manual'" label="Agente">{{
          a.agente || '—'
        }}</el-descriptions-item>
        <el-descriptions-item v-if="a.origem !== 'manual'" label="Último inventário">{{
          quando(a.ultimoInventario)
        }}</el-descriptions-item>
        <el-descriptions-item v-if="a.origem !== 'manual'" label="Último contato">{{
          quando(a.ultimoContato)
        }}</el-descriptions-item>
        <el-descriptions-item v-if="a.paginas" label="Páginas impressas">{{
          a.paginas.toLocaleString('pt-BR')
        }}</el-descriptions-item>
        <el-descriptions-item v-if="a.localizacao" label="Localização (SNMP)">{{
          a.localizacao
        }}</el-descriptions-item>
        <el-descriptions-item v-if="a.firmware" label="Firmware">{{
          a.firmware
        }}</el-descriptions-item>
        <el-descriptions-item v-if="a.descricaoSnmp" :span="2" label="Descrição (SNMP)">{{
          a.descricaoSnmp
        }}</el-descriptions-item>
        <el-descriptions-item v-if="a.observacao" :span="2" label="Observação">{{
          a.observacao
        }}</el-descriptions-item>
      </el-descriptions>

      <PaginasMes
        v-if="detalhe.d.ativo.tipo === 'impressora'"
        :ativo-id="detalhe.d.ativo.id"
      />

      <el-tabs v-model="aba" class="mt-12px" @tab-change="trocarAba">
        <el-tab-pane :label="`Hardware (${contar(HARDWARE)})`" name="hardware">
          <Pecas
            :componentes="detalhe.d.componentes"
            :tipos="HARDWARE"
            vazio="O agente ainda não mandou o hardware"
          />
        </el-tab-pane>
        <el-tab-pane :label="`Rede (${contar(REDE)})`" name="rede">
          <Pecas
            :componentes="detalhe.d.componentes"
            :tipos="REDE"
            vazio="Nenhuma placa de rede informada"
          />
        </el-tab-pane>
        <el-tab-pane :label="`Dispositivos (${contar(DISPOSITIVOS)})`" name="dispositivos">
          <Pecas
            :componentes="detalhe.d.componentes"
            :tipos="DISPOSITIVOS"
            vazio="Nenhum monitor, teclado, mouse, USB, impressora ou modem informado"
          />
        </el-tab-pane>
        <el-tab-pane :label="`Softwares (${detalhe.d.softwares.length})`" name="softwares">
          <el-input
            v-model="filtroSoftware"
            class="mb-8px !w-260px"
            clearable
            placeholder="Filtrar"
            size="small"
          />
          <el-table :data="softwaresFiltrados" max-height="460" size="small">
            <el-table-column label="Nome" min-width="220" prop="nome" show-overflow-tooltip />
            <el-table-column label="Versão" prop="versao" width="130" show-overflow-tooltip />
            <el-table-column label="Editora" min-width="150" prop="editora" show-overflow-tooltip />
            <el-table-column label="Instalado em" width="110">
              <template #default="{ row }">{{ dataCurta(row.instaladoEm) }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane :label="`Chamados (${detalhe.d.chamados.length})`" name="chamados">
          <el-empty
            v-if="!detalhe.d.chamados.length"
            :image-size="60"
            description="Nenhum chamado ligado a este ativo"
          />
          <el-table v-else :data="detalhe.d.chamados" size="small">
            <el-table-column label="Nº" width="80">
              <template #default="{ row }">
                <el-link type="primary" @click="irChamado(row.chamadoId)"
                  >#{{ row.chamadoId }}</el-link
                >
              </template>
            </el-table-column>
            <el-table-column label="Título" min-width="240" prop="titulo" show-overflow-tooltip />
            <el-table-column label="Aberto em" width="150">
              <template #default="{ row }">{{ quando(row.abertoEm) }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane
          v-if="detalhe.d.estoque?.length"
          :label="`Do estoque (${detalhe.d.estoque.length})`"
          name="estoque"
        >
          <el-table :data="detalhe.d.estoque" size="small">
            <el-table-column label="Quando" width="140">
              <template #default="{ row }">{{ quando(row.quando) }}</template>
            </el-table-column>
            <el-table-column label="" width="100">
              <template #default="{ row }">
                <el-tag
                  :type="row.movimento === 'retirada' ? 'success' : 'info'"
                  disable-transitions
                  size="small"
                  >{{ row.movimento === 'retirada' ? 'Instalada' : 'Saiu' }}</el-tag
                >
              </template>
            </el-table-column>
            <el-table-column label="Peça" min-width="200" show-overflow-tooltip>
              <template #default="{ row }"
                >{{ row.quantidade > 1 ? `${row.quantidade} × ` : '' }}{{ row.item
                }}<span v-if="row.identificador" class="text-[var(--el-text-color-secondary)]">
                  · {{ row.identificador }}</span
                ></template
              >
            </el-table-column>
            <el-table-column label="Pessoa" min-width="120" prop="pessoa" show-overflow-tooltip />
            <el-table-column label="Chamado" width="90">
              <template #default="{ row }">
                <el-link v-if="row.chamadoId" type="primary" @click="irChamado(row.chamadoId)"
                  >#{{ row.chamadoId }}</el-link
                >
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane
          v-if="conexao?.portas.length"
          :label="`Portas (${portasDoSwitch.length})`"
          name="portas"
        >
          <el-table :data="portasDoSwitch" max-height="520" size="small">
            <el-table-column label="Porta" min-width="110" prop="porta" />
            <el-table-column label="VLAN" width="70">
              <template #default="{ row }">{{ row.vlans.join(', ') || '—' }}</template>
            </el-table-column>
            <el-table-column label="O que está ligado" min-width="300">
              <template #default="{ row }">
                <div v-for="v in row.vizinhos" :key="'v' + v.vizinho">
                  <Icon class="mr-4px align-middle" icon="ep:connection" />
                  <b>{{ v.vizinho }}</b>
                  <span v-if="v.vizinhoPorta" class="text-12px text-[var(--el-text-color-secondary)]">
                    · porta {{ v.vizinhoPorta }}</span
                  >
                </div>
                <template v-if="row.macs.length <= 6">
                  <div v-for="m in row.macs" :key="m.mac">
                    <el-link v-if="m.ativoId" type="primary" @click="abrir(m.ativoId)">{{
                      m.ativoNome
                    }}</el-link>
                    <span v-else class="text-[var(--el-text-color-secondary)]">não cadastrado</span>
                    <span class="ml-4px text-12px text-[var(--el-text-color-secondary)]">{{
                      m.mac
                    }}</span>
                  </div>
                </template>
                <div v-else class="text-[var(--el-text-color-secondary)]">
                  {{ row.macs.length }} equipamentos (porta de subida para outro switch)
                </div>
              </template>
            </el-table-column>
          </el-table>
          <div class="mt-4px text-12px text-[var(--el-text-color-secondary)]">
            Pela tabela de MACs e pelo LLDP do switch, lidos pelo SNMP a cada varredura.
          </div>
        </el-tab-pane>
        <el-tab-pane :label="rotuloImpacto" name="impacto">
          <div v-loading="impacto.carregando" class="min-h-80px">
            <template v-if="impacto.d">
              <el-alert
                v-if="impacto.d.semDados"
                :closable="false"
                class="mb-8px"
                show-icon
                title="O mapa ainda está vazio"
                type="info"
                >Ele é montado pelas portas dos switches lidas pelo SNMP (tabela de MACs e LLDP).
                Cadastre a credencial SNMP e as faixas dos switches em Inventário → SNMP e espere a
                próxima varredura.</el-alert
              >
              <div v-if="impacto.d.monitoradoPor?.length" class="mb-6px">
                <span class="text-12px text-[var(--el-text-color-secondary)]">Monitorado por: </span>
                <el-tag
                  v-for="(m, i) in impacto.d.monitoradoPor"
                  :key="i"
                  :type="m.estado === 0 ? 'danger' : m.estado === 1 ? 'success' : 'info'"
                  class="mr-4px"
                  disable-transitions
                  size="small"
                  >{{ m.origem }}<template v-if="m.nome"> · {{ m.nome }}</template> ·
                  {{ ESTADOS_MONITOR[m.estado ?? -1] ?? 'sem verificação' }}</el-tag
                >
              </div>
              <div class="mb-10px">
                <span class="text-12px text-[var(--el-text-color-secondary)]">Depende de: </span>
                <template v-if="impacto.d.acima.length">
                  <template v-for="(x, i) in [...impacto.d.acima].reverse()" :key="x.ativoId">
                    <el-link type="primary" @click="abrir(x.ativoId)">{{ x.nome }}</el-link>
                    <span v-if="x.porta" class="text-12px text-[var(--el-text-color-secondary)]">
                      ({{ x.porta }})</span
                    >
                    <Icon
                      v-if="i < impacto.d.acima.length - 1"
                      class="mx-4px align-middle"
                      icon="ep:arrow-right"
                    />
                  </template>
                  <Icon class="mx-4px align-middle" icon="ep:arrow-right" /><b>{{ a.nome }}</b>
                </template>
                <span v-else class="text-[var(--el-text-color-secondary)]"
                  >nenhum switch lido pelo SNMP mostra onde ele está ligado</span
                >
              </div>
              <el-alert
                :closable="false"
                :type="impacto.d.afetados.length ? 'warning' : 'success'"
                class="mb-10px"
                :title="resumoImpacto"
              >
                <div v-if="impacto.d.unidades.length" class="mt-4px">
                  Unidades:
                  <el-tag
                    v-for="u in impacto.d.unidades"
                    :key="u.nome"
                    class="mr-4px"
                    disable-transitions
                    size="small"
                    type="info"
                    >{{ u.nome }} · {{ u.equipamentos }}</el-tag
                  >
                </div>
                <div v-if="impacto.d.sistemas.length" class="mt-4px">
                  Sistemas monitorados:
                  <el-tag
                    v-for="m in impacto.d.sistemas"
                    :key="m.monitorId"
                    :title="`${m.alvo} · em ${m.ativoNome}`"
                    :type="m.estado === 0 ? 'danger' : m.estado === 1 ? 'success' : 'info'"
                    class="mr-4px"
                    disable-transitions
                    size="small"
                    >{{ m.nome }}</el-tag
                  >
                </div>
              </el-alert>
              <template v-if="impacto.d.afetados.length">
                <div class="mb-8px flex flex-wrap items-center gap-8px">
                  <el-input
                    v-model="impacto.filtro"
                    class="!w-260px"
                    clearable
                    placeholder="Filtrar por nome, IP, usuário ou unidade"
                    size="small"
                  />
                  <el-radio-group v-model="impacto.aba" size="small">
                    <el-radio-button value="equipamentos">Equipamentos</el-radio-button>
                    <el-radio-button value="pessoas"
                      >Pessoas ({{ impacto.d.pessoas.length }})</el-radio-button
                    >
                  </el-radio-group>
                  <div class="flex-1"></div>
                  <el-button
                    v-hasRole="['super_admin']"
                    :loading="impacto.exportando"
                    plain
                    size="small"
                    @click="exportarImpacto"
                    ><Icon class="mr-4px" icon="ep:download" />Excel</el-button
                  >
                </div>
                <el-table
                  v-if="impacto.aba === 'equipamentos'"
                  :data="afetadosFiltrados"
                  max-height="460"
                  size="small"
                >
                  <el-table-column label="Equipamento" min-width="170" show-overflow-tooltip>
                    <template #default="{ row }">
                      <Icon :icon="icone(row.tipo)" class="mr-4px align-middle" />
                      <el-link type="primary" @click="abrir(row.ativoId)">{{ row.nome }}</el-link>
                    </template>
                  </el-table-column>
                  <el-table-column label="IP" prop="ip" width="120" />
                  <el-table-column
                    label="Usuário"
                    min-width="130"
                    prop="usuario"
                    show-overflow-tooltip
                  />
                  <el-table-column
                    label="Unidade"
                    min-width="130"
                    prop="unidade"
                    show-overflow-tooltip
                  />
                  <el-table-column label="Ligado em" min-width="160" show-overflow-tooltip>
                    <template #default="{ row }">
                      {{ row.paiNome
                      }}<span
                        v-if="row.porta"
                        class="text-12px text-[var(--el-text-color-secondary)]"
                      >
                        · {{ row.porta }}</span
                      >
                    </template>
                  </el-table-column>
                  <el-table-column label="Visto em" width="130">
                    <template #default="{ row }">{{ quando(row.vistoEm) }}</template>
                  </el-table-column>
                </el-table>
                <el-table v-else :data="pessoasFiltradas" max-height="460" size="small">
                  <el-table-column label="Pessoa" min-width="220" prop="nome" />
                  <el-table-column label="Equipamentos" prop="equipamentos" width="120" />
                </el-table>
                <div class="mt-4px text-12px text-[var(--el-text-color-secondary)]">
                  <template v-if="impacto.d.cortado">Lista cortada nos primeiros 5.000. </template>
                  Calculado pelas portas dos switches (SNMP). Máquina desligada continua na lista
                  por até 7 dias; atrás de switch que não responde SNMP, não aparece.
                </div>
              </template>
            </template>
          </div>
        </el-tab-pane>
        <el-tab-pane label="Histórico" name="historico">
          <el-table v-loading="hist.carregando" :data="hist.lista" size="small">
            <el-table-column label="Quando" width="150">
              <template #default="{ row }">{{ quando(row.quando) }}</template>
            </el-table-column>
            <el-table-column label="O quê" min-width="300">
              <template #default="{ row }">{{ descreverHistorico(row) }}</template>
            </el-table-column>
            <el-table-column label="Quem" prop="usuario" width="140" show-overflow-tooltip />
          </el-table>
          <Pagination
            v-model:limit="hist.pageSize"
            v-model:page="hist.pageNo"
            :total="hist.total"
            @pagination="carregarHistorico"
          />
        </el-tab-pane>
      </el-tabs>
    </template>
  </el-drawer>
</template>

<script lang="ts" setup>
/**
 * Ficha do ativo (painel lateral): dados, alertas, peças, softwares, chamados, portas do switch, impacto e histórico. Usada
 * pelas telas Ativos e Telefones; "Editar" devolve o ativo para a tela abrir o formulário dela.
 */
import Pecas from './Pecas.vue'
import PaginasMes from './PaginasMes.vue'
import * as Inv from '@/api/inventario'
import {
  ANTIVIRUS,
  COMPONENTES,
  DISCOS,
  ORIGENS,
  SITUACOES_ATIVO,
  TIPOS_ATIVO,
  cor,
  gb,
  rotulo
} from '@/api/inventario'
import { checkPermi } from '@/utils/permission'
import download from '@/utils/download'
import { ElMessageBox } from 'element-plus'

defineOptions({ name: 'FichaAtivo' })
const emit = defineEmits<{ editar: [ativo: Inv.Ativo] }>()
const router = useRouter()
/** Origens com agente instalado (antivírus e contato só fazem sentido nelas) */
const AGENTES = ['ocs', 'glpi_agent']
const pode = checkPermi(['inventario:ativo:update'])

// ---------- acesso remoto: copia o IP para o técnico colar no Aspia (que não abre por link) ----------
const message = useMessage()
const remoto = reactive({ abrindo: false, opcoes: [] as Inv.AcessoRemotoOpcao[], ativoId: 0 })
const sugerido = computed(() => remoto.opcoes.find((o) => o.sugerido))
/** Perfis de acesso (VNC, Aspia, RustDesk...) com o sugerido pela faixa de IP da máquina */
const carregarOpcoes = async (ativoId?: number) => {
  if (!pode || !ativoId || remoto.ativoId === ativoId) return
  remoto.ativoId = ativoId
  remoto.opcoes = []
  try {
    const l = await Inv.getAcessoRemotoOpcoes(ativoId)
    if (remoto.ativoId === ativoId) remoto.opcoes = l
  } catch {
    remoto.ativoId = 0
  }
}
const escolher = (a: Inv.Ativo, c: number | string) => {
  if (c === 'lancador') return baixarLancador()
  return acessar(a, c === 'ip' ? undefined : (c as number))
}
const baixarLancador = async () => {
  const zip = await Inv.baixarLancadorAcessoRemoto(window.location.origin)
  download.zip(zip, 'cti-acesso.zip')
  ElMessageBox.alert(
    'Extraia o .zip, copie para a pasta os programas que você usa (tvnviewer.exe, aspia_client.exe...) e execute instalar.ps1 com o PowerShell. É uma vez por computador e não precisa ser administrador. O LEIA-ME explica o resto.',
    'Lançador de acesso remoto'
  )
}
/** IP com mais de um dia sem o agente confirmar: com DHCP, pode estar hoje em outra máquina */
const UM_DIA = 24 * 60 * 60 * 1000
const acessar = async (a: Inv.Ativo, perfilId?: number) => {
  const ultimo = a.ultimoContato ? new Date(a.ultimoContato).getTime() : undefined
  const doAgente = a.origem !== 'manual'
  if (doAgente && (!ultimo || Date.now() - ultimo > UM_DIA)) {
    try {
      await message.confirm(
        `O agente desta máquina não se comunica desde ${
          ultimo ? new Date(ultimo).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' }) : 'há muito tempo'
        }. O IP ${a.ip} pode ter mudado e estar em outra máquina. Copiar mesmo assim? Na sessão, confira o nome do computador antes de mexer.`,
        'IP pode estar desatualizado'
      )
    } catch {
      return
    }
  }
  remoto.abrindo = true
  try {
    const { ip, ticket } = await Inv.registrarAcessoRemoto(a.id, perfilId)
    await copiarTexto(ip)
    if (ticket) {
      // o lançador do computador do técnico troca o ticket (uso único, 60 s) pela conexão
      window.location.href = `cti-acesso://abrir/${ticket}`
      const nome = remoto.opcoes.find((o) => o.id === perfilId)?.nome ?? 'o acesso'
      message.notify(
        `Abrindo ${nome} em ${ip} (IP copiado). Se nada abrir, falta instalar o lançador: menu ▾ do botão › Baixar o lançador.`
      )
    } else {
      message.success(`IP ${ip} copiado. Cole no programa de acesso remoto.`)
    }
  } finally {
    remoto.abrindo = false
  }
}
/** Área de transferência; em http sem certificado o navegador bloqueia a API e cai no método antigo */
const copiarTexto = async (texto: string) => {
  try {
    await navigator.clipboard.writeText(texto)
  } catch {
    const t = document.createElement('textarea')
    t.value = texto
    t.style.cssText = 'position:fixed;left:-9999px'
    document.body.appendChild(t)
    t.select()
    document.execCommand('copy')
    t.remove()
  }
}
const largura = computed(() => (window.innerWidth < 1100 ? '100%' : '62%'))

const detalhe = reactive({ visivel: false, d: undefined as Inv.Detalhe | undefined })
// carrega as opções do botão Acesso remoto quando a ficha troca de máquina
watch(
  () => detalhe.d?.ativo.id,
  (id) => carregarOpcoes(id)
)
const a = computed(() => detalhe.d!.ativo)
/** Sistema, processador, memória, disco e domínio só fazem sentido em computador (nos outros, só se vierem preenchidos) */
const computador = computed(() =>
  ['desktop', 'notebook', 'servidor', 'virtual'].includes(detalhe.d?.ativo.tipo ?? '')
)
const aba = ref('hardware')
const HARDWARE = [
  'bios',
  'processador',
  'memoria',
  'disco',
  'volume',
  'video',
  'som',
  'controlador',
  'bateria',
  'slot',
  'suprimento'
]
const REDE = ['rede']
const DISPOSITIVOS = ['monitor', 'entrada', 'usb', 'impressora', 'modem']
const contar = (tipos: string[]) =>
  (detalhe.d?.componentes ?? []).filter((c) => tipos.includes(c.tipo)).length
const filtroSoftware = ref('')
const hist = reactive({
  pageNo: 1,
  pageSize: 20,
  total: 0,
  lista: [] as Inv.Historico[],
  carregando: false
})

const icone = (tipo: string) => TIPOS_ATIVO.find((t) => t.valor === tipo)?.icone ?? 'ep:box'
const quando = (d?: string) =>
  d ? new Date(d).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' }) : '—'
const dataCurta = (d?: string) => (d ? d.split('-').reverse().join('/') : '—')

const softwaresFiltrados = computed(() => {
  const f = filtroSoftware.value.trim().toLowerCase()
  const l = detalhe.d?.softwares ?? []
  return f ? l.filter((s) => `${s.nome} ${s.editora ?? ''}`.toLowerCase().includes(f)) : l
})

const CAMPOS: Record<string, string> = {
  nome: 'Nome',
  tipo: 'Tipo',
  fabricante: 'Fabricante',
  modelo: 'Modelo',
  numero_serie: 'Número de série',
  patrimonio: 'Patrimônio',
  so_nome: 'Sistema',
  so_versao: 'Versão do sistema',
  so_arquitetura: 'Arquitetura',
  so_sem_suporte: 'Sem suporte',
  cpu: 'Processador',
  cpu_nucleos: 'Núcleos',
  memoria_mb: 'Memória (MB)',
  disco_total_mb: 'Disco (MB)',
  mac: 'MAC',
  ramal: 'Ramal',
  ip: 'IP',
  dominio: 'Domínio',
  usuario_login: 'Usuário logado',
  usuario_id: 'Usuário',
  antivirus: 'Antivírus',
  disco_tipo: 'Tipo de disco',
  situacao: 'Situação',
  dept_id: 'Unidade',
  device_id: 'Identificador do agente'
}
const descreverHistorico = (h: Inv.Historico) => {
  const de = h.antes ?? '—'
  const para = h.depois ?? '—'
  switch (h.tipo) {
    case 'componente_incluido':
      return `Peça incluída (${COMPONENTES[h.campo ?? ''] ?? h.campo ?? ''}): ${para}`
    case 'componente_removido':
      return `Peça removida (${COMPONENTES[h.campo ?? ''] ?? h.campo ?? ''}): ${para}`
    case 'software_instalado':
      return `Software instalado: ${para}`
    case 'software_removido':
      return `Software removido: ${para}`
    case 'limpeza':
      if (h.campo === 'mesclado') return `Limpeza: ${de} juntado → ${para}`
      if (h.campo === 'dados_agente') return `Limpeza: ${para} (agente de ${de})`
      return `Limpeza · ${CAMPOS[h.campo ?? ''] ?? h.campo}: ${de} → ${para}`
    default:
      if (h.campo === 'inventario' || h.campo === 'cadastro' || h.campo === 'chamado')
        return h.depois ?? `Desligado: ${de}`
      return `${CAMPOS[h.campo ?? ''] ?? h.campo}: ${de} → ${para}`
  }
}

// ligação na rede (portas dos switches, pelo SNMP)
const conexao = ref<Inv.Conexao>()
const portasDoSwitch = computed(() => {
  const porPorta = new Map<
    string,
    { porta: string; vlans: number[]; macs: Inv.ConexaoItem[]; vizinhos: Inv.ConexaoItem[] }
  >()
  for (const i of conexao.value?.portas || []) {
    const p = i.porta || '—'
    if (!porPorta.has(p)) porPorta.set(p, { porta: p, vlans: [], macs: [], vizinhos: [] })
    const x = porPorta.get(p)!
    if (i.vlan && !x.vlans.includes(i.vlan)) x.vlans.push(i.vlan)
    if (i.tipo === 'lldp') x.vizinhos.push(i)
    else x.macs.push(i)
  }
  return [...porPorta.values()]
})

const abrir = async (id: number) => {
  conexao.value = undefined
  Inv.getConexaoAtivo(id)
    .then((c) => (conexao.value = c))
    .catch(() => undefined)
  detalhe.d = await Inv.getAtivo(id)
  aba.value = 'hardware'
  filtroSoftware.value = ''
  hist.pageNo = 1
  hist.lista = []
  impacto.d = undefined
  impacto.filtro = ''
  impacto.aba = 'equipamentos'
  detalhe.visivel = true
}
/** Depois de salvar na tela: atualiza a ficha se ela está aberta neste ativo */
const recarregar = async (id: number) => {
  if (detalhe.visivel && detalhe.d?.ativo.id === id) await abrir(id)
}
const trocarAba = (nome: string | number) => {
  if (nome === 'historico' && !hist.lista.length) carregarHistorico()
  if (nome === 'impacto' && !impacto.d) carregarImpacto()
}
const carregarHistorico = async () => {
  hist.carregando = true
  try {
    const r = await Inv.getHistorico({
      id: a.value.id,
      pageNo: hist.pageNo,
      pageSize: hist.pageSize
    })
    hist.lista = r.list
    hist.total = r.total
  } finally {
    hist.carregando = false
  }
}

// ---------- mapa de impacto (carrega ao abrir a aba) ----------
const impacto = reactive({
  carregando: false,
  exportando: false,
  d: undefined as Inv.Impacto | undefined,
  filtro: '',
  aba: 'equipamentos'
})
const ESTADOS_MONITOR: Record<number, string> = {
  0: 'fora do ar',
  1: 'no ar',
  2: 'pendente',
  3: 'manutenção'
}
/** singular e plural de cada tipo, para a frase do resumo */
const NOMES_TIPO: Record<string, [string, string]> = {
  desktop: ['computador', 'computadores'],
  notebook: ['notebook', 'notebooks'],
  servidor: ['servidor', 'servidores'],
  virtual: ['máquina virtual', 'máquinas virtuais'],
  impressora: ['impressora', 'impressoras'],
  monitor: ['monitor', 'monitores'],
  rede: ['equipamento de rede', 'equipamentos de rede'],
  telefone: ['telefone', 'telefones'],
  outro: ['outro equipamento', 'outros equipamentos']
}
const contagem = (n: number, tipo: string) => {
  const [um, varios] = NOMES_TIPO[tipo] ?? [tipo, tipo]
  return `${n.toLocaleString('pt-BR')} ${n === 1 ? um : varios}`
}
const rotuloImpacto = computed(() =>
  impacto.d && impacto.d.afetados.length ? `Impacto (${impacto.d.afetados.length})` : 'Impacto'
)
const resumoImpacto = computed(() => {
  const d = impacto.d
  if (!d) return ''
  if (!d.afetados.length) return 'Nada depende deste equipamento na rede, pelo que o SNMP viu.'
  const partes = Object.entries(d.porTipo)
    .sort((x, y) => y[1] - x[1])
    .map(([t, n]) => contagem(n, t))
  const pessoas = d.pessoas.length
  const lista =
    partes.length > 1
      ? `${partes.slice(0, -1).join(', ')} e ${partes[partes.length - 1]}`
      : partes[0]
  return `Se este equipamento parar: ${lista} sem rede${
    pessoas
      ? `, afetando ${pessoas.toLocaleString('pt-BR')} ${pessoas === 1 ? 'pessoa' : 'pessoas'}`
      : ''
  }.`
})
const afetadosFiltrados = computed(() => {
  const f = impacto.filtro.trim().toLowerCase()
  const l = impacto.d?.afetados ?? []
  return f
    ? l.filter((x) =>
        `${x.nome} ${x.ip ?? ''} ${x.usuario ?? ''} ${x.unidade ?? ''}`.toLowerCase().includes(f)
      )
    : l
})
const pessoasFiltradas = computed(() => {
  const f = impacto.filtro.trim().toLowerCase()
  const l = impacto.d?.pessoas ?? []
  return f ? l.filter((p) => (p.nome ?? '').toLowerCase().includes(f)) : l
})
const carregarImpacto = async () => {
  const id = a.value.id
  impacto.carregando = true
  try {
    const d = await Inv.getImpactoAtivo(id)
    // a ficha pode ter trocado de ativo enquanto carregava
    if (detalhe.d?.ativo.id === id) impacto.d = d
  } finally {
    impacto.carregando = false
  }
}
const exportarImpacto = async () => {
  impacto.exportando = true
  try {
    download.excel(await Inv.exportarImpactoAtivo(a.value.id), `impacto-${a.value.nome}.xlsx`)
  } finally {
    impacto.exportando = false
  }
}

const irChamado = (id: number) => router.push({ path: '/servicedesk/chamados', query: { id } })

defineExpose({ abrir, recarregar })
</script>

<style scoped>
.opcao-remoto {
  display: flex;
  padding: 2px 0;
  line-height: 1.35;
  flex-direction: column;
}

.opcao-remoto small {
  font-size: 11.5px;
  color: var(--el-text-color-secondary);
}
</style>
