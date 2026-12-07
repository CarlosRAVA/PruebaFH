# Guía de Despliegue en Render (Solo Backend) y Compilación de APK

## 0. Probar el APK conectado primero a tu PC (antes de subir a Render)

### Paso A: Levantar MongoDB y Backend en tu computadora
1. Asegúrate de tener **PostgreSQL** (`gestopago`) y **MongoDB** corriendo en tu PC (por ejemplo `net start MongoDB`). Al iniciar el backend, `CatalogoMongoSeeder` inserta automáticamente los **903 productos reales** en MongoDB (`cat_products`).
2. En PowerShell, exporta tu correo Gmail (para enviar códigos OTP y tickets HTML con la leyenda completa de cada ítem); todas las transacciones consumen siempre la API real de GestoPago (`sendTx.do`), aun si el carrier rechaza o bloquea la IP:
   ```powershell
   $env:MAIL_HOST="smtp.gmail.com"
   $env:MAIL_PORT="587"
   $env:MAIL_USERNAME="tu_correo@gmail.com"
   $env:MAIL_PASSWORD="tu_clave_de_aplicacion_16_chars"
   $env:MAIL_FROM="tu_correo@gmail.com"
   .\gradlew.bat bootRun --console=plain
   ```

### Paso B: Conectar tu celular o emulador Android al Backend de tu PC
- **Opción 1 — Teléfono Android por cable USB (la más rápida y sin bloqueos de Firewall):**
  1. Activa *Depuración USB* en tu celular y conéctalo por USB a la PC.
  2. Ejecuta en PowerShell: `adb reverse tcp:8080 tcp:8080`
  3. En la pantalla de Login de la app, toca el ícono de **Servidor API** (arriba a la izquierda), selecciona el chip **`USB (adb reverse)`** (`http://127.0.0.1:8080`), presiona **Probar conexión** y luego **Guardar**.
- **Opción 2 — Teléfono Android por Wi-Fi (misma red que tu PC):**
  1. Obtén tu IPv4 ejecutando `ipconfig` en PowerShell (ej. `192.168.1.75`).
  2. Si Windows Firewall bloquea el puerto `8080`, abre una regla de entrada TCP `8080`.
  3. En **Servidor API** ingresa `http://192.168.1.75:8080`, toca **Probar conexión** y guarda.
- **Opción 3 — Emulador Android Studio:** ya apunta por defecto a `http://10.0.2.2:8080` (chip `Emulador (10.0.2.2)`).

---

## 1. Por qué el catálogo de GestoPago carga en Render
Al consultar `https://gestopago.portalventas.net/sistema/service/getProductList.do` desde una IP doméstica no autorizada, GestoPago devuelve `<CODIGO>05</CODIGO>` con la lista blanca `validIPS` del distribuidor `83` (donde ya figuran rangos de AWS usados por Render).

Una vez desplegado el backend en **Render**:
- `GET /getProductList` devuelve la lista completa real.
- `GET /products` y `POST /productos/catalogo` devuelven el catálogo **paginado** (`page`, `size`, categorías, búsqueda y detalle), respaldado por caché de 30 minutos y caché de respaldo si el proveedor falla.

---

## 2. Despliegue del Backend en Render (Paso a paso)

1. Sube tus cambios a GitHub (`git push`).
2. En **Render Dashboard** (`https://dashboard.render.com`):
   - Crea una base de datos **PostgreSQL** (Free/Starter) y copia sus credenciales internas (`DB_URL` en formato `jdbc:postgresql://HOST:PORT/DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`).
   - Crea un **Web Service** conectado al repositorio y selecciona **Docker** (o importa directamente [render.yaml](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/render.yaml)).
   - Health Check Path: `/actuator/health`.
3. Configura las siguientes **Environment Variables** en Render:

| Variable | Valor recomendado |
| :--- | :--- |
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `DB_URL` | `jdbc:postgresql://<host>:<port>/<database>` |
| `DB_USERNAME` | `<usuario_postgres_render>` |
| `DB_PASSWORD` | `<password_postgres_render>` |
| `MONGO_URI` | `mongodb+srv://<usuario>:<password>@<cluster>/gestopago` (catálogo GestoPago cacheado) |
| `JWT_SECRET` | Cadena aleatoria segura de al menos 64 caracteres |
| `JWT_EXPIRATION` | `3600000` |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,https://tu-web.onrender.com` |
| `GESTOPAGO_AUTH_URL` | `https://gestopago.portalventas.net` |
| `GESTOPAGO_SENDTX_URL` | `https://gestopago.portalventas.net/sistema/service/sendTx.do` |
| `GESTOPAGO_ID_DISTRIBUIDOR` | `83` |
| `GESTOPAGO_CODIGO_DISPOSITIVO` | `GPS83-TPV-17` |
| `GESTOPAGO_PASSWORD` | Tu contraseña real de distribuidor |
| `GESTOPAGO_TOKEN` | Vacío (se renueva automáticamente vía `/jwt-gp/authenticate/`) o token fijo |
| `MAIL_HOST` | `smtp.gmail.com` |
| `MAIL_PORT` | `587` |
| `MAIL_USERNAME` | Tu cuenta Gmail emisora |
| `MAIL_PASSWORD` | Contraseña de aplicación de Gmail (16 caracteres) |
| `MAIL_FROM` | Igual a `MAIL_USERNAME` |
| `MAIL_WEBHOOK_URL` | (Opcional para Render Free Tier si bloquea puerto SMTP 587) URL HTTPS de webhook |
| `APP_MAIL_STRICT` | `true` |

> **Nota sobre MongoDB (`cat_products`) y los 903 productos reales:**
> - El backend incluye el archivo completo `src/main/resources/data/gestopago_catalogo.csv` (903 productos reales de GestoPago).
> - Al arrancar la aplicación (`CatalogoMongoSeeder`), si la colección `cat_products` en MongoDB está vacía (`count() == 0`), **carga e inserta automáticamente los 903 productos en MongoDB**, sin necesidad de volver a llamar a la API externa ni sufrir bloqueos por IP.
> - Si prefieres importarlo manualmente en MongoDB Compass o CLI local (`mongoimport`), también puedes hacerlo sobre la base `gestopago` y colección `cat_products`:
>   ```powershell
>   "C:\Program Files\MongoDB\Tools\100\bin\mongoimport.exe" --uri="mongodb://localhost:27017/gestopago" --collection=cat_products --type=csv --headerline --file="src\main\resources\data\gestopago_catalogo.csv"
>   ```
> - Si en Render usas MongoDB Atlas, recuerda autorizar el acceso de red en Atlas (`Network Access -> 0.0.0.0/0`) y colocar tu URI en `MONGO_URI`. Si MongoDB llegara a estar desconectado en local, `ProductServiceImpl` usa automáticamente el mismo CSV de 903 productos como respaldo paginado.

> **Nota:** Flyway ejecutará automáticamente `V1` a `V9` (incluyendo la nueva columna `codigos_2fa.canal` para OTP por correo) la primera vez que arranque el contenedor en Render.

---

## 3. Conectar Web y APK al Backend en Render

- **Web (`web-app/`):** crea `web-app/.env.local` con:
  ```env
  VITE_API_URL=https://tu-backend.onrender.com
  ```
- **App Móvil Flutter (`mobile-app/`):**
  - Puedes compilar el APK apuntando directo a Render:
    ```powershell
    cd mobile-app
    flutter build apk --release --dart-define=API_BASE_URL=https://tu-backend.onrender.com
    ```
  - O usar el ícono de servidor (**Servidor API**, arriba a la izquierda en la pantalla de Login) en el celular para cambiar la URL en caliente sin recompilar.

---

## 4. Instalar el APK en el celular Android
1. Copia el archivo generado `mobile-app/build/app/outputs/flutter-apk/app-release.apk` a tu teléfono (USB, Drive o WhatsApp).
2. Abre el archivo en tu Android y habilita **"Instalar apps desconocidas"** si te lo solicita.
3. Si pruebas en local sin Render (Wi-Fi), configura en el ícono de servidor `http://TU_IP_LOCAL:8080`. Si ya subiste el backend a Render, ingresa `https://tu-backend.onrender.com`.
