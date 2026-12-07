import 'package:intl/intl.dart';
import '../models/models.dart';

class AppFormatters {
  static final NumberFormat _currency = NumberFormat('#,##0.00', 'en_US');

  static String currency(double amount) {
    return '\$${_currency.format(amount)} MXN';
  }

  static String dateTime(String? iso) {
    if (iso == null || iso.trim().isEmpty) return '-';
    final dt = DateTime.tryParse(iso);
    if (dt == null) return iso;
    final local = dt.toLocal();
    String two(int n) => n.toString().padLeft(2, '0');
    return '${two(local.day)}/${two(local.month)}/${local.year} '
        '${two(local.hour)}:${two(local.minute)}';
  }

  static String maskAccount(String account) {
    final trimmed = account.trim();
    if (trimmed.length <= 4) return trimmed;
    return '•••• ${trimmed.substring(trimmed.length - 4)}';
  }

  static String buildReceiptText(TransaccionResponse tx) {
    final buffer = StringBuffer()
      ..writeln('==============================')
      ..writeln('   GESTOPAGO DIGITAL - RECIBO')
      ..writeln('==============================')
      ..writeln('Folio: ${tx.folio}')
      ..writeln('Estatus: ${tx.estatus}')
      ..writeln('Fecha: ${dateTime(tx.fechaTransaccion)}')
      ..writeln('Producto: ${tx.nombreProducto ?? '-'}')
      ..writeln('Servicio: ${tx.nombreServicio ?? '-'}')
      ..writeln('Referencia: ${tx.referencia ?? '-'}')
      ..writeln('Cuenta: ${tx.numeroCuenta ?? '-'}')
      ..writeln('Importe: ${currency(tx.monto)}');
    if (tx.numAutorizacion != null && tx.numAutorizacion!.isNotEmpty) {
      buffer.writeln('Autorizacion: ${tx.numAutorizacion}');
    }
    if (tx.saldoPosterior != null) {
      buffer.writeln('Saldo posterior: ${currency(tx.saldoPosterior!)}');
    }
    if (tx.leyendaProducto != null && tx.leyendaProducto!.trim().isNotEmpty) {
      buffer
        ..writeln('------------------------------')
        ..writeln('LEYENDA DEL PRODUCTO:')
        ..writeln(tx.leyendaProducto!.trim());
    }
    buffer.writeln('==============================');
    return buffer.toString();
  }
}
