import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';
import 'package:qr_flutter/qr_flutter.dart';
import '../models/models.dart';
import '../providers/auth_provider.dart';
import '../services/api_client.dart';
import '../theme/app_theme.dart';
import '../utils/formatters.dart';
import '../utils/validators.dart';
import '../widgets/otp_input_field.dart';
import '../widgets/status_badge.dart';
import 'admin_screen.dart';

class AccountHubScreen extends StatefulWidget {
  const AccountHubScreen({super.key});

  @override
  State<AccountHubScreen> createState() => _AccountHubScreenState();
}

class _AccountHubScreenState extends State<AccountHubScreen> {
  final _newPwCtrl = TextEditingController();
  final _confirmPwCtrl = TextEditingController();
  final _totpConfirmCtrl = TextEditingController();

  bool _showAccountNumbers = false;
  bool _loadingInfo = true;
  bool _savingPw = false;
  bool _configuringTotp = false;
  bool _confirmingTotp = false;

  SesionActivaResponse? _sesion;
  UsuarioResponse? _perfil;
  TotpSetupResponse? _totpSetup;

  @override
  void initState() {
    super.initState();
    _loadAll();
  }

  @override
  void dispose() {
    _newPwCtrl.dispose();
    _confirmPwCtrl.dispose();
    _totpConfirmCtrl.dispose();
    super.dispose();
  }

  Future<void> _loadAll() async {
    setState(() => _loadingInfo = true);
    final auth = context.read<AuthProvider>();
    try {
      await auth.refreshCuentas();
      final results = await Future.wait<dynamic>([
        auth.api.sesionActual(),
        auth.api.consultarPerfil(),
      ]);
      if (mounted) {
        setState(() {
          _sesion = results[0] as SesionActivaResponse;
          _perfil = results[1] as UsuarioResponse;
        });
      }
    } catch (_) {
    } finally {
      if (mounted) setState(() => _loadingInfo = false);
    }
  }

  Future<void> _startTotpReconfig() async {
    setState(() => _configuringTotp = true);
    final auth = context.read<AuthProvider>();
    try {
      final setup = await auth.api.configurarTotp();
      if (mounted) {
        setState(() {
          _totpSetup = setup;
          _totpConfirmCtrl.clear();
        });
      }
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text(e.message)));
      }
    } finally {
      if (mounted) setState(() => _configuringTotp = false);
    }
  }

  Future<void> _confirmTotp() async {
    if (_totpConfirmCtrl.text.trim().length != 6) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Ingresa los 6 dígitos de Google Authenticator.'),
        ),
      );
      return;
    }
    setState(() => _confirmingTotp = true);
    final auth = context.read<AuthProvider>();
    try {
      await auth.api.confirmarTotp(_totpConfirmCtrl.text);
      if (mounted) {
        setState(() {
          _totpSetup = null;
          _totpConfirmCtrl.clear();
        });
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(
            content: Text('Google Authenticator confirmado exitosamente.'),
          ),
        );
      }
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text(e.message)));
      }
    } finally {
      if (mounted) setState(() => _confirmingTotp = false);
    }
  }

  Future<void> _changePassword() async {
    final err = AppValidators.strongPassword(_newPwCtrl.text);
    if (err != null) {
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(err)));
      return;
    }
    if (_newPwCtrl.text != _confirmPwCtrl.text) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Las contraseñas no coinciden.')),
      );
      return;
    }
    final perfil = _perfil;
    if (perfil == null) return;

    setState(() => _savingPw = true);
    final auth = context.read<AuthProvider>();
    try {
      await auth.api.actualizarUsuario(
        correo: perfil.correo,
        password: _newPwCtrl.text,
      );
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text(
            'Contraseña actualizada. Por seguridad se cerrará tu sesión.',
          ),
        ),
      );
      await auth.logout(motivo: 'Cambio de contraseña desde Flutter');
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text(e.message)));
      }
    } finally {
      if (mounted) setState(() => _savingPw = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthProvider>();
    final isAdmin = auth.session?.isAdmin == true;

    return RefreshIndicator(
      onRefresh: _loadAll,
      child: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          if (isAdmin) ...[
            Card(
              color: AppColors.primary.withValues(alpha: 0.08),
              child: ListTile(
                leading: const Icon(Icons.admin_panel_settings,
                    color: AppColors.primary),
                title: const Text(
                  'Panel de Administración',
                  style: TextStyle(fontWeight: FontWeight.w800),
                ),
                subtitle: const Text(
                  'Conciliación manual, usuarios y cuentas (ROLE_ADMIN)',
                ),
                trailing: const Icon(Icons.chevron_right),
                onTap: () => Navigator.push(
                  context,
                  MaterialPageRoute(builder: (_) => const AdminScreen()),
                ),
              ),
            ),
            const SizedBox(height: 14),
          ],

          // Mis Cuentas
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      const Text(
                        'Mis Cuentas Bancarias',
                        style: TextStyle(
                          fontWeight: FontWeight.w800,
                          fontSize: 16,
                        ),
                      ),
                      TextButton.icon(
                        onPressed: () => setState(
                          () => _showAccountNumbers = !_showAccountNumbers,
                        ),
                        icon: Icon(
                          _showAccountNumbers
                              ? Icons.visibility_off_outlined
                              : Icons.visibility_outlined,
                          size: 16,
                        ),
                        label: Text(_showAccountNumbers ? 'Ocultar' : 'Ver'),
                      ),
                    ],
                  ),
                  if (auth.cuentas.isEmpty)
                    const Text('No hay cuentas vinculadas.')
                  else
                    ...auth.cuentas.map(
                      (c) => Padding(
                        padding: const EdgeInsets.only(top: 10),
                        child: Row(
                          mainAxisAlignment: MainAxisAlignment.spaceBetween,
                          children: [
                            Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  _showAccountNumbers
                                      ? c.numeroCuenta
                                      : AppFormatters.maskAccount(
                                          c.numeroCuenta),
                                  style: const TextStyle(
                                    fontFamily: 'monospace',
                                    fontWeight: FontWeight.w700,
                                  ),
                                ),
                                const SizedBox(height: 4),
                                StatusBadge(status: c.estatus),
                              ],
                            ),
                            Text(
                              AppFormatters.currency(c.saldo),
                              style: const TextStyle(
                                fontWeight: FontWeight.w800,
                                fontSize: 16,
                                color: AppColors.success,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 14),

          // Sesión Única Activa
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const Row(
                    children: [
                      Icon(Icons.devices_rounded, color: AppColors.primary),
                      SizedBox(width: 8),
                      Text(
                        'Sesión Única Activa',
                        style: TextStyle(
                          fontWeight: FontWeight.w800,
                          fontSize: 16,
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 10),
                  if (_loadingInfo)
                    const Center(child: CircularProgressIndicator())
                  else if (_sesion != null) ...[
                    _kv('Correo', _sesion!.correo),
                    _kv('Plataforma', _sesion!.plataforma),
                    _kv('Rol', _sesion!.rol),
                    _kv('Inicio', AppFormatters.dateTime(_sesion!.fechaInicio)),
                    _kv('Expira',
                        AppFormatters.dateTime(_sesion!.fechaExpiracion)),
                  ],
                  const SizedBox(height: 10),
                  SizedBox(
                    width: double.infinity,
                    child: OutlinedButton.icon(
                      onPressed: () => auth.logout(),
                      icon: const Icon(Icons.logout_rounded),
                      label: const Text('Cerrar sesión en este dispositivo'),
                    ),
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 14),

          // Seguridad Google Authenticator 2FA
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  const Row(
                    children: [
                      Icon(Icons.verified_user_outlined,
                          color: AppColors.primary),
                      SizedBox(width: 8),
                      Text(
                        'Google Authenticator (2FA)',
                        style: TextStyle(
                          fontWeight: FontWeight.w800,
                          fontSize: 16,
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 8),
                  const Text(
                    'Puedes reconfigurar tu llave TOTP y generar nuevos códigos de recuperación.',
                    style: TextStyle(fontSize: 13),
                  ),
                  const SizedBox(height: 10),
                  OutlinedButton.icon(
                    onPressed: _configuringTotp ? null : _startTotpReconfig,
                    icon: const Icon(Icons.qr_code_2),
                    label: Text(
                      _configuringTotp
                          ? 'Generando QR...'
                          : 'Reconfigurar Google Authenticator',
                    ),
                  ),
                  if (_totpSetup != null) ...[
                    const SizedBox(height: 14),
                    if (_totpSetup!.otpauthUri.isNotEmpty)
                      Center(
                        child: Container(
                          padding: const EdgeInsets.all(10),
                          decoration: BoxDecoration(
                            color: Colors.white,
                            borderRadius: BorderRadius.circular(12),
                          ),
                          child: QrImageView(
                            data: _totpSetup!.otpauthUri,
                            size: 180,
                            backgroundColor: Colors.white,
                          ),
                        ),
                      ),
                    if (_totpSetup!.secretoManual.isNotEmpty) ...[
                      const SizedBox(height: 8),
                      Row(
                        mainAxisAlignment: MainAxisAlignment.center,
                        children: [
                          Flexible(
                            child: SelectableText(
                              _totpSetup!.secretoManual,
                              style: const TextStyle(
                                fontFamily: 'monospace',
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ),
                          IconButton(
                            onPressed: () {
                              Clipboard.setData(
                                ClipboardData(text: _totpSetup!.secretoManual),
                              );
                              ScaffoldMessenger.of(context).showSnackBar(
                                const SnackBar(content: Text('Clave copiada.')),
                              );
                            },
                            icon: const Icon(Icons.copy, size: 18),
                          ),
                        ],
                      ),
                    ],
                    if (!_totpSetup!.totpConfigurado) ...[
                      const SizedBox(height: 10),
                      OtpInputField(
                        controller: _totpConfirmCtrl,
                        enabled: !_confirmingTotp,
                        label: 'Confirma con un código de 6 dígitos:',
                      ),
                      const SizedBox(height: 10),
                      FilledButton(
                        onPressed: _confirmingTotp ? null : _confirmTotp,
                        child: Text(
                          _confirmingTotp
                              ? 'Confirmando...'
                              : 'Confirmar vinculación TOTP',
                        ),
                      ),
                    ],
                    if (_totpSetup!.codigosRecuperacion.isNotEmpty) ...[
                      const SizedBox(height: 10),
                      const Text(
                        'Códigos de recuperación:',
                        style: TextStyle(fontWeight: FontWeight.w700),
                      ),
                      const SizedBox(height: 6),
                      Wrap(
                        spacing: 6,
                        runSpacing: 6,
                        children: _totpSetup!.codigosRecuperacion
                            .map((c) => Chip(label: Text(c)))
                            .toList(),
                      ),
                    ],
                  ],
                ],
              ),
            ),
          ),
          const SizedBox(height: 14),

          // Mi Perfil & Contraseña
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  const Row(
                    children: [
                      Icon(Icons.person_outline, color: AppColors.primary),
                      SizedBox(width: 8),
                      Text(
                        'Mi Perfil y Contraseña',
                        style: TextStyle(
                          fontWeight: FontWeight.w800,
                          fontSize: 16,
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 10),
                  if (_perfil != null) ...[
                    _kv('Titular',
                        _perfil!.clienteNombreCompleto ?? _perfil!.correo),
                    _kv('Correo', _perfil!.correo),
                    _kv('Rol', _perfil!.rol),
                  ],
                  const Divider(height: 24),
                  TextField(
                    controller: _newPwCtrl,
                    obscureText: true,
                    decoration: const InputDecoration(
                      labelText: 'Nueva contraseña segura',
                      helperText: 'Mín. 8 chars: mayús, minús, número y símbolo',
                    ),
                  ),
                  const SizedBox(height: 10),
                  TextField(
                    controller: _confirmPwCtrl,
                    obscureText: true,
                    decoration: const InputDecoration(
                      labelText: 'Confirmar nueva contraseña',
                    ),
                  ),
                  const SizedBox(height: 12),
                  FilledButton(
                    onPressed: _savingPw ? null : _changePassword,
                    child: Text(
                      _savingPw
                          ? 'Actualizando...'
                          : 'Actualizar contraseña',
                    ),
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 24),
        ],
      ),
    );
  }

  Widget _kv(String k, String v) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 3),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Text(k, style: const TextStyle(color: Colors.grey)),
          const SizedBox(width: 10),
          Flexible(
            child: Text(
              v,
              textAlign: TextAlign.end,
              style: const TextStyle(fontWeight: FontWeight.w600),
            ),
          ),
        ],
      ),
    );
  }
}
