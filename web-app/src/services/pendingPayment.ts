export interface PendingPaymentRecord {
  claveIdempotencia: string;
  folio?: string;
  productoNombre: string;
  monto: number;
  creadoEn: string;
}

const PENDING_TX_KEY = 'gp_web_pending_tx';

export function getPendingPayment(): PendingPaymentRecord | null {
  try {
    const raw = sessionStorage.getItem(PENDING_TX_KEY);
    if (!raw) return null;
    return JSON.parse(raw) as PendingPaymentRecord;
  } catch {
    return null;
  }
}

export function savePendingPayment(record: PendingPaymentRecord): void {
  try {
    sessionStorage.setItem(PENDING_TX_KEY, JSON.stringify(record));
  } catch {
    // Ignorar errores de cuota de almacenamiento
  }
}

export function clearPendingPayment(): void {
  try {
    sessionStorage.removeItem(PENDING_TX_KEY);
  } catch {
    // Ignorar errores de limpieza
  }
}
