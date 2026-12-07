import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';
import 'package:qr_flutter/qr_flutter.dart';
import '../config/api_config.dart';
import '../models/models.dart';
import '../providers/auth_provider.dart';
import '../providers/theme_provider.dart';
import '../services/api_client.dart';
import '../theme/app_theme.dart';
import '../utils/validators.dart';
import '../widgets/otp_input_field.dart';
import '../widgets/register_form.dart';

enum _LoginStep { credentials, totp, recovery }

class LoginScreen extends StatefulWidget {
  const LoginScreen({super.key});

  @override
  State<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends State<LoginScreen> {
  final _correoCtrl = TextEditingController();
  final _passwordCtrl = TextEditingController();
  final _otpCtrl = TextEditingController();
  final _recoveryCtrl = TextEditingController();

  _LoginStep _step = _LoginStep.credentials;
  String _metodo2fa = 'EMAIL_OTP';
  bool _showRegisterTab = false;
  bool _obscurePassword = true;
  bool _isSubmitting = false;
  String? _errorMsg;
  String? _conflictMsg;
  AuthResponse? _desafio;

  @override
  void dispose() {
    _correoCtrl.dispose();
    _passwordCtrl.dispose();
    _otpCtrl.dispose();
    _recoveryCtrl.dispose();
    super.dispose();
  }

  Future<void> _submitCredentials({bool forzarCierre = false}) async {
    final emailErr = AppValidators.email(_correoCtrl.text);
    if (emailErr != null) {
      setState(() => _errorMsg = emailErr);
      return;
    }
    if (_passwordCtrl.text.isEmpty) {
      setState(() => _errorMsg = 'Ingresa tu contraseña.');
      return;
    }

    setState(() {
      _isSubmitting = true;
      _errorMsg = null;
      _conflictMsg = null;
    });

    final auth = context.read<AuthProvider>();
    auth.clearSessionAlert();

    try {
      final resp = await auth.api.login(
        correo: _correoCtrl.text,
        password: _passwordCtrl.text,
        metodo2fa: _metodo2fa,
        forzarCierreSesionPrevia: forzarCierre,
      );

      if (!mounted) return;
      if (resp.requiere2FA && resp.desafio2FAId != null) {
        setState(() {
          _desafio = resp;
          _otpCtrl.clear();
          _step = _LoginStep.totp;
        });
      } else if (resp.token != null) {
        await auth.establishSession(resp);
      } else {
        setState(() => _errorMsg = 'Respuesta inesperada del servidor.');
      }
    } on ApiException catch (e) {
      if (!mounted) return;
      if (e.status == 409) {
        setState(() => _conflictMsg = e.message);
      } else {
        setState(() => _errorMsg = e.message);
      }
    } catch (_) {
      if (!mounted) return;
      setState(() => _errorMsg = 'No fue posible iniciar sesión en este momento.');
    } finally {
      if (mounted) setState(() => _isSubmitting = false);
    }
  }

  Future<void> _submitTotp() async {
    final desafio = _desafio;
    if (desafio == null || desafio.desafio2FAId == null) return;
    final code = _otpCtrl.text.trim();
    if (code.length != 6) {
      setState(() => _errorMsg = 'Ingresa los 6 dígitos de Google Authenticator.');
      return;
    }

    setState(() {
      _isSubmitting = true;
      _errorMsg = null;
    });

    final auth = context.read<AuthProvider>();
    try {
      final resp = await auth.api.verificar2FA(
        desafio2FAId: desafio.desafio2FAId!,
        codigo: code,
      );
      await auth.establishSession(resp);
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _errorMsg = e.message);
    } catch (_) {
      if (!mounted) return;
      setState(() => _errorMsg = 'Error al validar el código de 6 dígitos.');
    } finally {
      if (mounted) setState(() => _isSubmitting = false);
    }
  }

  Future<void> _submitRecovery({bool forzarCierre = false}) async {
    final emailErr = AppValidators.email(_correoCtrl.text);
    if (emailErr != null) {
      setState(() => _errorMsg = emailErr);
      return;
    }
    if (_passwordCtrl.text.isEmpty || _recoveryCtrl.text.trim().isEmpty) {
      setState(
        () => _errorMsg = 'Ingresa tu contraseña y un código de recuperación.',
      );
      return;
    }

    setState(() {
      _isSubmitting = true;
      _errorMsg = null;
      _conflictMsg = null;
    });

    final auth = context.read<AuthProvider>();
    try {
      final resp = await auth.api.recuperar2FA(
        correo: _correoCtrl.text,
        password: _passwordCtrl.text,
        codigoRecuperacion: _recoveryCtrl.text,
        forzarCierreSesionPrevia: forzarCierre,
      );
      await auth.establishSession(resp);
    } on ApiException catch (e) {
      if (!mounted) return;
      if (e.status == 409) {
        setState(() => _conflictMsg = e.message);
      } else {
        setState(() => _errorMsg = e.message);
      }
    } finally {
      if (mounted) setState(() => _isSubmitting = false);
    }
  }

  Future<void> _openServerSettings() async {
    final ctrl = TextEditingController(text: ApiConfig.baseUrl);
    final auth = context.read<AuthProvider>();
    bool probando = false;
    bool? conexionOk;
    String? estadoTexto;

    final saved = await showDialog<String>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setDialogState) => AlertDialog(
          title: const Text('Servidor API Backend'),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                const Text(
                  'Conecta primero con tu computadora antes de subir a Render:',
                  style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600),
                ),
                const SizedBox(height: 8),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    ActionChip(
                      label: const Text('Emulador (10.0.2.2)'),
                      onPressed: () => setDialogState(() {
                        ctrl.text = 'http://10.0.2.2:8080';
                        conexionOk = null;
                        estadoTexto = null;
                      }),
                    ),
                    ActionChip(
                      label: const Text('USB (adb reverse)'),
                      onPressed: () => setDialogState(() {
                        ctrl.text = 'http://127.0.0.1:8080';
                        conexionOk = null;
                        estadoTexto = null;
                      }),
                    ),
                    ActionChip(
                      label: const Text('Wi-Fi PC (8080)'),
                      onPressed: () => setDialogState(() {
                        ctrl.text = 'http://192.168.1.10:8080';
                        conexionOk = null;
                        estadoTexto = null;
                      }),
                    ),
                  ],
                ),
                const SizedBox(height: 12),
                TextField(
                  controller: ctrl,
                  decoration: const InputDecoration(
                    labelText: 'URL base del backend',
                    hintText: 'http://192.168.1.X:8080',
                  ),
                  keyboardType: TextInputType.url,
                ),
                const SizedBox(height: 10),
                OutlinedButton.icon(
                  onPressed: probando
                      ? null
                      : () async {
                          setDialogState(() {
                            probando = true;
                            conexionOk = null;
                            estadoTexto = 'Probando conexión...';
                          });
                          final ok = await auth.api.probarConexion(ctrl.text);
                          if (!ctx.mounted) return;
                          setDialogState(() {
                            probando = false;
                            conexionOk = ok;
                            estadoTexto = ok
                                ? 'Conectado correctamente al backend.'
                                : 'Sin respuesta. Revisa IP de tu PC, misma red Wi-Fi o firewall en puerto 8080.';
                          });
                        },
                  icon: probando
                      ? const SizedBox(
                          width: 14,
                          height: 14,
                          child: CircularProgressIndicator(strokeWidth: 2),
                        )
                      : const Icon(Icons.wifi_tethering, size: 17),
                  label: const Text('Probar conexión'),
                ),
                if (estadoTexto != null) ...[
                  const SizedBox(height: 8),
                  Text(
                    estadoTexto!,
                    style: TextStyle(
                      fontSize: 12,
                      fontWeight: FontWeight.w600,
                      color: conexionOk == true
                          ? AppColors.success
                          : (conexionOk == false ? AppColors.danger : null),
                    ),
                  ),
                ],
              ],
            ),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(ctx, ''),
              child: const Text('Restaurar defecto'),
            ),
            TextButton(
              onPressed: () => Navigator.pop(ctx),
              child: const Text('Cancelar'),
            ),
            FilledButton(
              onPressed: () => Navigator.pop(ctx, ctrl.text.trim()),
              child: const Text('Guardar'),
            ),
          ],
        ),
      ),
    );
    ctrl.dispose();
    if (saved != null && mounted) {
      await auth.updateCustomApiUrl(saved);
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('Servidor configurado: ${ApiConfig.baseUrl}')),
        );
      }
    }
  }

  void _handleRegistered(String correoRegistrado) {
    setState(() {
      _correoCtrl.text = correoRegistrado;
      _showRegisterTab = false;
      _step = _LoginStep.credentials;
      _errorMsg = null;
      _conflictMsg = null;
    });
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(
          'Usuario $correoRegistrado creado (\$1,000.00 MXN iniciales). Ya puedes iniciar sesión.',
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthProvider>();
    final themeProvider = context.watch<ThemeProvider>();
    final maxCardWidth = _showRegisterTab ? 560.0 : 460.0;

    return Scaffold(
      body: SingleChildScrollView(
        child: Column(
          children: [
            Container(
              width: double.infinity,
              decoration: const BoxDecoration(
                gradient: LinearGradient(
                  colors: [
                    Color(0xFF0B1633),
                    Color(0xFF1D4ED8),
                    Color(0xFF4338CA),
                  ],
                  begin: Alignment.topLeft,
                  end: Alignment.bottomRight,
                ),
                borderRadius: BorderRadius.vertical(
                  bottom: Radius.circular(32),
                ),
              ),
              child: SafeArea(
                bottom: false,
                child: Padding(
                  padding: const EdgeInsets.fromLTRB(16, 10, 16, 56),
                  child: Column(
                    children: [
                      Row(
                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                        children: [
                          _FrostedIconButton(
                            tooltip: 'Configurar servidor API',
                            icon: Icons.dns_outlined,
                            onPressed: _openServerSettings,
                          ),
                          Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 12,
                              vertical: 5,
                            ),
                            decoration: BoxDecoration(
                              color: Colors.white.withValues(alpha: 0.14),
                              borderRadius: BorderRadius.circular(999),
                              border: Border.all(
                                color: Colors.white.withValues(alpha: 0.24),
                              ),
                            ),
                            child: const Text(
                              'SESIÓN ÚNICA · 2FA',
                              style: TextStyle(
                                color: Colors.white,
                                fontSize: 11,
                                fontWeight: FontWeight.w700,
                                letterSpacing: 0.6,
                              ),
                            ),
                          ),
                          _FrostedIconButton(
                            tooltip: themeProvider.isDark
                                ? 'Modo claro'
                                : 'Modo oscuro',
                            icon: themeProvider.isDark
                                ? Icons.light_mode_outlined
                                : Icons.dark_mode_outlined,
                            onPressed: themeProvider.toggle,
                          ),
                        ],
                      ),
                      const SizedBox(height: 16),
                      Container(
                        width: 58,
                        height: 58,
                        decoration: BoxDecoration(
                          color: Colors.white.withValues(alpha: 0.18),
                          borderRadius: BorderRadius.circular(18),
                          border: Border.all(
                            color: Colors.white.withValues(alpha: 0.35),
                          ),
                          boxShadow: const [
                            BoxShadow(
                              color: Color(0x33000000),
                              blurRadius: 16,
                              offset: Offset(0, 6),
                            ),
                          ],
                        ),
                        alignment: Alignment.center,
                        child: const Text(
                          'GP',
                          style: TextStyle(
                            color: Colors.white,
                            fontWeight: FontWeight.w900,
                            fontSize: 21,
                          ),
                        ),
                      ),
                      const SizedBox(height: 12),
                      const Text(
                        'GestoPago Digital',
                        textAlign: TextAlign.center,
                        style: TextStyle(
                          color: Colors.white,
                          fontSize: 24,
                          fontWeight: FontWeight.w800,
                          letterSpacing: -0.3,
                        ),
                      ),
                      const SizedBox(height: 4),
                      Text(
                        'Pagos, recargas oficiales y tickets digitales en un solo lugar',
                        textAlign: TextAlign.center,
                        style: TextStyle(
                          color: Colors.white.withValues(alpha: 0.85),
                          fontSize: 12.5,
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
            Transform.translate(
              offset: const Offset(0, -34),
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: ConstrainedBox(
                  constraints: BoxConstraints(maxWidth: maxCardWidth),
                  child: Card(
                    elevation: 6,
                    shadowColor: const Color(0x220F172A),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(24),
                      side: BorderSide(
                        color: Theme.of(context).dividerColor.withValues(alpha: 0.6),
                      ),
                    ),
                    child: Padding(
                      padding: const EdgeInsets.all(22),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          if (_step == _LoginStep.credentials) ...[
                            Container(
                              padding: const EdgeInsets.all(4),
                              decoration: BoxDecoration(
                                color: Theme.of(context)
                                    .colorScheme
                                    .surfaceContainerHighest
                                    .withValues(alpha: 0.55),
                                borderRadius: BorderRadius.circular(14),
                              ),
                              child: Row(
                                children: [
                                  Expanded(
                                    child: _AuthTabChip(
                                      key: const Key('auth_tab_login'),
                                      label: 'Iniciar sesión',
                                      icon: Icons.login_rounded,
                                      selected: !_showRegisterTab,
                                      onTap: _isSubmitting
                                          ? null
                                          : () => setState(() {
                                                _showRegisterTab = false;
                                                _errorMsg = null;
                                                _conflictMsg = null;
                                              }),
                                    ),
                                  ),
                                  const SizedBox(width: 4),
                                  Expanded(
                                    child: _AuthTabChip(
                                      key: const Key('auth_tab_register'),
                                      label: 'Crear cuenta',
                                      icon: Icons.person_add_alt_1,
                                      selected: _showRegisterTab,
                                      onTap: _isSubmitting
                                          ? null
                                          : () => setState(() {
                                                _showRegisterTab = true;
                                                _errorMsg = null;
                                                _conflictMsg = null;
                                              }),
                                    ),
                                  ),
                                ],
                              ),
                            ),
                            const SizedBox(height: 18),
                          ],
                          if (auth.sessionAlert != null) ...[
                            _AlertBanner(
                              color: AppColors.warning,
                              icon: Icons.warning_amber_rounded,
                              text: auth.sessionAlert!,
                            ),
                            const SizedBox(height: 12),
                          ],
                          if (_errorMsg != null) ...[
                            _AlertBanner(
                              color: AppColors.danger,
                              icon: Icons.error_outline,
                              text: _errorMsg!,
                            ),
                            const SizedBox(height: 12),
                          ],
                          if (_conflictMsg != null) ...[
                            Container(
                              padding: const EdgeInsets.all(14),
                              decoration: BoxDecoration(
                                color: AppColors.warning.withValues(alpha: 0.12),
                                borderRadius: BorderRadius.circular(12),
                                border: Border.all(
                                  color: AppColors.warning.withValues(alpha: 0.5),
                                ),
                              ),
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.stretch,
                                children: [
                                  const Row(
                                    children: [
                                      Icon(
                                        Icons.devices_other,
                                        color: AppColors.warning,
                                        size: 20,
                                      ),
                                      SizedBox(width: 8),
                                      Expanded(
                                        child: Text(
                                          'Sesión activa en otra plataforma',
                                          style: TextStyle(
                                            fontWeight: FontWeight.w700,
                                            color: AppColors.warning,
                                          ),
                                        ),
                                      ),
                                    ],
                                  ),
                                  const SizedBox(height: 6),
                                  Text(_conflictMsg!),
                                  const SizedBox(height: 10),
                                  FilledButton.icon(
                                    key: const Key('force_close_session_btn'),
                                    style: FilledButton.styleFrom(
                                      backgroundColor: const Color(0xFFD97706),
                                    ),
                                    onPressed: _isSubmitting
                                        ? null
                                        : () => _step == _LoginStep.recovery
                                            ? _submitRecovery(forzarCierre: true)
                                            : _submitCredentials(forzarCierre: true),
                                    icon: const Icon(Icons.logout_rounded),
                                    label: const Text(
                                      'Cerrar sesión anterior y continuar',
                                    ),
                                  ),
                                ],
                              ),
                            ),
                            const SizedBox(height: 14),
                          ],
                          if (_showRegisterTab && _step == _LoginStep.credentials)
                            RegisterForm(
                              embedded: true,
                              onRegistered: _handleRegistered,
                            )
                          else ...[
                            if (_step == _LoginStep.credentials) _buildCredentials(),
                            if (_step == _LoginStep.totp) _buildTotpStep(),
                            if (_step == _LoginStep.recovery) _buildRecoveryStep(),
                          ],
                        ],
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildCredentials() {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        TextField(
          key: const Key('login_email_field'),
          controller: _correoCtrl,
          keyboardType: TextInputType.emailAddress,
          textInputAction: TextInputAction.next,
          decoration: const InputDecoration(
            labelText: 'Correo electrónico',
            prefixIcon: Icon(Icons.mail_outline),
            hintText: 'usuario@empresa.com',
          ),
        ),
        const SizedBox(height: 12),
        TextField(
          key: const Key('login_password_field'),
          controller: _passwordCtrl,
          obscureText: _obscurePassword,
          textInputAction: TextInputAction.done,
          onSubmitted: (_) => _submitCredentials(),
          decoration: InputDecoration(
            labelText: 'Contraseña',
            prefixIcon: const Icon(Icons.lock_outline),
            suffixIcon: IconButton(
              onPressed: () =>
                  setState(() => _obscurePassword = !_obscurePassword),
              icon: Icon(
                _obscurePassword
                    ? Icons.visibility_outlined
                    : Icons.visibility_off_outlined,
              ),
            ),
          ),
        ),
        const SizedBox(height: 12),
        Text(
          'Método de verificación (6 dígitos)',
          style: Theme.of(context).textTheme.bodySmall?.copyWith(
                fontWeight: FontWeight.w600,
              ),
        ),
        const SizedBox(height: 6),
        SegmentedButton<String>(
          segments: const [
            ButtonSegment<String>(
              value: 'EMAIL_OTP',
              label: Text('Correo (OTP)'),
              icon: Icon(Icons.mark_email_read_outlined, size: 16),
            ),
            ButtonSegment<String>(
              value: 'TOTP',
              label: Text('Authenticator'),
              icon: Icon(Icons.qr_code_2, size: 16),
            ),
          ],
          selected: {_metodo2fa},
          onSelectionChanged: _isSubmitting
              ? null
              : (selection) => setState(() => _metodo2fa = selection.first),
        ),
        const SizedBox(height: 16),
        FilledButton(
          key: const Key('login_submit_btn'),
          onPressed: _isSubmitting ? null : () => _submitCredentials(),
          child: _isSubmitting
              ? const SizedBox(
                  height: 20,
                  width: 20,
                  child: CircularProgressIndicator(
                    strokeWidth: 2,
                    color: Colors.white,
                  ),
                )
              : const Text('Iniciar sesión'),
        ),
        const SizedBox(height: 10),
        Wrap(
          alignment: WrapAlignment.spaceBetween,
          crossAxisAlignment: WrapCrossAlignment.center,
          spacing: 8,
          runSpacing: 4,
          children: [
            TextButton(
              onPressed: _isSubmitting
                  ? null
                  : () => setState(() {
                        _errorMsg = null;
                        _conflictMsg = null;
                        _step = _LoginStep.recovery;
                      }),
              child: const Text('Usar código de respaldo 2FA'),
            ),
            TextButton.icon(
              key: const Key('login_register_btn'),
              onPressed: _isSubmitting
                  ? null
                  : () => setState(() {
                        _errorMsg = null;
                        _conflictMsg = null;
                        _showRegisterTab = true;
                      }),
              icon: const Icon(Icons.person_add_alt_1, size: 17),
              label: const Text('Crear cuenta nueva'),
            ),
          ],
        ),
      ],
    );
  }

  Widget _buildTotpStep() {
    final desafio = _desafio;
    final isEmailOtp =
        (desafio?.metodo2FA ?? _metodo2fa).toUpperCase() == 'EMAIL_OTP';

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Container(
          padding: const EdgeInsets.all(10),
          decoration: BoxDecoration(
            color: AppColors.primary.withValues(alpha: 0.1),
            borderRadius: BorderRadius.circular(10),
          ),
          child: Row(
            children: [
              Icon(
                isEmailOtp
                    ? Icons.mark_email_read_outlined
                    : Icons.verified_user_outlined,
                color: AppColors.primary,
              ),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  isEmailOtp
                      ? 'Código OTP de 6 dígitos enviado a tu correo'
                      : 'Verificación en dos pasos con Google Authenticator',
                  style: const TextStyle(
                    fontWeight: FontWeight.w700,
                    color: AppColors.primary,
                    fontSize: 13,
                  ),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 14),
        if (isEmailOtp) ...[
          Container(
            padding: const EdgeInsets.all(14),
            decoration: BoxDecoration(
              borderRadius: BorderRadius.circular(12),
              border: Border.all(color: Theme.of(context).dividerColor),
            ),
            child: Column(
              children: [
                Text(
                  'Ingresa el código de 6 dígitos que enviamos a ${_correoCtrl.text.trim().toLowerCase()} (vigencia 5 minutos).',
                  textAlign: TextAlign.center,
                  style: const TextStyle(fontSize: 13),
                ),
                if (desafio?.codigoOtpDemo != null &&
                    desafio!.codigoOtpDemo!.isNotEmpty) ...[
                  const SizedBox(height: 10),
                  const Text(
                    'Modo desarrollo sin SMTP — Código OTP:',
                    style: TextStyle(fontSize: 11),
                  ),
                  const SizedBox(height: 4),
                  SelectableText(
                    desafio.codigoOtpDemo!,
                    style: const TextStyle(
                      fontFamily: 'monospace',
                      fontSize: 20,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                ],
                const SizedBox(height: 8),
                TextButton.icon(
                  onPressed:
                      _isSubmitting ? null : () => _submitCredentials(),
                  icon: const Icon(Icons.refresh, size: 16),
                  label: const Text('Reenviar código al correo'),
                ),
              ],
            ),
          ),
          const SizedBox(height: 14),
        ],
        if (!isEmailOtp &&
            desafio?.requiereConfiguracionTotp == true &&
            (desafio?.otpauthUri?.isNotEmpty ?? false)) ...[
          Container(
            padding: const EdgeInsets.all(14),
            decoration: BoxDecoration(
              borderRadius: BorderRadius.circular(12),
              border: Border.all(
                color: Theme.of(context).dividerColor,
              ),
            ),
            child: Column(
              children: [
                const Text(
                  'Escanea este código QR en Google Authenticator:',
                  textAlign: TextAlign.center,
                  style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600),
                ),
                const SizedBox(height: 12),
                Container(
                  padding: const EdgeInsets.all(10),
                  decoration: BoxDecoration(
                    color: Colors.white,
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: QrImageView(
                    data: desafio!.otpauthUri!,
                    size: 180,
                    backgroundColor: Colors.white,
                  ),
                ),
                if (desafio.secretoTotpManual != null) ...[
                  const SizedBox(height: 10),
                  const Text(
                    'Clave manual (Base32):',
                    style: TextStyle(fontSize: 12),
                  ),
                  const SizedBox(height: 4),
                  SelectableText(
                    desafio.secretoTotpManual!,
                    style: const TextStyle(
                      fontFamily: 'monospace',
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  TextButton.icon(
                    onPressed: () {
                      Clipboard.setData(
                        ClipboardData(text: desafio.secretoTotpManual!),
                      );
                      ScaffoldMessenger.of(context).showSnackBar(
                        const SnackBar(content: Text('Clave secreta copiada.')),
                      );
                    },
                    icon: const Icon(Icons.copy, size: 15),
                    label: const Text('Copiar clave'),
                  ),
                ],
                if (desafio.codigosRecuperacion.isNotEmpty) ...[
                  const Divider(),
                  const Text(
                    'Códigos de recuperación (guárdalos en un lugar seguro):',
                    textAlign: TextAlign.center,
                    style: TextStyle(fontSize: 12, fontWeight: FontWeight.w700),
                  ),
                  const SizedBox(height: 8),
                  Wrap(
                    spacing: 8,
                    runSpacing: 6,
                    alignment: WrapAlignment.center,
                    children: desafio.codigosRecuperacion
                        .map(
                          (c) => Chip(
                            label: Text(
                              c,
                              style: const TextStyle(
                                fontFamily: 'monospace',
                                fontSize: 12,
                              ),
                            ),
                          ),
                        )
                        .toList(),
                  ),
                ],
              ],
            ),
          ),
          const SizedBox(height: 14),
        ],
        OtpInputField(
          controller: _otpCtrl,
          enabled: !_isSubmitting,
          label: isEmailOtp
              ? 'Código de 6 dígitos enviado por correo'
              : 'Código de 6 dígitos (Google Authenticator)',
          onSubmitted: (_) => _submitTotp(),
        ),
        const SizedBox(height: 14),
        FilledButton(
          key: const Key('verify_otp_btn'),
          onPressed: _isSubmitting ? null : _submitTotp,
          child: _isSubmitting
              ? const SizedBox(
                  height: 20,
                  width: 20,
                  child: CircularProgressIndicator(
                    strokeWidth: 2,
                    color: Colors.white,
                  ),
                )
              : const Text('Verificar y entrar'),
        ),
        const SizedBox(height: 8),
        TextButton(
          onPressed: _isSubmitting
              ? null
              : () => setState(() {
                    _step = _LoginStep.credentials;
                    _desafio = null;
                    _errorMsg = null;
                  }),
          child: const Text('Volver al inicio de sesión'),
        ),
      ],
    );
  }

  Widget _buildRecoveryStep() {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const Text(
          'Recuperación de acceso 2FA',
          style: TextStyle(fontWeight: FontWeight.w700, fontSize: 15),
        ),
        const SizedBox(height: 6),
        const Text(
          'Ingresa tu correo, tu contraseña y uno de tus códigos de recuperación de un solo uso.',
          style: TextStyle(fontSize: 13),
        ),
        const SizedBox(height: 12),
        TextField(
          controller: _correoCtrl,
          keyboardType: TextInputType.emailAddress,
          decoration: const InputDecoration(
            labelText: 'Correo electrónico',
            prefixIcon: Icon(Icons.mail_outline),
          ),
        ),
        const SizedBox(height: 10),
        TextField(
          controller: _passwordCtrl,
          obscureText: _obscurePassword,
          decoration: const InputDecoration(
            labelText: 'Contraseña',
            prefixIcon: Icon(Icons.lock_outline),
          ),
        ),
        const SizedBox(height: 10),
        TextField(
          controller: _recoveryCtrl,
          decoration: const InputDecoration(
            labelText: 'Código de recuperación (ej. ABCD-1234)',
            prefixIcon: Icon(Icons.vpn_key_outlined),
          ),
        ),
        const SizedBox(height: 14),
        FilledButton(
          onPressed: _isSubmitting ? null : () => _submitRecovery(),
          child: Text(_isSubmitting ? 'Verificando...' : 'Recuperar acceso'),
        ),
        TextButton(
          onPressed: _isSubmitting
              ? null
              : () => setState(() {
                    _step = _LoginStep.credentials;
                    _errorMsg = null;
                    _conflictMsg = null;
                  }),
          child: const Text('Cancelar y volver'),
        ),
      ],
    );
  }
}

class _AlertBanner extends StatelessWidget {
  final Color color;
  final IconData icon;
  final String text;

  const _AlertBanner({
    required this.color,
    required this.icon,
    required this.text,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.12),
        borderRadius: BorderRadius.circular(10),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(icon, color: color, size: 20),
          const SizedBox(width: 8),
          Expanded(
            child: Text(
              text,
              style: TextStyle(
                color: color,
                fontWeight: FontWeight.w600,
                fontSize: 13,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _FrostedIconButton extends StatelessWidget {
  final String tooltip;
  final IconData icon;
  final VoidCallback onPressed;

  const _FrostedIconButton({
    required this.tooltip,
    required this.icon,
    required this.onPressed,
  });

  @override
  Widget build(BuildContext context) {
    return Material(
      color: Colors.white.withValues(alpha: 0.16),
      shape: const CircleBorder(),
      child: IconButton(
        tooltip: tooltip,
        onPressed: onPressed,
        icon: Icon(icon, color: Colors.white, size: 20),
      ),
    );
  }
}

class _AuthTabChip extends StatelessWidget {
  final String label;
  final IconData icon;
  final bool selected;
  final VoidCallback? onTap;

  const _AuthTabChip({
    super.key,
    required this.label,
    required this.icon,
    required this.selected,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final activeBg = theme.cardTheme.color ?? theme.colorScheme.surface;
    final activeFg = theme.colorScheme.primary;
    final mutedFg = theme.textTheme.bodySmall?.color ?? Colors.grey;

    return Material(
      color: selected ? activeBg : Colors.transparent,
      elevation: selected ? 1 : 0,
      shadowColor: const Color(0x18000000),
      borderRadius: BorderRadius.circular(11),
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(11),
        child: Padding(
          padding: const EdgeInsets.symmetric(vertical: 10, horizontal: 8),
          child: Row(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              Icon(icon, size: 17, color: selected ? activeFg : mutedFg),
              const SizedBox(width: 6),
              Flexible(
                child: Text(
                  label,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(
                    fontWeight: FontWeight.w700,
                    fontSize: 13.5,
                    color: selected ? activeFg : mutedFg,
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
