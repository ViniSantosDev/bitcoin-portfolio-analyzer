// Isolated synthetic tests: no real wallet, backup, account or external price feed.
const { chromium } = require('playwright');
const { createServer } = require('node:http');
const { readFile, mkdir } = require('node:fs/promises');
const { resolve, extname } = require('node:path');
const assert = require('node:assert/strict');
const root = resolve(__dirname, '../src/main/resources/static');
const key = 'bitfolio-planner-v1';
const mime = { '.js':'text/javascript', '.mjs':'text/javascript', '.css':'text/css', '.html':'text/html', '.svg':'image/svg+xml', '.png':'image/png', '.webmanifest':'application/manifest+json' };
const server = createServer(async (req,res) => {
  try {
    const pathname = decodeURIComponent(new URL(req.url,'http://localhost').pathname);
    if (!pathname.startsWith('/bitfolio/')) throw new Error('Not found');
    const file = resolve(root, pathname.slice('/bitfolio/'.length) || 'index.html');
    if (!file.startsWith(root + '/')) throw new Error('Not found');
    const bytes = await readFile(file);res.writeHead(200,{'Content-Type':mime[extname(file)]||'application/octet-stream','Cache-Control':'no-store'});res.end(bytes);
  } catch { res.writeHead(404);res.end('{}'); }
});
const readState = page => page.evaluate(k=>JSON.parse(localStorage.getItem(k)),key);
const ensure = async (page, predicate) => { await page.waitForFunction(predicate); };
let browser;
(async () => {
  await new Promise(r=>server.listen(0,'127.0.0.1',r));
  const base=`http://127.0.0.1:${server.address().port}/bitfolio/`;
  browser=await chromium.launch({headless:true,...(process.env.PLAYWRIGHT_EXECUTABLE_PATH ? {executablePath:process.env.PLAYWRIGHT_EXECUTABLE_PATH,args:['--no-sandbox']} : {})});
  await mkdir(resolve(__dirname,'../test-results'),{recursive:true});
  for(const width of [1440,390]) {
    const context=await browser.newContext({viewport:{width,height:width===390?844:1050},serviceWorkers:'block'});
    const page=await context.newPage();const errors=[];page.on('pageerror',e=>errors.push(e.message));
    await page.route('https://api.coinbase.com/**',route=>route.fulfill({json:{data:{base:'BTC',currency:route.request().url().includes('USD')?'USD':'BRL',amount:route.request().url().includes('USD')?'58000':'310000'}}}));
    await page.goto(base);
    await page.locator('#quote-dot.live').waitFor();
    assert.equal(await page.locator('.hero-value').innerText(),'Vamos planejar?');
    assert.equal(await readState(page),null);
    await page.getByRole('button',{name:'Explorar exemplo'}).click();
    await page.locator('#demo-banner').waitFor();
    assert.match(await page.locator('.hero-value').innerText(),/51,7%/);
    await page.screenshot({path:resolve(__dirname,`../test-results/bitfolio-${width}.png`),fullPage:true});
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,`Overflow at ${width}`);
    // Demo changes are isolated; out-of-order use requires acknowledgement.
    await page.locator('[data-action="use"][data-threshold="60"]').click();
    await page.locator('#use-form [name="acknowledge"]').check();
    await page.locator('#use-form [name="amount"]').fill('1.500,00');
    await page.getByRole('button',{name:'Registrar uso',exact:true}).last().click();
    await page.locator('#modal').waitFor({state:'hidden'});
    assert.equal(await readState(page),null);
    await page.getByRole('button',{name:'Voltar aos meus dados →'}).click();
    assert.match(await page.locator('.reserve-value').innerText(),/0,00/);
    // Set an ATH and add real (synthetic) local reserve.
    await page.getByRole('button',{name:'Editar plano',exact:true}).click();
    await page.locator('#plan-form [name="ath"]').fill('100.000,00');
    await page.locator('#plan-form [name="date"]').fill('2025-10-06');
    await page.getByRole('button',{name:'Salvar plano'}).click();
    await page.locator('#modal').waitFor({state:'hidden'});
    await page.locator('.hero [data-action="move"]').click();
    await page.locator('#move-form [name="amount"]').fill('8.000,00');
    await page.getByRole('button',{name:'Salvar movimentação'}).click();
    await page.locator('#modal').waitFor({state:'hidden'});
    await page.locator('[data-action="use"][data-threshold="20"]').click();
    await page.locator('#use-form [name="amount"]').fill('1.250,50');
    await page.locator('#use-form [name="note"]').fill('<img src=x onerror=alert(1)>');
    await page.locator('#use-form [type="submit"]').click();
    await page.locator('#modal').waitFor({state:'hidden'});
    let s=await readState(page);assert.equal(s.movements.length,2);assert.equal(s.movements[1].amountCents,125050);
    // Reject an overdraft in the UI, preserving saved state.
    await page.locator('.hero [data-action="move"]').click();
    await page.locator('#move-form [name="kind"]').selectOption('withdraw');
    await page.locator('#move-form [name="amount"]').fill('9.000,00');
    await page.locator('#move-form [type="submit"]').click();
    await page.locator('#move-form .form-error').waitFor();assert.deepEqual(await readState(page),s);
    await page.getByRole('button',{name:'Fechar janela'}).click();
    // Navigation, escaped text and reload persistence.
    await page.locator(width===390?'#mobile-nav a[href="#movimentos"]':'#desktop-nav a[href="#movimentos"]').click();
    assert.equal(await page.locator('td img').count(),0);
    assert.match(await page.locator('table').innerText(),/<img src=x onerror=alert\(1\)>/);
    await page.reload();assert.deepEqual(await readState(page),s);
    // Export a valid JSON and restore it after an extra deposit.
    await page.goto(base+'#ajustes');
    const downloadPromise=page.waitForEvent('download');await page.getByRole('button',{name:'Exportar JSON',exact:true}).click();
    const download=await downloadPromise;const exported=await readFile(await download.path(),'utf8');
    assert.deepEqual(JSON.parse(exported).state,s);assert.match(JSON.parse(exported).exported_at,/-03:00$/);
    await page.locator('#backup-file').setInputFiles({name:'backup.json',mimeType:'application/json',buffer:Buffer.from(exported)});
    await page.getByRole('button',{name:'Substituir planejamento',exact:true}).click();await page.locator('#modal').waitFor({state:'hidden'});
    assert.deepEqual(await readState(page),s);
    // Invalid input does not replace anything.
    await page.locator('#backup-file').setInputFiles({name:'invalid.json',mimeType:'application/json',buffer:Buffer.from('{"application":"Other"}')});
    await ensure(page,()=>document.querySelector('#toast').textContent.includes('backup JSON'));assert.deepEqual(await readState(page),s);
    await page.locator('#privacy-toggle').click();assert.equal(await page.locator('body').evaluate(el=>el.classList.contains('mask-values')),true);
    assert.deepEqual(errors,[],`JS errors at ${width}`);await context.close();console.log(`PASS: ${width}px navigation, reserve, partial use, demo isolation, persistence, XSS, export/import, overdraft`);
  }
  // Service worker is tested separately, with no mocked market traffic or private APIs.
  const offlineContext=await browser.newContext();const offline=await offlineContext.newPage();
  await offline.goto(base);await offline.evaluate(()=>navigator.serviceWorker.ready);
  await offline.reload();await offline.waitForFunction(()=>!!navigator.serviceWorker.controller);
  await offline.getByRole('button',{name:'Explorar exemplo'}).click();
  const cachesBefore=await offline.evaluate(async()=>{const names=await caches.keys();return Promise.all(names.map(async n=>(await(await caches.open(n)).keys()).map(r=>r.url)))});
  assert.ok(cachesBefore.flat().length>=10);assert.ok(cachesBefore.flat().every(u=>!u.includes('/api/')&&!u.includes('coinbase')));
  await offlineContext.setOffline(true);await offline.reload();await offline.getByRole('button',{name:'Explorar exemplo'}).click();
  assert.match(await offline.locator('.hero-value').innerText(),/51,7%/);console.log('PASS: offline app shell at a subpath; API and quote data absent from cache');
  await offlineContext.close();
  console.log('All browser checks passed.');
})().catch(e=>{console.error(e);process.exitCode=1;}).finally(async()=>{await browser?.close();server.close();});
