// Money in integer BRL/USD cents. No transaction or Bitcoin cost is inferred here.
export const MAX_CENTS = 100_000_000_000;
export const brl = cents => new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' }).format(cents / 100);
export const usd = cents => new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'USD', maximumFractionDigits: 0 }).format(cents / 100);
export const percent = value => new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 }).format(value) + '%';
export const today = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo', year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date());
export function brasiliaTime(date = new Date()) {
  const parts = Object.fromEntries(new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23' }).formatToParts(date).map(p => [p.type, p.value]));
  return `${parts.year}-${parts.month}-${parts.day}T${parts.hour}:${parts.minute}:${parts.second}-03:00`;
}
export const displayDate = date => new Intl.DateTimeFormat('pt-BR', { timeZone: 'America/Sao_Paulo', day: '2-digit', month: 'short', year: 'numeric' }).format(new Date(date.length === 10 ? date + 'T12:00:00-03:00' : date));
export function moneyInput(input) {
  let value = String(input).trim().replace(/^(R\$|US\$|\$)\s*/, '').replace(/\s/g, '');
  if (!value || !/^[\d.,]+$/.test(value)) throw new Error('Informe um valor válido, como 4.000,00.');
  if (value.includes(',')) {
    if (!/^(\d+|\d{1,3}(\.\d{3})+)(,\d{1,2})?$/.test(value)) throw new Error('Use até duas casas decimais.');
    value = value.replaceAll('.', '').replace(',', '.');
  } else if (/^\d{1,3}(\.\d{3})+$/.test(value)) value = value.replaceAll('.', '');
  else if (!/^\d+(\.\d{1,2})?$/.test(value)) throw new Error('Confira os separadores do valor.');
  const [whole, fraction = ''] = value.split('.');
  const cents = Number(whole) * 100 + Number(fraction.padEnd(2, '0'));
  if (!Number.isSafeInteger(cents) || cents <= 0 || cents > MAX_CENTS) throw new Error('O valor deve ser positivo e de até R$ 1 bilhão.');
  return cents;
}
export function initialState() {
  return { version: 1, plan: { bucketCents: 400_000, thresholds: [20, 30, 40, 50, 60, 70, 80], athUsdCents: null, athDate: null }, quoteMode: 'live', manualQuote: null, movements: [] };
}
const int = (n, min = 1, max = MAX_CENTS) => Number.isSafeInteger(n) && n >= min && n <= max;
const validDate = d => typeof d === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(d) && !Number.isNaN(Date.parse(d)) && new Date(d).toISOString().slice(0, 10) === d && d <= today();
export function validateState(raw) {
  const invalid = () => { throw new Error('Backup inválido ou incompatível. Nenhum dado foi alterado.'); };
  if (!raw || raw.version !== 1 || !raw.plan || !Array.isArray(raw.movements) || raw.movements.length > 5000) invalid();
  const p = raw.plan;
  if (!int(p.bucketCents) || !Array.isArray(p.thresholds) || !p.thresholds.length || p.thresholds.length > 9 || p.thresholds.some((v, i, a) => !int(v, 1, 95) || (i && v <= a[i - 1]))) invalid();
  if (p.athUsdCents !== null && (!int(p.athUsdCents) || !validDate(p.athDate))) invalid();
  if (p.athUsdCents === null && p.athDate !== null) invalid();
  if (!['live', 'manual'].includes(raw.quoteMode)) invalid();
  let manualQuote = null;
  if (raw.manualQuote !== null) {
    const q = raw.manualQuote;
    if (!q || !int(q.usdCents) || !int(q.brlCents) || typeof q.at !== 'string' || !Number.isFinite(Date.parse(q.at)) || Date.parse(q.at) > Date.now() + 60_000) invalid();
    manualQuote = { usdCents: q.usdCents, brlCents: q.brlCents, at: q.at };
  }
  if (raw.quoteMode === 'manual' && !manualQuote) invalid();
  const ids = new Set();
  const movements = raw.movements.map(m => {
    if (!m || typeof m.id !== 'string' || !/^[\w-]{1,80}$/.test(m.id) || ids.has(m.id) || !['deposit', 'withdraw', 'bucket'].includes(m.kind) || !int(m.amountCents) || !validDate(m.date) || typeof m.note !== 'string' || m.note.length > 160 || typeof m.created_at !== 'string' || !Number.isFinite(Date.parse(m.created_at)) || Date.parse(m.created_at) > Date.now() + 60_000) invalid();
    if (m.kind === 'bucket' ? !p.thresholds.includes(m.bucket) : m.bucket !== null) invalid();
    ids.add(m.id);
    return { id: m.id, kind: m.kind, amountCents: m.amountCents, bucket: m.bucket, date: m.date, note: m.note, created_at: m.created_at };
  });
  const clean = { version: 1, plan: { bucketCents: p.bucketCents, thresholds: [...p.thresholds], athUsdCents: p.athUsdCents, athDate: p.athDate }, quoteMode: raw.quoteMode, manualQuote, movements };
  if (!int(balance(clean), 0) || p.thresholds.some(t => used(clean, t) > p.bucketCents)) invalid();
  return clean; // Whitelist fields: imported objects never become executable UI or application options.
}
export const used = (state, threshold) => state.movements.filter(m => m.kind === 'bucket' && m.bucket === threshold).reduce((sum, m) => sum + m.amountCents, 0);
export const balance = state => state.movements.reduce((sum, m) => sum + (m.kind === 'deposit' ? m.amountCents : -m.amountCents), 0);
export const drawdown = (ath, price) => ath && price ? Math.max(0, (1 - price / ath) * 100) : null;
export function buckets(state, price) {
  const drop = drawdown(state.plan.athUsdCents, price);
  return state.plan.thresholds.map(threshold => {
    const spent = used(state, threshold);
    return { threshold, spent, remaining: state.plan.bucketCents - spent, reached: drop !== null && drop + 1e-9 >= threshold, target: state.plan.athUsdCents ? Math.round(state.plan.athUsdCents * (1 - threshold / 100)) : null };
  });
}
export function addMovement(state, fields) {
  const next = structuredClone(state);
  next.movements.push({ id: crypto.randomUUID(), created_at: brasiliaTime(), ...fields });
  if (fields.kind !== 'deposit' && fields.amountCents > balance(state)) throw new Error('O colchão não tem saldo suficiente para essa saída.');
  if (fields.kind === 'bucket' && fields.amountCents + used(state, fields.bucket) > state.plan.bucketCents) throw new Error('O valor ultrapassa o que resta neste balde.');
  return validateState(next);
}
export function demoState() {
  const state = initialState();
  state.plan.athUsdCents = 12_000_000;
  state.plan.athDate = today();
  state.quoteMode = 'manual';
  state.manualQuote = { usdCents: 5_800_000, brlCents: 31_000_000, at: brasiliaTime() };
  state.movements = [{ id: 'demo-deposit', kind: 'deposit', amountCents: 1_600_000, bucket: null, date: today(), note: 'Reserva de exemplo · valores fictícios', created_at: brasiliaTime() }];
  return state;
}
