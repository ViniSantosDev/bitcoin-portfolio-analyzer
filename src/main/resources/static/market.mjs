import { MAX_CENTS } from './model.mjs';
export const QUOTE_TTL = 120_000;
export function parseSpot(data, currency) {
  if (!data?.data || data.data.currency !== currency || (data.data.base && data.data.base !== 'BTC') || typeof data.data.amount !== 'string' || !/^\d+(\.\d+)?$/.test(data.data.amount)) throw new Error('Resposta de cotação inválida.');
  const cents = Math.round(Number(data.data.amount) * 100);
  if (!Number.isSafeInteger(cents) || cents <= 0 || cents > MAX_CENTS) throw new Error('Preço fora do intervalo aceito.');
  return cents;
}
export async function fetchQuotes(fetcher = fetch) {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 8000);
  try {
    const [usdCents, brlCents] = await Promise.all(['USD', 'BRL'].map(async currency => {
      const response = await fetcher(`https://api.coinbase.com/v2/prices/BTC-${currency}/spot`, { signal: controller.signal, cache: 'no-store', credentials: 'omit', referrerPolicy: 'no-referrer' });
      if (!response.ok) throw new Error('Provedor temporariamente indisponível.');
      return parseSpot(await response.json(), currency);
    }));
    return { usdCents, brlCents, at: new Date().toISOString(), source: 'Coinbase' };
  } finally { clearTimeout(timeout); }
}
export function usableQuote(quote, now = Date.now()) {
  if (!quote || !Number.isFinite(Date.parse(quote.at))) return null;
  const age = now - Date.parse(quote.at);
  return age >= 0 && age <= QUOTE_TTL ? quote : null;
}
