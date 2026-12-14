import type { Item, Movimento } from '@/api/itsm/estoque'
import type { Termo } from '@/api/itsm/termo'
import { getCabecalhoDocumento, type CabecalhoRelatorio } from '@/api/logs'
import { useAppStoreWithOut } from '@/store/modules/app'
import { useMarcaStoreWithOut } from '@/store/modules/marca'

/** Impressão pelo navegador, que também oferece "Salvar como PDF". Todo dado passa por escapar. */
const escapar = (s: unknown) =>
  String(s ?? '').replace(
    /[&<>"']/g,
    (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]!
  )

const data = (d?: string) => (d ? d.split('-').reverse().join('/') : '')

const ESTILO = `
  @page { margin: 15mm 14mm; }
  body { font: 13px/1.5 Arial, sans-serif; color: #000; margin: 0; }
  h1 { font-size: 18px; text-align: center; margin: 0 0 20px; }
  .cabecalho { display: flex; align-items: center; gap: 14px; padding-bottom: 10px; border-bottom: 2px solid #1f4e8c; margin-bottom: 22px; }
  .cabecalho img { max-height: 64px; max-width: 170px; }
  .cabecalho .orgao { font-size: 16px; font-weight: bold; }
  .cabecalho .setor { font-size: 13px; }
  .cabecalho .endereco { font-size: 11px; color: #444; }
  .numero { text-align: center; margin: -14px 0 18px; font-size: 12px; color: #333; }
  .emissao { margin-top: 28px; padding-top: 6px; border-top: 1px solid #ccc; font-size: 10px; color: #555; text-align: right; }
  table { width: 100%; border-collapse: collapse; margin: 12px 0; }
  th, td { border: 1px solid #888; padding: 5px 7px; text-align: left; vertical-align: top; }
  th { background: #eee; }
  .assinaturas { display: flex; gap: 40px; margin-top: 70px; }
  .assinaturas div { flex: 1; border-top: 1px solid #000; padding-top: 4px; text-align: center; }
  .linha { border-bottom: 1px solid #000; display: inline-block; min-width: 260px; }
  .documento { white-space: pre-wrap; font: inherit; margin: 0; }
  .carimbo { white-space: pre-wrap; margin-top: 24px; padding: 10px; border: 1px solid #888; font-size: 12px; word-break: break-all; }
  .aviso { margin-top: 24px; padding: 10px; border: 1px dashed #888; font-size: 12px; }
`

/**
 * O topo de todo documento: o "Cabeçalho dos relatórios" (Logs → Histórico do navegador, só o Administrador edita).
 * Sem ele preenchido, o nome e a logo da Identidade visual. Lido uma vez por sessão da página.
 */
let cabecalhoGuardado: Promise<CabecalhoRelatorio> | undefined
const cabecalhoHtml = async () => {
  cabecalhoGuardado ??= getCabecalhoDocumento().catch(() => {
    cabecalhoGuardado = undefined // tenta de novo na próxima impressão
    return {}
  })
  const c = await cabecalhoGuardado
  const temCabecalho = !!(c.logo || c.orgao || c.setor || c.endereco)
  const logo = temCabecalho ? c.logo : useMarcaStoreWithOut().logoUrl
  const orgao = temCabecalho ? c.orgao : useAppStoreWithOut().getTitle
  return `<div class="cabecalho">${logo ? `<img src="${escapar(logo)}" alt="">` : ''}<div>
    ${orgao ? `<div class="orgao">${escapar(orgao)}</div>` : ''}
    ${temCabecalho && c.setor ? `<div class="setor">${escapar(c.setor)}</div>` : ''}
    ${temCabecalho && c.endereco ? `<div class="endereco">${escapar(c.endereco)}</div>` : ''}
  </div></div>`
}

/** {@code titulo} vira o nome sugerido ao salvar como PDF */
export const imprimirHtml = async (corpo: string, titulo = 'Estoque GTI') => {
  const topo = await cabecalhoHtml()
  const emissao = `<div class="emissao">Emitido pelo CO-TI em ${escapar(new Date().toLocaleString('pt-BR'))}</div>`
  const quadro = document.createElement('iframe')
  // fora da tela, e não display:none: alguns navegadores imprimem em branco um quadro oculto
  quadro.style.cssText = 'position:fixed;left:-10000px;top:0;width:1000px;height:800px;border:0'
  // sandbox sem scripts: o conteúdo vem do banco; a impressão é chamada daqui
  quadro.setAttribute('sandbox', 'allow-same-origin allow-modals')
  document.body.appendChild(quadro)
  quadro.srcdoc = `<!doctype html><html><head><meta charset="utf-8"><title>${escapar(titulo)}</title><style>${ESTILO}</style></head><body>${topo}${corpo}${emissao}</body></html>`
  quadro.onload = () => {
    quadro.contentWindow?.focus()
    quadro.contentWindow?.print()
    setTimeout(() => quadro.remove(), 60000)
  }
}

export const termoHtml = (m: Movimento) => {
  const retirada = m.tipo === 'retirada'
  const quando = new Date(m.quando).toLocaleDateString('pt-BR')
  const linhas: [string, unknown][] = [
    ['Tipo', m.tipoItem],
    ['Descrição', m.item],
    ['IMEI, ICCID ou número de série', m.identificador],
    ['Linha', m.linha],
    ['Patrimônio', m.patrimonio],
    ['Quantidade', m.quantidade],
    ['Chamado', m.chamadoId ? `#${m.chamadoId}` : '']
  ]
  const texto = retirada
    ? `Declaro ter recebido o bem abaixo, de propriedade do órgão, para uso exclusivo em serviço. Comprometo-me a
       zelar por sua guarda e conservação, a comunicar de imediato à área de TI qualquer defeito, perda, furto ou roubo e a
       devolvê-lo quando solicitado ou ao deixar a função.`
    : `Declaro ter devolvido à área de TI o bem abaixo, na data indicada.`
  return `
    <h1>Termo de ${retirada ? 'responsabilidade' : 'devolução'} de equipamento</h1>
    <p>Servidor(a): <b>${escapar(m.pessoa)}</b>${m.destino ? ` &nbsp; Setor/Unidade: <b>${escapar(m.destino)}</b>` : ''}</p>
    <p>Matrícula: <span class="linha">&nbsp;</span></p>
    <p>${texto}</p>
    <table>${linhas
      .filter(([, v]) => v)
      .map(([r, v]) => `<tr><th>${escapar(r)}</th><td>${escapar(v)}</td></tr>`)
      .join('')}</table>
    ${m.motivo ? `<p>Observação: ${escapar(m.motivo)}</p>` : ''}
    <p>Data: ${escapar(quando)}</p>
    <div class="assinaturas">
      <div>${escapar(m.pessoa)}</div>
      <div>Responsável pela entrega${m.registradoPor ? `: ${escapar(m.registradoPor)}` : ''}</div>
    </div>`
}

const SITUACAO: Record<string, string> = {
  disponivel: 'Disponível',
  em_uso: 'Em uso',
  manutencao: 'Em manutenção',
  baixado: 'Baixado'
}

export const relatorioHtml = (itens: Item[]) => `
  <h1>Estoque GTI</h1>
  <p>${escapar(new Date().toLocaleString('pt-BR'))} · ${itens.length} itens</p>
  <table>
    <tr><th>Tipo</th><th>Descrição</th><th>Identificação</th><th>Condição</th><th>Situação</th><th>Saldo</th><th>Com quem está</th><th>Garantia</th></tr>
    ${itens
      .map(
        (i) => `<tr><td>${escapar(i.tipo)}</td><td>${escapar(i.descricao)}</td>
          <td>${escapar([i.identificador, i.linha, i.patrimonio].filter(Boolean).join(' · '))}</td>
          <td>${i.condicao === 'novo' ? 'Novo' : 'Usado'}</td><td>${escapar(SITUACAO[i.situacao || ''])}</td>
          <td>${i.controle === 'quantidade' ? escapar(i.quantidade) : ''}</td>
          <td>${escapar([i.responsavel, i.destino].filter(Boolean).join(' · '))}</td><td>${escapar(data(i.garantiaAte))}</td></tr>`
      )
      .join('')}
  </table>`

/** O termo digital: o texto exato guardado e, se assinado, o registro da assinatura com o código de verificação. */
export const termoDigitalHtml = (t: Termo) => {
  const rodape =
    t.situacao === 'assinado' && t.carimbo
      ? `<div class="carimbo">${escapar(t.carimbo)}</div>`
      : t.situacao === 'pendente'
        ? `<div class="aviso">Aguardando a assinatura de ${escapar(t.pessoa)} no portal do CO-TI.</div>`
        : `<div class="aviso">Termo cancelado${t.encerramento ? `: ${escapar(t.encerramento)}` : ''}.</div>`
  const encerrado =
    t.situacao === 'assinado' && t.encerramento
      ? `<div class="aviso">${escapar(t.encerramento)}.</div>`
      : ''
  // o texto guardado é o que foi assinado: as duas primeiras linhas (título e número) só ganham destaque, nada muda
  const [titulo = '', numero = '', ...resto] = (t.documento ?? '').split('\n')
  const corpo = resto.join('\n').replace(/^\n+/, '')
  return `<h1>${escapar(titulo)}</h1><div class="numero">${escapar(numero)}</div>
    <pre class="documento">${escapar(corpo)}</pre>${rodape}${encerrado}`
}

/** Imprime (ou salva em PDF) o termo digital, com o nome do arquivo já sugerido */
export const imprimirTermo = (t: Termo) =>
  imprimirHtml(termoDigitalHtml(t), `Termo ${t.id} - ${t.pessoa}`)
