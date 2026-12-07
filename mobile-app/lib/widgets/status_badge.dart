import 'package:flutter/material.dart';
import '../theme/app_theme.dart';

class StatusBadge extends StatelessWidget {
  final String status;

  const StatusBadge({super.key, required this.status});

  @override
  Widget build(BuildContext context) {
    final upper = status.toUpperCase();
    final isDark = Theme.of(context).brightness == Brightness.dark;

    Color fg;
    Color bg;
    if (upper.contains('EXITOSA') ||
        upper == 'ACTIVA' ||
        upper == 'APROBADA') {
      fg = isDark ? const Color(0xFF4ADE80) : AppColors.success;
      bg = isDark
          ? const Color(0xFF22C55E).withValues(alpha: 0.18)
          : const Color(0xFFDCFCE7);
    } else if (upper.contains('CONCILIACION') ||
        upper.contains('PENDIENTE') ||
        upper.contains('PROCESO')) {
      fg = isDark ? const Color(0xFFFBBF24) : AppColors.warning;
      bg = isDark
          ? const Color(0xFFF59E0B).withValues(alpha: 0.18)
          : const Color(0xFFFEF3C7);
    } else if (upper.contains('RECHAZ') ||
        upper.contains('INACTIVA') ||
        upper.contains('BLOQUE') ||
        upper.contains('ERROR') ||
        upper.contains('FALLID')) {
      fg = isDark ? const Color(0xFFF87171) : AppColors.danger;
      bg = isDark
          ? const Color(0xFFEF4444).withValues(alpha: 0.18)
          : const Color(0xFFFEE2E2);
    } else {
      fg = isDark ? AppColors.primaryDark : AppColors.primary;
      bg = isDark
          ? AppColors.primaryDark.withValues(alpha: 0.18)
          : const Color(0xFFDBEAFE);
    }

    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        upper,
        style: TextStyle(
          color: fg,
          fontSize: 11,
          fontWeight: FontWeight.w700,
          letterSpacing: 0.3,
        ),
      ),
    );
  }
}
