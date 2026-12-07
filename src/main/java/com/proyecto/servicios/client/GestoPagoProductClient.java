package com.proyecto.servicios.client;

import com.proyecto.servicios.entity.gestopago.GestoPagoToken;
import com.proyecto.servicios.model.gestopago.CatProductXmlDto;
import com.proyecto.servicios.service.GestoPagoTokenService;
import com.proyecto.servicios.util.XmlSecurityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;

import java.nio.charset.StandardCharsets;

@Component
public class GestoPagoProductClient {
    private static final Logger log = LoggerFactory.getLogger(GestoPagoProductClient.class);
    private final RestTemplate restTemplate;

    @Value("${gestopago.auth.url}")
    private String baseUrl;

    @Value("${gestopago.service.getProductList}")
    private String endpointPath;

    @Value("${gestopago.auth.id-distribuidor}")
    private Integer idDistribuidor;

    @Value("${gestopago.auth.codigo-dispositivo}")
    private String codigoDispositivo;

    @Value("${external.service.token:}")
    private String configuredToken;

    @Autowired
    private GestoPagoTokenService gestoPagoTokenService;

    @Autowired
    public GestoPagoProductClient(
            @Value("${service.externo.timeout.connect:5000}") int connectTimeoutMs,
            @Value("${service.externo.timeout.read:20000}") int readTimeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(Math.max(readTimeoutMs, 20000));
        RestTemplate rt = new RestTemplate(factory);
        rt.getMessageConverters().removeIf(c -> c instanceof StringHttpMessageConverter);
        rt.getMessageConverters().add(0, new StringHttpMessageConverter(StandardCharsets.UTF_8));
        this.restTemplate = rt;
    }

    public GestoPagoProductClient() {
        this(5000, 20000);
    }

    public CatProductXmlDto getProductListXml() {
        String url = baseUrl + endpointPath;
        log.info("Iniciando invocación GET a {}", url);
        try {
            String bearerToken = resolverToken();
            CatProductXmlDto resultado = ejecutarConsultaCatalogo(url, bearerToken);

            // Si GestoPago devolvió un rechazo explícito de origen/IP (ej. CODIGO 05), NO reintentar autenticación innecesariamente.
            if (resultado != null && resultado.getMensaje() != null && resultado.getMensaje().getCodigo() != null) {
                String codigo = resultado.getMensaje().getCodigo().trim();
                if ("05".equals(codigo)) {
                    log.error("GestoPago rechazó getProductList.do con CODIGO=05 (IP pública actual no autorizada en lista blanca del distribuidor {}).", idDistribuidor);
                    throw new RuntimeException("GestoPago rechazó la consulta (CODIGO 05: IP pública no autorizada en lista blanca).");
                }
            }

            // Si GestoPago respondió 200 pero sin productos (posible token vencido), renovamos token y reintentamos una vez.
            if (resultado == null || resultado.getProducts() == null || resultado.getProducts().isEmpty()) {
                log.warn("GestoPago devolvió catálogo vacío; forzando renovación de token y reintentando una vez...");
                gestoPagoTokenService.forzarRenovacionToken();
                String nuevoToken = resolverToken();
                resultado = ejecutarConsultaCatalogo(url, nuevoToken);
            }

            int total = (resultado != null && resultado.getProducts() != null) ? resultado.getProducts().size() : 0;
            log.info("Catálogo real de GestoPago cargado exitosamente ({} productos).", total);
            return resultado;
        } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.Forbidden e) {
            log.warn("Token rechazado por GestoPago (HTTP {}); intentando renovación automática y reintento único...", e.getStatusCode());
            try {
                gestoPagoTokenService.forzarRenovacionToken();
                String nuevoToken = resolverToken();
                CatProductXmlDto reintento = ejecutarConsultaCatalogo(url, nuevoToken);
                int total = (reintento != null && reintento.getProducts() != null) ? reintento.getProducts().size() : 0;
                log.info("Catálogo real de GestoPago cargado tras renovar token ({} productos).", total);
                return reintento;
            } catch (Exception retryEx) {
                log.error("Falla persistente al obtener catálogo de GestoPago tras renovar token: {}", retryEx.getMessage());
                throw new RuntimeException("Error de autenticación con el proveedor externo", retryEx);
            }
        } catch (ResourceAccessException e) {
            log.error("Timeout de comunicación con servicio externo: {}", e.getMessage());
            throw new RuntimeException("Timeout al conectar con el servicio externo", e);
        } catch (RestClientResponseException e) {
            log.error("Respuesta no exitosa HTTP {} al consultar catálogo (sin exponer secretos)", e.getStatusCode());
            throw new RuntimeException("Falla en respuesta del servicio externo (HTTP " + e.getStatusCode() + ")", e);
        } catch (Exception e) {
            log.error("Error al consultar/parsear catálogo de GestoPago: {}", e.getMessage());
            throw new RuntimeException("Error de comunicación con el servicio externo", e);
        }
    }

    private CatProductXmlDto ejecutarConsultaCatalogo(String url, String bearerToken) throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(bearerToken);
        headers.setAccept(MediaType.parseMediaTypes("application/xml, text/xml, application/json"));

        HttpEntity<Void> entity = new HttpEntity<>(headers);
        ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.GET, entity, String.class);

        if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
            String body = response.getBody();
            log.info("Respuesta de getProductList recibida ({} bytes). Parseando XML de forma segura...", body.length());
            return XmlSecurityUtils.unmarshalSecure(body, CatProductXmlDto.class);
        }
        throw new RuntimeException("Respuesta no exitosa: " + response.getStatusCode());
    }

    private String resolverToken() {
        if (configuredToken != null && !configuredToken.isBlank()) {
            return configuredToken.trim();
        }
        return gestoPagoTokenService.obtenerTokenActivo(idDistribuidor, codigoDispositivo)
                .map(GestoPagoToken::getToken)
                .filter(t -> t != null && !t.isBlank())
                .orElseGet(() -> {
                    log.info("No había token de GestoPago en BD al consultar catálogo; solicitando token...");
                    gestoPagoTokenService.renovarToken();
                    return gestoPagoTokenService.obtenerTokenActivo(idDistribuidor, codigoDispositivo)
                            .map(GestoPagoToken::getToken)
                            .filter(t -> t != null && !t.isBlank())
                            .orElseThrow(() -> new RuntimeException("No hay token activo de GestoPago registrado en BD"));
                });
    }
}
