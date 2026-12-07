import 'dart:convert';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:gestopago_mobile/main.dart';
import 'package:gestopago_mobile/models/models.dart';
import 'package:gestopago_mobile/services/api_client.dart';
import 'package:gestopago_mobile/services/secure_session_storage.dart';

void main() {
  testWidgets(
    'Login detecta conflicto 409 de sesión previa, permite forzar cierre, muestra QR 2FA y verifica OTP',
    (tester) async {
      var loginCalls = 0;

      final mockHttp = MockClient((request) async {
        final path = request.url.path;

        if (path == '/auth/login') {
          loginCalls++;
          final body = jsonDecode(request.body) as Map<String, dynamic>;
          expect(body['plataforma'], 'FLUTTER');
          expect(body['metodo2fa'], 'TOTP');

          if (body['forzarCierreSesionPrevia'] != true) {
            return http.Response(
              jsonEncode({
                'success': false,
                'message':
                    'Ya existe una sesión activa en la plataforma WEB. Finalice la sesión anterior para continuar.',
              }),
              409,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }

          return http.Response(
            jsonEncode({
              'success': true,
              'message': 'Desafío 2FA generado',
              'data': {
                'requiere2fa': true,
                'desafioId': 'desafio-flutter-1',
                'metodo2fa': 'TOTP',
                'requiereConfigurarTotp': true,
                'totpSecret': 'JBSWY3DPEHPK3PXP',
                'otpAuthUrl':
                    'otpauth://totp/GestoPago:carlos@empresa.com?secret=JBSWY3DPEHPK3PXP&issuer=GestoPago',
                'codigosRecuperacionGenerados': ['AAAA-1111', 'BBBB-2222'],
              },
            }),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }

        if (path == '/auth/2fa/verificar') {
          final body = jsonDecode(request.body) as Map<String, dynamic>;
          expect(body['desafioId'], 'desafio-flutter-1');
          expect(body['codigoOtp'], '123456');

          return http.Response(
            jsonEncode({
              'success': true,
              'message': 'Sesión iniciada',
              'data': {
                'token': 'jwt-flutter-token',
                'correo': 'carlos@empresa.com',
                'rol': 'ROLE_USER',
                'plataforma': 'FLUTTER',
                'sessionId': 'sess-flutter-1',
                'requiere2fa': false,
                'clienteId': 1,
                'numeroCuenta': '1234567890',
              },
            }),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }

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

        if (path == '/transacciones/historial') {
          return http.Response(
            jsonEncode({
              'success': true,
              'data': {
                'operaciones': [],
                'paginaActual': 0,
                'tamanoPagina': 5,
                'totalElementos': 0,
                'totalPaginas': 0,
                'tieneSiguiente': false,
                'tieneAnterior': false,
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

      await tester.pumpWidget(
        GestoPagoApp(apiClient: api, sessionStorage: storage),
      );
      await tester.pumpAndSettle();

      expect(find.byKey(const Key('login_register_btn')), findsOneWidget);
      expect(find.text('Crear cuenta'), findsOneWidget);
      expect(find.byKey(const Key('reg_curp_field')), findsNothing);

      await tester.enterText(
        find.byKey(const Key('login_email_field')),
        'carlos@empresa.com',
      );
      await tester.enterText(
        find.byKey(const Key('login_password_field')),
        'Password123!',
      );

      // Cambiar a Google Authenticator
      await tester.tap(find.text('Authenticator'));
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const Key('login_submit_btn')));
      await tester.pumpAndSettle();

      // Debe aparecer la alerta de conflicto 409
      expect(find.byKey(const Key('force_close_session_btn')), findsOneWidget);

      // Forzar cierre de sesión previa
      await tester.tap(find.byKey(const Key('force_close_session_btn')));
      await tester.pumpAndSettle();

      expect(loginCalls, 2);
      expect(find.text('JBSWY3DPEHPK3PXP'), findsOneWidget);
      expect(find.byKey(const Key('otp_code_field')), findsOneWidget);

      // Ingresar código OTP y entrar
      await tester.ensureVisible(find.byKey(const Key('otp_code_field')));
      await tester.enterText(find.byKey(const Key('otp_code_field')), '123456');
      await tester.ensureVisible(find.byKey(const Key('verify_otp_btn')));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const Key('verify_otp_btn')));
      await tester.pumpAndSettle();

      // Ya estamos en HomeShell (Dashboard)
      expect(find.textContaining('Bienvenido, carlos@empresa.com'), findsOneWidget);
    },
  );

  testWidgets(
    'Login envía metodo2fa=EMAIL_OTP por defecto y permite verificar código de 6 dígitos al correo',
    (tester) async {
      final mockHttp = MockClient((request) async {
        final path = request.url.path;

        if (path == '/auth/login') {
          final body = jsonDecode(request.body) as Map<String, dynamic>;
          expect(body['plataforma'], 'FLUTTER');
          expect(body['metodo2fa'], 'EMAIL_OTP');

          return http.Response(
            jsonEncode({
              'success': true,
              'message': 'Código enviado al correo',
              'data': {
                'requiere2fa': true,
                'desafioId': 'des-email-flutter',
                'metodo2fa': 'EMAIL_OTP',
                'requiereConfigurarTotp': false,
                'correo': 'carlos@empresa.com',
              },
            }),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }

        if (path == '/auth/2fa/verificar') {
          final body = jsonDecode(request.body) as Map<String, dynamic>;
          expect(body['desafioId'], 'des-email-flutter');
          expect(body['codigoOtp'], '654321');

          return http.Response(
            jsonEncode({
              'success': true,
              'data': {
                'token': 'jwt-email-flutter',
                'correo': 'carlos@empresa.com',
                'rol': 'ROLE_USER',
                'plataforma': 'FLUTTER',
                'sessionId': 'sess-email-1',
                'requiere2fa': false,
                'clienteId': 1,
                'numeroCuenta': '1234567890',
              },
            }),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }

        if (path == '/cuentas/buscar') {
          return http.Response(
            jsonEncode({'success': true, 'data': []}),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }

        if (path == '/transacciones/historial') {
          return http.Response(
            jsonEncode({
              'success': true,
              'data': {
                'operaciones': [],
                'paginaActual': 0,
                'tamanoPagina': 5,
                'totalElementos': 0,
                'totalPaginas': 0,
                'tieneSiguiente': false,
                'tieneAnterior': false,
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

      await tester.pumpWidget(
        GestoPagoApp(apiClient: api, sessionStorage: storage),
      );
      await tester.pumpAndSettle();

      expect(find.byKey(const Key('login_register_btn')), findsOneWidget);
      expect(find.text('Crear cuenta'), findsOneWidget);
      expect(find.byKey(const Key('reg_curp_field')), findsNothing);

      await tester.enterText(
        find.byKey(const Key('login_email_field')),
        'carlos@empresa.com',
      );
      await tester.enterText(
        find.byKey(const Key('login_password_field')),
        'Password123!',
      );
      await tester.tap(find.byKey(const Key('login_submit_btn')));
      await tester.pumpAndSettle();

      expect(
        find.text('Código OTP de 6 dígitos enviado a tu correo'),
        findsOneWidget,
      );

      await tester.enterText(find.byKey(const Key('otp_code_field')), '654321');
      await tester.ensureVisible(find.byKey(const Key('verify_otp_btn')));
      await tester.tap(find.byKey(const Key('verify_otp_btn')));
      await tester.pumpAndSettle();

      expect(find.textContaining('Bienvenido, carlos@empresa.com'), findsOneWidget);
    },
  );

  testWidgets(
    'Login muestra pestaña/sección de registro de nuevo usuario y valida reglas estrictas',
    (tester) async {
      final mockHttp = MockClient((request) async {
        return http.Response(jsonEncode({'success': true, 'data': {}}), 200);
      });

      final api = GestoPagoApiClient(httpClient: mockHttp);
      final storage = MemorySessionStorage();

      await tester.pumpWidget(
        GestoPagoApp(apiClient: api, sessionStorage: storage),
      );
      await tester.pumpAndSettle();

      // Al inicio NO debe mostrar el formulario de registro hasta elegir "Crear cuenta"
      expect(find.byKey(const Key('reg_curp_field')), findsNothing);

      // Abrir apartado de registro desde la pestaña seleccionable
      await tester.tap(find.byKey(const Key('auth_tab_register')));
      await tester.pumpAndSettle();

      expect(find.byKey(const Key('reg_curp_field')), findsOneWidget);
      expect(find.byKey(const Key('reg_rfc_field')), findsOneWidget);
      expect(find.byKey(const Key('reg_password_field')), findsOneWidget);

      await tester.ensureVisible(find.byKey(const Key('reg_submit_btn')));
      await tester.tap(find.byKey(const Key('reg_submit_btn')));
      await tester.pumpAndSettle();

      expect(
        find.text('La fecha de nacimiento es obligatoria.'),
        findsOneWidget,
      );
      expect(find.text('La CURP es obligatoria.'), findsOneWidget);
      expect(find.text('La contraseña es obligatoria.'), findsOneWidget);
    },
  );

  testWidgets(
    'Cierra la sesión automáticamente sin recargar cuando otro dispositivo toma la sesión (401 en heartbeat)',
    (tester) async {
      var sesionRevocadaEnServidor = false;

      final mockHttp = MockClient((request) async {
        final path = request.url.path;

        if (path == '/auth/sesion-actual') {
          if (sesionRevocadaEnServidor) {
            return http.Response(
              jsonEncode({
                'success': false,
                'message':
                    'Su sesión fue cerrada porque inició sesión en otro dispositivo.',
              }),
              401,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          return http.Response(
            jsonEncode({
              'success': true,
              'data': {
                'sessionId': 'sess-auto-1',
                'correo': 'carlos@empresa.com',
                'plataforma': 'FLUTTER',
                'dispositivo': 'Android',
                'activa': true,
              },
            }),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }

        if (path == '/cuentas/buscar') {
          return http.Response(
            jsonEncode({'success': true, 'data': []}),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }

        if (path == '/transacciones/historial') {
          return http.Response(
            jsonEncode({
              'success': true,
              'data': {
                'operaciones': [],
                'paginaActual': 0,
                'tamanoPagina': 5,
                'totalElementos': 0,
                'totalPaginas': 0,
                'tieneSiguiente': false,
                'tieneAnterior': false,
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
      await storage.writeToken('jwt-activo-1');
      await storage.writeSession(
        const SessionInfo(
          correo: 'carlos@empresa.com',
          rol: 'ROLE_USER',
          plataforma: 'FLUTTER',
          sessionId: 'sess-auto-1',
          clienteId: 1,
          numeroCuenta: '1234567890',
        ),
      );

      await tester.pumpWidget(
        GestoPagoApp(
          apiClient: api,
          sessionStorage: storage,
          enableSessionHeartbeat: true,
        ),
      );
      await tester.pumpAndSettle();

      // Sesión activa en Dashboard
      expect(
        find.textContaining('Bienvenido, carlos@empresa.com'),
        findsOneWidget,
      );

      // Otro dispositivo inicia sesión y revoca esta sesión en el servidor
      sesionRevocadaEnServidor = true;

      // Sin tocar ni recargar la app, tras 4s el heartbeat detecta 401 y cierra la sesión sola
      await tester.pump(const Duration(seconds: 5));
      await tester.pumpAndSettle();

      expect(find.byKey(const Key('login_submit_btn')), findsOneWidget);
      expect(
        find.textContaining('inició sesión en otro dispositivo'),
        findsOneWidget,
      );
    },
  );
}
