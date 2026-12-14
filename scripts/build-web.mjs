import { cp, mkdir, rm } from 'node:fs/promises';
const root = new URL('../', import.meta.url);
await rm(new URL('dist/', root), { recursive: true, force: true });
await mkdir(new URL('dist/', root));
await cp(new URL('src/main/resources/static/', root), new URL('dist/', root), { recursive: true });
console.log('Bitfolio estático preparado em dist/. Sem backend, dados pessoais ou credenciais.');
