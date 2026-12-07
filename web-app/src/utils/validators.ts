import { CatProduct } from '../types/models';

export type ValidationErrors = Record<string, string>;

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const NAME_REGEX = /^[a-zA-ZáéíóúÁÉÍÓÚñÑ\s]+$/;
const CURP_REGEX = /^[A-Z]{4}\d{6}[HM][A-Z]{5}[A-Z0-9]\d$/;
const RFC_REGEX = /^[A-Z&Ñ]{3,4}\d{6}[A-V1-9][A-Z1-9][0-9A]$/;
const CP_REGEX = /^\d{5}$/;
const PHONE_REGEX = /^[1-9]\d{9}$/;
const STRONG_PW_REGEX = /^(?=.*[0-9])(?=.*[a-z])(?=.*[A-Z])(?=.*[@#$%^&+=!]).{8,}$/;

const LADAS_MX_2 = new Set(['33', '55', '56', '81']);
const LADAS_MX_3 = new Set([
  '220', '221', '222', '223', '224', '225', '226', '227', '228', '229',
  '231', '232', '233', '235', '236', '237', '238', '241', '243', '244',
  '245', '246', '247', '248', '249', '271', '272', '273', '274', '275',
  '276', '278', '279', '281', '282', '283', '284', '285', '287', '288',
  '294', '296', '297',
  '311', '312', '313', '314', '315', '316', '317', '319', '321', '322',
  '323', '324', '325', '326', '327', '328', '329', '341', '342', '343',
  '344', '345', '346', '347', '348', '349', '351', '352', '353', '354',
  '355', '356', '357', '358', '359', '371', '372', '373', '374', '375',
  '376', '377', '378', '381', '382', '383', '384', '385', '386', '387',
  '388', '389', '391', '392', '393', '394', '395',
  '411', '412', '413', '414', '415', '417', '418', '419', '421', '422',
  '423', '424', '425', '426', '427', '428', '429', '431', '432', '433',
  '434', '435', '436', '437', '438', '440', '441', '442', '443', '444',
  '445', '446', '447', '448', '449', '451', '452', '453', '454', '455',
  '456', '457', '458', '459', '461', '462', '463', '464', '465', '466',
  '467', '468', '469', '471', '472', '473', '474', '475', '476', '477',
  '478', '479', '481', '482', '483', '485', '486', '487', '488', '489',
  '492', '493', '494', '495', '496', '498', '499',
  '588', '591', '592', '593', '594', '595', '596', '597', '599',
  '612', '613', '614', '615', '616', '618', '621', '622', '623', '624',
  '625', '626', '627', '628', '629', '631', '632', '633', '634', '635',
  '636', '637', '638', '639', '641', '642', '643', '644', '645', '646',
  '647', '648', '649', '651', '652', '653', '656', '658', '659', '660',
  '661', '662', '663', '664', '665', '667', '668', '669', '671', '672',
  '673', '674', '675', '676', '677', '686', '687', '694', '695', '696',
  '697', '698',
  '711', '712', '713', '714', '715', '716', '717', '718', '719', '720',
  '721', '722', '723', '724', '725', '726', '727', '728', '729', '731',
  '732', '733', '734', '735', '736', '737', '738', '739', '741', '742',
  '743', '744', '745', '746', '747', '748', '749', '751', '753', '754',
  '755', '756', '757', '758', '759', '761', '762', '763', '764', '765',
  '766', '767', '768', '769', '771', '772', '773', '774', '775', '776',
  '777', '778', '779', '781', '782', '783', '784', '785', '786', '789',
  '791', '797',
  '821', '823', '824', '825', '826', '828', '829', '831', '832', '833',
  '834', '835', '836', '841', '842', '844', '845', '846', '861', '862',
  '864', '866', '867', '868', '869', '870', '871', '872', '873', '877',
  '878', '891', '892', '894', '897', '899',
  '913', '914', '916', '917', '918', '919', '921', '922', '923', '924',
  '932', '933', '934', '936', '937', '938', '951', '953', '954', '958',
  '961', '962', '963', '964', '965', '966', '967', '968', '969', '971',
  '972', '981', '982', '983', '984', '985', '986', '987', '988', '990',
  '991', '992', '993', '994', '995', '996', '997', '998', '999',
]);

export const ESTADOS_MEXICO: Array<{ id: number; nombre: string }> = [
  { id: 1, nombre: 'Aguascalientes' },
  { id: 2, nombre: 'Baja California' },
  { id: 3, nombre: 'Baja California Sur' },
  { id: 4, nombre: 'Campeche' },
  { id: 5, nombre: 'Chiapas' },
  { id: 6, nombre: 'Chihuahua' },
  { id: 7, nombre: 'Ciudad de México' },
  { id: 8, nombre: 'Coahuila' },
  { id: 9, nombre: 'Colima' },
  { id: 10, nombre: 'Durango' },
  { id: 11, nombre: 'Guanajuato' },
  { id: 12, nombre: 'Guerrero' },
  { id: 13, nombre: 'Hidalgo' },
  { id: 14, nombre: 'Jalisco' },
  { id: 15, nombre: 'México' },
  { id: 16, nombre: 'Michoacán' },
  { id: 17, nombre: 'Morelos' },
  { id: 18, nombre: 'Nayarit' },
  { id: 19, nombre: 'Nuevo León' },
  { id: 20, nombre: 'Oaxaca' },
  { id: 21, nombre: 'Puebla' },
  { id: 22, nombre: 'Querétaro' },
  { id: 23, nombre: 'Quintana Roo' },
  { id: 24, nombre: 'San Luis Potosí' },
  { id: 25, nombre: 'Sinaloa' },
  { id: 26, nombre: 'Sonora' },
  { id: 27, nombre: 'Tabasco' },
  { id: 28, nombre: 'Tamaulipas' },
  { id: 29, nombre: 'Tlaxcala' },
  { id: 30, nombre: 'Veracruz' },
  { id: 31, nombre: 'Yucatán' },
  { id: 32, nombre: 'Zacatecas' },
];

export function validateEmail(email: string): string | null {
  const v = email.trim();
  if (!v) return 'El correo electrónico es obligatorio.';
  if (!EMAIL_REGEX.test(v)) return 'El formato del correo electrónico es inválido.';
  return null;
}

export function validateStrongPassword(password: string): string | null {
  if (!password) return 'La contraseña es obligatoria.';
  if (!STRONG_PW_REGEX.test(password)) {
    return 'Mínimo 8 caracteres con mayúscula, minúscula, número y símbolo (@#$%^&+=!).';
  }
  return null;
}

export function validateCurp(curp: string): string | null {
  const v = curp.trim().toUpperCase();
  if (!v) return 'La CURP es obligatoria.';
  if (!CURP_REGEX.test(v)) return 'Formato de CURP inválido (18 caracteres oficiales).';
  return null;
}

export function validateRfc(rfc: string): string | null {
  const v = rfc.trim().toUpperCase();
  if (!v) return 'El RFC es obligatorio.';
  if (!RFC_REGEX.test(v)) return 'Formato de RFC inválido (12 o 13 caracteres con homoclave).';
  return null;
}

export function validatePhone10(phone: string, required = true): string | null {
  const clean = phone.replace(/\D/g, '');
  if (!clean) return required ? 'El teléfono de 10 dígitos es obligatorio.' : null;
  if (!PHONE_REGEX.test(clean)) {
    return 'El teléfono debe tener 10 dígitos numéricos y no iniciar con 0.';
  }
  return null;
}

export function validateCodigoPostal(cp: string): string | null {
  const v = cp.trim();
  if (!v) return 'El código postal es obligatorio (5 dígitos).';
  if (!CP_REGEX.test(v)) return 'El código postal debe tener exactamente 5 dígitos.';
  return null;
}

export function validateAdultBirthDate(isoDate: string): string | null {
  if (!isoDate) return 'La fecha de nacimiento es obligatoria.';
  const birth = new Date(isoDate + 'T00:00:00');
  if (Number.isNaN(birth.getTime())) return 'Fecha de nacimiento inválida.';
  const today = new Date();
  let age = today.getFullYear() - birth.getFullYear();
  const monthDiff = today.getMonth() - birth.getMonth();
  if (monthDiff < 0 || (monthDiff === 0 && today.getDate() < birth.getDate())) {
    age--;
  }
  if (age < 18) return 'Debes ser mayor de 18 años para registrarte.';
  if (age > 120) return 'Ingresa una fecha de nacimiento válida.';
  return null;
}

export function validatePersonName(value: string, label: string, required = true): string | null {
  const v = value.trim();
  if (!v) return required ? `${label} es obligatorio.` : null;
  if (required && v.length < 2) return `${label} debe tener al menos 2 caracteres.`;
  if (v.length > 50) return `${label} debe tener máximo 50 caracteres.`;
  if (!NAME_REGEX.test(v)) return `${label} solo puede contener letras y espacios.`;
  return null;
}

export function validateRequiredText(value: string, label: string, maxLength = 100): string | null {
  const v = value.trim();
  if (!v) return `${label} es obligatorio.`;
  if (v.length > maxLength) return `${label} debe tener máximo ${maxLength} caracteres.`;
  return null;
}

export function validateOptionalText(value: string, label: string, maxLength = 20): string | null {
  const v = value.trim();
  if (!v) return null;
  if (v.length > maxLength) return `${label} debe tener máximo ${maxLength} caracteres.`;
  return null;
}

export interface ServiceFieldConfig {
  kind: 'TELEFONO' | 'REFERENCIA_SERVICIO' | 'CORREO' | 'GENERAL';
  label: string;
  shortLabel: string;
  placeholder: string;
  helperText: string;
  maxLength: number;
  numericOnly: boolean;
}

export function validateMexicanPhone10(phone: string): string | null {
  const v = phone.trim();
  if (!v) {
    return 'El número de teléfono es obligatorio (10 dígitos).';
  }
  if (!/^\d{10}$/.test(v)) {
    return 'Ingresa estrictamente 10 dígitos numéricos (sin espacios ni letras).';
  }
  if (/^(\d)\1{9}$/.test(v)) {
    return 'El número de teléfono no es válido.';
  }
  const lada2 = v.slice(0, 2);
  const lada3 = v.slice(0, 3);
  if (!LADAS_MX_2.has(lada2) && !LADAS_MX_3.has(lada3)) {
    return `La clave LADA (${lada2}/${lada3}) no corresponde a una LADA válida de México.`;
  }
  return null;
}

export function resolveServiceFieldConfig(
  product: Pick<CatProduct, 'servicio' | 'nombreProducto' | 'categoria' | 'tipoFront' | 'tipoReferencia' | 'precio'>
): ServiceFieldConfig {
  const servicio = (product.servicio || '').toUpperCase();
  const nombre = (product.nombreProducto || '').toUpperCase();
  const categoria = (product.categoria || '').toUpperCase();
  const tipoRef = (product.tipoReferencia || '').toLowerCase();
  const texto = `${servicio} ${nombre}`;

  const esTipoRefServicio = tipoRef === 'b' || tipoRef === 'c' || tipoRef === 'bc';
  const pareceServicio =
    esTipoRefServicio ||
    product.tipoFront === '2' ||
    Number(product.precio) <= 0 ||
    categoria.includes('PAGO DE SERVICIO') ||
    categoria.includes('AGUA POTABLE') ||
    categoria.includes('GOBIERNO') ||
    categoria.includes('VENTAS POR CAT') ||
    categoria.includes('TRANSPORTE') ||
    categoria.includes('FINANZAS') ||
    /(CFE|LUZ|AGUA|SAPAL|SACMEX|SADM|SIAPA|CEA|COMAPA|CMAPAS|JAPAMI|JUMAPA|CAPA|SOAPAP|CIAPACOV|AGUAKAN|AMD|GAS|NATURGY|TELMEX|IZZI|TOTALPLAY|MEGACABLE|SKY|DISH|RECIBO)/.test(texto);

  if (pareceServicio) {
    let label = 'Número de referencia';
    if (/(CFE|LUZ)/.test(texto)) label = 'Número de referencia (CFE)';
    else if (categoria.includes('AGUA') || /(AGUA|SAPAL|SACMEX|SADM|SIAPA|CEA|COMAPA|CMAPAS|JAPAMI|JUMAPA|CAPA|SOAPAP|CIAPACOV|AGUAKAN|AMD)/.test(texto)) {
      label = 'Número de referencia (Agua)';
    } else if (/(GAS|NATURGY)/.test(texto)) label = 'Número de referencia (Gas)';
    else if (categoria.includes('GOBIERNO') || /GOBIERNO/.test(texto)) {
      label = 'Línea de captura / Referencia';
    } else if (categoria.includes('TRANSPORTE') || /(PASE|TELEVIA|EASYTRIP)/.test(texto)) {
      label = 'Número de TAG o referencia';
    } else if (/(TELMEX|IZZI|TOTALPLAY|MEGACABLE|SKY|DISH)/.test(texto) || product.servicio) {
      label = `Número de referencia (${product.servicio || 'Servicio'})`;
    }
    return {
      kind: 'REFERENCIA_SERVICIO',
      label,
      shortLabel: 'Referencia',
      placeholder: 'Ej. 123456789012',
      helperText: 'Ingresa únicamente el número de referencia de tu recibo (6 a 30 caracteres, sin espacios).',
      maxLength: 30,
      numericOnly: false,
    };
  }

  const esCorreo = tipoRef.includes('email') || tipoRef.includes('correo');
  if (esCorreo) {
    return {
      kind: 'CORREO',
      label: 'Correo electrónico de entrega',
      shortLabel: 'Correo',
      placeholder: 'usuario@correo.com',
      helperText: 'Ingresa el correo donde se enviará tu comprobante o PIN digital.',
      maxLength: 100,
      numericOnly: false,
    };
  }

  const esTelefono =
    tipoRef === 'a' ||
    /(tel|cel|móvil|movil|recarg)/.test(tipoRef) ||
    categoria.includes('RECARGA') ||
    categoria.includes('TELEFON') ||
    /(TELCEL|AT&T|AT-T|ATT|MOVISTAR|UNEFON|BAIT|VIRGIN|ABIB|PILLOFON|DIRI|NEWWW|BROMOVIL|RECARGA|TIEMPO AIRE|PAQUETE|AMIGO)/.test(texto);

  if (esTelefono) {
    return {
      kind: 'TELEFONO',
      label: 'Número de teléfono (10 dígitos)',
      shortLabel: 'Teléfono',
      placeholder: 'Ej. 4181234567',
      helperText: 'Solo números (10 dígitos con clave LADA válida de México).',
      maxLength: 10,
      numericOnly: true,
    };
  }

  return {
    kind: 'GENERAL',
    label: 'Número de cuenta o teléfono (10 dígitos)',
    shortLabel: 'Cuenta / Destino',
    placeholder: 'Ej. 4181234567',
    helperText: 'Ingresa el número de cuenta, teléfono o tarjeta asociada (4 a 30 caracteres).',
    maxLength: 30,
    numericOnly: false,
  };
}

export function validateServiceInput(value: string, config: ServiceFieldConfig): string | null {
  const v = value.trim();
  if (config.kind === 'TELEFONO') {
    return validateMexicanPhone10(v);
  }
  if (config.kind === 'REFERENCIA_SERVICIO') {
    if (!v) {
      return `El ${config.label.toLowerCase()} es obligatorio.`;
    }
    if (!/^[A-Za-z0-9-]{6,30}$/.test(v)) {
      return `Ingresa un ${config.label.toLowerCase()} válido (6 a 30 caracteres alfanuméricos, sin espacios).`;
    }
    return null;
  }
  if (config.kind === 'CORREO') {
    return validateEmail(v);
  }
  if (!v) {
    return `El campo ${config.shortLabel.toLowerCase()} es obligatorio.`;
  }
  if (v.length < 4 || v.length > config.maxLength) {
    return `El dato (${config.shortLabel}) debe tener entre 4 y ${config.maxLength} caracteres.`;
  }
  return null;
}
