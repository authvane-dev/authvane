import { createHmac } from 'node:crypto';

const BASE32_ALPHABET = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';

export function decodeBase32(input: string): Buffer {
  const cleaned = input.toUpperCase().replace(/[\s=-]/g, '');
  let bits = 0;
  let value = 0;
  const bytes: number[] = [];

  for (const ch of cleaned) {
    const idx = BASE32_ALPHABET.indexOf(ch);
    if (idx === -1) {
      throw new Error(`Invalid Base32 character: ${ch}`);
    }
    value = (value << 5) | idx;
    bits += 5;
    if (bits >= 8) {
      bytes.push((value >>> (bits - 8)) & 0xff);
      bits -= 8;
    }
  }
  return Buffer.from(bytes);
}

export function currentTotpStep(nowMs = Date.now(), periodSeconds = 30): number {
  return Math.floor(nowMs / 1000 / periodSeconds);
}

export function generateTotp(
  secret: string,
  step: number = currentTotpStep(),
  digits = 6,
): string {
  const key = decodeBase32(secret);
  const counter = Buffer.alloc(8);
  counter.writeBigUInt64BE(BigInt(step));

  const digest = createHmac('sha1', key).update(counter).digest();
  const offset = digest[digest.length - 1] & 0x0f;
  const binary =
    ((digest[offset] & 0x7f) << 24) |
    ((digest[offset + 1] & 0xff) << 16) |
    ((digest[offset + 2] & 0xff) << 8) |
    (digest[offset + 3] & 0xff);

  return (binary % 10 ** digits).toString().padStart(digits, '0');
}

export async function generateFreshTotp(
  secret: string,
  options: { afterStep?: number; minRemainingMs?: number; periodSeconds?: number; digits?: number } = {},
): Promise<{ code: string; step: number }> {
  const periodSeconds = options.periodSeconds ?? 30;
  const periodMs = periodSeconds * 1000;
  const minRemainingMs = options.minRemainingMs ?? 3000;
  const digits = options.digits ?? 6;

  for (;;) {
    const now = Date.now();
    const step = currentTotpStep(now, periodSeconds);
    const remainingMs = periodMs - (now % periodMs);

    if (options.afterStep !== undefined && step <= options.afterStep) {
      await new Promise((resolve) => setTimeout(resolve, Math.min(remainingMs + 50, 1000)));
      continue;
    }
    if (remainingMs < minRemainingMs) {
      await new Promise((resolve) => setTimeout(resolve, remainingMs + 50));
      continue;
    }

    return { code: generateTotp(secret, step, digits), step };
  }
}
