import { validateState, initialState, brasiliaTime } from './model.mjs';
export const STORAGE_KEY = 'bitfolio-planner-v1';
export function readState(storage) {
  const raw = storage.getItem(STORAGE_KEY);
  return raw === null ? initialState() : validateState(JSON.parse(raw));
}
export function saveState(storage, state) {
  const clean = validateState(state);
  storage.setItem(STORAGE_KEY, JSON.stringify(clean));
  return clean;
}
export function backup(state) {
  return JSON.stringify({ application: 'Bitfolio', exported_at: brasiliaTime(), state: validateState(state) }, null, 2);
}
export function parseBackup(text) {
  if (new TextEncoder().encode(text).length > 5_242_880) throw new Error('O backup deve ter até 5 MiB.');
  const data = JSON.parse(text);
  if (data?.application !== 'Bitfolio') throw new Error('Escolha um backup JSON do planejamento Bitfolio.');
  return validateState(data.state);
}
