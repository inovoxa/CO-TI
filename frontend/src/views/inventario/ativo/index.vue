<template>
  <ContentWrap>
    <div class="mb-12px flex flex-wrap items-center gap-8px">
      <el-check-tag :checked="!q.alerta" @change="alertar('')"
        >Todos ({{ contagens.todos ?? 0 }})</el-check-tag
      >
      <el-check-tag :checked="q.alerta === 'sem_suporte'" @change="alertar('sem_suporte')">
        Sistema sem suporte ({{ contagens.sem_suporte ?? 0 }})
      </el-check-tag>
      <el-check-tag :checked="q.alerta === 'antivirus'" @change="alertar('antivirus')">
        Antivírus com problema ({{ contagens.antivirus ?? 0 }})
      </el-check-tag>
      <el-check-tag :checked="q.alerta === 'sem_contato'" @change="alertar('sem_contato')">
        Sem comunicação ({{ contagens.sem_contato ?? 0 }})
      </el-check-tag>
      <span class="flex-1"></span>
      <el-button @click="inconsistenciasRef.abrir()">
        <Icon class="mr-5px" icon="ep:warning" /> Inconsistências
      </el-button>
      <el-button :loading="loading" @click="carregar">
        <Icon class="mr-5px" icon="ep:refresh" /> Atualizar
      </el-button>
    </div>
    <el-form :inline="true" class="-mb-15px" label-width="0">
      <el-form-item>
        <el-input
          v-model="q.busca"
          class="!w-280px"
          clearable
          placeholder="Nome, patrimônio, série, IP, MAC ou usuário"
          @keyup.enter="buscar"
        >
          <template #prefix><Icon icon="ep:search" /></template>
        </el-input>
      </el-form-item>
      <el-form-item>
        <el-select
          v-model="q.situacao"
          class="!w-150px"
          clearable
          placeholder="Situação"
          @change="buscar"
        >
          <el-option
            v-for="s in SITUACOES_ATIVO"
            :key="s.valor"
            :label="s.rotulo"
            :value="s.valor"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-select
          v-model="q.deptId"
          class="!w-220px"
          clearable
          filterable
          placeholder="Unidade"
          @change="buscar"
        >
          <el-option v-for="u in unidades" :key="u.id" :label="u.nome" :value="u.deptId" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button @click="buscar"><Icon class="mr-5px" icon="ep:search" /> Buscar</el-button>
        <el-button
          v-hasRole="['super_admin']"
          v-hasPermi="['inventario:ativo:exportar']"
          :loading="exportando"
          @click="exportarExcel"
        >
          <Icon class="mr-5px" icon="ep:download" /> Excel
        </el-button>
        <el-tooltip
          content="Relatório de equipamentos da unidade escolhida no filtro, com espaço para a conferência"
          placement="top"
        >
          <el-button
            v-hasPermi="['inventario:ativo:query']"
            :loading="gerandoPdf"
            @click="exportarPdf"
          >
            <Icon class="mr-5px" icon="ep:document" /> PDF
          </el-button>
        </el-tooltip>
        <el-button v-if="pode" plain type="primary" @click="abrirNovo">
          <Icon class="mr-5px" icon="ep:plus" /> Cadastrar sem agente
        </el-button>
      </el-form-item>
    </el-form>
    <el-form :inline="true" class="mt-10px -mb-15px" label-width="0">
      <el-form-item>
        <el-select
          v-model="q.sistema"
          class="!w-260px"
          clearable
          filterable
          placeholder="Sistema operacional"
          @change="buscar"
        >
          <el-option
            v-for="o in opcoes.sistemas"
            :key="o.valor"
            :label="`${o.valor} (${o.total})`"
            :value="o.valor"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-select
          v-model="q.fabricante"
          class="!w-190px"
          clearable
          filterable
          placeholder="Fabricante"
          @change="buscar"
        >
          <el-option
            v-for="o in opcoes.fabricantes"
            :key="o.valor"
            :label="`${o.valor} (${o.total})`"
            :value="o.valor"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-select
          v-model="q.modelo"
          class="!w-200px"
          clearable
          filterable
          placeholder="Modelo"
          @change="buscar"
        >
          <el-option
            v-for="o in opcoes.modelos"
            :key="o.valor"
            :label="`${o.valor} (${o.total})`"
            :value="o.valor"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-select
          v-model="q.tag"
          class="!w-170px"
          clearable
          filterable
          placeholder="TAG"
          @change="buscar"
        >
          <el-option
            v-for="o in opcoes.tags"
            :key="o.valor"
            :label="`${o.valor} (${o.total})`"
            :value="o.valor"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-select
          v-model="q.antivirus"
          class="!w-160px"
          clearable
          placeholder="Antivírus"
          @change="buscar"
        >
          <el-option v-for="av in ANTIVIRUS" :key="av.valor" :label="av.rotulo" :value="av.valor" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-select
          v-model="q.discoTipo"
          class="!w-190px"
          clearable
          placeholder="Tipo de disco"
          @change="buscar"
        >
          <el-option v-for="d in DISCOS" :key="d.valor" :label="d.rotulo" :value="d.valor" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-select
          v-model="q.origem"
          class="!w-170px"
          clearable
          placeholder="Origem"
          @change="buscar"
        >
          <el-option v-for="(r, v) in ORIGENS" :key="v" :label="r" :value="v" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <span class="mr-6px text-13px">Memória</span>
        <el-input-number
          v-model="q.memoriaMinGb"
          :min="0"
          class="!w-110px"
          controls-position="right"
          placeholder="de (GB)"
          @change="buscar"
        />
        <span class="mx-4px">a</span>
        <el-input-number
          v-model="q.memoriaMaxGb"
          :min="0"
          class="!w-110px"
          controls-position="right"
          placeholder="até (GB)"
          @change="buscar"
        />
      </el-form-item>
      <el-form-item>
        <el-button v-if="filtrosExtras" link type="primary" @click="limparExtras">
          <Icon class="mr-4px" icon="ep:close" /> Limpar filtros ({{ filtrosExtras }})
        </el-button>
      </el-form-item>
    </el-form>
    <div v-if="q.softwareId || q.tipo" class="mt-10px flex flex-wrap gap-6px">
      <el-tag v-if="q.tipo" closable disable-transitions @close="limparTipo"
        >Só {{ rotulo(TIPOS_ATIVO, q.tipo) }}</el-tag
      >
      <el-tag v-if="q.softwareId" closable disable-transitions @close="limparSoftware"
        >Com o software: {{ route.query.software || '#' + q.softwareId }}</el-tag
      >
    </div>
  </ContentWrap>

  <ContentWrap>
    <el-table
      v-loading="loading"
      :data="lista"
      :default-sort="{ prop: 'nome', order: 'ascending' }"
      class="cursor-pointer"
      @row-click="(r) => abrir(r.id)"
      @sort-change="ordenar"
    >
      <el-table-column label="Nome" min-width="190" prop="nome" sortable="custom">
        <template #default="{ row }">
          <Icon :icon="icone(row.tipo)" class="mr-6px align-middle" />
          <span class="font-medium">{{ row.nome }}</span>
          <div v-if="row.patrimonio" class="text-12px text-[var(--el-text-color-secondary)]">
            Patrimônio {{ row.patrimonio }}
          </div>
        </template>
      </el-table-column>
      <el-table-column label="Disco" min-width="135" prop="disco" sortable="custom">
        <template #default="{ row }">
          <template v-if="row.discoTotalMb || row.discoTipo">
            <el-tag
              v-if="row.discoTipo"
              :type="cor(DISCOS, row.discoTipo)"
              class="mr-4px"
              disable-transitions
              size="small"
              >{{ rotulo(DISCOS, row.discoTipo) }}</el-tag
            >
            <span v-if="row.discoTotalMb">{{ gb(row.discoTotalMb) }}</span>
          </template>
          <span v-else>—</span>
        </template>
      </el-table-column>
      <el-table-column
        label="Sistema"
        min-width="200"
        prop="sistema"
        show-overflow-tooltip
        sortable="custom"
      >
        <template #default="{ row }">
          {{ row.soNome || '—' }}
          <el-tag
            v-if="row.soSemSuporte"
            class="ml-4px"
            disable-transitions
            size="small"
            type="danger"
            >sem suporte</el-tag
          >
        </template>
      </el-table-column>
      <el-table-column
        label="Usuário"
        min-width="150"
        prop="usuario"
        show-overflow-tooltip
        sortable="custom"
      >
        <template #default="{ row }">{{ row.usuarioNome || row.usuarioLogin || '—' }}</template>
      </el-table-column>
      <el-table-column
        label="Unidade"
        min-width="150"
        prop="unidade"
        show-overflow-tooltip
        sortable="custom"
      >
        <template #default="{ row }">
          <template v-if="row.deptNome">{{ row.deptNome }}</template>
          <el-tooltip v-else content="Nenhum IP da máquina cai numa faixa de unidade" placement="top">
            <span class="text-[var(--el-text-color-placeholder)]">—</span>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column label="IP" prop="ip" sortable="custom" width="140">
        <template #default="{ row }">
          {{ row.ip || '—' }}
          <el-tooltip v-if="outrosIps(row).length" :content="'Outros IPs: ' + outrosIps(row).join(', ')">
            <el-tag class="ml-2px" disable-transitions size="small" type="info"
              >+{{ outrosIps(row).length }}</el-tag
            >
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column label="Memória" prop="memoria" sortable="custom" width="105">
        <template #default="{ row }">{{ gb(row.memoriaMb) }}</template>
      </el-table-column>
      <el-table-column label="Antivírus" prop="antivirus" sortable="custom" width="125">
        <template #default="{ row }">
          <el-tag
            v-if="AGENTES.includes(row.origem)"
            :type="cor(ANTIVIRUS, row.antivirus)"
            disable-transitions
            size="small"
            >{{ rotulo(ANTIVIRUS, row.antivirus) }}</el-tag
          >
          <span v-else>—</span>
        </template>
      </el-table-column>
      <el-table-column label="Último contato" prop="contato" sortable="custom" width="150">
        <template #default="{ row }">
          <span :class="row.semContato ? 'text-[var(--el-color-danger)]' : ''">{{
            quando(row.ultimoContato)
          }}</span>
        </template>
      </el-table-column>
      <el-table-column label="Situação" prop="situacao" sortable="custom" width="115">
        <template #default="{ row }">
          <el-tag :type="cor(SITUACOES_ATIVO, row.situacao)" disable-transitions size="small">{{
            rotulo(SITUACOES_ATIVO, row.situacao)
          }}</el-tag>
        </template>
      </el-table-column>
    </el-table>
    <Pagination
      v-model:limit="q.pageSize"
      v-model:page="q.pageNo"
      :total="total"
      @pagination="carregar"
    />
  </ContentWrap>

  <!-- detalhe -->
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
      <div v-if="pode" class="mb-12px">
        <el-button @click="abrirEdicao"><Icon class="mr-4px" icon="ep:edit" />Editar</el-button>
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
        <el-descriptions-item v-if="a.tipo === 'telefone' || a.ramal" label="Ramal">{{
          a.ramal || '—'
        }}</el-descriptions-item>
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
            {{ a.deptNome ? '(pela faixa de IP)' : '(nenhum IP numa faixa)' }}</span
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

  <!-- edição / cadastro -->
  <Dialog
    v-model="form.visivel"
    :title="form.novo ? 'Cadastrar ativo' : 'Editar ativo'"
    width="720px"
  >
    <el-alert
      v-if="!form.novo && !form.manual"
      :closable="false"
      class="mb-12px"
      show-icon
      title="Nome, peças, sistema e usuário vêm do agente de inventário e são atualizados por ele."
      type="info"
    />
    <el-form ref="formRef" :model="form.dados" :rules="regras" label-width="120px">
      <el-row :gutter="12">
        <template v-if="form.novo || form.manual">
          <el-col :span="12">
            <el-form-item label="Nome" prop="nome"
              ><el-input v-model="form.dados.nome" maxlength="255"
            /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="Tipo" prop="tipo">
              <el-select v-model="form.dados.tipo" class="w-full">
                <el-option
                  v-for="t in TIPOS_ATIVO"
                  :key="t.valor"
                  :label="t.rotulo"
                  :value="t.valor"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="Fabricante"
              ><el-input v-model="form.dados.fabricante" maxlength="255"
            /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="Modelo"
              ><el-input v-model="form.dados.modelo" maxlength="255"
            /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="Número de série"
              ><el-input v-model="form.dados.numeroSerie" maxlength="100"
            /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="IP"
              ><el-input v-model="form.dados.ip" maxlength="64"
            /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="MAC"
              ><el-input v-model="form.dados.mac" maxlength="17" placeholder="00:1B:4F:12:34:56"
            /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="Usuário">
              <UsuarioSelect v-model="form.dados.usuarioId" class="w-full" clearable filterable />
            </el-form-item>
          </el-col>
        </template>
        <el-col :span="12">
          <el-form-item label="Patrimônio"
            ><el-input v-model="form.dados.patrimonio" maxlength="100"
          /></el-form-item>
        </el-col>
        <el-col v-if="form.dados.tipo === 'telefone' || form.dados.ramal" :span="12">
          <el-form-item label="Ramal"
            ><el-input v-model="form.dados.ramal" maxlength="20"
          /></el-form-item>
        </el-col>
        <el-col v-if="!form.novo" :span="12">
          <el-form-item label="Situação">
            <el-select v-model="form.dados.situacao" class="w-full">
              <el-option
                v-for="s in SITUACOES_ATIVO"
                :key="s.valor"
                :label="s.rotulo"
                :value="s.valor"
              />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="Unidade">
            <el-select
              v-model="form.dados.deptId"
              :disabled="form.dados.deptAutomatico"
              class="w-full"
              clearable
              filterable
              placeholder="A da faixa de IP"
            >
              <el-option v-for="u in opcoesUnidade" :key="u.deptId" :label="u.nome" :value="u.deptId" />
            </el-select>
            <el-checkbox
              v-if="!form.novo && form.deptManual"
              v-model="form.dados.deptAutomatico"
              class="mt-4px"
              >Voltar a seguir a faixa de IP</el-checkbox
            >
          </el-form-item>
        </el-col>
        <el-col :span="24">
          <el-form-item label="Observação"
            ><el-input v-model="form.dados.observacao" :rows="3" type="textarea"
          /></el-form-item>
        </el-col>
      </el-row>
    </el-form>
    <template #footer>
      <el-button type="primary" @click="salvar">Salvar</el-button>
      <el-button @click="form.visivel = false">Cancelar</el-button>
    </template>
  </Dialog>
  <InconsistenciasInventario ref="inconsistenciasRef" @corrigido="carregar" />
</template>

<script lang="ts" setup>
import InconsistenciasInventario from './InconsistenciasInventario.vue'
import UsuarioSelect from '@/components/UsuarioSelect/index.vue'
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
import download from '@/utils/download'
import { formatDate } from '@/utils/formatTime'
import { checkPermi } from '@/utils/permission'

defineOptions({ name: 'InventarioAtivo' })
/** Origens com agente instalado (antivírus e contato só fazem sentido nelas) */
const AGENTES = ['ocs', 'glpi_agent']
const message = useMessage()
const route = useRoute()
const router = useRouter()
const pode = checkPermi(['inventario:ativo:update'])
const largura = computed(() => (window.innerWidth < 1100 ? '100%' : '62%'))
const regras = {
  nome: [{ required: true, message: 'Informe o nome', trigger: 'blur' }],
  tipo: [{ required: true, message: 'Escolha o tipo', trigger: 'change' }]
}

const loading = ref(true)
const lista = ref<Inv.Ativo[]>([])
const total = ref(0)
const contagens = ref<Record<string, number>>({})
/** Unidades de Monitoramento → Unidades e endereços; o valor é o departamento da unidade */
const unidades = ref<Inv.UnidadeAtivo[]>([])
/** No cadastro: as unidades e, se o ativo estiver hoje num setor que não é unidade, esse setor (para não sumir) */
const opcoesUnidade = computed(() => {
  const d = form.dados.deptId
  if (!d || unidades.value.some((u) => u.deptId === d)) return unidades.value
  return [{ id: 0, deptId: d, nome: `${a.value?.deptNome ?? '#' + d} (setor, não é uma unidade)`, ativa: true }, ...unidades.value]
})
const q = reactive({
  pageNo: 1,
  pageSize: 20,
  busca: '',
  tipo: undefined as string | undefined,
  situacao: undefined as string | undefined,
  deptId: undefined as number | undefined,
  alerta: '',
  softwareId: undefined as number | undefined,
  sistema: undefined as string | undefined,
  fabricante: undefined as string | undefined,
  modelo: undefined as string | undefined,
  antivirus: undefined as string | undefined,
  discoTipo: undefined as string | undefined,
  origem: undefined as string | undefined,
  memoriaMinGb: undefined as number | undefined,
  memoriaMaxGb: undefined as number | undefined,
  tag: undefined as string | undefined,
  ordem: 'nome',
  direcao: 'asc'
})
const opcoes = ref<Inv.Opcoes>({ sistemas: [], fabricantes: [], modelos: [], tags: [] })
const EXTRAS = [
  'busca',
  'situacao',
  'deptId',
  'sistema',
  'fabricante',
  'modelo',
  'antivirus',
  'discoTipo',
  'origem',
  'memoriaMinGb',
  'memoriaMaxGb',
  'tag'
] as const
const filtrosExtras = computed(
  () => EXTRAS.filter((k) => q[k] !== undefined && q[k] !== null && q[k] !== '').length
)
const limparExtras = () => {
  for (const k of EXTRAS) (q as any)[k] = undefined
  q.busca = ''
  buscar()
}
const detalhe = reactive({ visivel: false, d: undefined as Inv.Detalhe | undefined })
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
const formRef = ref()
const form = reactive({
  visivel: false,
  novo: false,
  manual: false,
  deptManual: false,
  dados: {} as any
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

const inconsistenciasRef = ref()
const outrosIps = (r: Inv.Ativo) => (r.ips || '').split(',').filter((x) => x && x !== r.ip)

const carregar = async () => {
  loading.value = true
  try {
    // os telefones têm tela própria (Inventário → Telefones); o PDF por unidade continua com eles
    const params: any = { ...q, semTelefones: true }
    for (const k of Object.keys(params)) {
      if (params[k] === '' || params[k] === null || params[k] === undefined) delete params[k]
    }
    const [r, c] = await Promise.all([
      Inv.getAtivos(params),
      Inv.getContagens({ semTelefones: true })
    ])
    lista.value = r.list
    total.value = r.total
    contagens.value = c
  } finally {
    loading.value = false
  }
}
const exportando = ref(false)
const exportarExcel = async () => {
  exportando.value = true
  try {
    download.excel(
      await Inv.exportarAtivos({ ...q, semTelefones: true }),
      `inventario-${formatDate(new Date(), 'YYYY-MM-DD')}.xlsx`
    )
  } finally {
    exportando.value = false
  }
}

const gerandoPdf = ref(false)
const exportarPdf = async () => {
  gerandoPdf.value = true
  try {
    download.pdf(
      await Inv.exportarAtivosPdf(q),
      `equipamentos-${formatDate(new Date(), 'YYYY-MM-DD')}.pdf`
    )
  } finally {
    gerandoPdf.value = false
  }
}

const buscar = () => {
  q.pageNo = 1
  carregar()
}
const ordenar = ({ prop, order }: { prop: string; order: 'ascending' | 'descending' | null }) => {
  q.ordem = order ? prop : 'nome'
  q.direcao = order === 'descending' ? 'desc' : 'asc'
  buscar()
}
const alertar = (v: string) => {
  q.alerta = v
  buscar()
}
const limparTipo = () => {
  q.tipo = undefined
  if (route.query.tipo) router.replace({ query: { ...route.query, tipo: undefined } })
  buscar()
}
const limparSoftware = () => {
  q.softwareId = undefined
  router.replace({ query: {} })
  buscar()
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
  detalhe.visivel = true
}
const trocarAba = (nome: string | number) => {
  if (nome === 'historico' && !hist.lista.length) carregarHistorico()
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

const carregarListas = async () => {}

const abrirNovo = async () => {
  form.novo = true
  form.manual = true
  form.deptManual = false
  form.dados = { nome: '', tipo: 'impressora' }
  form.visivel = true
  await carregarListas()
}
const abrirEdicao = async () => {
  const x = a.value
  form.novo = false
  form.manual = x.origem === 'manual'
  form.deptManual = !!x.deptManual
  form.dados = {
    id: x.id,
    nome: x.nome,
    tipo: x.tipo,
    fabricante: x.fabricante,
    modelo: x.modelo,
    numeroSerie: x.numeroSerie,
    ip: x.ip,
    mac: x.mac ?? '',
    ramal: x.ramal ?? '',
    usuarioId: x.usuarioId,
    patrimonio: x.patrimonio ?? '',
    situacao: x.situacao,
    deptId: x.deptId,
    deptAutomatico: false,
    observacao: x.observacao ?? ''
  }
  form.visivel = true
  if (form.manual) await carregarListas()
}
const salvar = async () => {
  await formRef.value.validate()
  let id: number
  if (form.novo) {
    id = await Inv.criarAtivo(form.dados)
    message.success('Ativo cadastrado')
  } else {
    const d = { ...form.dados }
    if (!form.manual) {
      for (const k of ['nome', 'tipo', 'fabricante', 'modelo', 'numeroSerie', 'ip', 'mac', 'usuarioId'])
        delete d[k]
    }
    if (d.deptAutomatico || d.deptId === a.value.deptId) delete d.deptId
    await Inv.atualizarAtivo(d)
    id = d.id
    message.success('Ativo atualizado')
  }
  form.visivel = false
  await carregar()
  await abrir(id)
}

const irChamado = (id: number) => router.push({ path: '/servicedesk/chamados', query: { id } })

/** Filtros vindos de outras telas (softwares, agentes); a página fica em cache, então vale também ao voltar */
const aplicarQuery = async () => {
  if (route.query.tipo === 'telefone' && !route.query.id) {
    // telefone não aparece aqui: o clique no painel vai para a tela deles
    router.replace({ path: '/inventario/telefones' })
    return
  }
  q.softwareId = route.query.softwareId ? Number(route.query.softwareId) : undefined
  if (route.query.alerta) q.alerta = String(route.query.alerta)
  // filtros vindos do painel (clique num gráfico)
  const filtros = [
    'tipo',
    'situacao',
    'origem',
    'sistema',
    'fabricante',
    'modelo',
    'antivirus',
    'discoTipo',
    'tag'
  ] as const
  if (filtros.some((k) => route.query[k])) {
    for (const k of filtros) (q as any)[k] = route.query[k] ? String(route.query[k]) : undefined
  }
  q.pageNo = 1
  await carregar()
  const id = Number(route.query.id)
  if (id) abrir(id)
}

watch(
  () => route.fullPath,
  () => {
    if (route.name === 'InventarioAtivo' && Object.keys(route.query).length) aplicarQuery()
  }
)

onMounted(async () => {
  unidades.value = await Inv.getUnidadesAtivo()
  Inv.getOpcoes().then((o) => (opcoes.value = o))
  await aplicarQuery()
})
</script>
