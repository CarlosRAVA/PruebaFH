import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';
import '../providers/auth_provider.dart';
import '../services/api_client.dart';
import '../theme/app_theme.dart';
import '../utils/validators.dart';

class RegisterForm extends StatefulWidget {
  final ValueChanged<String>? onRegistered;
  final bool embedded;

  const RegisterForm({
    super.key,
    this.onRegistered,
    this.embedded = false,
  });

  @override
  State<RegisterForm> createState() => _RegisterFormState();
}

class _RegisterFormState extends State<RegisterForm> {
  final _formKey = GlobalKey<FormState>();

  final _nombre = TextEditingController();
  final _segundoNombre = TextEditingController();
  final _apPaterno = TextEditingController();
  final _apMaterno = TextEditingController();
  final _curp = TextEditingController();
  final _rfc = TextEditingController();
  final _correo = TextEditingController();
  final _telefono = TextEditingController();
  final _telefonoAlt = TextEditingController();
  final _ocupacion = TextEditingController();
  final _empresa = TextEditingController();
  final _ingreso = TextEditingController();
  final _calle = TextEditingController();
  final _numExt = TextEditingController();
  final _numInt = TextEditingController();
  final _colonia = TextEditingController();
  final _municipio = TextEditingController();
  final _cp = TextEditingController();
  final _password = TextEditingController();
  final _confirmPassword = TextEditingController();

  DateTime? _fechaNacimiento;
  String _sexo = 'Hombre';
  String _estadoCivil = 'Soltero';
  int _estadoId = 11;
  bool _obscurePw = true;
  bool _isSubmitting = false;
  String? _errorMsg;
  Map<String, String> _serverFieldErrors = {};

  @override
  void dispose() {
    for (final c in [
      _nombre,
      _segundoNombre,
      _apPaterno,
      _apMaterno,
      _curp,
      _rfc,
      _correo,
      _telefono,
      _telefonoAlt,
      _ocupacion,
      _empresa,
      _ingreso,
      _calle,
      _numExt,
      _numInt,
      _colonia,
      _municipio,
      _cp,
      _password,
      _confirmPassword,
    ]) {
      c.dispose();
    }
    super.dispose();
  }

  Future<void> _pickBirthDate() async {
    final now = DateTime.now();
    final picked = await showDatePicker(
      context: context,
      initialDate: _fechaNacimiento ?? DateTime(now.year - 22, 1, 1),
      firstDate: DateTime(now.year - 110, 1, 1),
      lastDate: now,
    );
    if (picked != null) {
      setState(() => _fechaNacimiento = picked);
    }
  }

  String _formatIsoDate(DateTime d) {
    final m = d.month.toString().padLeft(2, '0');
    final day = d.day.toString().padLeft(2, '0');
    return '${d.year}-$m-$day';
  }

  void _clearFields() {
    for (final c in [
      _nombre,
      _segundoNombre,
      _apPaterno,
      _apMaterno,
      _curp,
      _rfc,
      _correo,
      _telefono,
      _telefonoAlt,
      _ocupacion,
      _empresa,
      _ingreso,
      _calle,
      _numExt,
      _numInt,
      _colonia,
      _municipio,
      _cp,
      _password,
      _confirmPassword,
    ]) {
      c.clear();
    }
    _fechaNacimiento = null;
  }

  Future<void> _submit() async {
    setState(() {
      _errorMsg = null;
      _serverFieldErrors = {};
    });

    final birthErr = AppValidators.adultBirthDate(_fechaNacimiento);
    final validForm = _formKey.currentState?.validate() ?? false;
    if (!validForm || birthErr != null) {
      setState(() {
        _errorMsg = birthErr ?? 'Revisa los campos marcados antes de continuar.';
      });
      return;
    }

    final correoNormalizado = _correo.text.trim().toLowerCase();
    final telAltDigits = _telefonoAlt.text.replaceAll(RegExp(r'\D'), '');

    setState(() => _isSubmitting = true);
    final auth = context.read<AuthProvider>();

    try {
      await auth.api.registrarCliente({
        'nombre': _nombre.text.trim(),
        if (_segundoNombre.text.trim().isNotEmpty)
          'segundoNombre': _segundoNombre.text.trim(),
        'apellidoPaterno': _apPaterno.text.trim(),
        'apellidoMaterno': _apMaterno.text.trim(),
        'fechaNacimiento': _formatIsoDate(_fechaNacimiento!),
        'curp': _curp.text.trim().toUpperCase(),
        'rfc': _rfc.text.trim().toUpperCase(),
        'sexo': _sexo,
        'paisNacionalidadId': 1,
        'estadoCivil': _estadoCivil,
        'correoElectronico': correoNormalizado,
        'telefonoMovil':
            int.parse(_telefono.text.replaceAll(RegExp(r'\D'), '')),
        if (telAltDigits.isNotEmpty)
          'telefonoAlternativo': int.parse(telAltDigits),
        'ocupacion': _ocupacion.text.trim(),
        'empresa': _empresa.text.trim(),
        'ingresoMensual': double.parse(
          double.parse(_ingreso.text.trim()).toStringAsFixed(2),
        ),
        'domicilio': {
          'calle': _calle.text.trim(),
          'numeroExterior': _numExt.text.trim(),
          if (_numInt.text.trim().isNotEmpty)
            'numeroInterior': _numInt.text.trim(),
          'colonia': _colonia.text.trim(),
          'municipio': _municipio.text.trim(),
          'estadoId': _estadoId,
          'codigoPostal': _cp.text.trim(),
        },
        'password': _password.text,
      });

      if (!mounted) return;
      _clearFields();
      setState(() {});
      widget.onRegistered?.call(correoNormalizado);
    } on ApiException catch (e) {
      if (!mounted) return;
      final normalized = <String, String>{};
      e.fieldErrors?.forEach((k, v) {
        final clean = k.startsWith('domicilio.') ? k.substring(10) : k;
        normalized[clean] = v;
      });
      setState(() {
        _errorMsg = e.message;
        _serverFieldErrors = normalized;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() => _errorMsg = 'No fue posible completar el registro.');
    } finally {
      if (mounted) setState(() => _isSubmitting = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final pw = _password.text;
    final checks = [
      ('8+ caracteres', pw.length >= 8),
      ('Mayúscula', RegExp(r'[A-Z]').hasMatch(pw)),
      ('Minúscula', RegExp(r'[a-z]').hasMatch(pw)),
      ('Número', RegExp(r'[0-9]').hasMatch(pw)),
      ('Símbolo (@#\$%^&+=!)', RegExp(r'[@#$%^&+=!]').hasMatch(pw)),
    ];

    return Form(
      key: _formKey,
      autovalidateMode: AutovalidateMode.onUserInteraction,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (_errorMsg != null) ...[
            Container(
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: AppColors.danger.withValues(alpha: 0.12),
                borderRadius: BorderRadius.circular(10),
              ),
              child: Text(
                _errorMsg!,
                style: const TextStyle(
                  color: AppColors.danger,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ),
            const SizedBox(height: 12),
          ],
          if (_serverFieldErrors.isNotEmpty) ...[
            Container(
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: AppColors.warning.withValues(alpha: 0.12),
                borderRadius: BorderRadius.circular(10),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: _serverFieldErrors.entries
                    .map((e) => Text('• ${e.key}: ${e.value}'))
                    .toList(),
              ),
            ),
            const SizedBox(height: 12),
          ],
          _sectionTitle('1. Datos personales'),
          _field(
            _nombre,
            'Nombre *',
            maxLength: 50,
            fieldKey: const Key('reg_nombre_field'),
            validator: (v) => AppValidators.personName(v, 'El nombre'),
          ),
          _field(
            _segundoNombre,
            'Segundo nombre (opcional)',
            maxLength: 50,
            validator: (v) => AppValidators.personName(
              v,
              'El segundo nombre',
              required: false,
            ),
          ),
          _field(
            _apPaterno,
            'Apellido paterno *',
            maxLength: 50,
            validator: (v) => AppValidators.personName(v, 'El apellido paterno'),
          ),
          _field(
            _apMaterno,
            'Apellido materno *',
            maxLength: 50,
            validator: (v) => AppValidators.personName(v, 'El apellido materno'),
          ),
          ListTile(
            key: const Key('reg_birthdate_tile'),
            contentPadding: EdgeInsets.zero,
            title: const Text('Fecha de nacimiento (18+) *'),
            subtitle: Text(
              _fechaNacimiento == null
                  ? 'Toca para seleccionar'
                  : _formatIsoDate(_fechaNacimiento!),
            ),
            trailing: const Icon(Icons.calendar_today_outlined),
            onTap: _pickBirthDate,
          ),
          if (_fechaNacimiento != null &&
              AppValidators.adultBirthDate(_fechaNacimiento) != null)
            Padding(
              padding: const EdgeInsets.only(bottom: 8),
              child: Text(
                AppValidators.adultBirthDate(_fechaNacimiento)!,
                style: const TextStyle(color: AppColors.danger, fontSize: 12),
              ),
            ),
          const SizedBox(height: 8),
          DropdownButtonFormField<String>(
            initialValue: _sexo,
            decoration: const InputDecoration(labelText: 'Sexo *'),
            items: const [
              DropdownMenuItem(value: 'Hombre', child: Text('Hombre')),
              DropdownMenuItem(value: 'Mujer', child: Text('Mujer')),
              DropdownMenuItem(value: 'Otro', child: Text('Otro')),
            ],
            onChanged: (v) => setState(() => _sexo = v ?? 'Hombre'),
          ),
          const SizedBox(height: 10),
          DropdownButtonFormField<String>(
            initialValue: _estadoCivil,
            decoration: const InputDecoration(labelText: 'Estado civil *'),
            items: const [
              DropdownMenuItem(value: 'Soltero', child: Text('Soltero(a)')),
              DropdownMenuItem(value: 'Casado', child: Text('Casado(a)')),
              DropdownMenuItem(
                value: 'Divorciado',
                child: Text('Divorciado(a)'),
              ),
              DropdownMenuItem(value: 'Viudo', child: Text('Viudo(a)')),
            ],
            onChanged: (v) => setState(() => _estadoCivil = v ?? 'Soltero'),
          ),
          const SizedBox(height: 10),
          _field(
            _curp,
            'CURP (18 caracteres) *',
            maxLength: 18,
            fieldKey: const Key('reg_curp_field'),
            textCapitalization: TextCapitalization.characters,
            validator: AppValidators.curp,
          ),
          _field(
            _rfc,
            'RFC con homoclave *',
            maxLength: 13,
            fieldKey: const Key('reg_rfc_field'),
            textCapitalization: TextCapitalization.characters,
            validator: AppValidators.rfc,
          ),
          _field(
            _telefono,
            'Teléfono móvil (10 dígitos) *',
            maxLength: 10,
            fieldKey: const Key('reg_phone_field'),
            keyboardType: TextInputType.phone,
            digitsOnly: true,
            validator: AppValidators.phone10,
          ),
          _field(
            _telefonoAlt,
            'Teléfono alternativo (10 dígitos, opcional)',
            maxLength: 10,
            keyboardType: TextInputType.phone,
            digitsOnly: true,
            validator: (v) => AppValidators.phone10(v, required: false),
          ),
          _sectionTitle('2. Datos laborales y domicilio'),
          _field(
            _ocupacion,
            'Ocupación *',
            maxLength: 100,
            validator: (v) => AppValidators.requiredText(v, 'La ocupación'),
          ),
          _field(
            _empresa,
            'Empresa / Institución *',
            maxLength: 100,
            validator: (v) =>
                AppValidators.requiredText(v, 'La empresa / institución'),
          ),
          _field(
            _ingreso,
            'Ingreso mensual (MXN) *',
            keyboardType: const TextInputType.numberWithOptions(decimal: true),
            validator: (v) {
              final n = double.tryParse((v ?? '').trim());
              if (n == null || !n.isFinite || n <= 0) {
                return 'El ingreso debe ser mayor a cero.';
              }
              return null;
            },
          ),
          _field(
            _calle,
            'Calle *',
            maxLength: 100,
            validator: (v) => AppValidators.requiredText(v, 'La calle'),
          ),
          _field(
            _numExt,
            'Número exterior *',
            maxLength: 20,
            validator: (v) => AppValidators.requiredText(
              v,
              'El número exterior',
              maxLength: 20,
            ),
          ),
          _field(
            _numInt,
            'Número interior (opcional)',
            maxLength: 20,
            validator: (v) =>
                AppValidators.optionalText(v, 'El número interior', maxLength: 20),
          ),
          _field(
            _colonia,
            'Colonia *',
            maxLength: 100,
            validator: (v) => AppValidators.requiredText(v, 'La colonia'),
          ),
          _field(
            _municipio,
            'Municipio *',
            maxLength: 100,
            validator: (v) => AppValidators.requiredText(v, 'El municipio'),
          ),
          DropdownButtonFormField<int>(
            initialValue: _estadoId,
            decoration: const InputDecoration(labelText: 'Estado *'),
            items: kEstadosMexico
                .map(
                  (e) => DropdownMenuItem(
                    value: e.id,
                    child: Text(e.nombre),
                  ),
                )
                .toList(),
            onChanged: (v) => setState(() => _estadoId = v ?? 11),
          ),
          const SizedBox(height: 10),
          _field(
            _cp,
            'Código postal (5 dígitos) *',
            maxLength: 5,
            fieldKey: const Key('reg_cp_field'),
            keyboardType: TextInputType.number,
            digitsOnly: true,
            validator: AppValidators.codigoPostal,
          ),
          _sectionTitle('3. Credenciales de acceso'),
          _field(
            _correo,
            'Correo electrónico *',
            maxLength: 100,
            fieldKey: const Key('reg_email_field'),
            keyboardType: TextInputType.emailAddress,
            validator: AppValidators.email,
          ),
          Padding(
            padding: const EdgeInsets.only(bottom: 10),
            child: TextFormField(
              key: const Key('reg_password_field'),
              controller: _password,
              obscureText: _obscurePw,
              onChanged: (_) => setState(() {}),
              validator: AppValidators.strongPassword,
              decoration: InputDecoration(
                labelText: 'Contraseña segura *',
                helperText: 'Mín. 8 chars: mayús, minús, número y @#\$%^&+=!',
                suffixIcon: IconButton(
                  onPressed: () => setState(() => _obscurePw = !_obscurePw),
                  icon: Icon(
                    _obscurePw
                        ? Icons.visibility_outlined
                        : Icons.visibility_off_outlined,
                  ),
                ),
              ),
            ),
          ),
          Wrap(
            spacing: 6,
            runSpacing: 6,
            children: checks
                .map(
                  (c) => Chip(
                    visualDensity: VisualDensity.compact,
                    label: Text(
                      '${c.$2 ? '✓' : '•'} ${c.$1}',
                      style: TextStyle(
                        fontSize: 11,
                        fontWeight: FontWeight.w600,
                        color: c.$2 ? AppColors.success : null,
                      ),
                    ),
                  ),
                )
                .toList(),
          ),
          const SizedBox(height: 10),
          Padding(
            padding: const EdgeInsets.only(bottom: 16),
            child: TextFormField(
              key: const Key('reg_confirm_pw_field'),
              controller: _confirmPassword,
              obscureText: _obscurePw,
              validator: (v) =>
                  v != _password.text ? 'Las contraseñas no coinciden.' : null,
              decoration: const InputDecoration(
                labelText: 'Confirmar contraseña *',
              ),
            ),
          ),
          FilledButton.icon(
            key: const Key('reg_submit_btn'),
            onPressed: _isSubmitting ? null : _submit,
            icon: const Icon(Icons.person_add_alt_1),
            label: Text(
              _isSubmitting
                  ? 'Registrando usuario...'
                  : 'Registrar nuevo usuario',
            ),
          ),
          if (!widget.embedded) const SizedBox(height: 24),
        ],
      ),
    );
  }

  Widget _sectionTitle(String title) {
    return Padding(
      padding: const EdgeInsets.only(top: 10, bottom: 8),
      child: Text(
        title,
        style: const TextStyle(
          color: AppColors.primary,
          fontWeight: FontWeight.w800,
          fontSize: 15,
        ),
      ),
    );
  }

  Widget _field(
    TextEditingController controller,
    String label, {
    Key? fieldKey,
    int? maxLength,
    TextInputType? keyboardType,
    bool digitsOnly = false,
    TextCapitalization textCapitalization = TextCapitalization.none,
    String? Function(String?)? validator,
  }) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 10),
      child: TextFormField(
        key: fieldKey,
        controller: controller,
        maxLength: maxLength,
        keyboardType: keyboardType,
        textCapitalization: textCapitalization,
        inputFormatters:
            digitsOnly ? [FilteringTextInputFormatter.digitsOnly] : null,
        validator: validator,
        decoration: InputDecoration(
          labelText: label,
          counterText: '',
        ),
      ),
    );
  }
}
