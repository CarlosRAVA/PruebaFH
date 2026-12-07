import 'package:flutter_test/flutter_test.dart';
import 'package:gestopago_mobile/models/models.dart';
import 'package:gestopago_mobile/providers/cart_provider.dart';

void main() {
  const prod1 = CatProduct(
    id: '14302',
    name: 'ABIB 100',
    status: 'ACTIVE',
    idServicio: '2284',
    servicio: 'ABIB',
    idProducto: '14302',
    nombreProducto: 'ABIB 100',
    descripcion: 'Recarga \$100',
    precio: 100,
    categoria: 'Recargas y Telefonía',
    tipoFront: '1',
    disponible: true,
  );

  const prod2 = CatProduct(
    id: '14293',
    name: 'ABIB 50',
    status: 'ACTIVE',
    idServicio: '2284',
    servicio: 'ABIB',
    idProducto: '14293',
    nombreProducto: 'ABIB 50',
    descripcion: 'Recarga \$50',
    precio: 50,
    categoria: 'Recargas y Telefonía',
    tipoFront: '1',
    disponible: true,
  );

  test('agrega sin duplicar, calcula total seleccionado y limpia al cerrar sesión', () {
    final cart = CartProvider();

    expect(cart.addItem(prod1), isTrue);
    expect(cart.addItem(prod1), isFalse);
    expect(cart.addItem(prod2), isTrue);
    expect(cart.totalCount, 2);
    expect(cart.selectedTotal, 150.0);

    cart.toggleSelect('14293');
    expect(cart.selectedTotal, 100.0);

    cart.clearCart();
    expect(cart.totalCount, 0);
  });
}
