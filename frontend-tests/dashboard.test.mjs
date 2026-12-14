// Pure module rendering tests with an in-memory DOM/storage stub, no browser or network.
import test from 'node:test';
import assert from 'node:assert/strict';
import { Dashboard } from '../src/main/resources/static/dashboard.mjs';
import { demoLedger,LEDGER_KEY } from '../src/main/resources/static/ledger.mjs';
const tick=()=>new Promise(r=>setImmediate(r));
function environment(fetcher=async()=>({ok:false})){
  const map=new Map();globalThis.localStorage={getItem:k=>map.get(k)??null,setItem:(k,v)=>map.set(k,v)};globalThis.document={addEventListener(){}};globalThis.window={addEventListener(){}};globalThis.location={href:'https://example.test/bitfolio/#painel'};globalThis.fetch=fetcher;return map;
}
const context=()=>({refresh(){},notify(){},openModal(){},closeModal(){}});
test('dashboard renders both monthly graphs and escapes user-controlled wallet names and notes',async()=>{
  environment();const d=new Dashboard(context());await tick();d.data=demoLedger();d.data.wallets[0].name='<script>alert(1)</script>';d.data.entries[0].note='<img src=x onerror=alert(1)>';d.enterDemo();d.leaveDemo();
  const home=d.renderHome({brlCents:30000000,usdCents:5000000,source:'Coinbase'});assert.match(home,/Patrimônio em Bitcoin/);assert.match(home,/Quando você investiu/);assert.match(home,/S&amp;P|S&P/);assert.match(home,/month-column/);
  const entries=d.renderEntries();assert.ok(entries.includes('&lt;img'));assert.ok(!entries.includes('<img src=x'));assert.ok(d.renderWallets({brlCents:30000000}).includes('&lt;script&gt;'));
});
test('local transactions are never silently imported into a signed-in Google account',async()=>{
  const account={mode:'google',authenticated:true,id:'account-A',name:'Synthetic',csrfHeader:'X-CSRF-TOKEN',csrfToken:'test-token'};
  const map=environment(async url=>String(url).includes('/api/account')?{ok:true,json:async()=>account}:{ok:true,json:async()=>({revision:0,data:{schema:1,wallets:[],entries:[]}})});
  map.set(LEDGER_KEY,JSON.stringify(demoLedger()));const d=new Dashboard(context());await tick();await tick();assert.equal(d.data.entries.length,0);assert.ok(map.get(LEDGER_KEY).includes('BUY'));assert.equal(d.key,LEDGER_KEY+'-account-A');assert.ok(![...map.values()].some(v=>v.includes('test-token')));
});
test('a remote revision conflict preserves the previous state and never writes a local replacement',async()=>{
  const map=environment();const d=new Dashboard(context());await tick();d.account={mode:'google',authenticated:true,id:'A',csrfHeader:'X-CSRF-TOKEN',csrfToken:'synthetic'};d.data=demoLedger();const old=structuredClone(d.data);
  globalThis.fetch=async()=>({ok:false,status:409,json:async()=>({mensagem:'Outra aba atualizou.'})});await assert.rejects(d.save({...old,entries:[]}),/Outra aba/);assert.deepEqual(d.data,old);assert.equal(map.get(LEDGER_KEY),undefined);
});
