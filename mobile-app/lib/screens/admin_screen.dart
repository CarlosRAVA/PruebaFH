import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../models/models.dart';
import '../providers/auth_provider.dart';
import '../services/api_client.dart';
import '../utils/formatters.dart';
import '../widgets/status_badge.dart';

class AdminScreen extends StatefulWidget {
  const AdminScreen({super.key});

  @override
  State<AdminScreen> createState() => _AdminScreenState();
}

class _AdminScreenState extends State<AdminScreen> {
  final _folioCtrl = TextEditingController();
  final _autCtrl = TextEditingController();
  final _motivoCtrl = TextEditingController();
  String _resultado = 'APROBADA';
  bool _conciliando = false;

  bool _loading = true;
  List<UsuarioResponse> _usuarios = const [];
  List<CuentaResponse> _cuentas = const [];

  @override
  void initState() {
    super.initState();
    _loadAdminData();
  }

  @override
  void dispose() {
    _folioCtrl.dispose();
    _autCtrl.dispose();
    _motivoCtrl.dispose();
    super.dispose();
  }

  Future<void> _loadAdminData() async {
    setState(() => _loading = true);
    final auth = context.read<AuthProvider>();
    try {
      final results = await Future.wait<dynamic>([
        auth.api.buscarUsuarios(),
        auth.api.buscarCuentas(),
      ]);
      if (mounted) {
        setState(() {
          _usuarios = results[0] as List<UsuarioResponse>;
          _cuentas = results[1] as List<CuentaResponse>;
        });
      }
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text(e.message)));
      }
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<bool> _confirmDialog(String title, String body) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(title),
        content: Text(body),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: const Text('Cancelar'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('Confirmar'),
          ),
        ],
      ),
    );
    return ok == true;
  }

  Future<void> _conciliar() async {
    final folio = _folioCtrl.text.trim();
    final motivo = _motivoCtrl.text.trim();
    if (folio.isEmpty || motivo.length < 5) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text(
            'Ingresa folio y motivo de auditoría (mínimo 5 caracteres).',
          ),
        ),
      );
      return;
    }

    final confirmed = await _confirmDialog(
      'Confirmar conciliación',
      '¿Conciliar folio $folio como $_resultado? Esta acción financiera es irreversible.',
    );
    if (!confirmed || !mounted) return;

    setState(() => _conciliando = true);
    final auth = context.read<AuthProvider>();
    try {
      final res = await auth.api.conciliar(
        folio: folio,
        resultadoConfirmado: _resultado,
        numAutorizacion: _autCtrl.text,
        motivo: motivo,
      );
      if (mounted) {
        _folioCtrl.clear();
        _autCtrl.clear();
        _motivoCtrl.clear();
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('Folio ${res.folio} -> ${res.estatus}')),
        );
      }
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text(e.message)));
      }
    } finally {
      if (mounted) setState(() => _conciliando = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthProvider>();
    if (auth.session?.isAdmin != true) {
      return Scaffold(
        appBar: AppBar(title: const Text('Acceso restringido')),
        body: const Center(
          child: Text('Esta vista requiere privilegios ROLE_ADMIN.'),
        ),
      );
    }

    return DefaultTabController(
      length: 3,
      child: Scaffold(
        appBar: AppBar(
          title: const Text('Panel de Administración'),
          actions: [
            IconButton(
              onPressed: _loading ? null : _loadAdminData,
              icon: const Icon(Icons.refresh),
            ),
          ],
          bottom: const TabBar(
            tabs: [
              Tab(text: 'Conciliar'),
              Tab(text: 'Usuarios'),
              Tab(text: 'Cuentas'),
            ],
          ),
        ),
        body: TabBarView(
          children: [
            // Tab 1: Conciliación
            ListView(
              padding: const EdgeInsets.all(16),
              children: [
                Card(
                  child: Padding(
                    padding: const EdgeInsets.all(16),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        const Text(
                          'Conciliar Transacción EN_CONCILIACION',
                          style: TextStyle(
                            fontWeight: FontWeight.w800,
                            fontSize: 16,
                          ),
                        ),
                        const SizedBox(height: 12),
                        TextField(
                          controller: _folioCtrl,
                          decoration: const InputDecoration(
                            labelText: 'Folio de transacción *',
                          ),
                        ),
                        const SizedBox(height: 10),
                        DropdownButtonFormField<String>(
                          initialValue: _resultado,
                          decoration: const InputDecoration(
                            labelText: 'Resultado confirmado *',
                          ),
                          items: const [
                            DropdownMenuItem(
                              value: 'APROBADA',
                              child: Text('APROBADA (confirmar débito)'),
                            ),
                            DropdownMenuItem(
                              value: 'RECHAZADA',
                              child: Text('RECHAZADA (reembolsar saldo)'),
                            ),
                          ],
                          onChanged: (v) =>
                              setState(() => _resultado = v ?? 'APROBADA'),
                        ),
                        const SizedBox(height: 10),
                        TextField(
                          controller: _autCtrl,
                          decoration: const InputDecoration(
                            labelText: 'Número de autorización (opcional)',
                          ),
                        ),
                        const SizedBox(height: 10),
                        TextField(
                          controller: _motivoCtrl,
                          decoration: const InputDecoration(
                            labelText: 'Motivo de auditoría *',
                          ),
                        ),
                        const SizedBox(height: 14),
                        FilledButton(
                          onPressed: _conciliando ? null : _conciliar,
                          child: Text(
                            _conciliando
                                ? 'Conciliando...'
                                : 'Ejecutar conciliación',
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ],
            ),

            // Tab 2: Usuarios
            _loading
                ? const Center(child: CircularProgressIndicator())
                : ListView.builder(
                    padding: const EdgeInsets.all(16),
                    itemCount: _usuarios.length,
                    itemBuilder: (_, idx) {
                      final u = _usuarios[idx];
                      final isSelf = u.correo.toLowerCase() ==
                          (auth.session?.correo.toLowerCase() ?? '');
                      return Padding(
                        padding: const EdgeInsets.only(bottom: 8),
                        child: Card(
                          child: ListTile(
                            title: Text(
                              u.correo,
                              style:
                                  const TextStyle(fontWeight: FontWeight.w700),
                            ),
                            subtitle: Row(
                              children: [
                                Text('${u.rol} · '),
                                StatusBadge(
                                  status: u.activo ? 'ACTIVA' : 'INACTIVA',
                                ),
                              ],
                            ),
                            trailing: isSelf
                                ? const Text('Tu cuenta')
                                : OutlinedButton(
                                    onPressed: () async {
                                      final ok = await _confirmDialog(
                                        'Cambiar estatus',
                                        '¿${u.activo ? 'Desactivar' : 'Activar'} a ${u.correo}?',
                                      );
                                      if (!ok || !mounted) return;
                                      try {
                                        await auth.api.cambiarEstatusUsuario(
                                          correo: u.correo,
                                          activo: !u.activo,
                                        );
                                        await _loadAdminData();
                                      } on ApiException catch (e) {
                                        if (context.mounted) {
                                          ScaffoldMessenger.of(context)
                                              .showSnackBar(
                                            SnackBar(content: Text(e.message)),
                                          );
                                        }
                                      }
                                    },
                                    child: Text(
                                      u.activo ? 'Desactivar' : 'Activar',
                                    ),
                                  ),
                          ),
                        ),
                      );
                    },
                  ),

            // Tab 3: Cuentas
            _loading
                ? const Center(child: CircularProgressIndicator())
                : ListView.builder(
                    padding: const EdgeInsets.all(16),
                    itemCount: _cuentas.length,
                    itemBuilder: (_, idx) {
                      final c = _cuentas[idx];
                      final target = c.isActiva ? 'BLOQUEADA' : 'ACTIVA';
                      return Padding(
                        padding: const EdgeInsets.only(bottom: 8),
                        child: Card(
                          child: ListTile(
                            title: Text(
                              c.numeroCuenta,
                              style: const TextStyle(
                                fontFamily: 'monospace',
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                            subtitle: Row(
                              children: [
                                Text('${AppFormatters.currency(c.saldo)} · '),
                                StatusBadge(status: c.estatus),
                              ],
                            ),
                            trailing: OutlinedButton(
                              onPressed: () async {
                                final ok = await _confirmDialog(
                                  'Actualizar cuenta',
                                  '¿Cambiar estatus de ${c.numeroCuenta} a $target?',
                                );
                                if (!ok || !mounted) return;
                                try {
                                  await auth.api.actualizarEstatusCuenta(
                                    numeroCuenta: c.numeroCuenta,
                                    estatus: target,
                                  );
                                  await _loadAdminData();
                                } on ApiException catch (e) {
                                  if (context.mounted) {
                                    ScaffoldMessenger.of(context).showSnackBar(
                                      SnackBar(content: Text(e.message)),
                                    );
                                  }
                                }
                              },
                              child: Text(c.isActiva ? 'Bloquear' : 'Activar'),
                            ),
                          ),
                        ),
                      );
                    },
                  ),
          ],
        ),
      ),
    );
  }
}
