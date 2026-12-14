import { analyze } from './ledger.mjs';
import { today } from './model.mjs';
const dayMs=86400000;
function clean(points,rate=false) {
  if(!Array.isArray(points)||points.length>50000)throw new Error('Série inválida.');
  const map=new Map();
  for(const p of points){const date=p.date,value=Number(p.value);if(!/^\d{4}-\d{2}-\d{2}$/.test(date)||!Number.isFinite(Date.parse(date))||new Date(date).toISOString().slice(0,10)!==date||!Number.isFinite(value)||(rate?value<0||value>10:value<=0||value>1e9))throw new Error('Série inválida.');if(date<=today())map.set(date,value);}
  return [...map].sort((a,b)=>a[0].localeCompare(b[0])).map(([date,value])=>({date,value}));
}
export function normalizeSources(result) {
  const series={};
  for(const [key,s] of Object.entries(result?.series||{})) {
    if(!['cdi','fx','sp500','btc'].includes(key))continue;
    try{series[key]={source:String(s.source||key),unit:String(s.unit||''),points:clean(s.points,key==='cdi'),error:s.error||null};}
    catch{series[key]={source:key,points:[],error:'Dados inválidos.'};}
  }
  return {consultedAt:result?.consultedAt||new Date().toISOString(),series};
}
export function compare(ledger,raw) {
  const result=normalizeSources(raw), all=analyze(ledger,null);
  if(!ledger.entries.length)return {rows:[],reason:'Cadastre uma compra para iniciar a comparação.',sources:result.series};
  if(!all.completeCashflows)return {rows:[],reason:'Há entradas sem custo e data de compra conhecidos. Complete o histórico para comparar os mesmos aportes.',sources:result.series};
  const first=[...ledger.entries].sort((a,b)=>a.date.localeCompare(b.date))[0].date;
  const needed=['cdi','fx','btc'];
  if(needed.some(k=>!result.series[k]?.points.length))return {rows:[],reason:'CDI, câmbio ou histórico BTC indisponível. Nenhum valor foi substituído por zero.',sources:result.series};
  const available=['cdi','fx','btc',...(result.series.sp500?.points.length?['sp500']:[])];
  const asOf=available.map(k=>result.series[k].points.at(-1).date).sort()[0];
  if(asOf<first)return {rows:[],reason:'As fontes ainda não cobrem o primeiro aporte.',sources:result.series};
  if((Date.parse(today())-Date.parse(asOf))/dayMs>10)return {rows:[],reason:'As fontes têm mais de dez dias de atraso. Comparação suspensa.',sources:result.series};
  for(const key of available){const p=result.series[key].points;if(p[0].date>first)return {rows:[],reason:'O histórico disponível não cobre todos os aportes. Não calculamos uma comparação parcial como se fosse completa.',sources:result.series};for(let i=1;i<p.length;i++)if(p[i].date<=asOf&&(Date.parse(p[i].date)-Date.parse(p[i-1].date))/dayMs>(key==='btc'?3:10))return {rows:[],reason:'Há lacunas relevantes nas séries de mercado. Comparação suspensa.',sources:result.series};}
  const maps=Object.fromEntries(available.map(k=>[k,new Map(result.series[k].points.map(p=>[p.date,p.value]))]));
  const flows=new Map();for(const e of ledger.entries)if(e.type==='BUY'||e.type==='SELL')flows.set(e.date,(flows.get(e.date)||0)+(e.type==='BUY'?e.cents:-e.cents));
  const last={};for(const key of ['fx','btc','sp500'])if(maps[key])for(const [d,v]of maps[key])if(d<first)last[key]=v;
  let cdi=0,units=0,fxUnits=0,net=0,spValid=!!maps.sp500,cdiValid=true,fxValid=true;
  const rows=[];
  for(let t=Date.parse(first+'T00:00:00Z');t<=Date.parse(asOf+'T00:00:00Z');t+=dayMs){
    const date=new Date(t).toISOString().slice(0,10);for(const key of ['fx','btc','sp500'])if(maps[key]?.has(date))last[key]=maps[key].get(date);
    if(maps.cdi.has(date))cdi*=1+maps.cdi.get(date)/100;
    const flow=flows.get(date)||0;net+=flow;cdi+=flow;
    if(last.fx)fxUnits+=flow/last.fx;else fxValid=false;
    if(spValid&&last.fx&&last.sp500)units+=flow/(last.fx*last.sp500);else spValid=false;
    if(cdi<-.5)cdiValid=false;if(fxUnits<-.000001)fxValid=false;if(units<-.000001)spValid=false;
    const next=new Date(t+dayMs).toISOString().slice(0,10);
    if(date===first||date===asOf||next.slice(0,7)!==date.slice(0,7)) {
      const position=analyze(ledger,last.btc&&last.fx?Math.round(last.btc*last.fx*100):null,date);
      rows.push({date,btc:position.value,cdi:cdiValid?Math.round(cdi):null,sp500:spValid?Math.round(units*last.sp500*last.fx):null,usd:fxValid?Math.round(fxUnits*last.fx):null,net});
    }
  }
  return {rows,asOf,sources:result.series,reason:null,notice:!cdiValid||!spValid||!fxValid?'Uma fonte indisponível ou retirada superior ao saldo simulado impede parte da comparação.':null};
}
async function getJSON(url){const r=await fetch(url,{credentials:'omit',cache:'no-store',signal:AbortSignal.timeout(10000),referrerPolicy:'no-referrer'});if(!r.ok)throw new Error('Fonte indisponível');return r.json();}
export async function loadSources(from,backend=false) {
  if(backend){const r=await fetch(new URL('./api/benchmarks?from='+from,location.href.split('#')[0]),{cache:'no-store',signal:AbortSignal.timeout(12000)});if(!r.ok)throw new Error('Não foi possível consultar os índices.');return normalizeSources(await r.json());}
  const start=new Date(Date.parse(from+'T00:00:00Z')-7*dayMs).toISOString().slice(0,10),br=d=>d.split('-').reverse().join('/');
  const make=async(code)=>{const rows=await getJSON(`https://api.bcb.gov.br/dados/serie/bcdata.sgs.${code}/dados?formato=json&dataInicial=${br(start)}&dataFinal=${br(today())}`);return rows.map(p=>({date:p.data.split('/').reverse().join('-'),value:Number(p.valor.replace(',','.'))}));};
  const tasks=await Promise.allSettled([make(12),make(1),getJSON('https://letabuild.com/btc/data/market.json').then(m=>m.price.filter(p=>p[0]>=start).map(p=>({date:p[0],value:p[1]})))]);
  const series={sp500:{source:'S&P Dow Jones Indices via FRED',unit:'pontos · sem dividendos',points:[],error:'O S&P 500 é consultado pelo backend. Na edição estática, essa fonte não está conectada.'}};
  ['cdi','fx','btc'].forEach((key,i)=>{series[key]={source:key==='btc'?'Leta · BTC/USD':`Banco Central · SGS ${i===0?'12':'1'}`,unit:key==='cdi'?'% ao dia':key==='fx'?'BRL/USD':'USD/BTC',points:tasks[i].status==='fulfilled'?tasks[i].value:[],error:tasks[i].status==='rejected'?'Fonte indisponível ou sem acesso direto pelo navegador.':null};});
  return normalizeSources({consultedAt:new Date().toISOString(),series});
}
export function demoSources(ledger){
  const first=ledger.entries[0].date;const series=Object.fromEntries(['cdi','fx','btc','sp500'].map(k=>[k,{source:'Exemplo fictício',unit:'simulação',points:[],error:null}]));
  let i=0;for(let t=Date.parse(first);t<=Date.parse(today());t+=dayMs,i++){const date=new Date(t).toISOString().slice(0,10);for(const [k,value]of Object.entries({cdi:.04,fx:5.1+.001*i,btc:72000-100*i+2000*Math.sin(i/20),sp500:6000+2*i}))series[k].points.push({date,value});}
  return {consultedAt:new Date().toISOString(),series};
}
