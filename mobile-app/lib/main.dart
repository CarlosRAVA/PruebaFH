import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import 'providers/auth_provider.dart';
import 'providers/cart_provider.dart';
import 'providers/theme_provider.dart';
import 'screens/home_shell.dart';
import 'screens/login_screen.dart';
import 'services/api_client.dart';
import 'services/secure_session_storage.dart';
import 'theme/app_theme.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const GestoPagoApp());
}

class GestoPagoApp extends StatefulWidget {
  final GestoPagoApiClient? apiClient;
  final SessionStorage? sessionStorage;
  final bool? enableSessionHeartbeat;

  const GestoPagoApp({
    super.key,
    this.apiClient,
    this.sessionStorage,
    this.enableSessionHeartbeat,
  });

  @override
  State<GestoPagoApp> createState() => _GestoPagoAppState();
}

class _GestoPagoAppState extends State<GestoPagoApp>
    with WidgetsBindingObserver {
  final GlobalKey<NavigatorState> _navigatorKey = GlobalKey<NavigatorState>();
  late final SessionStorage _storage;
  late final GestoPagoApiClient _api;
  AuthProvider? _authProvider;
  bool _wasAuthenticated = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _storage = widget.sessionStorage ?? FlutterSecureSessionStorage();
    _api = widget.apiClient ?? GestoPagoApiClient();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      _authProvider?.checkSessionAlive();
    }
  }

  @override
  Widget build(BuildContext context) {
    final heartbeatEnabled =
        widget.enableSessionHeartbeat ?? (widget.apiClient == null);

    return MultiProvider(
      providers: [
        ChangeNotifierProvider<ThemeProvider>(
          create: (_) => ThemeProvider(_storage)..load(),
        ),
        ChangeNotifierProvider<CartProvider>(
          create: (_) => CartProvider(),
        ),
        ChangeNotifierProvider<AuthProvider>(
          create: (ctx) {
            final provider = AuthProvider(
              api: _api,
              storage: _storage,
              cart: ctx.read<CartProvider>(),
              enableSessionHeartbeat: heartbeatEnabled,
            )..initialize();
            _authProvider = provider;
            return provider;
          },
        ),
      ],
      child: Consumer2<ThemeProvider, AuthProvider>(
        builder: (_, theme, auth, _) {
          final nowAuth = auth.isAuthenticated;
          if (_wasAuthenticated && !nowAuth) {
            WidgetsBinding.instance.addPostFrameCallback((_) {
              _navigatorKey.currentState?.popUntil((route) => route.isFirst);
            });
          }
          _wasAuthenticated = nowAuth;

          return MaterialApp(
            navigatorKey: _navigatorKey,
            title: 'GestoPago Digital',
            debugShowCheckedModeBanner: false,
            theme: AppTheme.light(),
            darkTheme: AppTheme.dark(),
            themeMode: theme.mode,
            home: auth.isInitializing
                ? const _SplashScreen()
                : nowAuth
                    ? const HomeShell()
                    : const LoginScreen(),
          );
        },
      ),
    );
  }
}

class _SplashScreen extends StatelessWidget {
  const _SplashScreen();

  @override
  Widget build(BuildContext context) {
    return const Scaffold(
      body: Center(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            CircularProgressIndicator(),
            SizedBox(height: 14),
            Text(
              'Verificando sesión segura...',
              style: TextStyle(fontWeight: FontWeight.w600),
            ),
          ],
        ),
      ),
    );
  }
}
