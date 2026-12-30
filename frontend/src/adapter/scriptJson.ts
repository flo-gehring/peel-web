import { isSafeNumber, LosslessNumber, parse, stringify } from 'lossless-json'

// Keep ordinary numbers convenient, but never round a JSON value on its way to PEEL.
export function parseScriptJson(text: string): unknown {
  return parse(text, null, (value) =>
    isSafeNumber(value) ? Number(value) : new LosslessNumber(value),
  )
}

export function stringifyScriptJson(value: unknown, space?: number): string {
  return stringify(value, null, space) ?? 'null'
}

export const scriptBodySerializer = (body: unknown): string => stringifyScriptJson(body)
