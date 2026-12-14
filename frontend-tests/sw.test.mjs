import test from 'node:test';
import assert from 'node:assert/strict';
import vm from 'node:vm';
import { readFileSync } from 'node:fs';
test('offline worker never intercepts API, third-party prices, backups or unknown pages', () => {
  const handlers={};
  vm.runInNewContext(readFileSync(new URL('../src/main/resources/static/sw.js',import.meta.url),'utf8'),{self:{registration:{scope:'https://example.test/bitfolio/'},addEventListener:(type,fn)=>handlers[type]=fn},URL,fetch:()=>Promise.reject(new Error('offline')),caches:{match:async()=>null},Response});
  for(const url of ['https://example.test/bitfolio/api/portfolios','https://api.coinbase.com/v2/prices/BTC-USD/spot','https://example.test/bitfolio/backup.json','https://example.test/other/']) {
    let intercepted=false;handlers.fetch({request:{method:'GET',url},respondWith(){intercepted=true;}});assert.equal(intercepted,false,url);
  }
  let intercepted=false;handlers.fetch({request:{method:'GET',url:'https://example.test/bitfolio/app.js'},respondWith(p){intercepted=true;p.catch(()=>{});}});assert.equal(intercepted,true);
});
