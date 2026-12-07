import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../models/models.dart';
import '../providers/auth_provider.dart';
import '../providers/cart_provider.dart';
import '../theme/app_theme.dart';
import '../utils/formatters.dart';
import 'product_banner.dart';

class ProductDetailSheet extends StatefulWidget {
  final CatProduct initialProduct;
  final ValueChanged<CatProduct> onBuyNow;

  const ProductDetailSheet({
    super.key,
    required this.initialProduct,
    required this.onBuyNow,
  });

  @override
  State<ProductDetailSheet> createState() => _ProductDetailSheetState();
}

class _ProductDetailSheetState extends State<ProductDetailSheet> {
  late CatProduct _product;
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _product = widget.initialProduct;
    _fetchLatest();
  }

  Future<void> _fetchLatest() async {
    final auth = context.read<AuthProvider>();
    try {
      final fresh = await auth.api.detalleProducto(
        idProducto: _product.key,
        idServicio: _product.idServicio,
      );
      if (mounted) setState(() => _product = fresh);
    } catch (_) {
      // Mantener datos iniciales si falla consulta puntual
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final cart = context.watch<CartProvider>();
    final inCart = cart.hasItem(_product.key);

    return SafeArea(
      child: Padding(
        padding: const EdgeInsets.fromLTRB(20, 14, 20, 20),
        child: SingleChildScrollView(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            mainAxisSize: MainAxisSize.min,
            children: [
              Center(
                child: Container(
                  width: 40,
                  height: 4,
                  margin: const EdgeInsets.only(bottom: 14),
                  decoration: BoxDecoration(
                    color: Theme.of(context).dividerColor,
                    borderRadius: BorderRadius.circular(99),
                  ),
                ),
              ),
              ProductBanner(product: _product, height: 120),
              const SizedBox(height: 14),
              Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  Expanded(
                    child: Text(
                      _product.displayName,
                      style: Theme.of(context)
                          .textTheme
                          .titleLarge
                          ?.copyWith(fontWeight: FontWeight.w800),
                    ),
                  ),
                  if (_loading)
                    const SizedBox(
                      width: 16,
                      height: 16,
                      child: CircularProgressIndicator(strokeWidth: 2),
                    ),
                ],
              ),
              const SizedBox(height: 6),
              Text(_product.descripcion),
              const SizedBox(height: 14),
              _specRow('Categoría', _product.categoria),
              _specRow('Servicio', '${_product.servicio} (ID ${_product.idServicio})'),
              _specRow('Producto ID', _product.key),
              _specRow(
                'Importe',
                _product.isVariableAmount
                    ? 'Monto variable (\$1.00 - \$50,000.00 MXN)'
                    : AppFormatters.currency(_product.precio),
              ),
              if (_product.tipoReferencia != null &&
                  _product.tipoReferencia!.isNotEmpty)
                _specRow('Referencia', _product.tipoReferencia!),
              const SizedBox(height: 12),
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
                      (_product.leyenda != null && _product.leyenda!.trim().isNotEmpty)
                          ? _product.leyenda!
                          : _product.descripcion,
                      style: const TextStyle(fontSize: 12.5, height: 1.4),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 18),
              Row(
                children: [
                  OutlinedButton.icon(
                    onPressed: !_product.disponible
                        ? null
                        : () {
                            final added = cart.addItem(_product);
                            ScaffoldMessenger.of(context).showSnackBar(
                              SnackBar(
                                content: Text(
                                  added
                                      ? '${_product.displayName} agregado al carrito.'
                                      : 'Ya está en tu carrito.',
                                ),
                              ),
                            );
                          },
                    icon: Icon(
                      inCart
                          ? Icons.shopping_cart
                          : Icons.add_shopping_cart_outlined,
                      size: 18,
                    ),
                    label: Text(inCart ? 'En carrito' : 'Carrito'),
                  ),
                  const SizedBox(width: 10),
                  Expanded(
                    child: FilledButton.icon(
                      onPressed: !_product.disponible
                          ? null
                          : () {
                              Navigator.pop(context);
                              widget.onBuyNow(_product);
                            },
                      icon: const Icon(Icons.shopping_bag_outlined, size: 18),
                      label: Text(
                        _product.disponible ? 'Comprar ahora' : 'No disponible',
                      ),
                    ),
                  ),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _specRow(String label, String value) {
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
              style: const TextStyle(fontWeight: FontWeight.w600),
            ),
          ),
        ],
      ),
    );
  }
}
