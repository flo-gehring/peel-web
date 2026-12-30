/** Retry-After accepts both seconds and an HTTP date. Bound malformed or extreme values. */
export function retryAfterSeconds(response: Response, fallback: number): number {
  const header = response.headers.get('Retry-After')
  const seconds =
    header === null
      ? fallback
      : /^\d+$/.test(header)
        ? Number(header)
        : (Date.parse(header) - Date.now()) / 1000
  return Number.isFinite(seconds) ? Math.min(300, Math.max(1, Math.ceil(seconds))) : fallback
}
