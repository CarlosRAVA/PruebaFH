# Paso 1: Explicación Lógica — Sesión Única y 2FA con Google Authenticator

## 1. La idea general (en palabras simples)

Antes de este cambio, el login solo revisaba correo y contraseña y te daba un token JWT que servía desde cualquier lugar al mismo tiempo.  
Con lo que implementamos en el **Paso 1**, ahora el servidor controla **dos reglas de seguridad reales**:

1. **Solo puede existir una sesión activa por usuario** (si estás en la app móvil y entras en la web, el servidor detecta la sesión anterior y exige cerrarla antes de dejarte entrar).
2. **Nadie recibe su token JWT sin pasar primero por Google Authenticator (2FA)**, validado 100 % del lado del servidor.

---

## 2. ¿Cómo funciona la Sesión Única entre Móvil y Web?

El problema de un JWT normal es que es "sin memoria" (*stateless*): si el servidor lo firma, sirve hasta que expire aunque el usuario haya entrado desde otro dispositivo.

**¿Cómo lo resolvimos?**
1. Cuando alguien completa el login, el servidor crea un registro en la tabla `sesiones_usuario` con un ID único (`sessionId`), la plataforma (`FLUTTER` o `WEB`), el dispositivo y `activa = true`.
2. Ese `sessionId` se guarda **dentro del token JWT**.
3. En cada petición que llega después ([JwtRequestFilter.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/security/JwtRequestFilter.java)), el servidor saca el `sessionId` del token y pregunta en la base de datos: *¿esta sesión sigue `activa = true` y no ha expirado?* Si la respuesta es no, rechaza la petición con **401 Unauthorized**.

**Ejemplo real (el escenario de tu evaluación):**
1. Inicias sesión en **Flutter**. Se guarda `sessionId = A` con `activa = true`.
2. Intentas iniciar sesión en **Web** con el mismo usuario. El servidor busca sesiones activas en BD, encuentra la sesión `A` en `FLUTTER` y responde **409 Conflict** avisando que ya hay una sesión abierta.
3. En la Web confirmas *"Cerrar sesión anterior y continuar"* (`forzarCierreSesionPrevia = true`).
4. El servidor marca la sesión `A` como `activa = false` (`motivo = REEMPLAZADA_POR_NUEVO_ACCESO`), crea la sesión `B` (`WEB`, `activa = true`) y entrega el nuevo JWT.
5. Cuando Flutter intenta hacer cualquier petición con su token viejo (que trae `sessionId = A`), el filtro ve en la base de datos que la sesión `A` está apagada y **lo bloquea al instante con 401**.

---

## 3. ¿Cómo funciona Google Authenticator (2FA)?

Google Authenticator funciona con el estándar **TOTP** (*códigos temporales de 6 dígitos que cambian cada 30 segundos*). No necesita internet ni envío de correos porque **el teléfono y el servidor comparten una misma clave secreta** y usan el reloj actual para calcular el mismo código.

**¿Cómo ocurre el flujo lógico?**
1. **Login paso 1 (`POST /auth/login`):**
   - El servidor revisa correo, contraseña (si fallas 5 veces bloquea la cuenta 15 min) y verifica que no haya conflicto de sesión activa.
   - **No entrega el JWT todavía.** En su lugar crea un "desafío" temporal (`desafioId`, válido por 5 minutos) en la tabla `codigos_2fa`.
   - Si es la **primera vez** del usuario, el servidor genera su secreto aleatorio (`totp_secret` en Base32), lo guarda en `usuarios`, crea **5 códigos de recuperación** (guardados con hash BCrypt en `codigos_recuperacion_2fa`) y devuelve la URL `otpauth://` para mostrar el QR en pantalla.
   - Si el usuario **ya había confirmado** Google Authenticator antes (`totp_confirmado = true`), ya no vuelve a mostrar el secreto ni el QR (por seguridad).
2. **Login paso 2 (`POST /auth/2fa/verificar`):**
   - El usuario abre Google Authenticator en su celular, lee los 6 dígitos y los envía junto con su `desafioId`.
   - El servidor calcula con [TotpUtil.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/security/TotpUtil.java) qué código corresponde en este bloque de 30 segundos (tolerando $\pm 1$ bloque por pequeñas diferencias de reloj).
   - **Seguridad anti-trampas que aplica el servidor:**
     - **Límite de intentos:** si fallas el código 3 veces, el desafío se bloquea.
     - **Sin reutilización (anti-replay):** guarda en `ultimo_paso_totp` el número del bloque de 30s que acabas de usar. Si alguien intercepta ese código de 6 dígitos e intenta usarlo otra vez en los siguientes segundos, el servidor lo rechaza.
     - **Rate-limiting:** no permite generar más de 3 desafíos cada 2 minutos.
   - Si todo es correcto, marca `totp_confirmado = true`, apaga el desafío (`usado = true`), registra la nueva sesión en `sesiones_usuario` y **ahora sí entrega el JWT**.
3. **¿Y si el usuario pierde su celular?**
   - Usa uno de sus **5 códigos de recuperación** en `POST /auth/2fa/recuperar`. El servidor verifica el código contra los hashes BCrypt en BD, lo marca como usado para que nunca sirva dos veces y le abre sesión.

---

## 4. Mapa rápido: ¿qué hace cada archivo que creamos o modificamos?

| Archivo | Qué función lógica cumple |
| :--- | :--- |
| [V7__sesiones_y_2fa.sql](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/resources/db/migration/V7__sesiones_y_2fa.sql) | Crea las tablas `sesiones_usuario`, `codigos_2fa`, `codigos_recuperacion_2fa` y agrega a `usuarios` las columnas de bloqueo y Google Authenticator. |
| [Usuario.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/entity/sf/Usuario.java), [SesionUsuario.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/entity/sf/SesionUsuario.java), [Codigo2FA.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/entity/sf/Codigo2FA.java), [CodigoRecuperacion2FA.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/entity/sf/CodigoRecuperacion2FA.java) | Representan en Java esas tablas para que JPA pueda leer y guardar sesiones, desafíos 2FA y códigos de respaldo. |
| Repositorios (`SesionUsuarioRepository`, `Codigo2FARepository`, `CodigoRecuperacion2FARepository`) | Permiten buscar sesiones activas, contar desafíos recientes y validar códigos de respaldo en PostgreSQL. |
| [TotpUtil.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/security/TotpUtil.java) | Es el "motor matemático" de Google Authenticator: genera el secreto Base32, arma la URL del QR y calcula/valida códigos de 6 dígitos cada 30 segundos. |
| [JwtUtil.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/security/JwtUtil.java) y [JwtRequestFilter.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/security/JwtRequestFilter.java) | Meten el `sessionId` dentro del JWT y verifican en cada petición que esa sesión siga encendida en la base de datos. |
| [SecurityConfig.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/security/SecurityConfig.java) | Habilita CORS (para Web/Flutter) y deja públicas solo las rutas de login/verificación/recuperación; todo lo demás (incluido `/auth/logout`) exige token válido. |
| [AuthServiceImpl.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/service/sf/Impl/AuthServiceImpl.java) y [AuthController.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/controller/AuthController.java) | Orquestan todo el flujo de negocio (login, bloqueo, conflicto de sesión, validación 2FA, recuperación, rotación de QR y logout) y lo exponen como endpoints REST. |
| [ActiveSessionConflictException.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/exceptions/ActiveSessionConflictException.java) y [GlobalExceptionHandler.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/exceptions/GlobalExceptionHandler.java) | Convierten el conflicto de sesión previa en una respuesta HTTP **409 Conflict** limpia con los datos de la sesión que está abierta. |
| DTOs (`AuthRequest`, `AuthResponse`, `Verificar2FARequest`, `Recuperar2FARequest`, `CerrarSesionRequest`, `SesionActivaResponse`, `TotpSetupResponse`) | Definen exactamente qué datos entran (validados con `@Valid`) y qué datos salen en JSON sin exponer nunca entidades ni contraseñas. |
| [AuthControllerTest.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/test/java/com/proyecto/servicios/controller/AuthControllerTest.java) y [AuthServiceTest.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/test/java/com/proyecto/servicios/service/AuthServiceTest.java) | Pruebas automatizadas que comprueban login, QR, códigos de Google Authenticator reales, anti-replay, bloqueos, conflicto 409, recuperación y logout. |

---

## 5. Endpoints nuevos disponibles

| Endpoint (`POST`) | Para qué sirve | ¿Pide JWT? |
| :--- | :--- | :---: |
| `/auth/login` | Valida usuario/contraseña y sesión única. Devuelve `desafioId` (y QR la 1a vez). | No |
| `/auth/2fa/verificar` | Recibe `desafioId` + código de 6 dígitos de Google Authenticator y entrega el JWT. | No |
| `/auth/2fa/recuperar` | Permite entrar con un código de respaldo de un solo uso si se perdió el teléfono. | No |
| `/auth/2fa/configurar-totp` | Genera un nuevo secreto/QR de Google Authenticator y renueva códigos de respaldo. | Sí |
| `/auth/2fa/regenerar-recuperacion` | Genera 5 nuevos códigos de respaldo invalidando los anteriores. | Sí |
| `/auth/sesion-actual` | Muestra la información de la sesión activa actual (`plataforma`, `dispositivo`, expiración). | Sí |
| `/auth/logout` | Apaga la sesión actual en PostgreSQL para que el JWT deje de servir al instante. | Sí |

---

## 6. Respuestas clave si te pregunta tu profesor

- **¿Por qué el 2FA no se puede validar solo en el frontend?**  
  Porque el código del navegador o de la app móvil está en manos del usuario: cualquiera puede modificar el JavaScript desde DevTools o saltar la pantalla de verificación y llamar directo a los endpoints del backend. Por eso aquí **`/auth/login` nunca entrega el JWT** cuando el 2FA está activo; el JWT solo se firma en el servidor después de validar el código en `TotpUtil`.

- **¿Cómo demuestras que la sesión única es real y no una variable local?**  
  Porque el estado de cada sesión vive en PostgreSQL (`sesiones_usuario`) y cada token lleva su `sessionId`. Si abres sesión en Flutter, luego reemplazas la sesión desde Web y después haces una petición con Postman o Flutter usando el token viejo, `JwtRequestFilter` consulta la base de datos, ve que esa sesión ya está en `activa = false` y el servidor devuelve **401 Unauthorized**.

- **¿Cómo proteges los códigos de Google Authenticator contra reutilización?**  
  Aunque el código de 6 dígitos dura 30 segundos, en la base de datos guardamos el número del último intervalo usado (`ultimo_paso_totp`). Si el mismo código se envía una segunda vez dentro de esos 30 segundos, el servidor detecta que ese intervalo ya se usó y lo rechaza.

- **¿Pasaron las pruebas automatizadas?**  
  Sí: las **96 pruebas** del proyecto (`./gradlew test`, incluyendo las 15 de `RubricaCumplimientoTest` y las 24 de `AuthControllerTest` + `AuthServiceTest`) pasaron sin errores.
