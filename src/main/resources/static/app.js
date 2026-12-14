import { initialState, demoState, brl, usd, percent, today, displayDate, moneyInput, balance, buckets, drawdown, used, addMovement, validateState } from './model.mjs';
import { readState, saveState, backup, parseBackup, STORAGE_KEY } from './storage.mjs';
import { fetchQuotes, usableQuote } from './market.mjs';
import { detectBackend } from './backend.mjs';

const $ = selector => document.querySelector(selector);
const escape = value => String(value ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const paths = {
  home: '<path d="m3 10 9-7 9 7v10a1 1 0 0 1-1 1h-5v-8H9v8H4a1 1 0 0 1-1-1Z"/>',
  bucket: '<path d="M4 8h16l-2 13H6L4 8Z"/><path d="M8 8V6a4 4 0 0 1 8 0v2M3 8h18"/>',
  list: '<path d="M8 5h13M8 12h13M8 19h13M3 5h.01M3 12h.01M3 19h.01"/>',
  wallet: '<path d="M20 8V5H5a2 2 0 0 1 0-4h13v4M3 3v16a2 2 0 0 0 2 2h15V8H5a2 2 0 0 1-2-2m17 7h-5v4h5"/>',
  settings: '<path d="M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8Zm-2-5h4l1 3 3 1 3 2v4l-3 1-1 3-2 4h-4l-1-3-3-1-4-2v-4l3-1 1-3Z"/>',
  eye: '<path d="M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12Z"/><circle cx="12" cy="12" r="3"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  down: '<path d="M12 3v17m-6-6 6 6 6-6"/>',
  up: '<path d="M12 21V4m-6 6 6-6 6 6"/>',
  shield: '<path d="m12 3 8 3v6c0 5-8 9-8 9s-8-4-8-9V6l8-3Z"/><path d="m8 12 3 3 5-6"/>',
  arrow: '<path d="M5 12h14m-5-5 5 5-5 5"/>',
  download: '<path d="M12 3v12m-5-5 5 5 5-5M4 16v5h16v-5"/>',
  upload: '<path d="M12 16V4m-5 5 5-5 5 5M4 16v5h16v-5"/>',
  phone: '<rect x="6" y="2" width="12" height="20" rx="3"/><path d="M10 18h4"/>',
  target: '<circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="5"/><circle cx="12" cy="12" r="1"/>',
  trash: '<path d="M3 6h18M9 6V3h6v3M5 6l1 15h12l1-15M10 10v7M14 10v7"/>',
  refresh: '<path d="M20 8a8 8 0 1 0 0 8M20 3v5h-5"/>',
};
const icon = name => `<svg viewBox="0 0 24 24" aria-hidden="true">${paths[name] || paths.bucket}</svg>`;
const routes = [ ['painel', 'Painel', 'home'], ['baldes', 'Colchão e baldes', 'bucket'], ['movimentos', 'Movimentações', 'list'], ['portfolio', 'Portfólio', 'wallet'], ['ajustes', 'Ajustes', 'settings'] ];
const fmtInput = cents => cents == null ? '' : new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(cents / 100);
const privateValue = text => `<span class="private">${escape(text)}</span>`;
let state, originalRaw = null, storageBlocked = false, demo = false, realState;
try { state = readState(localStorage); } catch {
  state = initialState(); storageBlocked = true;
  try { originalRaw = localStorage.getItem(STORAGE_KEY); } catch { /* Storage itself is disabled. */ }
  $('#storage-alert').hidden = false;
  $('#storage-alert').textContent = 'Não foi possível abrir o armazenamento. Seus dados existentes não serão sobrescritos. Em Ajustes, baixe o original ou tente novamente após liberar o armazenamento.';
}
let liveQuote = null, marketError = '', loadingQuote = false, hideValues = false, toastTimer;
let portfolio = null, preview = null, analysis = null, portfolioBusy = false;
const localHost = ['localhost', '127.0.0.1', '[::1]'].includes(location.hostname);
let backendAvailable = false;
function quote() { return state.quoteMode === 'manual' ? state.manualQuote : usableQuote(liveQuote); }
function view() { return routes.some(r => r[0] === location.hash.slice(1)) ? location.hash.slice(1) : 'baldes'; }
function notify(message) { const el = $('#toast'); el.textContent = message; el.hidden = false; clearTimeout(toastTimer); toastTimer = setTimeout(() => { el.hidden = true; }, 5000); }
function commit(next) {
  if (demo) state = validateState(next);
  else {
    if (storageBlocked) throw new Error('Armazenamento bloqueado. Exporte o original em Ajustes antes de continuar.');
    try { state = saveState(localStorage, next); } catch (error) {
      if (error.name === 'QuotaExceededError' || error.name === 'SecurityError') throw new Error('Não foi possível salvar. Nenhum valor mudou. Exporte um backup e libere o armazenamento do navegador.');
      throw error;
    }
  }
  render();
}
function heading(eyebrow, title, description = '', actions = '') {
  return `<div class="page-heading"><div><span class="eyebrow">${eyebrow}</span><h1>${title}</h1>${description ? `<p>${description}</p>` : ''}</div><div class="heading-actions">${actions}</div></div>`;
}
function button(action, label, primary = false, glyph = '', attrs = '') { return `<button ${attrs.includes('type=') ? '' : 'type="button"'} class="button${primary ? ' primary' : ''}" data-action="${action}" ${attrs}>${glyph ? icon(glyph) : ''}${label}</button>`; }
function demoCta() { return demo ? '' : `<div class="demo-cta"><div><h3>Quer conhecer antes de começar?</h3><p>Explore um plano de exemplo. Seus dados continuam separados.</p></div>${button('demo', 'Explorar exemplo', false, 'arrow')}</div>`; }
function render() {
  const current = view(), q = quote();
  const nav = routes.map(([id, label, glyph]) => `<a class="nav-item${id === current ? ' active' : ''}" href="#${id}" ${id === current ? 'aria-current="page"' : ''}>${icon(glyph)}<span>${label}</span></a>`).join('');
  $('#desktop-nav').innerHTML = nav;
  $('#mobile-nav').innerHTML = routes.map(([id, label, glyph]) => `<a class="${id === current ? 'active' : ''}" href="#${id}" ${id === current ? 'aria-current="page"' : ''}>${icon(glyph)}<span>${id === 'baldes' ? 'Baldes' : id === 'movimentos' ? 'Histórico' : label}</span></a>`).join('');
  $('#page-title').textContent = routes.find(r => r[0] === current)[1];
  document.title = `Bitfolio · ${$('#page-title').textContent}`;
  $('#top-price').textContent = q ? brl(q.brlCents) : 'Sem cotação';
  $('#top-price').classList.add('private');
  $('#quote-dot').className = `dot ${q ? state.quoteMode === 'manual' ? 'manual' : 'live' : ''}`;
  $('#privacy-toggle').innerHTML = icon('eye');
  $('#privacy-toggle').setAttribute('aria-pressed', String(hideValues));
  $('#install-icon').innerHTML = icon('phone');
  $('#demo-banner').hidden = !demo;
  $('#main').innerHTML = ({ baldes: renderBuckets, painel: renderHome, movimentos: renderHistory, ajustes: renderSettings, portfolio: renderPortfolio })[current]();
  for (const el of document.querySelectorAll('[data-fill]')) el.style.width = `${Math.max(0, Math.min(100, Number(el.dataset.fill)))}%`;
  document.body.classList.toggle('mask-values', hideValues);
}
function renderBuckets() {
  const q = quote(), plan = state.plan;
  const items = buckets(state, q?.usdCents), hit = items.filter(b => b.reached && b.remaining > 0).length;
  const drop = drawdown(plan.athUsdCents, q?.usdCents), cash = balance(state);
  let status;
  if (drop === null) status = `<div class="notice info">${icon('target')}<div><strong>${plan.athUsdCents ? 'Aguardando uma cotação válida.' : 'Seu plano começa pela máxima de referência.'}</strong><p>${plan.athUsdCents ? 'Atualize o preço ou informe uma cotação manual para comparar os níveis.' : 'Defina o ATH em dólares para acompanhar os gatilhos de cada balde.'}</p></div></div>`;
  else status = `<div class="notice">${icon('bucket')}<div><strong>${hit ? `${hit} ${hit === 1 ? 'balde com gatilho atingido' : 'baldes com gatilho atingido'}.` : 'Nenhum novo balde com gatilho atingido.'}</strong><p>${cash === 0 ? 'Seu colchão está sem saldo. Registre a reserva antes de usar um balde.' : 'O gatilho indica um nível do seu plano. Confira a liquidez antes de decidir usar.'}</p></div></div>`;
  const source = demo ? 'Exemplo fictício' : state.quoteMode === 'manual' ? 'Cotação manual' : q ? 'Coinbase · consultada' : loadingQuote ? 'Consultando Coinbase…' : 'Cotação indisponível';
  return heading('PLANEJAMENTO / BEAR', 'Colchão de liquidez', 'Dinheiro reservado. Compras no seu ritmo.', button('export', '<span class="desktop-text">Exportar </span>backup', false, 'download')) + `
    <section class="hero" aria-labelledby="hero-title"><div class="hero-top"><div class="hero-main"><span id="hero-title" class="eyebrow">Queda desde a máxima</span><div class="hero-value ${drop === null ? 'empty' : ''}">${drop === null ? 'Vamos planejar?' : privateValue('−' + percent(drop))}</div><p class="hero-description">${q ? `Bitcoin a <strong>${privateValue(usd(q.usdCents))}</strong>` : 'Preço de mercado ainda não disponível'}${plan.athUsdCents ? ` · máxima ${privateValue(usd(plan.athUsdCents))}` : ''}</p><p class="ath-detail">${plan.athDate ? `ATH informado por você · ${displayDate(plan.athDate)}` : 'A máxima de referência é configurável em dólares.'}</p><div class="price-status"><span class="dot ${q ? state.quoteMode === 'manual' ? 'manual' : 'live' : ''}"></span>${source}${q ? ' · ' + new Intl.DateTimeFormat('pt-BR', { timeZone: 'America/Sao_Paulo', hour: '2-digit', minute: '2-digit' }).format(new Date(q.at)) + ' Brasília' : ''} ${!demo ? `<button class="small-link" data-action="quote">Ajustar</button>` : ''}</div></div><div class="hero-reserve"><span class="eyebrow">Seu colchão</span><div class="reserve-value">${privateValue(brl(cash))}</div><div class="reserve-controls">${button('move', 'Movimentar', false, 'plus')}${button('plan', 'Ajustar')}</div></div></div><div class="drawdown-meter" aria-label="Queda de ${drop == null ? 'valor indisponível' : percent(drop)}"><div class="meter-track"><div class="meter-fill" data-fill="${drop ?? 0}"></div></div><div class="meter-labels"><span>ATH</span><span>−20%</span><span>−40%</span><span>−60%</span><span>−80%</span><span>−100%</span></div></div></section>
    ${marketError && state.quoteMode === 'live' ? `<div class="notice error"><div><strong>Não foi possível atualizar a cotação.</strong><p>${escape(marketError)} Nenhum preço fictício foi usado.</p></div></div>` : ''}${status}
    <div class="content-grid"><section class="panel"><div class="section-heading"><div><h2>Seus baldes</h2><p>${privateValue(brl(plan.bucketCents))} por balde · níveis em relação ao ATH</p></div>${button('plan', 'Editar plano')}</div><div class="bucket-grid">${items.map((b, i) => {
      const complete = b.remaining === 0, label = complete ? 'Usado' : b.reached ? 'Gatilho atingido' : 'Aguardar';
      return `<article class="bucket-card ${complete ? 'complete' : b.reached ? 'reached' : ''}"><div class="bucket-top"><div class="bucket-title">${icon('bucket')}Balde ${String(i + 1).padStart(2, '0')}</div><span class="badge ${complete ? 'green' : b.reached ? 'amber' : ''}">${label}</span></div><div><div class="bucket-amount">−${b.threshold}%</div><div class="bucket-target">${b.target ? `BTC a ${privateValue(usd(b.target))}` : 'Defina o ATH de referência'}</div></div><div class="bucket-progress"><span data-fill="${b.spent / plan.bucketCents * 100}"></span></div><div class="bucket-spent"><span>Usado ${privateValue(brl(b.spent))}</span><span>Resta ${privateValue(brl(b.remaining))}</span></div>${button('use', complete ? 'Balde concluído' : 'Registrar uso', false, '', `data-threshold="${b.threshold}" ${complete || cash === 0 ? 'disabled' : ''}`)}</article>`;
    }).join('')}</div></section><aside class="side-panels"><section class="panel"><div class="panel-icon">${icon('wallet')}</div><h3>Liquidez com propósito</h3><p class="aside-copy">O colchão é a reserva deste plano. Cada uso de balde desconta desse saldo.</p><div class="mini-stats"><div><span>Planejado nos baldes</span><strong>${privateValue(brl(plan.bucketCents * plan.thresholds.length))}</strong></div><div><span>Já usado</span><strong>${privateValue(brl(state.movements.filter(m => m.kind === 'bucket').reduce((s, m) => s + m.amountCents, 0)))}</strong></div><div><span>Disponível agora</span><strong>${privateValue(brl(cash))}</strong></div></div>${button('move', 'Adicionar à reserva', true, 'plus', 'class-extra=""')}</section><section class="panel"><div class="panel-icon">${icon('shield')}</div><h3>Um plano, sem pressa.</h3><p class="aside-copy">Você pode usar um balde aos poucos e registrar usos fora de ordem.</p><div class="mini-rule"><strong>HODL separado.</strong><br>Movimentar a reserva não vende Bitcoin nem altera suas carteiras.</div><div class="mini-rule">O registro do uso não cadastra automaticamente uma compra de BTC.</div></section></aside></div>${state.movements.length === 0 ? demoCta() : ''}`;
}
function renderHome() {
  const items = buckets(state, quote()?.usdCents);
  return heading('SEU ESPAÇO', 'Clareza para o próximo passo.', 'Acompanhe sua reserva e mantenha o plano por perto.', button('move', 'Movimentar', true, 'plus')) + `<div class="stats-grid"><section class="panel stat"><span class="eyebrow">Colchão disponível</span><div class="stat-value">${privateValue(brl(balance(state)))}</div><p>Reserva registrada neste navegador</p></section><section class="panel stat"><span class="eyebrow">Gatilhos atingidos</span><div class="stat-value">${items.filter(i => i.reached && i.remaining > 0).length}<span class="muted"> / ${items.length}</span></div><p>${quote() && state.plan.athUsdCents ? 'Comparação com a máxima informada' : 'Configure ATH e cotação para acompanhar'}</p></section><section class="panel stat"><span class="eyebrow">Tamanho de cada balde</span><div class="stat-value">${privateValue(brl(state.plan.bucketCents))}</div><p>Você pode ajustar o valor e os níveis</p></section></div><div class="content-grid"><section class="panel"><h2>Seu plano em três passos</h2><ol class="step-list"><li><span class="step-number">1</span><div><strong>Defina sua referência</strong><p>Informe a máxima do BTC em dólares e escolha seus níveis de queda.</p></div></li><li><span class="step-number">2</span><div><strong>Organize a liquidez</strong><p>Registre o dinheiro reservado. Ele fica separado do saldo em Bitcoin.</p></div></li><li><span class="step-number">3</span><div><strong>Acompanhe e registre</strong><p>Um gatilho atingido é um ponto de atenção do seu plano. Você decide quando usar.</p></div></li></ol><div class="inline-actions section-heading no-margin">${button('go-buckets', 'Ver meus baldes', true, 'arrow')}</div></section><section class="panel"><div class="panel-icon">${icon('phone')}</div><h3>Bitfolio, sempre por perto.</h3><p class="aside-copy">Use no navegador ou adicione à tela inicial do iPhone. O planejamento funciona offline depois da primeira abertura.</p><br>${button('install', 'Como instalar', false, 'phone')}<p class="aside-copy">Os dados são locais a cada navegador. Para levar o plano a outro dispositivo, use o backup JSON.</p></section></div>${demoCta()}`;
}
function renderHistory() {
  const labels = { deposit: 'Adição à reserva', withdraw: 'Retirada da reserva', bucket: 'Uso de balde' };
  return heading('SEU PLANEJAMENTO', 'Movimentações', 'O histórico do colchão, sem confundir reserva com aportes em BTC.', button('move', 'Movimentar', true, 'plus')) + `<section class="panel">${state.movements.length ? `<div class="table-wrap"><table><thead><tr><th>Data</th><th>Movimentação</th><th>Valor</th><th>Ação</th></tr></thead><tbody>${[...state.movements].reverse().map(m => `<tr><td>${displayDate(m.date)}</td><td><strong>${labels[m.kind]}${m.bucket ? ` · −${m.bucket}%` : ''}</strong><small>${escape(m.note)}</small></td><td class="${m.kind === 'deposit' ? 'positive' : 'negative'}">${privateValue((m.kind === 'deposit' ? '+ ' : '− ') + brl(m.amountCents))}</td><td><button class="icon-button" data-action="remove" data-id="${escape(m.id)}" aria-label="Excluir ${labels[m.kind]} de ${displayDate(m.date)}">${icon('trash')}</button></td></tr>`).join('')}</tbody></table></div>` : `<div class="empty-state"><div class="panel-icon">${icon('list')}</div><h2>Seu histórico começa aqui.</h2><p>Registre a primeira adição ao colchão para começar a organizar seus baldes.</p>${button('move', 'Adicionar à reserva', true, 'plus')}</div>`}</section><div class="notice info"><div><strong>Este é o histórico da reserva.</strong><p>As compras e vendas de Bitcoin do portfólio têm um cadastro separado. Nenhuma movimentação aqui executa uma ordem.</p></div></div>`;
}
function renderSettings() {
  return heading('DO SEU JEITO', 'Ajustes', 'Seu plano, suas referências e uma cópia sempre com você.') + `<div class="settings-grid"><section class="panel"><div class="panel-icon">${icon('bucket')}</div><h2>Plano de baldes</h2><p>Valor por balde: ${privateValue(brl(state.plan.bucketCents))}<br>Níveis: ${state.plan.thresholds.map(t => '−' + t + '%').join(' · ')}<br>ATH: ${state.plan.athUsdCents ? privateValue(usd(state.plan.athUsdCents)) : 'Não informado'}</p>${button('plan', 'Editar plano')}</section><section class="panel"><div class="panel-icon">${icon('refresh')}</div><h2>Cotação do Bitcoin</h2><p>Preço atual em BRL e USD via API pública Coinbase, consultado a cada minuto com o app aberto. Você também pode fixar uma cotação manual para simular.</p><p>A cotação atual não é usada para estimar o que você pagou em compras antigas.</p>${button('quote', 'Ver e ajustar cotação')}</section><section class="panel"><div class="panel-icon">${icon('download')}</div><h2>Backup do planejamento</h2><p>Exporte o colchão, o histórico e as configurações em JSON. O arquivo tem informações financeiras e deve ser guardado com cuidado. A restauração substitui o plano após sua confirmação.</p><div class="inline-actions">${button('export', 'Exportar JSON', true, 'download', storageBlocked ? 'disabled' : '')}${button('import-backup', 'Restaurar JSON', false, 'upload', demo ? 'disabled' : '')}${originalRaw ? button('export-original', 'Baixar original com erro') : ''}</div><p>Não inclui extratos importados no backend, carteiras, xpubs ou seeds.</p></section><section class="panel"><div class="panel-icon">${icon('shield')}</div><h2>Privado neste navegador</h2><p>Os dados do planejamento ficam no armazenamento local deste dispositivo. A API de preço recebe apenas consultas de cotação, sem seus valores ou movimentações.</p><p>Não há sincronização, senha, envio de e-mail ou alertas em segundo plano nesta edição.</p>${button('install', 'Adicionar à tela inicial', false, 'phone')}${button('reset', 'Apagar planejamento local', false, 'trash', demo ? 'disabled' : '')}</section></div>${demoCta()}`;
}

// Desktop integration uses only the existing same-origin, loopback-restricted API.
// Public static deployments never connect to a private backend on another address.
async function api(path, options = {}) {
  if (!localHost || demo) throw new Error('Importação disponível somente no servidor local, fora do modo de exemplo.');
  const headers = { 'X-Portfolio-Request': '1', ...options.headers };
  const response = await fetch(new URL('./api/' + path, location.href.split('#')[0]), { ...options, headers, cache: 'no-store', signal: AbortSignal.timeout(15000) });
  const json = await response.json();
  if (!response.ok) throw new Error(json.mensagem || 'Não foi possível concluir a operação.');
  return json;
}
function renderPortfolio() {
  const s = analysis?.resumo;
  return heading('PRIMEIRA INTEGRAÇÃO', 'Portfólio local', 'Importe um extrato com prévia antes de confirmar.') + `<div class="notice info no-margin"><div><strong>Portfólio e colchão têm armazenamentos separados nesta edição.</strong><p>O portfólio importado fica na memória do servidor até ele reiniciar. O backup JSON desta tela de planejamento não inclui esse extrato.</p></div></div><br><section class="panel">${!backendAvailable || demo ? `<div class="empty-state"><div class="panel-icon">${icon('wallet')}</div><h2>${demo ? 'Explore o planejamento de exemplo.' : 'Conecte pelo computador local.'}</h2><p>A importação de extratos funciona quando o Bitfolio é aberto pelo Spring Boot em localhost. A edição web mantém o planejamento no dispositivo.</p><p>Cadastro manual e leitura de carteiras serão integrados nas próximas etapas do projeto.</p></div>` : !portfolio ? `<h2>Comece por um extrato</h2><p class="aside-copy">CSV do Mercado Bitcoin, até 1 MiB por arquivo. As taxas legadas são estimadas em 0,5% e aparecem na prévia.</p><br><form id="create-portfolio"><label>Nome do portfólio<input name="name" required maxlength="80" placeholder="Ex.: Principal" autocomplete="off"></label><div class="form-error" hidden role="alert"></div><div>${button('submit', 'Criar portfólio local', true, 'plus', 'type="submit"')}</div></form>` : `<div class="section-heading"><div><h2>${escape(portfolio.nome)}</h2><p>Dados em memória · não são salvos no backup do planejamento</p></div><span class="badge">LOCAL</span></div>${s ? `<div class="stats-grid"><div class="stat"><span class="eyebrow">Bitcoin</span><div class="stat-value">${privateValue(new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 8 }).format(s.totalBTC))}</div><p>BTC · posição do extrato</p></div><div class="stat"><span class="eyebrow">Investido</span><div class="stat-value">${privateValue(brl(Math.round(s.investimentoTotal * 100)))}</div><p>Inclui taxas estimadas do parser</p></div><div class="stat"><span class="eyebrow">Avaliação</span><div class="stat-value">${s.avaliacaoDisponivel ? privateValue(brl(Math.round(s.valorAtual * 100))) : '—'}</div><p>${s.avaliacaoDisponivel ? escape(analysis.cotacao?.fonte || '') : 'Cotação indisponível, sem substituição por zero'}</p></div></div><p class="compact-notice">O resumo legado ainda não separa custo remanescente e resultado realizado após vendas. Esses cálculos seguem na issue #6.</p>` : ''}<form id="preview-files"><div class="file-drop"><label>Escolha de um a três arquivos CSV<input name="files" type="file" accept=".csv,text/csv" required multiple></label><small>UTF-8 · colunas data, categoria, moeda, quantidade, saldo</small></div><div class="form-error" hidden role="alert"></div><div>${button('submit', portfolioBusy ? 'Aguarde…' : 'Preparar prévia', true, 'upload', `type="submit" ${portfolioBusy ? 'disabled' : ''}`)}</div></form>${preview ? `<div class="import-summary"><h3>Confira antes de importar</h3><p>${preview.transacoes.length} lançamentos encontrados. A prévia expira em dez minutos.</p>${preview.avisos.map(a => `<p>${escape(a)}</p>`).join('')}<div class="table-wrap"><table><thead><tr><th>Data</th><th>Tipo</th><th>BTC</th><th>BRL</th></tr></thead><tbody>${preview.transacoes.slice(0, 20).map(t => `<tr><td>${escape(t.data)}</td><td>${escape(t.tipo)}</td><td>${privateValue(t.quantidadeBTC)}</td><td>${privateValue(brl(Math.round(t.valorBRL * 100)))}</td></tr>`).join('')}</tbody></table></div>${preview.transacoes.length > 20 ? '<p>Exibindo os primeiros 20 lançamentos.</p>' : ''}<br><div class="inline-actions">${button('confirm-preview', 'Confirmar importação', true, '', portfolioBusy ? 'disabled' : '')}${button('discard-preview', 'Descartar prévia', false, '', portfolioBusy ? 'disabled' : '')}</div></div>` : ''}`}</section>`;
}
function openModal(title, content) { $('#modal-title').textContent = title; $('#modal-content').innerHTML = content; if (!$('#modal').open) $('#modal').showModal(); }
function closeModal() { $('#modal').close(); }
const errorBox = '<div class="form-error" hidden role="alert"></div>';
const formActions = label => `<div class="form-actions">${button('close-modal', 'Cancelar')}${button('submit', label, true, '', 'type="submit"')}</div>`;
function planModal() {
  openModal('Ajustar seu plano', `<form id="plan-form"><p class="form-help">Os níveis usam o ATH em dólares. Alterar a referência atualiza os gatilhos, sem alterar o histórico de uso.</p><div class="form-grid"><label>Valor por balde · R$<input name="amount" inputmode="decimal" value="${fmtInput(state.plan.bucketCents)}" required></label><label>ATH de referência · US$/BTC<input name="ath" inputmode="decimal" value="${fmtInput(state.plan.athUsdCents)}" placeholder="Ex.: 120.000,00" required></label></div><label>Data da máxima<input name="date" type="date" value="${state.plan.athDate || today()}" max="${today()}" required></label><label>Níveis de queda · %<input name="thresholds" value="${state.plan.thresholds.join(', ')}" required><small>De 1 a 95%, em ordem crescente. Ex.: 20, 30, 40, 50, 60, 70, 80.</small></label>${errorBox}${formActions('Salvar plano')}</form>`);
}
function moveModal() {
  openModal('Movimentar o colchão', `<form id="move-form"><p class="form-help">Disponível: ${brl(balance(state))}. Este registro controla a reserva do plano e não compra ou vende Bitcoin.</p><label>Movimentação<select name="kind"><option value="deposit">Adicionar à reserva</option><option value="withdraw">Retirar da reserva</option></select></label><div class="form-grid"><label>Valor · R$<input name="amount" inputmode="decimal" placeholder="4.000,00" required></label><label>Data<input name="date" type="date" value="${today()}" max="${today()}" required></label></div><label>Observação (opcional)<input name="note" maxlength="160" placeholder="Ex.: Reserva de dezembro"></label>${errorBox}${formActions('Salvar movimentação')}</form>`);
}
function useModal(threshold) {
  const b = buckets(state, quote()?.usdCents).find(b => b.threshold === threshold);
  if (!b || b.remaining === 0 || balance(state) === 0) return;
  openModal(`Registrar uso · balde −${threshold}%`, `<form id="use-form"><input name="threshold" type="hidden" value="${threshold}"><p class="form-help">Resta ${brl(b.remaining)} neste balde. Colchão disponível: ${brl(balance(state))}. O uso desconta da reserva; cadastre a compra de BTC separadamente.</p>${!b.reached ? '<p class="compact-notice">Este gatilho ainda não foi atingido ou não há cotação válida. Você pode registrar um uso anterior ou fora da ordem do plano.</p><label class="check-label"><input name="acknowledge" type="checkbox" required>Entendi e quero registrar este uso.</label>' : ''}<div class="form-grid"><label>Valor usado · R$<input name="amount" inputmode="decimal" value="${fmtInput(Math.min(b.remaining, balance(state)))}" required></label><label>Data<input name="date" type="date" value="${today()}" max="${today()}" required></label></div><label>Observação (opcional)<input name="note" maxlength="160" placeholder="Ex.: Primeira parte deste balde"></label>${errorBox}${formActions('Registrar uso')}</form>`);
}
function quoteModal() {
  const q = quote();
  openModal('Cotação do Bitcoin', `<form id="quote-form"><p class="form-help">${loadingQuote ? 'Consultando Coinbase…' : marketError ? escape(marketError) : state.quoteMode === 'live' ? 'Modo automático · API pública Coinbase, sem chave de acesso.' : 'Modo manual · preço definido por você.'}</p>${q ? `<p class="compact-notice">${brl(q.brlCents)} / BTC · ${usd(q.usdCents)} / BTC<br>Consulta ou ajuste: ${new Intl.DateTimeFormat('pt-BR', { timeZone: 'America/Sao_Paulo', dateStyle: 'short', timeStyle: 'short' }).format(new Date(q.at))} Brasília.<br>O provedor spot não informa o horário efetivo do preço.</p>` : ''}<div class="form-grid"><label>Preço manual · US$/BTC<input name="usd" inputmode="decimal" value="${fmtInput(q?.usdCents)}" required></label><label>Preço manual · R$/BTC<input name="brl" inputmode="decimal" value="${fmtInput(q?.brlCents)}" required></label></div><p class="form-help">Um preço manual fica fixo até você voltar ao automático. Sem uso para custo de compras históricas.</p>${errorBox}<div class="form-actions">${button('live-quote', 'Usar automático', false, 'refresh', demo ? 'disabled' : '')}${button('submit', 'Fixar preço manual', true, '', 'type="submit"')}</div></form>`);
}
function downloadText(text, name) {
  const url = URL.createObjectURL(new Blob([text], { type: 'application/json;charset=utf-8' }));
  const link = document.createElement('a'); link.href = url; link.download = name; document.body.append(link); link.click(); link.remove(); setTimeout(() => URL.revokeObjectURL(url), 60_000);
}
async function updateMarket() {
  if (loadingQuote || demo || state.quoteMode !== 'live') return;
  loadingQuote = true; render();
  try { liveQuote = await fetchQuotes(); marketError = ''; }
  catch { marketError = 'A API pode estar sem conexão ou ter limitado as consultas. Use o ajuste manual enquanto isso.'; }
  finally { loadingQuote = false; render(); }
}
const actions = {
  'close-modal': closeModal,
  plan: planModal,
  move: moveModal,
  quote: quoteModal,
  use: el => useModal(Number(el.dataset.threshold)),
  privacy: () => { hideValues = !hideValues; render(); },
  'go-buckets': () => { location.hash = 'baldes'; },
  install: () => openModal('Bitfolio no seu iPhone', `<p class="form-help">No Safari, abra o endereço HTTPS publicado do Bitfolio. Toque em <strong>Compartilhar → Adicionar à Tela de Início → Adicionar</strong>. O ícone abre o app em uma janela própria.</p><br><p class="compact-notice">A interface está pronta para hospedagem estática HTTPS. Esta execução no computador (localhost) não é acessível pelo iPhone. O backend de extratos continua restrito ao computador.</p><br><p class="form-help">Depois da primeira abertura, o planejamento funciona offline. Preços automáticos exigem internet. Os dados não sincronizam entre dispositivos: exporte e restaure o JSON.</p><br>${button('close-modal', 'Entendi', true)}`),
  demo: () => { if (demo) return; realState = state; state = demoState(); demo = true; render(); notify('Exemplo aberto. Seus dados permanecem separados.'); },
  'leave-demo': () => { state = realState; demo = false; render(); updateMarket(); },
  'live-quote': () => { const next = structuredClone(state); next.quoteMode = 'live'; commit(next); closeModal(); updateMarket(); },
  export: () => { if (storageBlocked && !demo) throw new Error('Use “Baixar original com erro” em Ajustes.'); downloadText(backup(state), `bitfolio-${demo ? 'exemplo-' : ''}${today()}.json`); notify('Backup preparado para download.'); },
  'export-original': () => downloadText(originalRaw, `bitfolio-original-${today()}.json`),
  'import-backup': () => { if (!demo) $('#backup-file').click(); },
  remove: el => {
    const movement = state.movements.find(m => m.id === el.dataset.id); if (!movement) return;
    openModal('Excluir esta movimentação?', `<p class="form-help">${brl(movement.amountCents)} de ${displayDate(movement.date)}. Excluir um uso devolve o valor à reserva; excluir uma adição só é permitido se o saldo final continuar positivo.</p><br>${errorBox}<div class="form-actions">${button('close-modal', 'Cancelar')}${button('confirm-remove', 'Excluir movimentação', false, 'trash', `data-id="${escape(movement.id)}"`)}</div>`);
  },
  'confirm-remove': el => { const next = structuredClone(state); next.movements = next.movements.filter(m => m.id !== el.dataset.id); if (balance(next) < 0) throw new Error('Essa exclusão deixaria o colchão negativo. Revise primeiro os usos e retiradas.'); commit(next); closeModal(); notify('Movimentação excluída.'); },
  reset: () => openModal('Apagar o planejamento?', `<p class="form-help">Isso apaga apenas o colchão, seus movimentos e os ajustes deste navegador. Exporte um backup antes de continuar. Extratos no servidor não são alterados.</p><br>${errorBox}<div class="form-actions">${button('close-modal', 'Cancelar')}${button('confirm-reset', 'Apagar planejamento', false, 'trash')}</div>`),
  'confirm-reset': () => { localStorage.removeItem(STORAGE_KEY); storageBlocked = false; originalRaw = null; state = initialState(); $('#storage-alert').hidden = true; closeModal(); render(); updateMarket(); notify('Planejamento local apagado.'); },
  'discard-preview': () => { preview = null; render(); },
  'confirm-preview': async () => {
    if (!preview || portfolioBusy) return;
    portfolioBusy = true; render();
    try {
      const receipt = await api(`portfolios/${portfolio.id}/importacoes/${preview.id}/confirmar`, { method: 'POST' });
      preview = null; notify(`${receipt.adicionadas} lançamentos importados.`);
      try { analysis = await api(`portfolios/${portfolio.id}/resumo`); }
      catch { notify('Importação confirmada. Não foi possível carregar o resumo; seus lançamentos continuam no servidor local.'); }
    }
    finally { portfolioBusy = false; render(); }
  },
};
document.addEventListener('click', async event => {
  const el = event.target.closest('[data-action]');
  if (!el || el.disabled || el.dataset.action === 'submit') return;
  event.preventDefault();
  try { await actions[el.dataset.action]?.(el); } catch (error) { showError(error.message); }
});
function showError(message, form = null) {
  const box = form?.querySelector('.form-error') || ($('#modal').open ? $('#modal-content .form-error') : null);
  if (box) { box.textContent = message; box.hidden = false; } else notify(message);
}
document.addEventListener('submit', async event => {
  const form = event.target; event.preventDefault();
  const fields = new FormData(form);
  try {
    if (form.id === 'plan-form') {
      const next = structuredClone(state), thresholds = fields.get('thresholds').split(/[,;\s]+/).filter(Boolean).map(Number);
      if (next.movements.some(m => m.kind === 'bucket' && !thresholds.includes(m.bucket))) throw new Error('Mantenha os níveis que já têm usos registrados.');
      next.plan = { bucketCents: moneyInput(fields.get('amount')), athUsdCents: moneyInput(fields.get('ath')), athDate: fields.get('date'), thresholds };
      if (thresholds.some(t => used(state, t) > next.plan.bucketCents)) throw new Error('O valor por balde não pode ser menor que o que já foi usado.');
      commit(next); closeModal(); notify('Plano atualizado.');
    } else if (form.id === 'move-form' || form.id === 'use-form') {
      commit(addMovement(state, { kind: form.id === 'use-form' ? 'bucket' : fields.get('kind'), amountCents: moneyInput(fields.get('amount')), bucket: form.id === 'use-form' ? Number(fields.get('threshold')) : null, date: fields.get('date'), note: fields.get('note').trim() }));
      closeModal(); notify(demo ? 'Registrado somente no exemplo.' : 'Movimentação salva neste navegador.');
    } else if (form.id === 'quote-form') {
      const next = structuredClone(state); next.quoteMode = 'manual'; next.manualQuote = { usdCents: moneyInput(fields.get('usd')), brlCents: moneyInput(fields.get('brl')), at: new Date().toISOString() }; commit(next); closeModal(); notify('Cotação manual fixada.');
    } else if (form.id === 'create-portfolio') {
      if (portfolioBusy) return;
      portfolioBusy = true; form.querySelector('[type="submit"]').disabled = true;
      portfolio = await api('portfolios', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ nome: fields.get('name').trim() }) });
      try { sessionStorage.setItem('bitfolio-portfolio-id', portfolio.id); } catch { notify('O ID do portfólio não pôde ser guardado para recarregar esta aba.'); }
      render();
    } else if (form.id === 'preview-files') {
      if (portfolioBusy) return;
      const files = fields.getAll('files');
      if (!files.length || files.length > 3 || files.some(f => !f.size || f.size > 1_048_576)) throw new Error('Escolha de um a três CSVs, com até 1 MiB cada.');
      portfolioBusy = true; form.querySelector('[type="submit"]').disabled = true;
      preview = await api(`portfolios/${portfolio.id}/importacoes/preview`, { method: 'POST', body: fields }); render();
    }
  } catch (error) { showError(error.message, form.isConnected ? form : null); }
  finally { portfolioBusy = false; const submit = form.querySelector('[type="submit"]'); if (submit) submit.disabled = false; }
});
$('#backup-file').addEventListener('change', async event => {
  const file = event.target.files[0]; event.target.value = ''; if (!file || demo) return;
  try {
    if (file.size > 5_242_880) throw new Error('O backup deve ter até 5 MiB.');
    const next = parseBackup(await file.text());
    openModal('Restaurar planejamento?', `<p class="form-help">O arquivo contém ${next.movements.length} movimentações e ${brl(balance(next))} de reserva. Restaurar substitui o planejamento atual deste navegador. Seus extratos não são alterados.</p><br>${errorBox}<div class="form-actions">${button('close-modal', 'Cancelar')}${button('restore-confirm', 'Substituir planejamento', true)}</div>`);
    actions['restore-confirm'] = () => { commit(next); closeModal(); notify('Planejamento restaurado.'); updateMarket(); };
  } catch (error) { notify(error.message); }
});
window.addEventListener('hashchange', () => { render(); window.scrollTo(0, 0); $('#main').focus({ preventScroll: true }); });
window.addEventListener('online', updateMarket);
window.addEventListener('storage', event => {
  if (event.key !== STORAGE_KEY) return;
  try {
    const next = readState(localStorage);
    if (demo) realState = next; else state = next;
    closeModal(); render(); notify('Planejamento atualizado em outra aba. Confira os valores antes de continuar.');
  } catch {
    storageBlocked = true; $('#storage-alert').hidden = false;
    $('#storage-alert').textContent = 'O armazenamento mudou em outra aba e não pôde ser validado. Recarregue antes de continuar.';
  }
});
document.addEventListener('visibilitychange', () => { if (!document.hidden) updateMarket(); });
render(); updateMarket();
if (localHost) detectBackend(new URL('./api/cotacao/atual', location.href.split('#')[0])).then(async available => {
  backendAvailable = available;
  if (available) {
    let id;
    try { id = sessionStorage.getItem('bitfolio-portfolio-id'); } catch { /* Session storage is optional. */ }
    if (id && /^[a-f0-9-]{36}$/i.test(id)) {
      try { portfolio = await api(`portfolios/${id}`); analysis = await api(`portfolios/${id}/resumo`); }
      catch { /* A restarted local server loses its in-memory portfolios. */ }
    }
  }
  if (view() === 'portfolio') render();
});
setInterval(() => { if (!document.hidden) updateMarket(); }, 60_000);
setInterval(() => { if (!document.hidden && state.quoteMode === 'live' && liveQuote && !usableQuote(liveQuote)) render(); }, 15_000);
if ('serviceWorker' in navigator && window.isSecureContext) navigator.serviceWorker.register('./sw.js').catch(() => { /* App remains usable online; no false installation promise. */ });
