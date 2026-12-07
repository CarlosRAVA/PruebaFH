import 'dart:convert';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:provider/provider.dart';
import 'package:gestopago_mobile/models/models.dart';
import 'package:gestopago_mobile/providers/auth_provider.dart';
import 'package:gestopago_mobile/providers/cart_provider.dart';
import 'package:gestopago_mobile/services/api_client.dart';
import 'package:gestopago_mobile/services/secure_session_storage.dart';
import 'package:gestopago_mobile/widgets/purchase_modal.dart';

void main() {
  const sampleProduct = CatProduct(
    id: '14293',
    name: 'ABIB 50',
    status: 'ACTIVE',
    idServicio: '2284',
    servicio: 'ABIB',
    idProducto: '14293',
    nombreProducto: 'ABIB 50',
    descripcion: 'Recarga ABIB \$50',
    precio: 50,
    categoria: 'Recargas y Telefonía',
    tipoFront: '1',
    tipoReferencia: 'Teléfono',
    disponible: true,
  );

  testWidgets(
    'PurchaseModal maneja timeout 504 -> EN_CONCILIACION y permite consultar estatus',
    (tester) async {
      var pagarCalls = 0;

      final mockHttp = MockClient((request) async {
        final path = request.url.path;

        if (path == '/cuentas/buscar') {
          return http.Response(
            jsonEncode({
              'success': true,
              'data': [
                {
                  'id': 1,
                  'numeroCuenta': '1234567890',
                  'saldo': 1000.0,
                  'estatus': 'ACTIVA',
                  'clienteId': 1,
                }
              ],
            }),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }

        if (path == '/transacciones/pagar') {
          pagarCalls++;
          return http.Response(
            jsonEncode({
              'success': false,
              'message':
                  'Tiempo de espera agotado con GestoPago. La operación quedó EN_CONCILIACION.',
              'data': {
                'folio': 'TX-TIMEOUT-01',
                'estatus': 'EN_CONCILIACION',
                'monto': 50.0,
              },
            }),
            504,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }

        if (path == '/transacciones/consultar') {
          return http.Response(
            jsonEncode({
              'success': true,
              'data': {
                'folio': 'TX-TIMEOUT-01',
                'estatus': 'CONCILIADA_EXITOSA',
                'numAutorizacion': 'AUT-9991',
                'monto': 50.0,
                'saldoPosterior': 950.0,
              },
            }),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }

        return http.Response(jsonEncode({'success': true, 'data': {}}), 200);
      });

      final api = GestoPagoApiClient(httpClient: mockHttp);
      final storage = MemorySessionStorage();
      final cart = CartProvider();
      final auth = AuthProvider(api: api, storage: storage, cart: cart);

      await auth.establishSession(
        const AuthResponse(
          token: 'jwt-test',
          correo: 'carlos@empresa.com',
          rol: 'ROLE_USER',
          plataforma: 'FLUTTER',
          sessionId: 'sess-1',
          requiere2FA: false,
          clienteId: 1,
          numeroCuenta: '1234567890',
        ),
      );

      await tester.pumpWidget(
        MultiProvider(
          providers: [
            ChangeNotifierProvider.value(value: cart),
            ChangeNotifierProvider.value(value: auth),
          ],
          child: const MaterialApp(
            home: Scaffold(
              body: PurchaseModal(product: sampleProduct),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      await tester.enterText(
        find.byKey(const Key('purchase_reference_field')),
        '4181234567',
      );
      await tester.tap(find.byKey(const Key('purchase_continue_btn')));
      await tester.pumpAndSettle();

      // Confirmar pago (recibe 504 -> EN_CONCILIACION)
      await tester.tap(find.byKey(const Key('purchase_confirm_btn')));
      await tester.pumpAndSettle();

      expect(pagarCalls, 1);
      expect(find.text('Operación en Conciliación'), findsOneWidget);
      expect(auth.pendingTx, isNotNull);

      // Consultar estatus -> pasa a Compra Exitosa y limpia pendingTx
      await tester.tap(find.byKey(const Key('check_pending_status_btn')));
      await tester.pumpAndSettle();

      expect(find.text('Compra Exitosa'), findsOneWidget);
      expect(auth.pendingTx, isNull);
    },
  );

  testWidgets(
    'PurchaseModal muestra leyenda del producto y estado de ticket por correo en compra exitosa',
    (tester) async {
      final mockHttp = MockClient((request) async {
        final path = request.url.path;
        if (path == '/cuentas/buscar') {
          return http.Response(
            jsonEncode({
              'success': true,
              'data': [
                {
                  'id': 1,
                  'numeroCuenta': '1234567890',
                  'saldo': 1000.0,
                  'estatus': 'ACTIVA',
                  'clienteId': 1,
                }
              ],
            }),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }
        if (path == '/transacciones/pagar') {
          return http.Response(
            jsonEncode({
              'success': true,
              'data': {
                'folio': 'TX-TK-FL-1',
                'estatus': 'EXITOSA',
                'numAutorizacionProveedor': 'AUT-FL-77',
                'monto': 50.0,
                'leyendaProducto':
                    'Recibe soporte las 24h marcando *787. Conserva tu ticket.',
                'correoTicket': 'ca***@empresa.com',
                'ticketEnviadoCorreo': true,
              },
            }),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }
        return http.Response(jsonEncode({'success': true, 'data': {}}), 200);
      });

      final api = GestoPagoApiClient(httpClient: mockHttp);
      final storage = MemorySessionStorage();
      final cart = CartProvider();
      final auth = AuthProvider(api: api, storage: storage, cart: cart);

      await auth.establishSession(
        const AuthResponse(
          token: 'jwt-test',
          correo: 'carlos@empresa.com',
          rol: 'ROLE_USER',
          plataforma: 'FLUTTER',
          sessionId: 'sess-1',
          requiere2FA: false,
          clienteId: 1,
          numeroCuenta: '1234567890',
        ),
      );

      await tester.pumpWidget(
        MultiProvider(
          providers: [
            ChangeNotifierProvider.value(value: cart),
            ChangeNotifierProvider.value(value: auth),
          ],
          child: const MaterialApp(
            home: Scaffold(
              body: PurchaseModal(product: sampleProduct),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      await tester.enterText(
        find.byKey(const Key('purchase_reference_field')),
        '4181234567',
      );
      await tester.tap(find.byKey(const Key('purchase_continue_btn')));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const Key('purchase_confirm_btn')));
      await tester.pumpAndSettle();

      expect(find.text('LEYENDA DEL PRODUCTO'), findsOneWidget);
      expect(
        find.text('Recibe soporte las 24h marcando *787. Conserva tu ticket.'),
        findsOneWidget,
      );
      expect(find.text('Reenviar ticket al correo'), findsOneWidget);
      expect(find.textContaining('AUT-FL-77'), findsOneWidget);
    },
  );
}
