import test from 'node:test';
import assert from 'node:assert/strict';
import { emptyLedger,validateLedger,parseSats,analyze,monthlyPurchases } from '../src/main/resources/static/ledger.mjs';
import { compare } from '../src/main/resources/static/benchmarks.mjs';
import { today } from '../src/main/resources/static/model.mjs';
const w1='11111111-1111-4111-8111-111111111111',w2='22222222-2222-4222-8222-222222222222';
let id=0;
const tx=(type,sats,cents,date='2026-01-01',walletId=w1,toWalletId=null)=>({id:`33333333-3333-4333-8333-${String(++id).padStart(12,'0')}`,type,date,walletId,toWalletId,sats,cents,note:''});
const ledger=entries=>({schema:1,wallets:[{id:w1,name:'Test A'},{id:w2,name:'Test B'}],entries});
test('BTC input is parsed into exact integer sats, never estimated from a current quote',()=>{
  assert.equal(parseSats('0,00400076'),400076);assert.equal(parseSats('0.00000001'),1);
  for(const input of ['0','-1','0.000000001','NaN','1e3','1.000,00'])assert.throws(()=>parseSats(input));
});
test('partial sale removes average cost once and keeps actual realized and unrealized results separate',()=>{
  const s=analyze(validateLedger(ledger([tx('BUY',100000000,100000),tx('BUY',100000000,300000),tx('SELL',50000000,150000,'2026-02-01')])),250000);
  assert.equal(s.sats,150000000);assert.equal(s.cost,300000);assert.equal(s.average,200000);assert.equal(s.realized,50000);assert.equal(s.value,375000);assert.equal(s.unrealized,75000);
});
test('transfer carries its cost without adding invested money or realized profit',()=>{
  const data=validateLedger(ledger([tx('BUY',10000000,100000),tx('TRANSFER',4000000,null,'2026-02-01',w1,w2)]));const s=analyze(data,2000000);
  assert.equal(s.buys,100000);assert.equal(s.cost,100000);assert.equal(s.realized,0);assert.equal(s.positions.get(w2).cost,40000);assert.equal(s.sats,10000000);
  assert.equal(monthlyPurchases(data,12,'all','2026-12-14').reduce((s,m)=>s+m.cents,0),100000);
});
test('unknown cost is not zero; mixed lots remain unknown after a tiny sale or transfer',()=>{
  const data=validateLedger(ledger([tx('RECEIVE',1,null),tx('BUY',10000000,100000),tx('TRANSFER',1,null,'2026-01-02',w1,w2)]));
  const s=analyze(data,2000000);assert.equal(s.average,null);assert.equal(s.unrealized,null);assert.ok(s.positions.get(w2).unknown>0);assert.equal(s.completeCashflows,false);
});
test('dates, duplicate IDs, missing wallets and negative historical balances are rejected',()=>{
  const buy=tx('BUY',100,1000);assert.throws(()=>validateLedger(ledger([buy,buy])));
  assert.throws(()=>validateLedger(ledger([tx('BUY',100,1000,'2099-01-01')])));
  assert.throws(()=>validateLedger(ledger([tx('SELL',1,100,'2025-12-01'),buy])));
  assert.throws(()=>validateLedger(ledger([{...buy,walletId:'bad'}])));
});
test('month chart uses purchase dates, includes genuine zero months and never treats a transfer as a deposit',()=>{
  const data=ledger([tx('BUY',100,1000,'2026-09-12'),tx('BUY',100,2000,'2026-10-01'),tx('TRANSFER',50,null,'2026-10-02',w1,w2)]);
  const months=monthlyPurchases(data,6,'all','2026-12-14');assert.deepEqual(months.map(m=>m.cents),[0,0,1000,2000,0,0]);assert.equal(monthlyPurchases(data,6,w2,'2026-12-14').every(m=>m.cents===0),true);
});
function sourceRows(first,days=4){return Array.from({length:days},(_,i)=>new Date(Date.parse(first)+i*86400000).toISOString().slice(0,10));}
const dates=sourceRows(new Date(Date.parse(today())-3*86400000).toISOString().slice(0,10));
const source=(cdi=1)=>({series:{cdi:{points:dates.map(date=>({date,value:cdi}))},fx:{points:dates.map((date,i)=>({date,value:i<2?5:6}))},btc:{points:dates.map(date=>({date,value:100}))},sp500:{points:dates.map((date,i)=>({date,value:i<2?100:120}))}}});
test('benchmark invests each cash flow at its date, accrues CDI after purchase day, and uses historical FX',()=>{
  const data=ledger([tx('BUY',100000000,10000,dates[0]),tx('BUY',100000000,10000,dates[2])]);const c=compare(data,source());const last=c.rows.at(-1);
  assert.equal(last.cdi,20403); // 10000*1.01^3 + 10000*1.01
  assert.equal(last.sp500,24400); // 10000/(100*5) * 120*6 + 10000
  assert.equal(last.usd,22000);assert.equal(last.btc,120000);assert.equal(last.net,20000);
});
test('missing sources do not become neutral or zero; future observations are ignored',()=>{
  const data=ledger([tx('BUY',100,1000,dates[0])]);assert.equal(compare(data,{series:{}}).rows.length,0);
  const raw=source();raw.series.btc.points.push({date:'2099-01-01',value:1e9});assert.equal(compare(data,raw).asOf,today());
});
test('comparison stops at common source date, excluding future and later contributions',()=>{
  const raw=source();raw.series.cdi.points.pop();const data=ledger([tx('BUY',100,1000,dates[0]),tx('BUY',100,50000,dates[3])]);const c=compare(data,raw);assert.equal(c.asOf,dates[2]);assert.equal(c.rows.at(-1).net,1000);
});
test('unknown contributions disable comparable performance rather than fabricating paid amounts',()=>{
  assert.match(compare(ledger([tx('RECEIVE',100,null,dates[0])]),source()).reason,/custo/);
});
test('withdrawals that exceed a reference balance invalidate that reference without going negative',()=>{
  const data=ledger([tx('BUY',100,1000,dates[0]),tx('SELL',50,2000,dates[1])]);const c=compare(data,source(0));assert.equal(c.rows.at(-1).cdi,null);assert.equal(c.rows.at(-1).sp500,null);
});
