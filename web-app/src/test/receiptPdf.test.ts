import { describe, expect, it } from 'vitest';
import { buildTransactionReceiptPdf } from '../utils/receiptPdf';

describe('receiptPdf - Generación de comprobante PDF oficial', () => {
  it('genera un documento PDF válido con los datos enmascarados de la transacción', () => {
    const doc = buildTransactionReceiptPdf({
      folio: 'TX-20261130-PDF01',
      claveIdempotencia: 'WEB-UUID-1',
      numeroCuenta: '******7890',
      idServicio: '2284',
      nombreServicio: 'ABIB',
      idProducto: '14302',
      nombreProducto: 'ABIB 100',
      referencia: '******4567',
      monto: 100,
      estatus: 'EXITOSA',
      numAutorizacionProveedor: 'AUT-999111',
      mensaje: 'Operación autorizada por GestoPago.',
      fechaTransaccion: '2026-11-30T13:00:00',
    });

    const output = doc.output('datauristring');
    expect(output.startsWith('data:application/pdf')).toBe(true);
  });

  it('genera comprobante PDF para operación rechazada incluyendo motivo y leyenda del producto', () => {
    const doc = buildTransactionReceiptPdf({
      folio: 'TX-20261130-PDF02',
      claveIdempotencia: 'WEB-UUID-2',
      numeroCuenta: '******7890',
      idServicio: '2284',
      nombreServicio: 'Telcel',
      idProducto: '14302',
      nombreProducto: 'Recarga 100',
      referencia: '******4567',
      monto: 100,
      estatus: 'FALLIDA',
      mensaje: 'IP no autorizada por carrier.',
      leyendaProducto: 'Soporte *264 las 24 horas.',
      fechaTransaccion: '2026-11-30T13:05:00',
    });

    const output = doc.output('datauristring');
    expect(output.startsWith('data:application/pdf')).toBe(true);
  });
});
