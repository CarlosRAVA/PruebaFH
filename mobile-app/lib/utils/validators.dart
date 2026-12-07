import '../models/models.dart';

class EstadoMexico {
  final int id;
  final String nombre;
  const EstadoMexico(this.id, this.nombre);
}

const List<EstadoMexico> kEstadosMexico = [
  EstadoMexico(1, 'Aguascalientes'),
  EstadoMexico(2, 'Baja California'),
  EstadoMexico(3, 'Baja California Sur'),
  EstadoMexico(4, 'Campeche'),
  EstadoMexico(5, 'Chiapas'),
  EstadoMexico(6, 'Chihuahua'),
  EstadoMexico(7, 'Ciudad de México'),
  EstadoMexico(8, 'Coahuila'),
  EstadoMexico(9, 'Colima'),
  EstadoMexico(10, 'Durango'),
  EstadoMexico(11, 'Guanajuato'),
  EstadoMexico(12, 'Guerrero'),
  EstadoMexico(13, 'Hidalgo'),
  EstadoMexico(14, 'Jalisco'),
  EstadoMexico(15, 'México'),
  EstadoMexico(16, 'Michoacán'),
  EstadoMexico(17, 'Morelos'),
  EstadoMexico(18, 'Nayarit'),
  EstadoMexico(19, 'Nuevo León'),
  EstadoMexico(20, 'Oaxaca'),
  EstadoMexico(21, 'Puebla'),
  EstadoMexico(22, 'Querétaro'),
  EstadoMexico(23, 'Quintana Roo'),
  EstadoMexico(24, 'San Luis Potosí'),
  EstadoMexico(25, 'Sinaloa'),
  EstadoMexico(26, 'Sonora'),
  EstadoMexico(27, 'Tabasco'),
  EstadoMexico(28, 'Tamaulipas'),
  EstadoMexico(29, 'Tlaxcala'),
  EstadoMexico(30, 'Veracruz'),
  EstadoMexico(31, 'Yucatán'),
  EstadoMexico(32, 'Zacatecas'),
];

const Set<String> kLadasMx2 = {'33', '55', '56', '81'};

const Set<String> kLadasMx3 = {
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
};

enum ServiceFieldKind { telefono, referenciaServicio, correo, general }

class ServiceFieldConfig {
  final ServiceFieldKind kind;
  final String label;
  final String shortLabel;
  final String placeholder;
  final String helperText;
  final int maxLength;
  final bool numericOnly;

  const ServiceFieldConfig({
    required this.kind,
    required this.label,
    required this.shortLabel,
    required this.placeholder,
    required this.helperText,
    required this.maxLength,
    required this.numericOnly,
  });
}

class AppValidators {
  static final RegExp _emailRegex = RegExp(r'^[^\s@]+@[^\s@]+\.[^\s@]+$');
  static final RegExp _nameRegex = RegExp(r'^[a-zA-ZáéíóúÁÉÍÓÚñÑ\s]+$');
  static final RegExp _curpRegex =
      RegExp(r'^[A-Z]{4}\d{6}[HM][A-Z]{5}[A-Z0-9]\d$');
  static final RegExp _rfcRegex =
      RegExp(r'^[A-Z&Ñ]{3,4}\d{6}[A-V1-9][A-Z1-9][0-9A]$');
  static final RegExp _cpRegex = RegExp(r'^\d{5}$');
  static final RegExp _phoneRegex = RegExp(r'^[1-9]\d{9}$');
  static final RegExp _strongPwRegex =
      RegExp(r'^(?=.*[0-9])(?=.*[a-z])(?=.*[A-Z])(?=.*[@#$%^&+=!]).{8,}$');
  static final RegExp _controlCharsRegex = RegExp(r'[\x00-\x1F\x7F]');

  static String? email(String? value) {
    final v = (value ?? '').trim();
    if (v.isEmpty) return 'El correo electrónico es obligatorio.';
    if (!_emailRegex.hasMatch(v)) {
      return 'El formato del correo electrónico es inválido.';
    }
    return null;
  }

  static String? strongPassword(String? value) {
    final v = value ?? '';
    if (v.isEmpty) return 'La contraseña es obligatoria.';
    if (!_strongPwRegex.hasMatch(v)) {
      return 'Mínimo 8 caracteres con mayúscula, minúscula, número y símbolo (@#\$%^&+=!).';
    }
    return null;
  }

  static String? curp(String? value) {
    final v = (value ?? '').trim().toUpperCase();
    if (v.isEmpty) return 'La CURP es obligatoria.';
    if (!_curpRegex.hasMatch(v)) {
      return 'Formato de CURP inválido (18 caracteres oficiales).';
    }
    return null;
  }

  static String? rfc(String? value) {
    final v = (value ?? '').trim().toUpperCase();
    if (v.isEmpty) return 'El RFC es obligatorio.';
    if (!_rfcRegex.hasMatch(v)) {
      return 'Formato de RFC inválido (12 o 13 caracteres con homoclave).';
    }
    return null;
  }

  static String? phone10(String? value, {bool required = true}) {
    final clean = (value ?? '').replaceAll(RegExp(r'\D'), '');
    if (clean.isEmpty) {
      return required ? 'El teléfono de 10 dígitos es obligatorio.' : null;
    }
    if (!_phoneRegex.hasMatch(clean)) {
      return 'El teléfono debe tener 10 dígitos y no iniciar con 0.';
    }
    return null;
  }

  static String? mexicanPhone10(String? value) {
    final v = (value ?? '').trim();
    if (!RegExp(r'^\d{10}$').hasMatch(v)) {
      return 'Ingresa estrictamente 10 dígitos numéricos (sin letras ni espacios).';
    }
    if (RegExp(r'^(\d)\1{9}$').hasMatch(v)) {
      return 'El número telefónico no es válido.';
    }
    final lada2 = v.substring(0, 2);
    final lada3 = v.substring(0, 3);
    if (!kLadasMx2.contains(lada2) && !kLadasMx3.contains(lada3)) {
      return 'La clave LADA ($lada2/$lada3) no corresponde a una LADA válida de México.';
    }
    return null;
  }

  static ServiceFieldConfig resolveServiceField(CatProduct product) {
    final servicio = product.servicio.toUpperCase();
    final nombre = product.displayName.toUpperCase();
    final categoria = product.categoria.toUpperCase();
    final tipoRef = (product.tipoReferencia ?? '').toLowerCase();
    final texto = '$servicio $nombre';

    final esTipoRefServicio =
        tipoRef == 'b' || tipoRef == 'c' || tipoRef == 'bc';
    final pareceServicio = esTipoRefServicio ||
        product.isVariableAmount ||
        categoria.contains('PAGO DE SERVICIO') ||
        categoria.contains('AGUA POTABLE') ||
        categoria.contains('GOBIERNO') ||
        categoria.contains('VENTAS POR CAT') ||
        categoria.contains('TRANSPORTE') ||
        categoria.contains('FINANZAS') ||
        RegExp(
          r'(CFE|LUZ|AGUA|SAPAL|SACMEX|SADM|SIAPA|CEA|COMAPA|CMAPAS|JAPAMI|JUMAPA|CAPA|SOAPAP|CIAPACOV|AGUAKAN|AMD|GAS|NATURGY|TELMEX|IZZI|TOTALPLAY|MEGACABLE|SKY|DISH|RECIBO)',
        ).hasMatch(texto);

    if (pareceServicio) {
      var label = 'Número de referencia';
      if (RegExp(r'(CFE|LUZ)').hasMatch(texto)) {
        label = 'Número de referencia (CFE)';
      } else if (categoria.contains('AGUA') ||
          RegExp(
            r'(AGUA|SAPAL|SACMEX|SADM|SIAPA|CEA|COMAPA|CMAPAS|JAPAMI|JUMAPA|CAPA|SOAPAP|CIAPACOV|AGUAKAN|AMD)',
          ).hasMatch(texto)) {
        label = 'Número de referencia (Agua)';
      } else if (RegExp(r'(GAS|NATURGY)').hasMatch(texto)) {
        label = 'Número de referencia (Gas)';
      } else if (categoria.contains('GOBIERNO') ||
          texto.contains('GOBIERNO')) {
        label = 'Línea de captura / Referencia';
      } else if (categoria.contains('TRANSPORTE') ||
          RegExp(r'(PASE|TELEVIA|EASYTRIP)').hasMatch(texto)) {
        label = 'Número de TAG o referencia';
      } else if (RegExp(r'(TELMEX|IZZI|TOTALPLAY|MEGACABLE|SKY|DISH)')
              .hasMatch(texto) ||
          product.servicio.isNotEmpty) {
        label =
            'Número de referencia (${product.servicio.isNotEmpty ? product.servicio : 'Servicio'})';
      }
      return ServiceFieldConfig(
        kind: ServiceFieldKind.referenciaServicio,
        label: label,
        shortLabel: 'Referencia',
        placeholder: 'Ej. 123456789012',
        helperText:
            'Ingresa únicamente el número de referencia de tu recibo (6 a 30 caracteres).',
        maxLength: 30,
        numericOnly: false,
      );
    }

    if (tipoRef.contains('email') || tipoRef.contains('correo')) {
      return const ServiceFieldConfig(
        kind: ServiceFieldKind.correo,
        label: 'Correo electrónico de entrega',
        shortLabel: 'Correo',
        placeholder: 'usuario@correo.com',
        helperText: 'Correo donde se enviará el comprobante o PIN digital.',
        maxLength: 100,
        numericOnly: false,
      );
    }

    final esTelefono = tipoRef == 'a' ||
        RegExp(r'tel|cel|móvil|movil|recarg').hasMatch(tipoRef) ||
        categoria.contains('RECARGA') ||
        categoria.contains('TELEFON') ||
        RegExp(
          r'(TELCEL|AT&T|AT-T|ATT|MOVISTAR|UNEFON|BAIT|VIRGIN|ABIB|PILLOFON|DIRI|NEWWW|BROMOVIL|RECARGA|TIEMPO AIRE|PAQUETE|AMIGO)',
        ).hasMatch(texto);

    if (esTelefono) {
      return const ServiceFieldConfig(
        kind: ServiceFieldKind.telefono,
        label: 'Número de teléfono (10 dígitos)',
        shortLabel: 'Teléfono',
        placeholder: 'Ej. 4181234567',
        helperText: 'Solo números (10 dígitos con clave LADA válida de México).',
        maxLength: 10,
        numericOnly: true,
      );
    }

    return const ServiceFieldConfig(
      kind: ServiceFieldKind.general,
      label: 'Número de cuenta o teléfono (10 dígitos)',
      shortLabel: 'Cuenta / Destino',
      placeholder: 'Ej. 4181234567',
      helperText: 'Ingresa el número de cuenta o destino (4 a 30 caracteres).',
      maxLength: 30,
      numericOnly: false,
    );
  }

  static String? validateServiceField(
    String? value,
    ServiceFieldConfig config,
  ) {
    final v = (value ?? '').trim();
    switch (config.kind) {
      case ServiceFieldKind.telefono:
        return mexicanPhone10(v);
      case ServiceFieldKind.referenciaServicio:
        if (!RegExp(r'^[A-Za-z0-9-]{6,30}$').hasMatch(v)) {
          return 'Ingresa un ${config.label.toLowerCase()} válido (6 a 30 caracteres sin espacios).';
        }
        return null;
      case ServiceFieldKind.correo:
        return email(v);
      case ServiceFieldKind.general:
        if (v.length < 4 || v.length > config.maxLength) {
          return 'Ingresa un ${config.shortLabel.toLowerCase()} válido (4 a ${config.maxLength} caracteres).';
        }
        if (_controlCharsRegex.hasMatch(v)) {
          return 'Contiene caracteres no permitidos.';
        }
        return null;
    }
  }

  static String? codigoPostal(String? value) {
    final v = (value ?? '').trim();
    if (!_cpRegex.hasMatch(v)) {
      return 'El código postal debe tener exactamente 5 dígitos.';
    }
    return null;
  }

  static String? adultBirthDate(DateTime? birthDate) {
    if (birthDate == null) return 'La fecha de nacimiento es obligatoria.';
    final today = DateTime.now();
    var age = today.year - birthDate.year;
    final mDiff = today.month - birthDate.month;
    if (mDiff < 0 || (mDiff == 0 && today.day < birthDate.day)) {
      age--;
    }
    if (age < 18) return 'Debes ser mayor de 18 años para registrarte.';
    if (age > 120) return 'Ingresa una fecha de nacimiento válida.';
    return null;
  }

  static String? personName(
    String? value,
    String label, {
    bool required = true,
  }) {
    final v = (value ?? '').trim();
    if (v.isEmpty) return required ? '$label es obligatorio.' : null;
    if (required && v.length < 2) {
      return '$label debe tener al menos 2 caracteres.';
    }
    if (v.length > 50) {
      return '$label debe tener máximo 50 caracteres.';
    }
    if (!_nameRegex.hasMatch(v)) {
      return '$label solo puede contener letras y espacios.';
    }
    return null;
  }

  static String? requiredText(
    String? value,
    String label, {
    int maxLength = 100,
  }) {
    final v = (value ?? '').trim();
    if (v.isEmpty) return '$label es obligatorio.';
    if (v.length > maxLength) {
      return '$label debe tener máximo $maxLength caracteres.';
    }
    return null;
  }

  static String? optionalText(
    String? value,
    String label, {
    int maxLength = 20,
  }) {
    final v = (value ?? '').trim();
    if (v.isEmpty) return null;
    if (v.length > maxLength) {
      return '$label debe tener máximo $maxLength caracteres.';
    }
    return null;
  }

  static String? paymentReference(String? value, {String? tipoReferencia}) {
    final v = (value ?? '').trim();
    if (v.length < 4 || v.length > 50) {
      return 'Ingresa una referencia válida (4 a 50 caracteres).';
    }
    if (_controlCharsRegex.hasMatch(v)) {
      return 'La referencia contiene caracteres no permitidos.';
    }
    final isPhone = RegExp(r'tel|cel|móvil|movil|recarga', caseSensitive: false)
        .hasMatch(tipoReferencia ?? '');
    if (isPhone && !RegExp(r'^\d{10}$').hasMatch(v)) {
      return 'Para recargas ingresa exactamente 10 dígitos telefónicos.';
    }
    return null;
  }

  static String? amountRange(String? value) {
    final parsed = double.tryParse((value ?? '').trim());
    if (parsed == null || !parsed.isFinite || parsed < 1 || parsed > 50000) {
      return 'El monto debe estar entre \$1.00 y \$50,000.00 MXN.';
    }
    return null;
  }
}
