import 'package:flutter/material.dart';
import '../models/models.dart';

class ProductBanner extends StatelessWidget {
  final CatProduct product;
  final double height;

  const ProductBanner({
    super.key,
    required this.product,
    this.height = 104,
  });

  List<Color> _gradientForCategory(String categoria) {
    final c = categoria.toLowerCase();
    if (c.contains('telefon') || c.contains('recarg')) {
      return const [Color(0xFF1D4ED8), Color(0xFF2563EB)];
    }
    if (c.contains('entreten')) {
      return const [Color(0xFF92400E), Color(0xFFD97706)];
    }
    if (c.contains('servicio') || c.contains('luz') || c.contains('agua')) {
      return const [Color(0xFF065F46), Color(0xFF059669)];
    }
    if (c.contains('pin') || c.contains('tarjeta') || c.contains('regalo')) {
      return const [Color(0xFF5B21B6), Color(0xFF7C3AED)];
    }
    return const [Color(0xFF1E3A8A), Color(0xFF3B82F6)];
  }

  IconData _iconForCategory(String categoria) {
    final c = categoria.toLowerCase();
    if (c.contains('telefon') || c.contains('recarg')) {
      return Icons.smartphone_rounded;
    }
    if (c.contains('entreten')) {
      return Icons.movie_creation_outlined;
    }
    if (c.contains('servicio') || c.contains('luz')) {
      return Icons.bolt_rounded;
    }
    if (c.contains('pin') || c.contains('regalo')) {
      return Icons.card_giftcard_rounded;
    }
    return Icons.shopping_bag_outlined;
  }

  @override
  Widget build(BuildContext context) {
    final colors = _gradientForCategory(product.categoria);
    final icon = _iconForCategory(product.categoria);

    return ClipRRect(
      borderRadius: BorderRadius.circular(10),
      child: Container(
        height: height,
        width: double.infinity,
        decoration: BoxDecoration(
          gradient: LinearGradient(
            colors: colors,
            begin: Alignment.topLeft,
            end: Alignment.bottomRight,
          ),
        ),
        child: Stack(
          children: [
            Positioned(
              right: -18,
              bottom: -18,
              child: Icon(
                icon,
                size: 88,
                color: Colors.white.withValues(alpha: 0.14),
              ),
            ),
            Padding(
              padding: const EdgeInsets.all(12),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 8,
                          vertical: 3,
                        ),
                        decoration: BoxDecoration(
                          color: Colors.white.withValues(alpha: 0.2),
                          borderRadius: BorderRadius.circular(999),
                        ),
                        child: Text(
                          product.servicio.isNotEmpty
                              ? product.servicio.toUpperCase()
                              : 'GESTOPAGO',
                          style: const TextStyle(
                            color: Colors.white,
                            fontSize: 10,
                            fontWeight: FontWeight.w700,
                            letterSpacing: 0.5,
                          ),
                        ),
                      ),
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 8,
                          vertical: 3,
                        ),
                        decoration: BoxDecoration(
                          color: product.disponible
                              ? const Color(0xFFDCFCE7)
                              : const Color(0xFFFEE2E2),
                          borderRadius: BorderRadius.circular(999),
                        ),
                        child: Text(
                          product.disponible ? 'Disponible' : 'Agotado',
                          style: TextStyle(
                            color: product.disponible
                                ? const Color(0xFF15803D)
                                : const Color(0xFFB91C1C),
                            fontSize: 10,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                    ],
                  ),
                  Row(
                    children: [
                      Icon(icon, color: Colors.white, size: 18),
                      const SizedBox(width: 6),
                      Expanded(
                        child: Text(
                          'GESTOPAGO VERIFICADO',
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: TextStyle(
                            color: Colors.white.withValues(alpha: 0.9),
                            fontSize: 10,
                            fontWeight: FontWeight.w600,
                            letterSpacing: 0.8,
                          ),
                        ),
                      ),
                    ],
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
