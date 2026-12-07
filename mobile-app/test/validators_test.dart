import 'package:flutter_test/flutter_test.dart';
import 'package:gestopago_mobile/models/models.dart';
import 'package:gestopago_mobile/utils/validators.dart';

void main() {
  group('AppValidators - Paridad con backend Spring Boot', () {
    test('valida CURP y RFC oficiales', () {
      expect(AppValidators.curp('RALC980515HGTMRR01'), isNull);
      expect(AppValidators.curp('MALA_CURP'), isNotNull);

      expect(AppValidators.rfc('RALC980515AB1'), isNull);
      expect(AppValidators.rfc('123'), isNotNull);
    });

    test('exige mayoría de edad (18+) y rechaza edades irreales', () {
      expect(AppValidators.adultBirthDate(DateTime(1998, 5, 15)), isNull);
      expect(AppValidators.adultBirthDate(DateTime(2020, 1, 1)), isNotNull);
      expect(AppValidators.adultBirthDate(DateTime(1800, 1, 1)), isNotNull);
    });

    test('valida correo, teléfono 10 dígitos sin cero inicial, CP y contraseña', () {
      expect(AppValidators.email('carlos@empresa.com'), isNull);
      expect(AppValidators.email('invalido'), isNotNull);

      expect(AppValidators.phone10('4181234567'), isNull);
      expect(AppValidators.phone10('0123456789'), isNotNull);
      expect(AppValidators.phone10('123'), isNotNull);

      expect(AppValidators.codigoPostal('37800'), isNull);
      expect(AppValidators.codigoPostal('378'), isNotNull);

      expect(AppValidators.strongPassword('Password123!'), isNull);
      expect(AppValidators.strongPassword('debil'), isNotNull);
    });

    test('valida referencias de pago y rangos de monto', () {
      expect(
        AppValidators.paymentReference('4181234567', tipoReferencia: 'Teléfono'),
        isNull,
      );
      expect(
        AppValidators.paymentReference('abc123', tipoReferencia: 'Teléfono'),
        isNotNull,
      );
      expect(AppValidators.amountRange('150.00'), isNull);
      expect(AppValidators.amountRange('0'), isNotNull);
      expect(AppValidators.amountRange('99999'), isNotNull);
    });

    test('valida LADA mexicana y separa teléfono de recarga vs referencia CFE', () {
      expect(AppValidators.mexicanPhone10('4181234567'), isNull);
      expect(AppValidators.mexicanPhone10('5512345678'), isNull);
      expect(AppValidators.mexicanPhone10('1991234567'), isNotNull);
      expect(AppValidators.mexicanPhone10('5555555555'), isNotNull);

      const telcel = CatProduct(
        id: '14302',
        name: 'Telcel 100',
        status: 'ACTIVE',
        idServicio: '2284',
        servicio: 'TELCEL',
        idProducto: '14302',
        nombreProducto: 'Telcel 100',
        descripcion: 'Recarga',
        precio: 100,
        categoria: 'Recargas y Telefonía',
        tipoFront: '1',
        disponible: true,
      );
      final cfgTel = AppValidators.resolveServiceField(telcel);
      expect(cfgTel.kind, ServiceFieldKind.telefono);
      expect(cfgTel.numericOnly, isTrue);

      const cfe = CatProduct(
        id: '1001',
        name: 'CFE Pago de Luz',
        status: 'ACTIVE',
        idServicio: '100',
        servicio: 'CFE',
        idProducto: '1001',
        nombreProducto: 'CFE Pago de Luz',
        descripcion: 'Recibo luz',
        precio: 0,
        categoria: 'Pago de Servicios',
        tipoFront: '2',
        disponible: true,
      );
      final cfgCfe = AppValidators.resolveServiceField(cfe);
      expect(cfgCfe.kind, ServiceFieldKind.referenciaServicio);
      expect(cfgCfe.label, contains('CFE'));
    });
  });
}
