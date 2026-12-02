import { CURRENCY_META, CurrencyCode } from '../config/brand';

export function formatCurrency(amount: number | string | undefined | null, currency: string): string {
  const num = typeof amount === 'string' ? parseFloat(amount) : (amount ?? 0);
  const code = (currency?.toUpperCase() || 'USD') as CurrencyCode;
  const meta = CURRENCY_META[code];
  const decimals = meta?.decimals ?? 2;
  try {
    return new Intl.NumberFormat('en-US', {
      style: 'currency',
      currency: code,
      minimumFractionDigits: decimals,
      maximumFractionDigits: decimals,
    }).format(Number.isFinite(num) ? num : 0);
  } catch {
    return `${meta?.symbol ?? ''}${num.toFixed(decimals)} ${code}`;
  }
}

export function formatDateTime(iso: string | undefined | null): string {
  if (!iso) return '—';
  return new Date(iso).toLocaleString('en-US', {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function newIdempotencyKey(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `idem-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

export function downloadTextReceipt(filename: string, content: string): void {
  const blob = new Blob([content], { type: 'text/plain;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}
