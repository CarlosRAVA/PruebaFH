import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';
import 'package:uuid/uuid.dart';
import '../models/models.dart';
import '../providers/auth_provider.dart';
import '../providers/cart_provider.dart';
import '../services/api_client.dart';
import '../theme/app_theme.dart';
import '../utils/formatters.dart';
import '../utils/validators.dart';

class _BatchResult {
  final String nombre;
  final double monto;
  final String estado; // exitosa, pendiente, rechazada
  final String mensaje;
  final String? leyenda;
  final TransaccionResponse? tx;

  const _BatchResult({
    required this.nombre,
    required this.monto,
    required this.estado,
    required this.mensaje,
    this.leyenda,
    this.tx,
  });
}

class CartScreen extends StatefulWidget {
  final VoidCallback onExploreCatalog;

  const CartScreen({super.key, required this.onExploreCatalog});

  @override
  State<CartScreen> createState() => _CartScreenState();
}

class _CartScreenState extends State<CartScreen> {
  static const _uuid = Uuid();

  String? _selectedAccount;
  bool _isProcessing = false;
  bool _inFlight = false;
  String? _errorMsg;
  List<_BatchResult>? _results;

  Future<void> _checkout() async {
    if (_inFlight || _isProcessing) return;
    setState(() => _errorMsg = null);

    final auth = context.read<AuthProvider>();
    final cart = context.read<CartProvider>();
    final selected = cart.selectedItems;

    final accNum =
        _selectedAccount ?? auth.cuentaPrincipal?.numeroCuenta ?? '';
    final cuenta =
        auth.cuentas.where((c) => c.numeroCuenta == accNum).firstOrNull;

    if (cuenta == null) {
      setState(() => _errorMsg = 'Selecciona una cuenta de cargo válida.');
      return;
    }
    if (!cuenta.isActiva) {
      setState(
        () => _errorMsg =
            'La cuenta ${cuenta.numeroCuenta} está ${cuenta.estatus}. Solo puedes pagar desde una cuenta ACTIVA.',
      );
      return;
    }
    if (selected.isEmpty) {
      setState(() => _errorMsg = 'Selecciona al menos un producto para pagar.');
      return;
    }
    if (cart.selectedTotal > cuenta.saldo) {
      setState(() => _errorMsg = 'El total excede tu saldo disponible.');
      return;
    }

    for (final item in selected) {
      final campo = AppValidators.resolveServiceField(item.product);
      final refErr = AppValidators.validateServiceField(item.referencia, campo);
      if (refErr != null) {
        setState(() => _errorMsg = '${item.product.displayName}: $refErr');
        return;
      }
      final price = item.effectivePrice;
      if (!price.isFinite || price < 1 || price > 50000) {
        setState(
          () => _errorMsg =
              'El importe de ${item.product.displayName} debe estar entre \$1.00 y \$50,000.00 MXN.',
        );
        return;
      }
    }

    _inFlight = true;
    setState(() => _isProcessing = true);

    final batch = <_BatchResult>[];
    final toRemove = <String>[];
    var okCount = 0;

    for (final item in selected) {
      final monto = double.parse(item.effectivePrice.toStringAsFixed(2));
      final keyIdem = 'FLUTTER-CART-${item.product.key}-${_uuid.v4()}';
      try {
        final res = await auth.api.pagar(
          claveIdempotencia: keyIdem,
          numeroCuenta: cuenta.numeroCuenta,
          idServicio: item.product.idServicio,
          idProducto: item.product.key,
          monto: monto,
          referencia: item.referencia.trim(),
        );
        okCount++;
        toRemove.add(item.product.key);
        batch.add(
          _BatchResult(
            nombre: item.product.displayName,
            monto: monto,
            estado: 'exitosa',
            mensaje: res.mensaje ?? 'Autorizada por GestoPago',
            leyenda: res.leyendaProducto ??
                item.product.leyenda ??
                item.product.descripcion,
            tx: res,
          ),
        );
      } on ApiException catch (e) {
        TransaccionResponse? txErr;
        if (e.data is Map<String, dynamic>) {
          txErr = TransaccionResponse.fromJson(e.data as Map<String, dynamic>);
        }
        final isPending = e.status == 504 ||
            e.status == 409 ||
            (e.status == 502 && txErr != null && txErr.folio.isNotEmpty);

        if (isPending) {
          toRemove.add(item.product.key);
          await auth.setPendingTx(
            PendingTxInfo(
              claveIdempotencia: keyIdem,
              folio: txErr?.folio,
              producto: item.product.displayName,
              monto: monto,
              referencia: item.referencia.trim(),
              timestamp: DateTime.now().millisecondsSinceEpoch,
            ),
          );
          batch.add(
            _BatchResult(
              nombre: item.product.displayName,
              monto: monto,
              estado: 'pendiente',
              mensaje:
                  '${e.message} (Retirado del carrito para evitar doble cobro).',
              tx: txErr,
            ),
          );
        } else {
          batch.add(
            _BatchResult(
              nombre: item.product.displayName,
              monto: monto,
              estado: 'rechazada',
              mensaje: e.message,
              leyenda: item.product.leyenda ?? item.product.descripcion,
            ),
          );
        }
      } catch (_) {
        batch.add(
          _BatchResult(
            nombre: item.product.displayName,
            monto: monto,
            estado: 'rechazada',
            mensaje: 'Error inesperado al procesar pago.',
          ),
        );
      }
    }

    if (toRemove.isNotEmpty) {
      cart.removeMany(toRemove);
    }
    await auth.refreshCuentas();

    _inFlight = false;
    if (mounted) {
      setState(() {
        _results = batch;
        _isProcessing = false;
      });
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            'Checkout finalizado: $okCount de ${batch.length} pago(s) exitosos.',
          ),
        ),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthProvider>();
    final cart = context.watch<CartProvider>();
    final cuentas = auth.cuentas;
    final activeAcc = _selectedAccount ??
        auth.cuentaPrincipal?.numeroCuenta ??
        (cuentas.isNotEmpty ? cuentas.first.numeroCuenta : null);
    final cuentaActual =
        cuentas.where((c) => c.numeroCuenta == activeAcc).firstOrNull;
    final saldoInsuficiente =
        cuentaActual != null && cart.selectedTotal > cuentaActual.saldo;
    final cuentaInactiva = cuentaActual == null || !cuentaActual.isActiva;

    return PopScope(
      canPop: !_isProcessing,
      child: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              Text(
                'Carrito y Checkout',
                style: Theme.of(context)
                    .textTheme
                    .titleLarge
                    ?.copyWith(fontWeight: FontWeight.w800),
              ),
              if (cart.items.isNotEmpty)
                TextButton.icon(
                  onPressed: _isProcessing ? null : cart.clearCart,
                  icon: const Icon(Icons.delete_outline, size: 18),
                  label: const Text('Vaciar'),
                ),
            ],
          ),
          const SizedBox(height: 10),
          if (_errorMsg != null) ...[
            Container(
              padding: const EdgeInsets.all(12),
              margin: const EdgeInsets.only(bottom: 12),
              decoration: BoxDecoration(
                color: AppColors.danger.withValues(alpha: 0.12),
                borderRadius: BorderRadius.circular(10),
              ),
              child: Text(
                _errorMsg!,
                style: const TextStyle(
                  color: AppColors.danger,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ),
          ],
          if (_results != null) ...[
            Card(
              child: Padding(
                padding: const EdgeInsets.all(14),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const Text(
                      'Resumen de Ejecución',
                      style:
                          TextStyle(fontWeight: FontWeight.w800, fontSize: 15),
                    ),
                    const SizedBox(height: 8),
                    ..._results!.map(
                      (r) => ListTile(
                        contentPadding: EdgeInsets.zero,
                        leading: Icon(
                          r.estado == 'exitosa'
                              ? Icons.check_circle
                              : r.estado == 'pendiente'
                                  ? Icons.schedule
                                  : Icons.cancel,
                          color: r.estado == 'exitosa'
                              ? AppColors.success
                              : r.estado == 'pendiente'
                                  ? AppColors.warning
                                  : AppColors.danger,
                        ),
                        title: Text(
                          '${r.nombre} — ${AppFormatters.currency(r.monto)}',
                          style: const TextStyle(fontWeight: FontWeight.w700),
                        ),
                        subtitle: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(r.mensaje),
                            if ((r.tx?.leyendaProducto ?? r.leyenda) != null &&
                                (r.tx?.leyendaProducto ?? r.leyenda)!
                                    .trim()
                                    .isNotEmpty) ...[
                              const SizedBox(height: 4),
                              Text(
                                'Leyenda: ${(r.tx?.leyendaProducto ?? r.leyenda)!.trim()}',
                                style: const TextStyle(
                                  fontSize: 12,
                                  fontWeight: FontWeight.w600,
                                ),
                              ),
                            ],
                          ],
                        ),
                        trailing: r.tx != null && r.estado == 'exitosa'
                            ? Row(
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  IconButton(
                                    tooltip: 'Reenviar ticket al correo',
                                    icon: const Icon(
                                      Icons.mail_outline,
                                      size: 18,
                                    ),
                                    onPressed: () async {
                                      try {
                                        final upd = await auth.api.reenviarTicket(
                                          folio: r.tx!.folio,
                                        );
                                        if (!context.mounted) return;
                                        ScaffoldMessenger.of(context)
                                            .showSnackBar(
                                          SnackBar(
                                            content: Text(
                                              upd.ticketEnviadoCorreo
                                                  ? 'Ticket enviado a ${upd.correoTicket ?? 'tu correo'}.'
                                                  : 'Ticket generado; verifica SMTP/Webhook en backend.',
                                            ),
                                          ),
                                        );
                                      } on ApiException catch (e) {
                                        if (!context.mounted) return;
                                        ScaffoldMessenger.of(context)
                                            .showSnackBar(
                                          SnackBar(content: Text(e.message)),
                                        );
                                      }
                                    },
                                  ),
                                  IconButton(
                                    tooltip: 'Copiar recibo',
                                    icon: const Icon(
                                      Icons.copy_outlined,
                                      size: 18,
                                    ),
                                    onPressed: () {
                                      Clipboard.setData(
                                        ClipboardData(
                                          text: AppFormatters.buildReceiptText(
                                            r.tx!,
                                          ),
                                        ),
                                      );
                                      ScaffoldMessenger.of(context)
                                          .showSnackBar(
                                        const SnackBar(
                                          content: Text('Recibo copiado.'),
                                        ),
                                      );
                                    },
                                  ),
                                ],
                              )
                            : null,
                      ),
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(height: 14),
          ],
          if (cart.items.isEmpty)
            Card(
              child: Padding(
                padding: const EdgeInsets.all(28),
                child: Column(
                  children: [
                    const Icon(Icons.shopping_cart_outlined,
                        size: 46, color: Colors.grey),
                    const SizedBox(height: 10),
                    const Text('Tu carrito de pagos está vacío.'),
                    const SizedBox(height: 14),
                    FilledButton.icon(
                      onPressed: widget.onExploreCatalog,
                      icon: const Icon(Icons.shopping_bag_outlined, size: 18),
                      label: const Text('Explorar catálogo'),
                    ),
                  ],
                ),
              ),
            )
          else ...[
            ...cart.items.map(
              (item) => Padding(
                padding: const EdgeInsets.only(bottom: 12),
                child: Card(
                  child: Padding(
                    padding: const EdgeInsets.all(14),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Row(
                          children: [
                            Checkbox(
                              value: item.selected,
                              onChanged: _isProcessing
                                  ? null
                                  : (_) => cart.toggleSelect(item.product.key),
                            ),
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(
                                    item.product.displayName,
                                    style: const TextStyle(
                                      fontWeight: FontWeight.w800,
                                    ),
                                  ),
                                  Text(
                                    item.product.servicio,
                                    style:
                                        Theme.of(context).textTheme.bodySmall,
                                  ),
                                ],
                              ),
                            ),
                            IconButton(
                              onPressed: _isProcessing
                                  ? null
                                  : () => cart.removeItem(item.product.key),
                              icon: const Icon(Icons.delete_outline),
                            ),
                          ],
                        ),
                        const SizedBox(height: 8),
                        Builder(
                          builder: (_) {
                            final campo =
                                AppValidators.resolveServiceField(item.product);
                            final liveRefErr = item.referencia.isNotEmpty
                                ? AppValidators.validateServiceField(
                                    item.referencia,
                                    campo,
                                  )
                                : null;
                            return TextFormField(
                              initialValue: item.referencia,
                              enabled: !_isProcessing,
                              maxLength: campo.maxLength,
                              keyboardType: campo.numericOnly
                                  ? TextInputType.phone
                                  : TextInputType.text,
                              inputFormatters: campo.numericOnly
                                  ? [
                                      FilteringTextInputFormatter.digitsOnly,
                                      LengthLimitingTextInputFormatter(
                                          campo.maxLength),
                                    ]
                                  : campo.kind ==
                                          ServiceFieldKind.referenciaServicio
                                      ? [
                                          FilteringTextInputFormatter.deny(
                                              RegExp(r'\s')),
                                          LengthLimitingTextInputFormatter(
                                              campo.maxLength),
                                        ]
                                      : null,
                              decoration: InputDecoration(
                                labelText: '${campo.label} *',
                                hintText: campo.placeholder,
                                helperText: campo.helperText,
                                helperMaxLines: 2,
                                errorText: liveRefErr,
                                counterText: '',
                              ),
                              onChanged: (v) =>
                                  cart.updateReferencia(item.product.key, v),
                            );
                          },
                        ),
                        const SizedBox(height: 8),
                        TextFormField(
                          initialValue: item.product.isVariableAmount
                              ? item.montoVariable
                              : item.product.precio.toStringAsFixed(2),
                          enabled:
                              !_isProcessing && item.product.isVariableAmount,
                          keyboardType: const TextInputType.numberWithOptions(
                            decimal: true,
                          ),
                          decoration: InputDecoration(
                            labelText: item.product.isVariableAmount
                                ? 'Importe variable (MXN) *'
                                : 'Importe fijo (MXN)',
                            prefixText: '\$ ',
                            errorText: item.product.isVariableAmount &&
                                    item.montoVariable.isNotEmpty
                                ? AppValidators.amountRange(item.montoVariable)
                                : null,
                          ),
                          onChanged: (v) =>
                              cart.updateMontoVariable(item.product.key, v),
                        ),
                        if ((item.product.leyenda ?? item.product.descripcion)
                            .trim()
                            .isNotEmpty) ...[
                          const SizedBox(height: 10),
                          Container(
                            padding: const EdgeInsets.all(10),
                            decoration: BoxDecoration(
                              color: Theme.of(context)
                                  .colorScheme
                                  .surfaceContainerHighest
                                  .withValues(alpha: 0.45),
                              borderRadius: BorderRadius.circular(10),
                              border: const Border(
                                left: BorderSide(
                                  color: AppColors.primary,
                                  width: 3,
                                ),
                              ),
                            ),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                const Text(
                                  'LEYENDA DEL PRODUCTO',
                                  style: TextStyle(
                                    fontSize: 10.5,
                                    fontWeight: FontWeight.w800,
                                    color: AppColors.primary,
                                  ),
                                ),
                                const SizedBox(height: 3),
                                Text(
                                  (item.product.leyenda != null &&
                                          item.product.leyenda!
                                              .trim()
                                              .isNotEmpty)
                                      ? item.product.leyenda!
                                      : item.product.descripcion,
                                  style: const TextStyle(
                                    fontSize: 12,
                                    height: 1.35,
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ],
                      ],
                    ),
                  ),
                ),
              ),
            ),
            Card(
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    const Text(
                      'Resumen de Pago',
                      style:
                          TextStyle(fontWeight: FontWeight.w800, fontSize: 16),
                    ),
                    const SizedBox(height: 12),
                    DropdownButtonFormField<String>(
                      initialValue: activeAcc,
                      decoration:
                          const InputDecoration(labelText: 'Cuenta de cargo'),
                      items: cuentas
                          .map(
                            (c) => DropdownMenuItem(
                              value: c.numeroCuenta,
                              child: Text(
                                '${AppFormatters.maskAccount(c.numeroCuenta)} · ${AppFormatters.currency(c.saldo)} (${c.estatus})',
                                overflow: TextOverflow.ellipsis,
                              ),
                            ),
                          )
                          .toList(),
                      onChanged: _isProcessing
                          ? null
                          : (v) => setState(() => _selectedAccount = v),
                    ),
                    const SizedBox(height: 12),
                    Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        const Text('Servicios seleccionados:'),
                        Text(
                          '${cart.selectedItems.length}',
                          style: const TextStyle(fontWeight: FontWeight.w700),
                        ),
                      ],
                    ),
                    const SizedBox(height: 6),
                    Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        const Text('Total a pagar:'),
                        Text(
                          AppFormatters.currency(cart.selectedTotal),
                          style: const TextStyle(
                            fontWeight: FontWeight.w800,
                            fontSize: 17,
                          ),
                        ),
                      ],
                    ),
                    if (saldoInsuficiente) ...[
                      const SizedBox(height: 10),
                      const Text(
                        'El total excede tu saldo disponible.',
                        style: TextStyle(
                          color: AppColors.danger,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ],
                    const SizedBox(height: 14),
                    FilledButton(
                      onPressed: _isProcessing ||
                              cart.selectedItems.isEmpty ||
                              saldoInsuficiente ||
                              cuentaInactiva
                          ? null
                          : _checkout,
                      child: Text(
                        _isProcessing
                            ? 'Procesando operaciones...'
                            : 'Pagar ${AppFormatters.currency(cart.selectedTotal)}',
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }
}
