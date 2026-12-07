import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';
import 'package:uuid/uuid.dart';
import '../models/models.dart';
import '../providers/auth_provider.dart';
import '../services/api_client.dart';
import '../theme/app_theme.dart';
import '../utils/formatters.dart';
import '../utils/validators.dart';
import 'status_badge.dart';

enum _PurchaseStep { capture, confirm, result }

enum _ResultKind { exitosa, rechazada, pendiente }

class PurchaseModal extends StatefulWidget {
  final CatProduct product;
  final VoidCallback? onSuccess;

  const PurchaseModal({
    super.key,
    required this.product,
    this.onSuccess,
  });

  @override
  State<PurchaseModal> createState() => _PurchaseModalState();
}

class _PurchaseModalState extends State<PurchaseModal> {
  static const _uuid = Uuid();

  final _referenciaCtrl = TextEditingController();
  late final TextEditingController _montoCtrl;

  _PurchaseStep _step = _PurchaseStep.capture;
  _ResultKind? _resultKind;
  String? _selectedAccount;
  String _claveIdempotencia = '';
  bool _isSubmitting = false;
  bool _inFlight = false;
  bool _checkingStatus = false;
  bool _resendingTicket = false;
  String? _refError;
  String? _montoError;
  String? _errorMsg;
  String? _resultMsg;
  TransaccionResponse? _txResult;

  @override
  void initState() {
    super.initState();
    _montoCtrl = TextEditingController(
      text: widget.product.isVariableAmount
          ? ''
          : widget.product.precio.toStringAsFixed(2),
    );
    _claveIdempotencia = 'FLUTTER-${_uuid.v4()}';
    final auth = context.read<AuthProvider>();
    _selectedAccount = auth.cuentaPrincipal?.numeroCuenta ??
        auth.session?.numeroCuenta ??
        '';
  }

  @override
  void dispose() {
    _referenciaCtrl.dispose();
    _montoCtrl.dispose();
    super.dispose();
  }

  double get _montoValue => widget.product.isVariableAmount
      ? (double.tryParse(_montoCtrl.text.trim()) ?? 0.0)
      : widget.product.precio;

  ServiceFieldConfig get _campoServicio =>
      AppValidators.resolveServiceField(widget.product);

  void _goToConfirm() {
    setState(() => _errorMsg = null);
    final auth = context.read<AuthProvider>();
    final cuenta = auth.cuentas
        .where((c) => c.numeroCuenta == _selectedAccount)
        .firstOrNull;

    if (cuenta == null) {
      setState(() => _errorMsg = 'Selecciona una cuenta de cargo válida.');
      return;
    }
    if (!cuenta.isActiva) {
      setState(
        () => _errorMsg =
            'La cuenta ${cuenta.numeroCuenta} está ${cuenta.estatus}. Solo puedes operar con cuentas ACTIVAS.',
      );
      return;
    }

    final refErr =
        AppValidators.validateServiceField(_referenciaCtrl.text, _campoServicio);
    if (refErr != null) {
      setState(() => _errorMsg = refErr);
      return;
    }

    if (widget.product.isVariableAmount) {
      final amtErr = AppValidators.amountRange(_montoCtrl.text);
      if (amtErr != null) {
        setState(() => _errorMsg = amtErr);
        return;
      }
    }

    if (_montoValue > cuenta.saldo) {
      setState(
        () => _errorMsg =
            'Saldo insuficiente (${AppFormatters.currency(cuenta.saldo)} disponible).',
      );
      return;
    }

    setState(() => _step = _PurchaseStep.confirm);
  }

  Future<void> _executePayment() async {
    if (_inFlight || _isSubmitting) return;
    _inFlight = true;
    setState(() {
      _isSubmitting = true;
      _errorMsg = null;
    });

    final auth = context.read<AuthProvider>();
    final cuentaNum = _selectedAccount ?? '';
    final monto = double.parse(_montoValue.toStringAsFixed(2));
    final referencia = _referenciaCtrl.text.trim();

    try {
      final res = await auth.api.pagar(
        claveIdempotencia: _claveIdempotencia,
        numeroCuenta: cuentaNum,
        idServicio: widget.product.idServicio,
        idProducto: widget.product.key,
        monto: monto,
        referencia: referencia,
      );

      await auth.setPendingTx(null);
      await auth.refreshCuentas();
      if (!mounted) return;
      setState(() {
        _txResult = res;
        _resultKind = _ResultKind.exitosa;
        _resultMsg = res.mensaje ?? 'Pago autorizado exitosamente por GestoPago.';
        _step = _PurchaseStep.result;
      });
      widget.onSuccess?.call();
    } on ApiException catch (e) {
      TransaccionResponse? txFromError;
      if (e.data is Map<String, dynamic>) {
        txFromError = TransaccionResponse.fromJson(
          e.data as Map<String, dynamic>,
        );
      }

      final isPending = e.status == 504 ||
          e.status == 409 ||
          (e.status == 502 && txFromError != null && txFromError.folio.isNotEmpty);

      if (isPending) {
        await auth.setPendingTx(
          PendingTxInfo(
            claveIdempotencia: _claveIdempotencia,
            folio: txFromError?.folio,
            producto: widget.product.displayName,
            monto: monto,
            referencia: referencia,
            timestamp: DateTime.now().millisecondsSinceEpoch,
          ),
        );
      }
      await auth.refreshCuentas();

      if (!mounted) return;
      setState(() {
        _txResult = txFromError;
        _resultKind = isPending ? _ResultKind.pendiente : _ResultKind.rechazada;
        _resultMsg = e.message;
        _step = _PurchaseStep.result;
      });
    } catch (_) {
      await auth.refreshCuentas();
      if (!mounted) return;
      setState(() {
        _resultKind = _ResultKind.pendiente;
        _resultMsg =
            'Ocurrió un error de conexión. Verifica el estatus de la operación antes de reintentar.';
        _step = _PurchaseStep.result;
      });
    } finally {
      _inFlight = false;
      if (mounted) setState(() => _isSubmitting = false);
    }
  }

  Future<void> _consultarEstatusPendiente() async {
    if (_checkingStatus) return;
    setState(() => _checkingStatus = true);
    final auth = context.read<AuthProvider>();

    try {
      final res = await auth.api.consultarTransaccion(
        folio: _txResult?.folio,
        claveIdempotencia: _claveIdempotencia,
      );
      await auth.refreshCuentas();
      if (!mounted) return;

      final upper = res.estatus.toUpperCase();
      if (upper == 'EXITOSA' || upper == 'CONCILIADA_EXITOSA') {
        await auth.setPendingTx(null);
        setState(() {
          _txResult = res;
          _resultKind = _ResultKind.exitosa;
          _resultMsg = 'La operación fue confirmada exitosamente.';
        });
      } else if (upper.contains('RECHAZ') || upper.contains('ERROR')) {
        await auth.setPendingTx(null);
        setState(() {
          _txResult = res;
          _resultKind = _ResultKind.rechazada;
          _resultMsg =
              res.mensaje ?? 'La operación fue rechazada y el saldo reembolsado.';
        });
      } else {
        setState(() {
          _txResult = res;
          _resultMsg =
              'La operación sigue en conciliación (${res.estatus}). No generes un nuevo pago todavía.';
        });
      }
    } on ApiException catch (e) {
      if (!mounted) return;
      if (e.status == 404) {
        await auth.setPendingTx(null);
        setState(() {
          _resultKind = _ResultKind.rechazada;
          _resultMsg =
              'No se registró ningún cobro en el servidor. Tu saldo está intacto y puedes intentar nuevamente.';
        });
      } else {
        ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text(e.message)));
      }
    } finally {
      if (mounted) setState(() => _checkingStatus = false);
    }
  }

  Future<void> _reenviarTicketCorreo() async {
    final folio = _txResult?.folio;
    if (_resendingTicket || folio == null || folio.isEmpty) return;
    setState(() => _resendingTicket = true);
    final auth = context.read<AuthProvider>();
    try {
      final updated = await auth.api.reenviarTicket(folio: folio);
      if (!mounted) return;
      setState(() => _txResult = updated);
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            updated.ticketEnviadoCorreo
                ? 'Ticket enviado a ${updated.correoTicket ?? 'tu correo'}.'
                : 'Ticket generado. Activa SMTP/Webhook en el servidor para entrega por correo.',
          ),
        ),
      );
    } on ApiException catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context)
          .showSnackBar(SnackBar(content: Text(e.message)));
    } finally {
      if (mounted) setState(() => _resendingTicket = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthProvider>();

    return PopScope(
      canPop: !_isSubmitting,
      child: SafeArea(
        child: Padding(
          padding: EdgeInsets.only(
            left: 20,
            right: 20,
            top: 16,
            bottom: MediaQuery.of(context).viewInsets.bottom + 20,
          ),
          child: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Row(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            widget.product.categoria,
                            style: const TextStyle(
                              color: AppColors.primary,
                              fontWeight: FontWeight.w700,
                              fontSize: 12,
                            ),
                          ),
                          Text(
                            widget.product.displayName,
                            style: Theme.of(context)
                                .textTheme
                                .titleLarge
                                ?.copyWith(fontWeight: FontWeight.w800),
                          ),
                        ],
                      ),
                    ),
                    IconButton(
                      onPressed:
                          _isSubmitting ? null : () => Navigator.pop(context),
                      icon: const Icon(Icons.close),
                    ),
                  ],
                ),
                const Divider(),
                if (_errorMsg != null) ...[
                  Container(
                    padding: const EdgeInsets.all(10),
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
                  const SizedBox(height: 12),
                ],
                if (_step == _PurchaseStep.capture) _buildCapture(auth),
                if (_step == _PurchaseStep.confirm) _buildConfirm(),
                if (_step == _PurchaseStep.result) _buildResult(),
              ],
            ),
          ),
        ),
      ),
    );
  }

  Widget _buildCapture(AuthProvider auth) {
    final cuentas = auth.cuentas;
    final campo = _campoServicio;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        DropdownButtonFormField<String>(
          initialValue: cuentas.any((c) => c.numeroCuenta == _selectedAccount)
              ? _selectedAccount
              : null,
          decoration: const InputDecoration(labelText: 'Cuenta de cargo'),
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
          onChanged: (v) => setState(() => _selectedAccount = v),
        ),
        const SizedBox(height: 12),
        TextField(
          key: const Key('purchase_reference_field'),
          controller: _referenciaCtrl,
          maxLength: campo.maxLength,
          onChanged: (val) {
            if (val.isNotEmpty || _refError != null) {
              setState(() {
                _refError = AppValidators.validateServiceField(val, campo);
              });
            }
          },
          keyboardType: campo.numericOnly
              ? TextInputType.phone
              : campo.kind == ServiceFieldKind.correo
                  ? TextInputType.emailAddress
                  : TextInputType.text,
          inputFormatters: campo.numericOnly
              ? [
                  FilteringTextInputFormatter.digitsOnly,
                  LengthLimitingTextInputFormatter(campo.maxLength),
                ]
              : campo.kind == ServiceFieldKind.referenciaServicio
                  ? [
                      FilteringTextInputFormatter.deny(RegExp(r'\s')),
                      LengthLimitingTextInputFormatter(campo.maxLength),
                    ]
                  : null,
          decoration: InputDecoration(
            labelText: '${campo.label} *',
            hintText: campo.placeholder,
            helperText: campo.helperText,
            helperMaxLines: 2,
            errorText: _refError,
            counterText: '',
          ),
        ),
        const SizedBox(height: 12),
        TextField(
          key: const Key('purchase_amount_field'),
          controller: _montoCtrl,
          readOnly: !widget.product.isVariableAmount,
          onChanged: widget.product.isVariableAmount
              ? (val) {
                  if (val.isNotEmpty || _montoError != null) {
                    setState(() => _montoError = AppValidators.amountRange(val));
                  }
                }
              : null,
          keyboardType: const TextInputType.numberWithOptions(decimal: true),
          decoration: InputDecoration(
            labelText: widget.product.isVariableAmount
                ? 'Monto a pagar (MXN) *'
                : 'Importe fijo (MXN)',
            prefixText: '\$ ',
            errorText: _montoError,
          ),
        ),
        const SizedBox(height: 12),
        Container(
          padding: const EdgeInsets.all(10),
          decoration: BoxDecoration(
            color: Theme.of(context)
                .colorScheme
                .surfaceContainerHighest
                .withValues(alpha: 0.45),
            borderRadius: BorderRadius.circular(10),
            border: const Border(
              left: BorderSide(color: AppColors.primary, width: 3),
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
                widget.product.leyenda ?? widget.product.descripcion,
                style: const TextStyle(fontSize: 12, height: 1.35),
              ),
            ],
          ),
        ),
        const SizedBox(height: 16),
        FilledButton(
          key: const Key('purchase_continue_btn'),
          onPressed: _goToConfirm,
          child: const Text('Revisar operación'),
        ),
      ],
    );
  }

  Widget _buildConfirm() {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Container(
          padding: const EdgeInsets.all(14),
          decoration: BoxDecoration(
            color: Theme.of(context).colorScheme.surfaceContainerHighest
                .withValues(alpha: 0.45),
            borderRadius: BorderRadius.circular(12),
          ),
          child: Column(
            children: [
              _row('Producto', widget.product.displayName),
              _row('Servicio', widget.product.servicio),
              _row('Cuenta origen', _selectedAccount ?? '-'),
              _row(_campoServicio.shortLabel, _referenciaCtrl.text.trim()),
              const Divider(),
              _row(
                'Total a cobrar',
                AppFormatters.currency(_montoValue),
                bold: true,
              ),
            ],
          ),
        ),
        const SizedBox(height: 8),
        Text(
          'Idempotencia: $_claveIdempotencia',
          style: Theme.of(context).textTheme.bodySmall,
        ),
        if (_isSubmitting) ...[
          const SizedBox(height: 12),
          const Row(
            children: [
              SizedBox(
                width: 18,
                height: 18,
                child: CircularProgressIndicator(strokeWidth: 2),
              ),
              SizedBox(width: 10),
              Expanded(
                child: Text(
                  'Procesando con GestoPago... No cierres la app.',
                  style: TextStyle(fontWeight: FontWeight.w600),
                ),
              ),
            ],
          ),
        ],
        const SizedBox(height: 16),
        Row(
          children: [
            OutlinedButton(
              onPressed: _isSubmitting
                  ? null
                  : () => setState(() => _step = _PurchaseStep.capture),
              child: const Text('Regresar'),
            ),
            const SizedBox(width: 10),
            Expanded(
              child: FilledButton(
                key: const Key('purchase_confirm_btn'),
                onPressed: _isSubmitting ? null : _executePayment,
                child: Text(
                  _isSubmitting ? 'Procesando...' : 'Confirmar y pagar',
                ),
              ),
            ),
          ],
        ),
      ],
    );
  }

  Widget _buildResult() {
    final auth = context.read<AuthProvider>();
    final kind = _resultKind ?? _ResultKind.rechazada;
    final IconData icon;
    final Color color;
    final String title;

    switch (kind) {
      case _ResultKind.exitosa:
        icon = Icons.check_circle_rounded;
        color = AppColors.success;
        title = 'Compra Exitosa';
        break;
      case _ResultKind.pendiente:
        icon = Icons.schedule_rounded;
        color = AppColors.warning;
        title = 'Operación en Conciliación';
        break;
      case _ResultKind.rechazada:
        icon = Icons.cancel_rounded;
        color = AppColors.danger;
        title = 'Compra Rechazada';
        break;
    }

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Icon(icon, color: color, size: 54),
        const SizedBox(height: 8),
        Text(
          title,
          textAlign: TextAlign.center,
          style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w800),
        ),
        const SizedBox(height: 6),
        Text(
          _resultMsg ?? '',
          textAlign: TextAlign.center,
        ),
        const SizedBox(height: 14),
        if (_txResult != null)
          Container(
            padding: const EdgeInsets.all(12),
            decoration: BoxDecoration(
              borderRadius: BorderRadius.circular(12),
              border: Border.all(color: Theme.of(context).dividerColor),
            ),
            child: Column(
              children: [
                _row('Folio', _txResult!.folio),
                Row(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  children: [
                    const Text('Estatus'),
                    StatusBadge(status: _txResult!.estatus),
                  ],
                ),
                const SizedBox(height: 4),
                if (_txResult!.numAutorizacion != null)
                  _row('Autorización', _txResult!.numAutorizacion!),
                _row('Importe', AppFormatters.currency(_txResult!.monto)),
                if (_txResult!.saldoPosterior != null)
                  _row(
                    'Saldo posterior',
                    AppFormatters.currency(_txResult!.saldoPosterior!),
                  ),
              ],
            ),
          ),
        const SizedBox(height: 14),
        if (kind == _ResultKind.exitosa && _txResult != null) ...[
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
            decoration: BoxDecoration(
              color: AppColors.primary.withValues(alpha: 0.1),
              borderRadius: BorderRadius.circular(10),
            ),
            child: Row(
              children: [
                const Icon(
                  Icons.mark_email_read_outlined,
                  size: 18,
                  color: AppColors.primary,
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    _txResult!.ticketEnviadoCorreo
                        ? 'Ticket enviado al correo (${_txResult!.correoTicket ?? auth.session?.correo ?? 'registrado'})'
                        : 'Ticket digital listo (${_txResult!.correoTicket ?? auth.session?.correo ?? 'titular'})',
                    style: const TextStyle(
                      fontSize: 12,
                      fontWeight: FontWeight.w600,
                      color: AppColors.primary,
                    ),
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(height: 10),
          Container(
            padding: const EdgeInsets.all(12),
            decoration: BoxDecoration(
              color: Theme.of(context).colorScheme.surfaceContainerHighest
                  .withValues(alpha: 0.45),
              borderRadius: BorderRadius.circular(10),
              border: Border(
                left: BorderSide(color: AppColors.primary, width: 3.5),
              ),
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                const Text(
                  'LEYENDA DEL PRODUCTO',
                  style: TextStyle(
                    fontSize: 11,
                    fontWeight: FontWeight.w800,
                    color: AppColors.primary,
                    letterSpacing: 0.5,
                  ),
                ),
                const SizedBox(height: 4),
                Text(
                  _txResult!.leyendaProducto ??
                      widget.product.leyenda ??
                      widget.product.descripcion,
                  style: const TextStyle(fontSize: 12.5, height: 1.4),
                ),
              ],
            ),
          ),
          const SizedBox(height: 10),
          OutlinedButton.icon(
            onPressed: _resendingTicket ? null : _reenviarTicketCorreo,
            icon: Icon(
              _resendingTicket ? Icons.hourglass_top : Icons.mail_outline,
              size: 18,
            ),
            label: Text(
              _resendingTicket ? 'Enviando ticket...' : 'Reenviar ticket al correo',
            ),
          ),
          const SizedBox(height: 8),
          OutlinedButton.icon(
            onPressed: () {
              Clipboard.setData(
                ClipboardData(text: AppFormatters.buildReceiptText(_txResult!)),
              );
              ScaffoldMessenger.of(context).showSnackBar(
                const SnackBar(content: Text('Comprobante digital copiado.')),
              );
            },
            icon: const Icon(Icons.copy_outlined, size: 18),
            label: const Text('Copiar comprobante'),
          ),
          const SizedBox(height: 8),
        ],
        if (kind == _ResultKind.rechazada) ...[
          Container(
            padding: const EdgeInsets.all(12),
            decoration: BoxDecoration(
              color: Theme.of(context)
                  .colorScheme
                  .surfaceContainerHighest
                  .withValues(alpha: 0.45),
              borderRadius: BorderRadius.circular(10),
              border: const Border(
                left: BorderSide(color: AppColors.primary, width: 3.5),
              ),
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                const Text(
                  'LEYENDA DEL PRODUCTO',
                  style: TextStyle(
                    fontSize: 11,
                    fontWeight: FontWeight.w800,
                    color: AppColors.primary,
                    letterSpacing: 0.5,
                  ),
                ),
                const SizedBox(height: 4),
                Text(
                  widget.product.leyenda ?? widget.product.descripcion,
                  style: const TextStyle(fontSize: 12.5, height: 1.4),
                ),
              ],
            ),
          ),
          const SizedBox(height: 10),
          Text(
            'El ticket de rechazo con esta leyenda fue enviado a tu correo y tu saldo fue reembolsado.',
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.bodySmall,
          ),
          const SizedBox(height: 12),
        ],
        if (kind == _ResultKind.pendiente) ...[
          FilledButton.icon(
            key: const Key('check_pending_status_btn'),
            onPressed: _checkingStatus ? null : _consultarEstatusPendiente,
            icon: const Icon(Icons.refresh),
            label: Text(
              _checkingStatus ? 'Consultando...' : 'Consultar estatus',
            ),
          ),
          const SizedBox(height: 8),
        ],
        FilledButton(
          onPressed: () => Navigator.pop(context),
          child: const Text('Cerrar'),
        ),
      ],
    );
  }

  Widget _row(String label, String value, {bool bold = false}) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 4),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Text(label),
          const SizedBox(width: 12),
          Flexible(
            child: Text(
              value,
              textAlign: TextAlign.end,
              style: TextStyle(
                fontWeight: bold ? FontWeight.w800 : FontWeight.w600,
                fontSize: bold ? 16 : 14,
              ),
            ),
          ),
        ],
      ),
    );
  }
}
