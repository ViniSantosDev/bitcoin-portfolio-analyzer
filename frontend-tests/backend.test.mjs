import test from 'node:test';
import assert from 'node:assert/strict';
import { detectBackend } from '../src/main/resources/static/backend.mjs';
test('quote HTTP 503 still exposes an available local portfolio backend', async () => {
  assert.equal(await detectBackend('/api/cotacao/atual', async()=>({status:503,json:async()=>({moeda:'BRL',estado:'INDISPONIVEL'})})),true);
});
test('static hosting errors and unrelated responses do not enable private upload', async () => {
  for (const response of [{status:404,json:async()=>({})},{status:200,json:async()=>({price:123})},{status:403,json:async()=>({moeda:'BRL',estado:'ATUAL'})}]) assert.equal(await detectBackend('/api/cotacao/atual',async()=>response),false);
  assert.equal(await detectBackend('/api/cotacao/atual',async()=>{throw new Error('offline')}),false);
});
