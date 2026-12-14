import { today, moneyInput } from './model.mjs';
export const LEDGER_KEY='bitfolio-investments-v1';
export const emptyLedger=()=>({schema:1,wallets:[],entries:[]});
export function parseSats(text) {
  const input=String(text).trim().replace(',','.');
  if(!/^\d+(\.\d{1,8})?$/.test(input))throw new Error('Informe BTC com até oito casas decimais.');
  const [whole,fraction='']=input.split('.');const n=BigInt(whole)*100000000n+BigInt(fraction.padEnd(8,'0'));
  if(n<=0||n>2100000000000000n)throw new Error('Quantidade de BTC inválida.');return Number(n);
}
export const btc=sats=>new Intl.NumberFormat('pt-BR',{minimumFractionDigits:8,maximumFractionDigits:8}).format(sats/1e8);
const uuid=s=>typeof s==='string'&&/^[a-f\d]{8}-[a-f\d]{4}-[a-f\d]{4}-[a-f\d]{4}-[a-f\d]{12}$/i.test(s);
const date=d=>typeof d==='string'&&/^\d{4}-\d{2}-\d{2}$/.test(d)&&!Number.isNaN(Date.parse(d))&&new Date(d).toISOString().slice(0,10)===d&&d>='2009-01-03'&&d<=today();
export function validateLedger(raw) {
  const bad=()=>{throw new Error('Portfólio inválido. Confira datas, carteiras, valores e saldos.');};
  if(!raw||raw.schema!==1||!Array.isArray(raw.wallets)||!Array.isArray(raw.entries)||raw.wallets.length>50||raw.entries.length>5000)bad();
  const ids=new Set(),txs=new Set();
  const wallets=raw.wallets.map(w=>{if(!w||!uuid(w.id)||ids.has(w.id)||typeof w.name!=='string'||!w.name.trim()||w.name.length>60)bad();ids.add(w.id);return {id:w.id,name:w.name};});
  const entries=raw.entries.map(e=>{
    if(!e||!uuid(e.id)||txs.has(e.id)||!['BUY','SELL','TRANSFER','RECEIVE'].includes(e.type)||!date(e.date)||!ids.has(e.walletId)||!Number.isSafeInteger(e.sats)||e.sats<=0||e.sats>2100000000000000||typeof e.note!=='string'||e.note.length>200)bad();
    txs.add(e.id);
    if(['BUY','SELL'].includes(e.type)?!Number.isSafeInteger(e.cents)||e.cents<=0||e.cents>100000000000:e.cents!==null)bad();
    if(e.type==='TRANSFER'?(!ids.has(e.toWalletId)||e.toWalletId===e.walletId):e.toWalletId!==null)bad();
    return {id:e.id,type:e.type,date:e.date,walletId:e.walletId,toWalletId:e.toWalletId,sats:e.sats,cents:e.cents,note:e.note};
  });
  const clean={schema:1,wallets,entries};if(new TextEncoder().encode(JSON.stringify(clean)).length>1048576)throw new Error('O portfólio deve ter até 1 MiB para permitir backup e sincronização.');analyze(clean,null);return clean;
}
const portion=(amount,n,total)=>{const v=(BigInt(amount)*BigInt(n)+BigInt(Math.floor(total/2)))/BigInt(total);return v>BigInt(Number.MAX_SAFE_INTEGER)?null:Number(v);};
export function analyze(ledger,priceCents,until=today(),walletId='all') {
  const positions=new Map(ledger.wallets.map(w=>[w.id,{...w,sats:0,cost:0,unknown:0}]));
  let buys=0,sales=0,realized=0,realizedKnown=true,externalUnknown=false;
  for(const e of [...ledger.entries].filter(e=>e.date<=until).sort((a,b)=>a.date.localeCompare(b.date))) {
    const p=positions.get(e.walletId);if(!p)throw new Error('Carteira inexistente.');
    const relevant=walletId==='all'||walletId===e.walletId;
    if(e.type==='BUY'||e.type==='RECEIVE') {
      p.sats+=e.sats;if(e.type==='BUY'){p.cost+=e.cents;if(relevant)buys+=e.cents;}else {p.unknown+=e.sats;if(relevant)externalUnknown=true;}
    } else {
      if(e.sats>p.sats)throw new Error('Essa saída deixaria uma carteira com saldo negativo nessa data.');
      const wasUnknown=p.unknown>0;
      const cost=portion(p.cost,e.sats,p.sats), unknown=wasUnknown?Math.max(1,portion(p.unknown,e.sats,p.sats)):0;
      p.sats-=e.sats;p.cost-=cost;p.unknown=p.sats&&wasUnknown?Math.max(1,p.unknown-unknown):0;
      if(e.type==='TRANSFER') {const dest=positions.get(e.toWalletId);if(!dest)throw new Error('Carteira de destino inválida.');dest.sats+=e.sats;dest.cost+=cost;dest.unknown+=unknown;}
      else if(relevant){sales+=e.cents;realized+=e.cents-cost;if(unknown)realizedKnown=false;}
    }
    if([...positions.values()].some(p=>p.sats>2100000000000000)||[...positions.values()].reduce((s,p)=>s+p.sats,0)>2100000000000000)throw new Error('Limite de saldo excedido.');
  }
  const chosen=[...positions.values()].filter(p=>walletId==='all'||walletId===p.id);
  const sats=chosen.reduce((s,p)=>s+p.sats,0),cost=chosen.reduce((s,p)=>s+p.cost,0),unknown=chosen.reduce((s,p)=>s+p.unknown,0);
  const value=priceCents?portion(priceCents,sats,100000000):null;
  return {sats,cost,unknown,value,buys,sales,realized:realizedKnown?realized:null,unrealized:value!==null&&!unknown?value-cost:null,average:sats&&!unknown?portion(cost,100000000,sats):null,positions,completeCashflows:!externalUnknown&&walletId==='all'};
}
export function monthlyPurchases(ledger,months=12,walletId='all',now=today()) {
  const rows=new Map();const date=new Date(now+'T12:00:00Z');
  for(let n=months-1;n>=0;n--){const d=new Date(Date.UTC(date.getUTCFullYear(),date.getUTCMonth()-n,1));rows.set(d.toISOString().slice(0,7),0);}
  for(const e of ledger.entries)if(e.type==='BUY'&&(walletId==='all'||walletId===e.walletId)&&rows.has(e.date.slice(0,7)))rows.set(e.date.slice(0,7),rows.get(e.date.slice(0,7))+e.cents);
  return [...rows].map(([month,cents])=>({month,cents}));
}
export function demoLedger() {
  const w1='11111111-1111-4111-8111-111111111111',w2='22222222-2222-4222-8222-222222222222';
  const months=monthlyPurchases(emptyLedger(),6);
  return {schema:1,wallets:[{id:w1,name:'HODL · exemplo'},{id:w2,name:'Oportunidades · exemplo'}],entries:months.map((m,i)=>({id:`33333333-3333-4333-8333-${String(i+1).padStart(12,'0')}`,type:'BUY',date:m.month+'-01',walletId:i%3===0?w2:w1,toWalletId:null,sats:[850000,700000,650000,900000,1200000,1500000][i],cents:[300000,250000,230000,280000,320000,350000][i],note:'Compra sintética de demonstração'}))};
}
export { moneyInput };
