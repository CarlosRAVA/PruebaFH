import { jsPDF } from 'jspdf';
import { TransaccionResponse } from '../types/models';
import { formatCurrency, formatDateTime } from './format';

function sanitizeFilePart(value: string | undefined | null, fallback: string): string {
  const clean = (value || '')
    .trim()
    .replace(/[^a-zA-Z0-9_-]+/g, '_')
    .replace(/^_+|_+$/g, '');
  return clean || fallback;
}

function getStatusPalette(status?: string): {
  label: string;
  bg: [number, number, number];
  fg: [number, number, number];
} {
  switch (status) {
    case 'EXITOSA':
      return { label: 'APROBADA', bg: [220, 252, 231], fg: [21, 128, 61] };
    case 'CONCILIADA_EXITOSA':
      return { label: 'CONCILIADA EXITOSA', bg: [220, 252, 231], fg: [21, 128, 61] };
    case 'EN_CONCILIACION':
    case 'PROCESANDO':
      return { label: 'EN CONCILIACIÓN', bg: [254, 243, 199], fg: [180, 83, 9] };
    default:
      return { label: status || 'PROCESADA', bg: [254, 226, 226], fg: [185, 28, 28] };
  }
}

export function buildTransactionReceiptPdf(tx: TransaccionResponse): jsPDF {
  const doc = new jsPDF({ unit: 'mm', format: 'a4' });
  const pageWidth = doc.internal.pageSize.getWidth();
  const palette = getStatusPalette(tx.estatus);

  // Header band
  doc.setFillColor(15, 23, 42);
  doc.rect(0, 0, pageWidth, 38, 'F');

  doc.setTextColor(255, 255, 255);
  doc.setFont('helvetica', 'bold');
  doc.setFontSize(20);
  doc.text('GestoPago Digital', 18, 18);

  doc.setFont('helvetica', 'normal');
  doc.setFontSize(10);
  doc.setTextColor(203, 213, 225);
  doc.text('Comprobante Oficial de Operación Comercial', 18, 26);

  // Status badge on header right
  doc.setFillColor(...palette.bg);
  doc.roundedRect(pageWidth - 68, 12, 50, 11, 3, 3, 'F');
  doc.setTextColor(...palette.fg);
  doc.setFont('helvetica', 'bold');
  doc.setFontSize(9);
  doc.text(palette.label, pageWidth - 43, 19, { align: 'center' });

  // Amount highlight box
  doc.setFillColor(248, 250, 252);
  doc.setDrawColor(226, 232, 240);
  doc.roundedRect(18, 48, pageWidth - 36, 28, 4, 4, 'FD');

  doc.setTextColor(100, 116, 139);
  doc.setFont('helvetica', 'bold');
  doc.setFontSize(9);
  doc.text('IMPORTE TOTAL PAGADO', 26, 57);

  doc.setTextColor(15, 23, 42);
  doc.setFontSize(22);
  doc.text(formatCurrency(tx.monto), 26, 69);

  // Details table
  const rows: Array<[string, string]> = [
    ['Folio de transacción', tx.folio || 'N/A'],
    ['Fecha y hora', formatDateTime(tx.fechaTransaccion)],
    ['Proveedor / Servicio', `${tx.nombreServicio || 'N/A'} (ID ${tx.idServicio || '-'})`],
    ['Producto adquirido', `${tx.nombreProducto || 'N/A'} (ID ${tx.idProducto || '-'})`],
    ['Número de autorización', tx.numAutorizacionProveedor || 'N/A'],
    ['Cuenta de cargo (protegida)', tx.numeroCuenta || 'N/A'],
    ['Referencia / Teléfono', tx.referencia || 'N/A'],
    ['Estatus final', tx.estatus || 'N/A'],
    ['Clave de idempotencia', tx.claveIdempotencia || 'N/A'],
  ];

  let y = 90;
  doc.setFontSize(10);
  rows.forEach(([label, value], idx) => {
    if (idx % 2 === 0) {
      doc.setFillColor(248, 250, 252);
      doc.rect(18, y - 6, pageWidth - 36, 10, 'F');
    }
    doc.setFont('helvetica', 'bold');
    doc.setTextColor(71, 85, 105);
    doc.text(label, 22, y);

    doc.setFont('helvetica', 'normal');
    doc.setTextColor(15, 23, 42);
    doc.text(String(value).slice(0, 62), pageWidth - 22, y, { align: 'right' });
    y += 11;
  });

  const esRechazada = tx.estatus === 'FALLIDA' || tx.estatus === 'CONCILIADA_REEMBOLSADA';
  if (esRechazada && tx.mensaje) {
    y += 6;
    doc.setFillColor(254, 242, 242);
    doc.setDrawColor(252, 165, 165);
    const msgLines = doc.splitTextToSize(tx.mensaje, pageWidth - 44);
    const msgHeight = Math.max(16, 10 + msgLines.length * 4.5);
    doc.roundedRect(18, y - 4, pageWidth - 36, msgHeight, 3, 3, 'FD');
    doc.setFont('helvetica', 'bold');
    doc.setFontSize(9);
    doc.setTextColor(185, 28, 28);
    doc.text('Motivo del rechazo:', 22, y + 2);
    doc.setFont('helvetica', 'normal');
    doc.setTextColor(127, 29, 29);
    doc.text(msgLines, 22, y + 8);
    y += msgHeight + 4;
  }

  const leyendaTexto =
    tx.leyendaProducto || 'Conserva tu comprobante de pago para cualquier aclaración.';
  if (leyendaTexto) {
    y += 4;
    const legendLines = doc.splitTextToSize(leyendaTexto, pageWidth - 44);
    const legendHeight = Math.min(54, Math.max(18, 12 + legendLines.length * 4.5));
    if (y + legendHeight < 268) {
      doc.setFillColor(248, 250, 252);
      doc.setDrawColor(148, 163, 184);
      doc.roundedRect(18, y - 4, pageWidth - 36, legendHeight, 3, 3, 'FD');
      doc.setFont('helvetica', 'bold');
      doc.setFontSize(9);
      doc.setTextColor(15, 23, 42);
      doc.text('Leyenda e instrucciones del producto:', 22, y + 2);
      doc.setFont('helvetica', 'normal');
      doc.setFontSize(8.5);
      doc.setTextColor(51, 65, 85);
      doc.text(legendLines, 22, y + 8);
    }
  }

  // Footer
  doc.setDrawColor(226, 232, 240);
  doc.line(18, 272, pageWidth - 18, 272);
  doc.setFontSize(8);
  doc.setTextColor(100, 116, 139);
  doc.text(
    'Documento generado automáticamente por GestoPago Digital. Datos sensibles enmascarados por seguridad.',
    pageWidth / 2,
    279,
    { align: 'center' }
  );

  return doc;
}

export function downloadTransactionReceiptPdf(tx: TransaccionResponse): string {
  const doc = buildTransactionReceiptPdf(tx);
  const filename = `Comprobante_GestoPago_${sanitizeFilePart(tx.folio, 'Operacion')}.pdf`;
  doc.save(filename);
  return filename;
}
