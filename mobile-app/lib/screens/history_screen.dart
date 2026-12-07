import 'dart:async';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';
import '../models/models.dart';
import '../providers/auth_provider.dart';
import '../services/api_client.dart';
import '../theme/app_theme.dart';
import '../utils/formatters.dart';
import '../widgets/status_badge.dart';

class HistoryScreen extends StatefulWidget {
  const HistoryScreen({super.key});

  @override
  State<HistoryScreen> createState() => _HistoryScreenState();
}

class _HistoryScreenState extends State<HistoryScreen> {
  final _searchCtrl = TextEditingController();
  Timer? _debounce;

  HistorialPaginadoResponse? _historial;
  int _page = 0;
  String _filtroEstatus = 'TODAS';
  bool _loading = true;
  String? _errorMsg;

  @override
  void initState() {
    super.initState();
    _loadHistory();
  }

  @override
  void dispose() {
    _debounce?.cancel();
    _searchCtrl.dispose();
    super.dispose();
  }

  Future<void> _loadHistory() async {
    setState(() {
      _loading = true;
      _errorMsg = null;
    });
    final auth = context.read<AuthProvider>();
    try {
      final res = await auth.api.historial(
        busqueda: _searchCtrl.text,
        page: _page,
        size: 10,
      );
      if (mounted) setState(() => _historial = res);
    } on ApiException catch (e) {
      if (mounted) setState(() => _errorMsg = e.message);
    } catch (_) {
      if (mounted) {
        setState(() => _errorMsg = 'No fue posible consultar tu historial.');
      }
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _openDetail(TransaccionResponse initial) async {
    final auth = context.read<AuthProvider>();
    TransaccionResponse detail = initial;
    try {
      detail = await auth.api.consultarTransaccion(folio: initial.folio);
    } catch (_) {}

    if (!mounted) return;
    var resending = false;
    showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setSheetState) {
          return SafeArea(
            child: SingleChildScrollView(
              padding: const EdgeInsets.all(20),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      const Text(
                        'Comprobante de Compra',
                        style: TextStyle(fontSize: 18, fontWeight: FontWeight.w800),
                      ),
                      StatusBadge(status: detail.estatus),
                    ],
                  ),
                  const Divider(),
                  _row('Folio', detail.folio),
                  _row('Fecha', AppFormatters.dateTime(detail.fechaTransaccion)),
                  _row('Producto', detail.nombreProducto ?? '-'),
                  _row('Servicio', detail.nombreServicio ?? '-'),
                  _row('Referencia', detail.referencia ?? '-'),
                  _row('Cuenta', detail.numeroCuenta ?? '-'),
                  if (detail.numAutorizacion != null)
                    _row('Autorización', detail.numAutorizacion!),
                  _row('Importe', AppFormatters.currency(detail.monto), bold: true),
                  if (detail.saldoPosterior != null)
                    _row(
                      'Saldo posterior',
                      AppFormatters.currency(detail.saldoPosterior!),
                    ),
                  const SizedBox(height: 10),
                  Container(
                    padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
                    decoration: BoxDecoration(
                      color: AppColors.primary.withValues(alpha: 0.1),
                      borderRadius: BorderRadius.circular(10),
                    ),
                    child: Row(
                      children: [
                        const Icon(
                          Icons.mark_email_read_outlined,
                          size: 16,
                          color: AppColors.primary,
                        ),
                        const SizedBox(width: 8),
                        Expanded(
                          child: Text(
                            detail.ticketEnviadoCorreo
                                ? 'Ticket enviado a ${detail.correoTicket ?? 'tu correo'}'
                                : 'Ticket disponible para envío al correo',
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
                  if (detail.mensaje != null && detail.mensaje!.trim().isNotEmpty) ...[
                    const SizedBox(height: 10),
                    Container(
                      padding: const EdgeInsets.all(10),
                      decoration: BoxDecoration(
                        color: (detail.estatus.toUpperCase() == 'FALLIDA' ||
                                    detail.estatus.toUpperCase() ==
                                        'CONCILIADA_REEMBOLSADA'
                                ? AppColors.danger
                                : AppColors.warning)
                            .withValues(alpha: 0.12),
                        borderRadius: BorderRadius.circular(10),
                      ),
                      child: Text(
                        detail.mensaje!,
                        style: const TextStyle(
                          fontSize: 12.5,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ),
                  ],
                  if (detail.leyendaProducto != null &&
                      detail.leyendaProducto!.trim().isNotEmpty) ...[
                    const SizedBox(height: 10),
                    Container(
                      padding: const EdgeInsets.all(12),
                      decoration: BoxDecoration(
                        color: Theme.of(ctx)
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
                            ),
                          ),
                          const SizedBox(height: 4),
                          Text(
                            detail.leyendaProducto!,
                            style: const TextStyle(fontSize: 12.5, height: 1.4),
                          ),
                        ],
                      ),
                    ),
                  ],
                  const SizedBox(height: 14),
                  OutlinedButton.icon(
                    onPressed: resending
                        ? null
                        : () async {
                            setSheetState(() => resending = true);
                            try {
                              final updated = await auth.api.reenviarTicket(
                                folio: detail.folio,
                              );
                              if (!ctx.mounted) return;
                              setSheetState(() {
                                detail = updated;
                                resending = false;
                              });
                              if (mounted) {
                                ScaffoldMessenger.of(context).showSnackBar(
                                  SnackBar(
                                    content: Text(
                                      updated.ticketEnviadoCorreo
                                          ? 'Ticket enviado a ${updated.correoTicket ?? 'tu correo'}.'
                                          : 'Ticket generado; verifica SMTP/Webhook en backend.',
                                    ),
                                  ),
                                );
                              }
                            } on ApiException catch (e) {
                              if (!ctx.mounted) return;
                              setSheetState(() => resending = false);
                              ScaffoldMessenger.of(ctx).showSnackBar(
                                SnackBar(content: Text(e.message)),
                              );
                            }
                          },
                    icon: const Icon(Icons.mail_outline, size: 18),
                    label: Text(
                      resending ? 'Enviando...' : 'Reenviar ticket al correo',
                    ),
                  ),
                  const SizedBox(height: 8),
                  Row(
                    children: [
                      Expanded(
                        child: OutlinedButton.icon(
                          onPressed: () {
                            Clipboard.setData(
                              ClipboardData(
                                text: AppFormatters.buildReceiptText(detail),
                              ),
                            );
                            ScaffoldMessenger.of(context).showSnackBar(
                              const SnackBar(
                                content: Text('Comprobante digital copiado.'),
                              ),
                            );
                          },
                          icon: const Icon(Icons.copy_outlined, size: 18),
                          label: const Text('Copiar recibo'),
                        ),
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: FilledButton(
                          onPressed: () => Navigator.pop(ctx),
                          child: const Text('Cerrar'),
                        ),
                      ),
                    ],
                  ),
                ],
              ),
            ),
          );
        },
      ),
    );
  }

  Widget _row(String label, String value, {bool bold = false}) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 4),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Text(label, style: const TextStyle(color: Colors.grey)),
          const SizedBox(width: 12),
          Flexible(
            child: Text(
              value,
              textAlign: TextAlign.end,
              style: TextStyle(
                fontWeight: bold ? FontWeight.w800 : FontWeight.w600,
              ),
            ),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return RefreshIndicator(
      onRefresh: _loadHistory,
      child: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Text(
            'Historial de Operaciones',
            style: Theme.of(context)
                .textTheme
                .titleLarge
                ?.copyWith(fontWeight: FontWeight.w800),
          ),
          const SizedBox(height: 4),
          Text(
            'Compras exitosas, rechazadas (reembolsadas) y en conciliación',
            style: Theme.of(context).textTheme.bodySmall,
          ),
          const SizedBox(height: 12),
          TextField(
            controller: _searchCtrl,
            onChanged: (_) {
              _debounce?.cancel();
              _debounce = Timer(const Duration(milliseconds: 350), () {
                _page = 0;
                _loadHistory();
              });
            },
            decoration: const InputDecoration(
              hintText: 'Buscar por folio, producto o autorización...',
              prefixIcon: Icon(Icons.search),
            ),
          ),
          const SizedBox(height: 10),
          Wrap(
            spacing: 8,
            children: [
              ChoiceChip(
                label: const Text('Todas'),
                selected: _filtroEstatus == 'TODAS',
                onSelected: (_) => setState(() => _filtroEstatus = 'TODAS'),
              ),
              ChoiceChip(
                label: const Text('Exitosas'),
                selected: _filtroEstatus == 'EXITOSAS',
                onSelected: (_) => setState(() => _filtroEstatus = 'EXITOSAS'),
              ),
              ChoiceChip(
                label: const Text('Rechazadas'),
                selected: _filtroEstatus == 'RECHAZADAS',
                onSelected: (_) =>
                    setState(() => _filtroEstatus = 'RECHAZADAS'),
              ),
            ],
          ),
          const SizedBox(height: 14),
          if (_loading)
            const Padding(
              padding: EdgeInsets.all(40),
              child: Center(child: CircularProgressIndicator()),
            )
          else if (_errorMsg != null)
            Card(
              child: Padding(
                padding: const EdgeInsets.all(20),
                child: Column(
                  children: [
                    Text(_errorMsg!),
                    const SizedBox(height: 10),
                    FilledButton(
                      onPressed: _loadHistory,
                      child: const Text('Reintentar'),
                    ),
                  ],
                ),
              ),
            )
          else ...[
            Builder(
              builder: (_) {
                final ops = (_historial?.operaciones ?? const []).where((op) {
                  final upper = op.estatus.toUpperCase();
                  if (_filtroEstatus == 'EXITOSAS') {
                    return upper == 'EXITOSA' || upper == 'CONCILIADA_EXITOSA';
                  }
                  if (_filtroEstatus == 'RECHAZADAS') {
                    return upper == 'FALLIDA' ||
                        upper == 'CONCILIADA_REEMBOLSADA';
                  }
                  return true;
                }).toList();

                if (ops.isEmpty) {
                  return const Card(
                    child: Padding(
                      padding: EdgeInsets.all(24),
                      child: Text(
                        'No tienes operaciones registradas con este filtro.',
                        textAlign: TextAlign.center,
                      ),
                    ),
                  );
                }

                return Column(
                  children: [
                    ...ops.map(
                      (op) => Padding(
                        padding: const EdgeInsets.only(bottom: 10),
                        child: Card(
                          child: ListTile(
                            onTap: () => _openDetail(op),
                            title: Row(
                              mainAxisAlignment: MainAxisAlignment.spaceBetween,
                              children: [
                                Expanded(
                                  child: Text(
                                    op.nombreProducto ?? 'Servicio GestoPago',
                                    style: const TextStyle(
                                      fontWeight: FontWeight.w700,
                                    ),
                                  ),
                                ),
                                Text(
                                  AppFormatters.currency(op.monto),
                                  style: const TextStyle(
                                    fontWeight: FontWeight.w800,
                                  ),
                                ),
                              ],
                            ),
                            subtitle: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                const SizedBox(height: 4),
                                Text(
                                  '${AppFormatters.dateTime(op.fechaTransaccion)} · Ref: ${op.referencia ?? '-'}',
                                  style: const TextStyle(fontSize: 12),
                                ),
                                const SizedBox(height: 6),
                                Row(
                                  mainAxisAlignment:
                                      MainAxisAlignment.spaceBetween,
                                  children: [
                                    Flexible(
                                      child: Text(
                                        op.folio,
                                        overflow: TextOverflow.ellipsis,
                                        style: const TextStyle(
                                          fontFamily: 'monospace',
                                          fontSize: 11,
                                        ),
                                      ),
                                    ),
                                    StatusBadge(status: op.estatus),
                                  ],
                                ),
                              ],
                            ),
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(height: 6),
                    Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        OutlinedButton(
                          onPressed: _historial!.tieneAnterior
                              ? () {
                                  _page = (_page - 1).clamp(0, 9999);
                                  _loadHistory();
                                }
                              : null,
                          child: const Text('Anterior'),
                        ),
                        Text(
                          'Pág. ${_historial!.paginaActual + 1} de ${_historial!.totalPaginas < 1 ? 1 : _historial!.totalPaginas}',
                          style: Theme.of(context).textTheme.bodySmall,
                        ),
                        OutlinedButton(
                          onPressed: _historial!.tieneSiguiente
                              ? () {
                                  _page++;
                                  _loadHistory();
                                }
                              : null,
                          child: const Text('Siguiente'),
                        ),
                      ],
                    ),
                  ],
                );
              },
            ),
          ],
        ],
      ),
    );
  }
}
