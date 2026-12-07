import { describe, expect, it } from 'vitest';
import {
  resolveServiceFieldConfig,
  validateAdultBirthDate,
  validateCodigoPostal,
  validateCurp,
  validateEmail,
  validateMexicanPhone10,
  validatePhone10,
  validateRfc,
  validateStrongPassword,
} from '../utils/validators';

describe('validators - Validaciones de onboarding y seguridad', () => {
  it('valida CURP y RFC oficiales', () => {
    expect(validateCurp('RALC980515HGTMRR01')).toBeNull();
    expect(validateCurp('CURP_MALA')).not.toBeNull();

    expect(validateRfc('RALC980515AB1')).toBeNull();
    expect(validateRfc('123')).not.toBeNull();
  });

  it('exige mayoría de edad (18+) y rechaza fechas irreales', () => {
    expect(validateAdultBirthDate('1998-05-15')).toBeNull();
    expect(validateAdultBirthDate('2020-01-01')).not.toBeNull();
    expect(validateAdultBirthDate('1800-01-01')).not.toBeNull();
  });

  it('valida correo, teléfono de 10 dígitos sin cero inicial, CP de 5 dígitos y contraseña fuerte', () => {
    expect(validateEmail('carlos@empresa.com')).toBeNull();
    expect(validateEmail('invalido')).not.toBeNull();
    expect(validatePhone10('4181234567')).toBeNull();
    expect(validatePhone10('0123456789')).not.toBeNull();
    expect(validatePhone10('123')).not.toBeNull();
    expect(validateCodigoPostal('37800')).toBeNull();
    expect(validateCodigoPostal('378')).not.toBeNull();
    expect(validateStrongPassword('Password123!')).toBeNull();
    expect(validateStrongPassword('debil')).not.toBeNull();
  });

  it('valida LADA mexicana en teléfonos y distingue recarga vs servicio CFE/Agua', () => {
    expect(validateMexicanPhone10('4181234567')).toBeNull();
    expect(validateMexicanPhone10('5512345678')).toBeNull();
    expect(validateMexicanPhone10('1991234567')).not.toBeNull();
    expect(validateMexicanPhone10('5555555555')).not.toBeNull();
    expect(validateMexicanPhone10('41812abc67')).not.toBeNull();

    const recarga = resolveServiceFieldConfig({
      servicio: 'TELCEL',
      nombreProducto: 'Telcel 100',
      categoria: 'Recargas y Telefonía',
      tipoFront: '1',
      precio: 100,
    });
    expect(recarga.kind).toBe('TELEFONO');
    expect(recarga.numericOnly).toBe(true);

    const luz = resolveServiceFieldConfig({
      servicio: 'CFE',
      nombreProducto: 'CFE Pago de Luz',
      categoria: 'Pago de Servicios',
      tipoFront: '2',
      precio: 0,
    });
    expect(luz.kind).toBe('REFERENCIA_SERVICIO');
    expect(luz.label).toContain('CFE');
  });
});
