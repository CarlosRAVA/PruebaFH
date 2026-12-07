import 'package:flutter/foundation.dart';
import '../models/models.dart';

class CartItem {
  final CatProduct product;
  String referencia;
  String montoVariable;
  bool selected;

  CartItem({
    required this.product,
    this.referencia = '',
    String? montoVariable,
    this.selected = true,
  }) : montoVariable = montoVariable ??
            (product.precio > 0 ? product.precio.toStringAsFixed(2) : '');

  double get effectivePrice {
    if (product.isVariableAmount) {
      final parsed = double.tryParse(montoVariable.trim()) ?? 0.0;
      return parsed.isFinite && parsed > 0 ? parsed : 0.0;
    }
    return product.precio;
  }
}

class CartProvider extends ChangeNotifier {
  final List<CartItem> _items = [];

  List<CartItem> get items => List.unmodifiable(_items);
  int get totalCount => _items.length;

  List<CartItem> get selectedItems =>
      _items.where((i) => i.selected).toList(growable: false);

  double get selectedTotal =>
      selectedItems.fold(0.0, (sum, item) => sum + item.effectivePrice);

  bool hasItem(String productKey) =>
      _items.any((i) => i.product.key == productKey);

  bool addItem(CatProduct product) {
    if (hasItem(product.key)) {
      return false;
    }
    _items.add(CartItem(product: product));
    notifyListeners();
    return true;
  }

  void removeItem(String productKey) {
    _items.removeWhere((i) => i.product.key == productKey);
    notifyListeners();
  }

  void removeMany(Iterable<String> productKeys) {
    final set = productKeys.toSet();
    _items.removeWhere((i) => set.contains(i.product.key));
    notifyListeners();
  }

  void toggleSelect(String productKey) {
    final idx = _items.indexWhere((i) => i.product.key == productKey);
    if (idx != -1) {
      _items[idx].selected = !_items[idx].selected;
      notifyListeners();
    }
  }

  void updateReferencia(String productKey, String value) {
    final idx = _items.indexWhere((i) => i.product.key == productKey);
    if (idx != -1) {
      _items[idx].referencia = value;
      notifyListeners();
    }
  }

  void updateMontoVariable(String productKey, String value) {
    final idx = _items.indexWhere((i) => i.product.key == productKey);
    if (idx != -1) {
      _items[idx].montoVariable = value;
      notifyListeners();
    }
  }

  void clearCart() {
    if (_items.isEmpty) return;
    _items.clear();
    notifyListeners();
  }
}
