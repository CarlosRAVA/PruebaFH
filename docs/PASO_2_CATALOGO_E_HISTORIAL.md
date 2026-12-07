# Paso 2: Explicación Lógica — Catálogo de Productos e Historial de Compras

## 1. La idea general (en palabras simples)

En este **Paso 2** preparamos el backend para que tanto la aplicación **Web** como la app **Flutter** consuman exactamente los mismos datos comerciales y la misma seguridad para dos módulos clave:

1. **Catálogo de Productos (Módulo 3):** antes el endpoint `/getProductList` solo devolvía `id`, `name` y `status` sin precios ni paginación. Ahora entrega el catálogo enriquecido (precio, servicio, categoría, descripción, tipo de monto), paginado, filtrable y con caché en memoria.
2. **Historial de Compras Exitosas (Módulo 5):** permite al usuario ver únicamente sus compras exitosas ordenadas de la más reciente a la más antigua, paginadas y sin exponer datos de otros usuarios ni cuentas completas.

---

## 2. ¿Cómo funciona la lógica del Catálogo de Productos?

GestoPago devuelve todo el catálogo en un solo documento XML (`getProductList.do`) y no ofrece paginación ni filtros en su API externa.

**¿Cómo lo resolvimos en el backend?**
1. **Caché de 60 segundos para evitar peticiones HTTP innecesarias:**
   - La primera vez que alguien pide el catálogo, el servidor consulta a GestoPago y guarda la lista en memoria durante `60 segundos`.
   - Si el usuario cambia de página, filtra por categoría o busca por texto en esos 60 segundos, el backend responde al instante sin volver a saturar a GestoPago.
   - Si el usuario pulsa *"Actualizar"* (`forzarActualizacion = true`), el caché se refresca al momento.
2. **Respaldo si GestoPago falla:**
   - Si GestoPago está caído o lento, primero intenta usar el último catálogo en caché y, si no hay ninguno, usa el catálogo base de respaldo (`ABIB`, `Cinepolis`, `CFE`, `Telmex`) para no bloquear la interfaz.
3. **Clasificación automática, búsqueda y paginación:**
   - El servidor enriquece cada producto con su `precio`, `descripcion`, `tipoFront` (precio fijo vs. monto abierto) y `categoria` (*Entretenimiento*, *Pago de Servicios*, *Recargas y Telefonía* o *Servicios Digitales*).
   - Aplica los filtros (`categoria`, `idServicio`, `busqueda`) y corta la lista en páginas (`paginaActual`, `totalPaginas`, `tieneSiguiente`, `tieneAnterior`).

---

## 3. ¿Cómo funciona la lógica del Historial de Compras?

El requerimiento pide mostrar **solo operaciones exitosas**, en orden cronológico, paginadas y **nunca mostrar compras de otro usuario**.

**¿Cómo lo garantiza el servidor?**
1. **Identidad tomada del JWT (no de lo que envíe el frontend):**
   - Aunque el usuario no envíe correo ni cuenta, el servidor toma el correo directamente del usuario autenticado (`SecurityContextHolder`).
   - Si un usuario normal intenta filtrar por un `numeroCuenta` que pertenece a otra persona, el servidor lo detecta y responde **403 Forbidden**.
2. **Filtro estricto de estatus exitosos:**
   - La consulta en PostgreSQL (`transacciones`) filtra siempre por `estatus IN ('EXITOSA', 'CONCILIADA_EXITOSA')`. Las compras fallidas, pendientes o en conciliación no aparecen en este historial.
3. **Orden cronológico y datos enmascarados:**
   - Siempre ordena de la fecha más nueva a la más vieja (`fechaCreacion DESC`) y pagina desde la base de datos (`Pageable`).
   - Cada registro devuelto usa `TransaccionResponse`, que enmascara el número de cuenta y la referencia (`******7890`, `******4567`) para no filtrar datos sensibles.

---

## 4. Mapa rápido de archivos del Paso 2

| Archivo | Qué función lógica cumple |
| :--- | :--- |
| [CatProductJsonDto.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/model/gestopago/CatProductJsonDto.java) | Amplía el DTO de producto con precio, servicio, categoría, descripción y tipo de monto sin romper `/getProductList`. |
| [ProductoCatalogoRequest.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/model/sf/ProductoCatalogoRequest.java), [ProductoDetalleRequest.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/model/sf/ProductoDetalleRequest.java), [CatalogoPaginadoResponse.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/model/sf/CatalogoPaginadoResponse.java) | DTOs validados para pedir páginas/filtros/detalle de productos y devolver resultados paginados junto con las categorías disponibles. |
| [ProductServiceImpl.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/service/Impl/ProductServiceImpl.java) y [ProductController.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/controller/ProductController.java) | Implementan el caché de 60s, clasificación por categorías, búsqueda, paginación y los endpoints de catálogo y detalle. |
| [HistorialComprasRequest.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/model/sf/HistorialComprasRequest.java) y [HistorialPaginadoResponse.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/model/sf/HistorialPaginadoResponse.java) | DTOs para pedir páginas/búsqueda del historial y devolver la lista paginada de compras exitosas. |
| [TransaccionRepository.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/repositorys/sf/TransaccionRepository.java), [TransaccionServiceImpl.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/service/sf/Impl/TransaccionServiceImpl.java) y [TransaccionController.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/main/java/com/proyecto/servicios/controller/TransaccionController.java) | Filtran por usuario autenticado + estatus exitoso, ordenan cronológicamente, validan propiedad de la cuenta y exponen `POST /transacciones/historial`. |
| [ProductControllerTest.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/test/java/com/proyecto/servicios/controller/ProductControllerTest.java), [ProductServiceTest.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/test/java/com/proyecto/servicios/service/ProductServiceTest.java), [TransaccionControllerTest.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/test/java/com/proyecto/servicios/controller/TransaccionControllerTest.java), [TransaccionServiceTest.java](file:///c:/Users/titos/Documents/UTNG/Tenth%20Quarter/Aplicaciones%20web%20progresivas%20-%20Hasani/PruebaFH/PruebaFH/src/test/java/com/proyecto/servicios/service/TransaccionServiceTest.java) | Prueban caché, filtros, paginación, detalle, respaldo ante fallo externo, historial exclusivo del usuario y bloqueo `403` ante cuentas ajenas. |

---

## 5. Endpoints nuevos del Paso 2

| Endpoint | Método | ¿Pide JWT? | Qué devuelve |
| :--- | :---: | :---: | :--- |
| `/productos/catalogo` | `POST` | Sí | Catálogo paginado, categorías disponibles, precios y descripciones (soporta `page`, `size`, `categoria`, `busqueda`, `forzarActualizacion`). |
| `/productos/detalle` | `POST` | Sí | Detalle completo de un producto (`idServicio` + `idProducto`); `404` si no existe. |
| `/transacciones/historial` | `POST` | Sí | Compras exitosas (`EXITOSA` y `CONCILIADA_EXITOSA`) del usuario autenticado, paginadas y ordenadas de la más reciente a la más antigua. |

---

## 6. Respuestas clave si te pregunta tu profesor

- **¿Por qué paginar y filtrar en el backend si GestoPago devuelve todo el XML de golpe?**  
  Porque la API externa `getProductList.do` de GestoPago no soporta parámetros de paginación ni filtros. Centralizar el caché, filtrado y paginación en el backend evita que Web y Flutter dupliquen esa lógica o descarguen innecesariamente todo el XML en cada navegación (ahorrando datos móviles en Flutter y manteniendo consistencia entre ambas plataformas).

- **¿Cómo evitas solicitudes HTTP repetitivas a GestoPago?**  
  Mediante un caché en memoria con vigencia de 60 segundos dentro de `ProductServiceImpl`. Mientras el caché esté vigente, navegar entre páginas o filtrar por categorías no dispara nuevas llamadas HTTP hacia GestoPago.

- **¿Cómo aseguras que un usuario no pueda ver el historial de compras de otro?**  
  Porque la consulta no confía en un `usuarioId` enviado desde el frontend: usa el correo autenticado extraído del token JWT validado, y si se intenta filtrar explícitamente por un `numeroCuenta` ajeno, responde con **403 Forbidden**.

---

## 7. Verificación con Pruebas Automatizadas

Ejecución de `.\gradlew.bat test --console=plain`: **110 pruebas ejecutadas, 0 fallos, 0 errores, 0 omitidas** (incluyendo las pruebas de catálogo, caché, detalle, historial de compras y las 15 pruebas estructurales de rúbrica).
