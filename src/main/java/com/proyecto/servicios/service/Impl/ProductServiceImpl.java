package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.client.GestoPagoProductClient;
import com.proyecto.servicios.entity.mongo.CatProductMongo;
import com.proyecto.servicios.exceptions.ResourceNotFoundException;
import com.proyecto.servicios.model.gestopago.CatProductJsonDto;
import com.proyecto.servicios.model.gestopago.CatProductXmlDto;
import com.proyecto.servicios.model.gestopago.ProductStatusEnum;
import com.proyecto.servicios.model.sf.CatalogoPaginadoResponse;
import com.proyecto.servicios.model.sf.ProductoCatalogoRequest;
import com.proyecto.servicios.model.sf.ProductoDetalleRequest;
import com.proyecto.servicios.repositorys.mongo.CatProductMongoRepository;
import com.proyecto.servicios.service.ProductService;
import com.proyecto.servicios.util.GestoPagoCsvCatalogLoader;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

@Service
@Slf4j
public class ProductServiceImpl implements ProductService {

    private static final long CACHE_TTL_MILLIS = 1_800_000L;
    private static final long FALLBACK_CACHE_TTL_MILLIS = 1_800_000L;
    private static final long MONGO_RETRY_COOLDOWN_MILLIS = 300_000L;

    private final GestoPagoProductClient client;
    private final CatProductMongoRepository mongoRepository;
    private final Object cacheLock = new Object();
    private volatile List<CatProductXmlDto.ProductXmlItem> cachedXmlProducts;
    private volatile long cacheExpirationTime = 0L;
    private volatile long mongoUnavailableUntil = 0L;

    public ProductServiceImpl(GestoPagoProductClient client, CatProductMongoRepository mongoRepository) {
        this.client = client;
        this.mongoRepository = mongoRepository;
    }

    @Override
    public List<CatProductJsonDto> getProductList() {
        return obtenerItemsCatalogo(false).stream()
                .map(this::mapearProducto)
                .collect(Collectors.toList());
    }

    @Override
    public void syncProductsToMongo() {
        CatProductXmlDto xmlDto = client.getProductListXml();
        if (xmlDto != null && xmlDto.getProducts() != null && !xmlDto.getProducts().isEmpty()) {
            List<CatProductXmlDto.ProductXmlItem> items = List.copyOf(xmlDto.getProducts());
            guardarCatalogoEnMongo(items);
            synchronized (cacheLock) {
                cachedXmlProducts = items;
                cacheExpirationTime = System.currentTimeMillis() + CACHE_TTL_MILLIS;
            }
        }
    }

    @Override
    public Optional<CatProductXmlDto.ProductXmlItem> buscarProducto(String idServicio, String idProducto) {
        Optional<CatProductXmlDto.ProductXmlItem> enCatalogo = obtenerItemsCatalogo(false).stream()
                .filter(p -> coincide(p, idServicio, idProducto))
                .findFirst();
        if (enCatalogo.isPresent()) {
            return enCatalogo;
        }
        return obtenerCatalogoRespaldo().stream()
                .filter(p -> coincide(p, idServicio, idProducto))
                .findFirst();
    }

    @Override
    public CatalogoPaginadoResponse consultarCatalogo(ProductoCatalogoRequest request) {
        ProductoCatalogoRequest filtro = request != null ? request : new ProductoCatalogoRequest();
        int page = filtro.getPage() != null && filtro.getPage() >= 0 ? filtro.getPage() : 0;
        int size = filtro.getSize() != null && filtro.getSize() > 0 ? filtro.getSize() : 12;
        boolean forzarActualizacion = Boolean.TRUE.equals(filtro.getForzarActualizacion());

        List<CatProductJsonDto> todos = obtenerItemsCatalogo(forzarActualizacion).stream()
                .map(this::mapearProducto)
                .collect(Collectors.toList());

        List<String> categoriasDisponibles = todos.stream()
                .map(CatProductJsonDto::getCategoria)
                .filter(c -> c != null && !c.isBlank())
                .distinct()
                .sorted()
                .collect(Collectors.toList());

        String categoriaFiltro = filtro.getCategoria() != null ? filtro.getCategoria().trim() : "";
        String idServicioFiltro = filtro.getIdServicio() != null ? filtro.getIdServicio().trim() : "";
        String busquedaFiltro = filtro.getBusqueda() != null ? filtro.getBusqueda().trim().toLowerCase(Locale.ROOT) : "";

        List<CatProductJsonDto> filtrados = todos.stream()
                .filter(p -> categoriaFiltro.isEmpty()
                        || (p.getCategoria() != null && p.getCategoria().equalsIgnoreCase(categoriaFiltro))
                        || (p.getServicio() != null && p.getServicio().equalsIgnoreCase(categoriaFiltro)))
                .filter(p -> idServicioFiltro.isEmpty()
                        || (p.getIdServicio() != null && p.getIdServicio().equalsIgnoreCase(idServicioFiltro)))
                .filter(p -> busquedaFiltro.isEmpty() || coincideBusqueda(p, busquedaFiltro))
                .collect(Collectors.toList());

        long totalElementos = filtrados.size();
        int totalPaginas = totalElementos == 0 ? 0 : (int) Math.ceil((double) totalElementos / size);
        int fromIndex = page * size;
        List<CatProductJsonDto> pagina = fromIndex >= filtrados.size()
                ? List.of()
                : new ArrayList<>(filtrados.subList(fromIndex, Math.min(fromIndex + size, filtrados.size())));

        boolean tieneSiguiente = page + 1 < totalPaginas;
        boolean tieneAnterior = page > 0 && totalPaginas > 0;

        return CatalogoPaginadoResponse.builder()
                .productos(pagina)
                .categoriasDisponibles(categoriasDisponibles)
                .paginaActual(page)
                .tamanoPagina(size)
                .totalElementos(totalElementos)
                .totalPaginas(totalPaginas)
                .tieneSiguiente(tieneSiguiente)
                .tieneAnterior(tieneAnterior)
                .build();
    }

    @Override
    public CatProductJsonDto consultarDetalleProducto(ProductoDetalleRequest request) {
        CatProductXmlDto.ProductXmlItem encontrado = buscarProducto(request.getIdServicio(), request.getIdProducto())
                .orElseThrow(() -> new ResourceNotFoundException("El producto con ID " + request.getIdProducto()
                        + " no se encontró en el catálogo de GestoPago."));
        return mapearProducto(encontrado);
    }

    private List<CatProductXmlDto.ProductXmlItem> obtenerItemsCatalogo(boolean forzarActualizacion) {
        long ahora = System.currentTimeMillis();
        if (!forzarActualizacion && cachedXmlProducts != null && ahora < cacheExpirationTime) {
            return cachedXmlProducts;
        }

        synchronized (cacheLock) {
            ahora = System.currentTimeMillis();
            if (!forzarActualizacion && cachedXmlProducts != null && ahora < cacheExpirationTime) {
                return cachedXmlProducts;
            }

            if (!forzarActualizacion) {
                List<CatProductXmlDto.ProductXmlItem> desdeMongo = leerCatalogoDesdeMongo();
                if (!desdeMongo.isEmpty()) {
                    cachedXmlProducts = List.copyOf(desdeMongo);
                    cacheExpirationTime = System.currentTimeMillis() + CACHE_TTL_MILLIS;
                    log.info("Catálogo cargado desde MongoDB ({} productos) sin saturar API externa.", cachedXmlProducts.size());
                    return cachedXmlProducts;
                }
            }

            try {
                CatProductXmlDto xmlDto = client.getProductListXml();
                if (xmlDto != null && xmlDto.getProducts() != null && !xmlDto.getProducts().isEmpty()) {
                    cachedXmlProducts = List.copyOf(xmlDto.getProducts());
                    cacheExpirationTime = System.currentTimeMillis() + CACHE_TTL_MILLIS;
                    guardarCatalogoEnMongo(cachedXmlProducts);
                    return cachedXmlProducts;
                }
            } catch (Exception e) {
                log.warn("No fue posible consultar el catálogo en vivo de Gestopago ({}), buscando respaldo.", e.getMessage());
            }

            if (cachedXmlProducts != null && !cachedXmlProducts.isEmpty()) {
                return cachedXmlProducts;
            }

            if (forzarActualizacion) {
                List<CatProductXmlDto.ProductXmlItem> desdeMongo = leerCatalogoDesdeMongo();
                if (!desdeMongo.isEmpty()) {
                    cachedXmlProducts = List.copyOf(desdeMongo);
                    cacheExpirationTime = System.currentTimeMillis() + CACHE_TTL_MILLIS;
                    return cachedXmlProducts;
                }
            }

            List<CatProductXmlDto.ProductXmlItem> respaldo = List.copyOf(obtenerCatalogoRespaldo());
            cachedXmlProducts = respaldo;
            cacheExpirationTime = System.currentTimeMillis() + FALLBACK_CACHE_TTL_MILLIS;
            return respaldo;
        }
    }

    public void precargarCatalogoInicial() {
        synchronized (cacheLock) {
            if (cachedXmlProducts == null || cachedXmlProducts.isEmpty()) {
                List<CatProductXmlDto.ProductXmlItem> desdeMongo = leerCatalogoDesdeMongo();
                if (!desdeMongo.isEmpty()) {
                    cachedXmlProducts = List.copyOf(desdeMongo);
                    cacheExpirationTime = System.currentTimeMillis() + CACHE_TTL_MILLIS;
                    log.info("Catálogo inicial precargado en memoria desde MongoDB ({} productos).", cachedXmlProducts.size());
                } else {
                    List<CatProductXmlDto.ProductXmlItem> respaldo = List.copyOf(obtenerCatalogoRespaldo());
                    cachedXmlProducts = respaldo;
                    cacheExpirationTime = System.currentTimeMillis() + FALLBACK_CACHE_TTL_MILLIS;
                    log.info("Catálogo inicial precargado en memoria desde CSV oficial ({} productos).", respaldo.size());
                }
            }
        }
        CompletableFuture.runAsync(() -> {
            try {
                syncProductsToMongo();
            } catch (Exception e) {
                log.info("Sincronización inicial en segundo plano con GestoPago omitida ({}); operando con catálogo precargado.", e.getMessage());
            }
        });
    }

    private List<CatProductXmlDto.ProductXmlItem> leerCatalogoDesdeMongo() {
        if (mongoRepository == null || System.currentTimeMillis() < mongoUnavailableUntil) {
            return List.of();
        }
        try {
            List<CatProductMongo> docs = mongoRepository.findAll();
            mongoUnavailableUntil = 0L;
            if (docs == null || docs.isEmpty()) {
                return List.of();
            }
            List<CatProductXmlDto.ProductXmlItem> items = new ArrayList<>(docs.size());
            for (CatProductMongo doc : docs) {
                String idProd = firstNonBlank(doc.getIdProducto(), doc.getProductId(), doc.getId());
                String nombreProd = firstNonBlank(doc.getNombreProducto(), doc.getName(), idProd);
                if (idProd == null || nombreProd == null) {
                    continue;
                }
                CatProductXmlDto.ProductXmlItem item = new CatProductXmlDto.ProductXmlItem();
                item.setIdProducto(idProd);
                item.setNombreProducto(nombreProd);
                item.setServicio(firstNonBlank(doc.getServicio(), inferirServicioDesdeNombre(nombreProd), "Servicio"));
                item.setIdServicio(firstNonBlank(doc.getIdServicio(), "0"));
                item.setPrecio(firstNonBlank(doc.getPrecio(), "0.0"));
                item.setTipoFront(doc.getTipoFront());
                item.setTipoReferencia(doc.getTipoReferencia());
                item.setIdCatTipoServicio(doc.getIdCatTipoServicio());
                item.setLegend(doc.getLegend());
                items.add(item);
            }
            return items;
        } catch (Exception e) {
            mongoUnavailableUntil = System.currentTimeMillis() + MONGO_RETRY_COOLDOWN_MILLIS;
            log.warn("MongoDB no disponible al leer catálogo ({}); enfriamiento de 5 min activado y continuando con GestoPago/respaldo.", e.getMessage());
            return List.of();
        }
    }

    private void guardarCatalogoEnMongo(List<CatProductXmlDto.ProductXmlItem> items) {
        if (mongoRepository == null || items == null || items.isEmpty()
                || System.currentTimeMillis() < mongoUnavailableUntil) {
            return;
        }
        try {
            List<CatProductMongo> mongoList = new ArrayList<>(items.size());
            for (CatProductXmlDto.ProductXmlItem item : items) {
                CatProductMongo m = new CatProductMongo();
                String idProd = firstNonBlank(item.getIdProducto(), item.getIdServicio());
                String nombre = firstNonBlank(item.getNombreProducto(), item.getServicio(), idProd);
                m.setProductId(idProd);
                m.setName(nombre);
                m.setStatus(ProductStatusEnum.ACTIVE);
                m.setIdServicio(item.getIdServicio());
                m.setServicio(item.getServicio());
                m.setIdProducto(item.getIdProducto());
                m.setNombreProducto(nombre);
                m.setPrecio(item.getPrecio());
                m.setTipoFront(item.getTipoFront());
                m.setTipoReferencia(item.getTipoReferencia());
                m.setIdCatTipoServicio(item.getIdCatTipoServicio());
                m.setLegend(item.getLegend());
                mongoList.add(m);
            }
            mongoRepository.deleteAll();
            mongoRepository.saveAll(mongoList);
            mongoUnavailableUntil = 0L;
            log.info("Catálogo persistido en MongoDB ({} productos).", mongoList.size());
        } catch (Exception e) {
            mongoUnavailableUntil = System.currentTimeMillis() + MONGO_RETRY_COOLDOWN_MILLIS;
            log.warn("No se pudo persistir el catálogo en MongoDB ({}); enfriamiento de 5 min activado.", e.getMessage());
        }
    }

    private String firstNonBlank(String... candidates) {
        if (candidates == null) {
            return null;
        }
        for (String c : candidates) {
            if (c != null && !c.isBlank()) {
                return c.trim();
            }
        }
        return null;
    }

    private String inferirServicioDesdeNombre(String nombreProducto) {
        if (nombreProducto == null || nombreProducto.isBlank()) {
            return "GestoPago";
        }
        String[] parts = nombreProducto.trim().split("\\s+");
        return parts.length > 0 ? parts[0] : nombreProducto.trim();
    }

    private CatProductJsonDto mapearProducto(CatProductXmlDto.ProductXmlItem p) {
        String idFinal = p.getIdProducto() != null ? p.getIdProducto() : p.getIdServicio();
        String nombreFinal = p.getNombreProducto() != null ? p.getNombreProducto() : p.getServicio();
        String servicioNombre = p.getServicio() != null ? p.getServicio() : "Servicio";
        BigDecimal precio = parsePrecio(p.getPrecio());
        String categoria = clasificarCategoria(p, precio);
        String descripcion = construirDescripcion(p, nombreFinal, servicioNombre, precio);
        String imagenUrl = generarImagenProducto(servicioNombre, categoria);

        return CatProductJsonDto.builder()
                .id(idFinal)
                .name(nombreFinal)
                .status(ProductStatusEnum.ACTIVE)
                .idServicio(p.getIdServicio())
                .servicio(servicioNombre)
                .idProducto(p.getIdProducto())
                .nombreProducto(nombreFinal)
                .descripcion(descripcion)
                .precio(precio)
                .categoria(categoria)
                .tipoFront(p.getTipoFront())
                .tipoReferencia(p.getTipoReferencia())
                .leyenda(p.getLegend() != null && !p.getLegend().isBlank() ? p.getLegend().trim() : null)
                .imagenUrl(imagenUrl)
                .disponible(true)
                .build();
    }

    private String generarImagenProducto(String servicioNombre, String categoria) {
        String norm = (servicioNombre != null ? servicioNombre : "").toUpperCase(Locale.ROOT);
        String colorInicio;
        String colorFin;
        String etiqueta = servicioNombre != null && !servicioNombre.isBlank() ? servicioNombre.trim() : "GestoPago";

        if (norm.contains("CINE")) {
            colorInicio = "#1e3a8a";
            colorFin = "#eab308";
        } else if (norm.contains("NETFLIX")) {
            colorInicio = "#7f1d1d";
            colorFin = "#dc2626";
        } else if (norm.contains("SPOTIFY")) {
            colorInicio = "#064e3b";
            colorFin = "#16a34a";
        } else if (norm.contains("XBOX")) {
            colorInicio = "#14532d";
            colorFin = "#22c55e";
        } else if (norm.contains("CFE")) {
            colorInicio = "#065f46";
            colorFin = "#10b981";
        } else if (norm.contains("TELMEX")) {
            colorInicio = "#0c4a6e";
            colorFin = "#0284c7";
        } else if (norm.contains("TELCEL")) {
            colorInicio = "#1e3a8a";
            colorFin = "#2563eb";
        } else if (norm.contains("AT&T") || norm.contains("AT-T") || norm.contains("ATT")) {
            colorInicio = "#0369a1";
            colorFin = "#38bdf8";
        } else if (norm.contains("MOVISTAR")) {
            colorInicio = "#0f766e";
            colorFin = "#06b6d4";
        } else if ("Entretenimiento".equalsIgnoreCase(categoria)) {
            colorInicio = "#4c1d95";
            colorFin = "#7c3aed";
        } else if ("Pago de Servicios".equalsIgnoreCase(categoria)) {
            colorInicio = "#0f766e";
            colorFin = "#0ea5e9";
        } else if ("Recargas y Telefonía".equalsIgnoreCase(categoria)) {
            colorInicio = "#1d4ed8";
            colorFin = "#3b82f6";
        } else if ("Agua Potable".equalsIgnoreCase(categoria)) {
            colorInicio = "#0369a1";
            colorFin = "#06b6d4";
        } else if ("Gobierno e Impuestos".equalsIgnoreCase(categoria)) {
            colorInicio = "#334155";
            colorFin = "#475569";
        } else if ("Tarjetas de Regalo y Software".equalsIgnoreCase(categoria)) {
            colorInicio = "#6d28d9";
            colorFin = "#a855f7";
        } else if ("Finanzas y Envíos".equalsIgnoreCase(categoria)) {
            colorInicio = "#065f46";
            colorFin = "#059669";
        } else if ("Transporte y Peaje".equalsIgnoreCase(categoria)) {
            colorInicio = "#b45309";
            colorFin = "#f59e0b";
        } else if ("Ventas por Catálogo".equalsIgnoreCase(categoria)) {
            colorInicio = "#9d174d";
            colorFin = "#ec4899";
        } else if ("Internet Móvil y Hogar".equalsIgnoreCase(categoria)) {
            colorInicio = "#1e40af";
            colorFin = "#0ea5e9";
        } else if ("Apuestas y Deportes".equalsIgnoreCase(categoria)) {
            colorInicio = "#991b1b";
            colorFin = "#f59e0b";
        } else {
            colorInicio = "#1e293b";
            colorFin = "#4f46e5";
        }

        String textoSeguro = escaparXml(etiqueta.length() > 16 ? etiqueta.substring(0, 16) : etiqueta);
        String categoriaSegura = escaparXml(categoria != null ? categoria : "Servicio");
        String monograma = escaparXml(etiqueta.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT));
        if (monograma.length() > 3) {
            monograma = monograma.substring(0, 3);
        } else if (monograma.isEmpty()) {
            monograma = "GP";
        }

        String svg = "<svg xmlns='http://www.w3.org/2000/svg' width='320' height='140' viewBox='0 0 320 140'>"
                + "<defs><linearGradient id='g' x1='0%' y1='0%' x2='100%' y2='100%'>"
                + "<stop offset='0%' stop-color='" + colorInicio + "'/>"
                + "<stop offset='100%' stop-color='" + colorFin + "'/>"
                + "</linearGradient></defs>"
                + "<rect width='320' height='140' rx='14' fill='url(#g)'/>"
                + "<circle cx='286' cy='24' r='44' fill='rgba(255,255,255,0.10)'/>"
                + "<circle cx='262' cy='124' r='32' fill='rgba(255,255,255,0.08)'/>"
                + "<rect x='20' y='24' width='52' height='52' rx='12' fill='rgba(255,255,255,0.18)'/>"
                + "<text x='46' y='57' text-anchor='middle' fill='#ffffff' font-family='Arial,sans-serif' font-size='20' font-weight='700'>" + monograma + "</text>"
                + "<text x='86' y='48' fill='#ffffff' font-family='Arial,sans-serif' font-size='20' font-weight='700'>" + textoSeguro + "</text>"
                + "<text x='86' y='71' fill='rgba(255,255,255,0.88)' font-family='Arial,sans-serif' font-size='12'>" + categoriaSegura + "</text>"
                + "<text x='20' y='118' fill='rgba(255,255,255,0.78)' font-family='Arial,sans-serif' font-size='11' font-weight='600'>GESTOPAGO VERIFICADO</text>"
                + "</svg>";

        return "data:image/svg+xml;base64," + Base64.getEncoder().encodeToString(svg.getBytes(StandardCharsets.UTF_8));
    }

    private String escaparXml(String texto) {
        return texto
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    private BigDecimal parsePrecio(String precioTexto) {
        if (precioTexto == null || precioTexto.isBlank()) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(precioTexto.trim());
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    private String clasificarCategoria(CatProductXmlDto.ProductXmlItem p, BigDecimal precio) {
        String idCat = p.getIdCatTipoServicio() != null ? p.getIdCatTipoServicio().trim() : "";
        String tipoFront = p.getTipoFront() != null ? p.getTipoFront().trim() : "";
        String tipoRef = p.getTipoReferencia() != null ? p.getTipoReferencia().trim() : "";

        if (!idCat.isEmpty()) {
            switch (idCat) {
                case "1":
                    return ("2".equals(tipoFront) || "b".equalsIgnoreCase(tipoRef))
                            ? "Finanzas y Envíos"
                            : "Recargas y Telefonía";
                case "2":
                case "3":
                case "4":
                case "12":
                case "13":
                    return "Recargas y Telefonía";
                case "19":
                    return "Internet Móvil y Hogar";
                case "5":
                    return "Pago de Servicios";
                case "15":
                    return "Agua Potable";
                case "7":
                    return "Gobierno e Impuestos";
                case "8":
                case "50":
                case "60":
                    return "Finanzas y Envíos";
                case "9":
                    return "Ventas por Catálogo";
                case "10":
                    return "Tarjetas de Regalo y Software";
                case "11":
                    return "Entretenimiento";
                case "16":
                    return "Apuestas y Deportes";
                case "18":
                    return "Transporte y Peaje";
                default:
                    break;
            }
        }

        String servicio = p.getServicio() != null ? p.getServicio().toUpperCase(Locale.ROOT) : "";
        String nombre = p.getNombreProducto() != null ? p.getNombreProducto().toUpperCase(Locale.ROOT) : "";
        String texto = servicio + " " + nombre;

        if (texto.contains("CINE") || texto.contains("NETFLIX") || texto.contains("SPOTIFY")
                || texto.contains("XBOX") || texto.contains("PLAYSTATION") || texto.contains("STEAM")
                || texto.contains("NINTENDO") || texto.contains("PRIME") || texto.contains("DISNEY")) {
            return "Entretenimiento";
        }
        if ("2".equals(tipoFront) || precio.compareTo(BigDecimal.ZERO) == 0
                || texto.contains("CFE") || texto.contains("TELMEX") || texto.contains("AGUA")
                || texto.contains("GAS") || texto.contains("IZZI") || texto.contains("TOTALPLAY")
                || texto.contains("MEGACABLE") || texto.contains("SKY")) {
            return "Pago de Servicios";
        }
        if (texto.contains("TELCEL") || texto.contains("AT&T") || texto.contains("AT-T")
                || texto.contains("MOVISTAR") || texto.contains("UNEFON")
                || texto.contains("BAIT") || texto.contains("VIRGIN")
                || texto.contains("ABIB") || texto.contains("RECARGA")) {
            return "Recargas y Telefonía";
        }
        return "Servicios Digitales";
    }

    private String construirDescripcion(CatProductXmlDto.ProductXmlItem p, String nombreFinal,
                                        String servicioNombre, BigDecimal precio) {
        if (p.getLegend() != null && !p.getLegend().isBlank()) {
            return p.getLegend().trim();
        }
        boolean esVariable = "2".equals(p.getTipoFront()) || precio.compareTo(BigDecimal.ZERO) == 0;
        if (esVariable) {
            return "Pago de servicio " + servicioNombre + " con monto abierto desde $1.00 MXN.";
        }
        return nombreFinal + " de " + servicioNombre + " por $" + precio.setScale(2, RoundingMode.HALF_UP) + " MXN.";
    }

    private boolean coincideBusqueda(CatProductJsonDto p, String busquedaLower) {
        return contiene(p.getNombreProducto(), busquedaLower)
                || contiene(p.getServicio(), busquedaLower)
                || contiene(p.getDescripcion(), busquedaLower)
                || contiene(p.getCategoria(), busquedaLower)
                || contiene(p.getIdProducto(), busquedaLower);
    }

    private boolean contiene(String campo, String busquedaLower) {
        return campo != null && campo.toLowerCase(Locale.ROOT).contains(busquedaLower);
    }

    private boolean coincide(CatProductXmlDto.ProductXmlItem p, String idServicio, String idProducto) {
        if (idProducto == null || p.getIdProducto() == null) {
            return false;
        }
        boolean matchProducto = idProducto.trim().equalsIgnoreCase(p.getIdProducto().trim());
        if (!matchProducto) {
            return false;
        }
        if (idServicio == null || idServicio.isBlank()) {
            return true;
        }
        return p.getIdServicio() != null && idServicio.trim().equalsIgnoreCase(p.getIdServicio().trim());
    }

    private List<CatProductXmlDto.ProductXmlItem> obtenerCatalogoRespaldo() {
        List<CatProductXmlDto.ProductXmlItem> desdeCsv = GestoPagoCsvCatalogLoader.cargarComoXmlItems();
        if (!desdeCsv.isEmpty()) {
            return desdeCsv;
        }

        List<CatProductXmlDto.ProductXmlItem> lista = new ArrayList<>();

        CatProductXmlDto.ProductXmlItem abib100 = new CatProductXmlDto.ProductXmlItem();
        abib100.setIdServicio("2284");
        abib100.setServicio("ABIB");
        abib100.setIdProducto("14302");
        abib100.setNombreProducto("ABIB 100");
        abib100.setPrecio("100.0");
        abib100.setTipoFront("1");
        lista.add(abib100);

        CatProductXmlDto.ProductXmlItem abib50 = new CatProductXmlDto.ProductXmlItem();
        abib50.setIdServicio("2284");
        abib50.setServicio("ABIB");
        abib50.setIdProducto("14293");
        abib50.setNombreProducto("ABIB 50");
        abib50.setPrecio("50.0");
        abib50.setTipoFront("1");
        lista.add(abib50);

        CatProductXmlDto.ProductXmlItem cinepolis = new CatProductXmlDto.ProductXmlItem();
        cinepolis.setIdServicio("151");
        cinepolis.setServicio("Cinepolis");
        cinepolis.setIdProducto("5896");
        cinepolis.setNombreProducto("Cinepolis 3D - IMAX (1 boleto)");
        cinepolis.setPrecio("105.0");
        cinepolis.setTipoFront("1");
        lista.add(cinepolis);

        CatProductXmlDto.ProductXmlItem cfe = new CatProductXmlDto.ProductXmlItem();
        cfe.setIdServicio("100");
        cfe.setServicio("CFE");
        cfe.setIdProducto("1001");
        cfe.setNombreProducto("CFE Pago de Luz");
        cfe.setPrecio("0.0");
        cfe.setTipoFront("2");
        lista.add(cfe);

        CatProductXmlDto.ProductXmlItem telmex = new CatProductXmlDto.ProductXmlItem();
        telmex.setIdServicio("101");
        telmex.setServicio("Telmex");
        telmex.setIdProducto("1002");
        telmex.setNombreProducto("Telmex Recibo");
        telmex.setPrecio("0.0");
        telmex.setTipoFront("2");
        lista.add(telmex);

        return lista;
    }
}
