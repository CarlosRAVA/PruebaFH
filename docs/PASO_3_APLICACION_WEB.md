# Paso 3: Explicación Lógica — Protección de Credenciales GestoPago y Aplicación Web (React + TypeScript)

## 1. Protección de tus credenciales de GestoPago en el backend

Para evitar que GestoPago bloquee tus credenciales por llamadas repetitivas al encender o probar el servidor, reforzamos dos puntos:

1. **[GestoPagoTokenServiceImpl.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/service/Impl/GestoPagoTokenServiceImpl.java):**
   - Antes la tarea programada llamaba a `authenticate(...)` cada vez que iniciaba la aplicación (`initialDelay = 0`).
   - Ahora revisa primero la tabla `gestopago_tokens`: si ya hay un token activo guardado hace menos de **50 minutos**, lo reutiliza sin llamar a GestoPago.
   - Si GestoPago falla o rechaza, activa un **enfriamiento de 5 minutos** para no seguir insistiendo en bucle.
2. **[ProductServiceImpl.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/service/Impl/ProductServiceImpl.java):**
   - El caché del catálogo en memoria ahora dura **30 minutos** (y 5 minutos para el catálogo de respaldo si falla la red), reduciendo al mínimo las peticiones a `getProductList.do`.

---

## 2. La idea general de la Aplicación Web (`web-app/`)

La aplicación web construida en **React + TypeScript + Vite** es un portal comercial responsivo que consume únicamente nuestro backend REST (nunca guarda lógica secreta ni contraseñas en el navegador):

1. **Login, Sesión Única y Google Authenticator ([LoginPage.tsx](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/web-app/src/pages/LoginPage.tsx)):**
   - Envía `plataforma: "WEB"` y el navegador detectado.
   - Si el usuario ya tiene sesión abierta en Flutter, el backend responde **409 Conflict** y la pantalla muestra un aviso claro con el botón **"Cerrar sesión anterior e ingresar aquí"**, reenviando `forzarCierreSesionPrevia = true`.
   - En el paso 2FA muestra el **código QR** (generado con `qrcode.react`) la primera vez para vincular **Google Authenticator**, junto con los **5 códigos de respaldo**. También incluye opción para entrar con un código de respaldo si se perdió el teléfono.
2. **Detección automática de sesión expirada o reemplazada ([api.ts](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/web-app/src/services/api.ts) y [AuthContext.tsx](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/web-app/src/context/AuthContext.tsx)):**
   - Guarda el token en `sessionStorage` (nunca la contraseña) y lo envía en cada petición.
   - Si otro dispositivo toma la sesión o expira, el servidor responde **401 Unauthorized**; el cliente dispara el evento `gestopago:unauthorized`, borra la sesión local y redirige al login avisando que la sesión se cerró desde otro dispositivo.
   - [ProtectedRoute.tsx](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/web-app/src/components/ProtectedRoute.tsx) impide abrir `/catalogo`, `/historial` o `/seguridad` sin estar autenticado.
3. **Catálogo de Productos ([CatalogoPage.tsx](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/web-app/src/pages/CatalogoPage.tsx)):**
   - Muestra categorías, buscador con *debounce* de `350ms` (para no disparar peticiones HTTP con cada tecla), paginación y estados de carga/error.
4. **Compra Segura Anti-Doble Clic y Manejo de Timeout ([CompraModal.tsx](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/web-app/src/components/CompraModal.tsx)):**
   - Al abrir el producto consulta su precio actualizado, pide cuenta, referencia y confirmación.
   - Genera una `claveIdempotencia` única (`UUID`) por compra y bloquea el botón tanto en estado React como con una referencia sincrónica (`useRef`) para impedir cobros dobles por doble clic rápido.
   - Distingue claramente entre **Éxito**, **Rechazo** (422), **Timeout / En conciliación** (504/409) y **Error de red**; en caso de timeout ofrece el botón **"Verificar estado real"** (`/transacciones/consultar`) en lugar de reenviar el cobro.
5. **Historial Cronológico y Seguridad ([HistorialPage.tsx](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/web-app/src/pages/HistorialPage.tsx) y [SeguridadPage.tsx](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/web-app/src/pages/SeguridadPage.tsx)):**
   - Lista únicamente compras exitosas paginadas con detalle por folio y referencias enmascaradas.
   - La vista de seguridad permite inspeccionar la sesión activa en el servidor, rotar el QR de Google Authenticator y regenerar códigos de respaldo.

---

## 3. Mapa rápido de archivos del Paso 3

| Archivo | Propósito lógico |
| :--- | :--- |
| [GestoPagoTokenServiceImpl.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/service/Impl/GestoPagoTokenServiceImpl.java) y [ProductServiceImpl.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/service/Impl/ProductServiceImpl.java) | Reutilizan el token vigente en BD y cachean el catálogo para proteger las credenciales de GestoPago. |
| [models.ts](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/web-app/src/types/models.ts) y [api.ts](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/web-app/src/services/api.ts) | Contratos TypeScript y cliente HTTP centralizado con `Authorization`, timeout de 12s y detección automática de `401`/`409`. |
| [AuthContext.tsx](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/web-app/src/context/AuthContext.tsx), [ProtectedRoute.tsx](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/web-app/src/components/ProtectedRoute.tsx), [Navbar.tsx](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/web-app/src/components/Navbar.tsx) | Estado global de sesión, protección de rutas privadas, saldo en vivo y navegación responsiva. |
| [LoginPage.tsx](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/web-app/src/pages/LoginPage.tsx) | Inicio de sesión, resolución de conflicto de sesión `409`, QR de Google Authenticator y recuperación 2FA. |
| [CatalogoPage.tsx](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/web-app/src/pages/CatalogoPage.tsx) y [CompraModal.tsx](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/web-app/src/components/CompraModal.tsx) | Catálogo paginado con búsqueda/filtros y flujo de compra idempotente anti-doble clic y consulta tras timeout. |
| [HistorialPage.tsx](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/web-app/src/pages/HistorialPage.tsx) y [SeguridadPage.tsx](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/web-app/src/pages/SeguridadPage.tsx) | Historial cronológico de operaciones exitosas y administración de sesión/QR 2FA. |

---

## 4. Cómo ejecutar la aplicación Web en desarrollo

1. Copiar `web-app/.env.example` a `web-app/.env` si el backend corre en otra URL distinta a `http://localhost:8080`.
2. Desde `web-app/`, ejecutar `npm.cmd run dev` y abrir `http://localhost:5173`.

