export function formatCurrency(amount: number | string | undefined | null): string {
  const num = Number(amount ?? 0);
  if (!Number.isFinite(num)) return '$0.00 MXN';
  return `$${num.toLocaleString('es-MX', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })} MXN`;
}

export function formatDateTime(iso: string | undefined | null): string {
  if (!iso) return 'N/A';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString('es-MX', {
    year: 'numeric',
    month: 'short',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function maskAccountNumber(account: string | undefined | null): string {
  if (!account) return '****';
  const clean = account.trim();
  if (clean.length <= 4) return '****';
  return `******${clean.slice(-4)}`;
}
