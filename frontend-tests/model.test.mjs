import test from 'node:test';
import assert from 'node:assert/strict';
import { initialState, demoState, validateState, moneyInput, balance, addMovement, buckets, drawdown, today, brasiliaTime } from '../src/main/resources/static/model.mjs';
import { backup, parseBackup, saveState, readState, STORAGE_KEY } from '../src/main/resources/static/storage.mjs';
import { parseSpot, fetchQuotes, usableQuote, QUOTE_TTL } from '../src/main/resources/static/market.mjs';
const deposit = (state, amountCents = 800000) => addMovement(state, { kind: 'deposit', amountCents, date: today(), note: 'Synthetic', bucket: null });
const use = (state, amountCents, bucket = 20) => addMovement(state, { kind: 'bucket', amountCents, bucket, date: today(), note: '' });

test('fresh installation has no invented market values or personal balance', () => {
  const s = initialState();
  assert.equal(balance(s), 0); assert.equal(s.plan.athUsdCents, null); assert.equal(s.manualQuote, null);
  assert.deepEqual(s.plan.thresholds, [20,30,40,50,60,70,80]); assert.equal(s.plan.bucketCents, 400000);
  assert.equal(drawdown(null, 50000), null); assert.ok(buckets(s).every(b => !b.reached));
});
test('BRL parser supports Brazilian grouping, USD decimal entry and exact cents', () => {
  for (const [input, cents] of [['4.000,00',400000],['R$ 4.000',400000],['4000',400000],['4000.15',400015],['48.314',4831400],['0,01',1],['US$ 43.000,50',4300050]]) assert.equal(moneyInput(input), cents);
  for (const input of ['-1','0','1,001','1.00.00','abc','1e5','Infinity','4,000.00','']) assert.throws(() => moneyInput(input));
});
test('partial and out-of-order bucket use changes reserve once, without Bitcoin purchases', () => {
  const s = use(use(deposit(initialState()), 150000, 60), 125000, 20);
  assert.equal(balance(s), 525000);
  assert.equal(buckets(s)[0].spent, 125000); assert.equal(buckets(s)[4].remaining, 250000);
  assert.equal(s.movements.length, 3); assert.equal('transactions' in s, false);
});
test('cash and bucket limits reject overdrafts without mutating the old state', () => {
  const s = deposit(initialState(), 200000);
  assert.throws(() => use(s, 200001), /saldo/);
  assert.equal(balance(s), 200000); assert.equal(s.movements.length, 1);
  assert.throws(() => use(deposit(initialState()),400001), /ultrapassa/);
});
test('bucket eligibility is separate from cash funding and handles boundary exactly', () => {
  const s = initialState(); s.plan.athUsdCents = 10000000;
  const values = buckets(s, 7000000);
  assert.deepEqual(values.filter(b => b.reached).map(b => b.threshold), [20,30]);
  assert.equal(values[1].target, 7000000); assert.equal(balance(s), 0);
  assert.equal(drawdown(100,110),0);
});
test('config edits cannot remove used buckets or shrink below used amounts', () => {
  const s = use(deposit(initialState()), 250000);
  const removed = structuredClone(s); removed.plan.thresholds = [30,40]; assert.throws(() => validateState(removed));
  const shrunk = structuredClone(s); shrunk.plan.bucketCents = 200000; assert.throws(() => validateState(shrunk));
});
test('deleting a deposit cannot produce a negative reserve', () => {
  const s = use(deposit(initialState()),200000);
  s.movements.shift(); assert.throws(() => validateState(s));
});
test('backups round-trip all planning data and whitelist imported fields', () => {
  const s = use(deposit(demoState()), 123456, 50);
  assert.deepEqual(parseBackup(backup(s)), s);
  const data = JSON.parse(backup(s)); data.state.admin = true; data.state.plan.script = '<script>';
  const result = parseBackup(JSON.stringify(data)); assert.equal(result.admin, undefined); assert.equal(result.plan.script, undefined);
  assert.equal(JSON.parse(backup(s)).exported_at.endsWith('-03:00'), true);
});
test('malformed backups, unsupported schemas and oversized files are rejected', () => {
  for(const value of ['{}','null','{"application":"Other"}', '{', ' '.repeat(5242881)]) assert.throws(() => parseBackup(value));
  const s = initialState(); s.version = 2; assert.throws(() => validateState(s));
});
test('duplicate IDs, future/impossible dates and unsafe amounts are rejected', () => {
  const s = deposit(initialState());
  for(const change of [m=>m.amountCents=Number.MAX_SAFE_INTEGER, m=>m.date='2099-01-01',m=>m.date='2026-02-30',m=>m.amountCents=-1,m=>m.created_at='2099-01-01T00:00:00Z']) {
    const next=structuredClone(s);change(next.movements[0]);assert.throws(()=>validateState(next));
  }
  const duplicate=structuredClone(s);duplicate.movements.push(duplicate.movements[0]);assert.throws(()=>validateState(duplicate));
});
test('demo modifications never mutate an independent real plan', () => {
  const real=deposit(initialState());const original=structuredClone(real);const demo=use(demoState(),150000);
  assert.equal(balance(demo),1450000);assert.deepEqual(real,original);
});
test('Brasilia timestamps are independent of the execution host timezone', () => {
  assert.equal(brasiliaTime(new Date('2026-12-06T05:18:25.608Z')),'2026-12-06T02:18:25-03:00');
  assert.equal(brasiliaTime(new Date('2026-12-06T02:18:25Z')),'2026-12-05T23:18:25-03:00');
});
test('storage writes and reads only validated state; failure propagates', () => {
  const map=new Map();const storage={getItem:k=>map.get(k)??null,setItem:(k,v)=>map.set(k,v)};
  assert.deepEqual(readState(storage),initialState());saveState(storage,demoState());assert.deepEqual(readState(storage),demoState());
  assert.ok(map.has(STORAGE_KEY)); assert.throws(()=>saveState({setItem(){throw new Error('QuotaExceededError');}},initialState()),/QuotaExceeded/);
});
test('spot validates currency, finite positive price and provider data', () => {
  assert.equal(parseSpot({data:{base:'BTC',currency:'USD',amount:'48314.25'}},'USD'),4831425);
  for(const data of [null,{data:{currency:'BRL',amount:'100'}},{data:{base:'ETH',currency:'USD',amount:'100'}},{data:{currency:'USD',amount:'0'}},{data:{currency:'USD',amount:'NaN'}}]) assert.throws(()=>parseSpot(data,'USD'));
});
test('a quote expires and future timestamps are not marked fresh', () => {
  const now=Date.now(), q={at:new Date(now).toISOString()};assert.equal(usableQuote(q,now),q);
  assert.equal(usableQuote(q,now+QUOTE_TTL+1),null);assert.equal(usableQuote(q,now-1),null);assert.equal(usableQuote({at:'bad'}),null);
});
test('public spot fetch has no credentials, no portfolio data and no fallback on failure', async () => {
  const calls=[];
  const q=await fetchQuotes(async(url,options)=>{calls.push({url,options});return {ok:true,json:async()=>({data:{base:'BTC',currency:url.includes('USD')?'USD':'BRL',amount:'50000'}})}});
  assert.equal(q.usdCents,5000000);assert.equal(q.brlCents,5000000);assert.equal(calls.length,2);
  assert.ok(calls.every(c=>c.options.credentials==='omit'&&c.options.cache==='no-store'&&!c.options.body));
  await assert.rejects(fetchQuotes(async()=>({ok:false})),/indisponível/);
});
