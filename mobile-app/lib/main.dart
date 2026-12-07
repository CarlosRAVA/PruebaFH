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

class GestoPagoApp extends StatelessWidget {
  final GestoPagoApiClient? apiClient;
  final SessionStorage? sessionStorage;

  const GestoPagoApp({
    super.key,
    this.apiClient,
    this.sessionStorage,
  });

  @override
  Widget build(BuildContext context) {
    final storage = sessionStorage ?? FlutterSecureSessionStorage();
    final api = apiClient ?? GestoPagoApiClient();

    return MultiProvider(
      providers: [
        ChangeNotifierProvider<ThemeProvider>(
          create: (_) => ThemeProvider(storage)..load(),
        ),
        ChangeNotifierProvider<CartProvider>(
          create: (_) => CartProvider(),
        ),
        ChangeNotifierProvider<AuthProvider>(
          create: (ctx) => AuthProvider(
            api: api,
            storage: storage,
            cart: ctx.read<CartProvider>(),
          )..initialize(),
        ),
      ],
      child: Consumer2<ThemeProvider, AuthProvider>(
        builder: (_, theme, auth, _) {
          return MaterialApp(
            title: 'GestoPago Digital',
            debugShowCheckedModeBanner: false,
            theme: AppTheme.light(),
            darkTheme: AppTheme.dark(),
            themeMode: theme.mode,
            home: auth.isInitializing
                ? const _SplashScreen()
                : auth.isAuthenticated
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
