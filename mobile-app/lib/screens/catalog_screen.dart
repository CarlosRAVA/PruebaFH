import 'dart:async';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../models/models.dart';
import '../providers/auth_provider.dart';
import '../providers/cart_provider.dart';
import '../services/api_client.dart';
import '../theme/app_theme.dart';
import '../utils/formatters.dart';
import '../widgets/product_banner.dart';
import '../widgets/product_detail_sheet.dart';
import '../widgets/purchase_modal.dart';

class CatalogScreen extends StatefulWidget {
  const CatalogScreen({super.key});

  @override
  State<CatalogScreen> createState() => _CatalogScreenState();
}

class _CatalogScreenState extends State<CatalogScreen> {
  final _searchCtrl = TextEditingController();
  Timer? _debounce;

  CatalogoPaginadoResponse? _catalogo;
  String _categoria = '';
  int _page = 0;
  bool _loading = true;
  bool _checkingPending = false;
  String? _errorMsg;

  @override
  void initState() {
    super.initState();
    _loadCatalog();
  }

  @override
  void dispose() {
    _debounce?.cancel();
    _searchCtrl.dispose();
    super.dispose();
  }

  Future<void> _loadCatalog() async {
    setState(() {
      _loading = true;
      _errorMsg = null;
    });
    final auth = context.read<AuthProvider>();
    try {
      final res = await auth.api.catalogo(
        categoria: _categoria.isEmpty ? null : _categoria,
        busqueda: _searchCtrl.text,
        page: _page,
        size: 12,
      );
      if (mounted) setState(() => _catalogo = res);
    } on ApiException catch (e) {
      if (mounted) setState(() => _errorMsg = e.message);
    } catch (_) {
      if (mounted) {
        setState(() => _errorMsg = 'No fue posible cargar el catálogo.');
      }
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  void _onSearchChanged(String _) {
    _debounce?.cancel();
    _debounce = Timer(const Duration(milliseconds: 350), () {
      _page = 0;
      _loadCatalog();
    });
  }

  Future<void> _checkPendingTx(PendingTxInfo pending) async {
    setState(() => _checkingPending = true);
    final auth = context.read<AuthProvider>();
    try {
      final res = await auth.api.consultarTransaccion(
        folio: pending.folio,
        claveIdempotencia: pending.claveIdempotencia,
      );
      await auth.refreshCuentas();
      if (!mounted) return;
      final upper = res.estatus.toUpperCase();
      if (upper != 'EN_CONCILIACION' && upper != 'PROCESANDO') {
        await auth.setPendingTx(null);
      }
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text('Folio ${res.folio}: estatus ${res.estatus}.'),
        ),
      );
    } on ApiException catch (e) {
      if (!mounted) return;
      if (e.status == 404) {
        await auth.setPendingTx(null);
        if (!mounted) return;
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(
            content: Text(
              'No hubo cargo registrado en el servidor. Puedes volver a intentar.',
            ),
          ),
        );
      } else {
        ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text(e.message)));
      }
    } finally {
      if (mounted) setState(() => _checkingPending = false);
    }
  }

  void _openDetail(CatProduct product) {
    showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      builder: (_) => ProductDetailSheet(
        initialProduct: product,
        onBuyNow: _openPurchase,
      ),
    );
  }

  void _openPurchase(CatProduct product) {
    showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      isDismissible: false,
      enableDrag: false,
      builder: (_) => PurchaseModal(
        product: product,
        onSuccess: () {
          ScaffoldMessenger.of(context).showSnackBar(
            const SnackBar(
              content: Text('Compra autorizada y registrada en tu historial.'),
            ),
          );
        },
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthProvider>();
    final cart = context.watch<CartProvider>();
    final pending = auth.pendingTx;
    final categorias = _catalogo?.categoriasDisponibles ?? const [];

    return RefreshIndicator(
      onRefresh: _loadCatalog,
      child: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          if (pending != null) ...[
            Container(
              padding: const EdgeInsets.all(14),
              margin: const EdgeInsets.only(bottom: 14),
              decoration: BoxDecoration(
                color: AppColors.warning.withValues(alpha: 0.14),
                borderRadius: BorderRadius.circular(12),
                border: Border.all(
                  color: AppColors.warning.withValues(alpha: 0.5),
                ),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const Text(
                    'Operación previa en conciliación',
                    style: TextStyle(
                      fontWeight: FontWeight.w800,
                      color: AppColors.warning,
                    ),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    '${pending.producto} (${AppFormatters.currency(pending.monto)}) · Ref: ${pending.referencia}',
                    style: const TextStyle(fontSize: 13),
                  ),
                  const SizedBox(height: 8),
                  Wrap(
                    spacing: 8,
                    children: [
                      FilledButton.tonal(
                        onPressed: _checkingPending
                            ? null
                            : () => _checkPendingTx(pending),
                        child: Text(
                          _checkingPending
                              ? 'Consultando...'
                              : 'Consultar estatus',
                        ),
                      ),
                      TextButton(
                        onPressed: () => auth.setPendingTx(null),
                        child: const Text('Descartar aviso'),
                      ),
                    ],
                  ),
                ],
              ),
            ),
          ],
          TextField(
            controller: _searchCtrl,
            onChanged: _onSearchChanged,
            decoration: InputDecoration(
              hintText: 'Buscar producto, servicio o descripción...',
              prefixIcon: const Icon(Icons.search),
              suffixIcon: _searchCtrl.text.isNotEmpty
                  ? IconButton(
                      onPressed: () {
                        _searchCtrl.clear();
                        _page = 0;
                        _loadCatalog();
                      },
                      icon: const Icon(Icons.clear),
                    )
                  : null,
            ),
          ),
          const SizedBox(height: 10),
          SizedBox(
            height: 40,
            child: ListView(
              scrollDirection: Axis.horizontal,
              children: [
                Padding(
                  padding: const EdgeInsets.only(right: 8),
                  child: ChoiceChip(
                    label: const Text('Todas'),
                    selected: _categoria.isEmpty,
                    onSelected: (_) {
                      setState(() {
                        _categoria = '';
                        _page = 0;
                      });
                      _loadCatalog();
                    },
                  ),
                ),
                ...categorias.map(
                  (cat) => Padding(
                    padding: const EdgeInsets.only(right: 8),
                    child: ChoiceChip(
                      label: Text(cat),
                      selected: _categoria == cat,
                      onSelected: (_) {
                        setState(() {
                          _categoria = cat;
                          _page = 0;
                        });
                        _loadCatalog();
                      },
                    ),
                  ),
                ),
              ],
            ),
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
                    Text(_errorMsg!, textAlign: TextAlign.center),
                    const SizedBox(height: 12),
                    FilledButton(
                      onPressed: _loadCatalog,
                      child: const Text('Reintentar'),
                    ),
                  ],
                ),
              ),
            )
          else if (_catalogo == null || _catalogo!.productos.isEmpty)
            const Card(
              child: Padding(
                padding: EdgeInsets.all(24),
                child: Text(
                  'No se encontraron productos que coincidan con tu búsqueda.',
                  textAlign: TextAlign.center,
                ),
              ),
            )
          else ...[
            ..._catalogo!.productos.map(
              (prod) => Padding(
                padding: const EdgeInsets.only(bottom: 12),
                child: Card(
                  child: Padding(
                    padding: const EdgeInsets.all(14),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        ProductBanner(product: prod),
                        const SizedBox(height: 10),
                        Row(
                          mainAxisAlignment: MainAxisAlignment.spaceBetween,
                          children: [
                            Expanded(
                              child: Text(
                                prod.displayName,
                                style: const TextStyle(
                                  fontWeight: FontWeight.w800,
                                  fontSize: 16,
                                ),
                              ),
                            ),
                            Text(
                              prod.isVariableAmount
                                  ? 'Monto abierto'
                                  : AppFormatters.currency(prod.precio),
                              style: TextStyle(
                                fontWeight: FontWeight.w800,
                                fontSize: 15,
                                color: prod.isVariableAmount
                                    ? AppColors.primary
                                    : null,
                              ),
                            ),
                          ],
                        ),
                        const SizedBox(height: 4),
                        Text(
                          prod.descripcion,
                          style: Theme.of(context).textTheme.bodySmall,
                        ),
                        const SizedBox(height: 12),
                        Row(
                          children: [
                            OutlinedButton(
                              onPressed: () => _openDetail(prod),
                              child: const Text('Detalle'),
                            ),
                            const SizedBox(width: 8),
                            OutlinedButton(
                              style: OutlinedButton.styleFrom(
                                padding:
                                    const EdgeInsets.symmetric(horizontal: 12),
                              ),
                              onPressed: !prod.disponible
                                  ? null
                                  : () {
                                      final added = cart.addItem(prod);
                                      ScaffoldMessenger.of(context)
                                          .showSnackBar(
                                        SnackBar(
                                          content: Text(
                                            added
                                                ? '${prod.displayName} agregado al carrito.'
                                                : 'Ya está en tu carrito.',
                                          ),
                                        ),
                                      );
                                    },
                              child: Icon(
                                cart.hasItem(prod.key)
                                    ? Icons.shopping_cart
                                    : Icons.add_shopping_cart_outlined,
                                size: 18,
                              ),
                            ),
                            const SizedBox(width: 8),
                            Expanded(
                              child: FilledButton.icon(
                                onPressed: !prod.disponible
                                    ? null
                                    : () => _openPurchase(prod),
                                icon: const Icon(Icons.shopping_bag_outlined,
                                    size: 18),
                                label: Text(
                                  prod.disponible ? 'Comprar' : 'Agotado',
                                ),
                              ),
                            ),
                          ],
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                OutlinedButton(
                  onPressed: _catalogo!.tieneAnterior
                      ? () {
                          _page = (_page - 1).clamp(0, 9999);
                          _loadCatalog();
                        }
                      : null,
                  child: const Text('Anterior'),
                ),
                Text(
                  'Pág. ${_catalogo!.paginaActual + 1} de ${_catalogo!.totalPaginas < 1 ? 1 : _catalogo!.totalPaginas}',
                  style: Theme.of(context).textTheme.bodySmall,
                ),
                OutlinedButton(
                  onPressed: _catalogo!.tieneSiguiente
                      ? () {
                          _page++;
                          _loadCatalog();
                        }
                      : null,
                  child: const Text('Siguiente'),
                ),
              ],
            ),
          ],
        ],
      ),
    );
  }
}
