// A quote outage does not mean the local portfolio API is unavailable.
export async function detectBackend(endpoint, fetcher = fetch) {
  try {
    const response = await fetcher(endpoint, { cache: 'no-store', signal: AbortSignal.timeout(8000) });
    if (![200, 503].includes(response.status)) return false;
    const body = await response.json();
    return body?.moeda === 'BRL' && ['ATUAL', 'DESATUALIZADA', 'INDISPONIVEL'].includes(body.estado);
  } catch { return false; }
}
