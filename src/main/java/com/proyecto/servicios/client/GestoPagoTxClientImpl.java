package com.proyecto.servicios.client;

import com.proyecto.servicios.entity.gestopago.GestoPagoToken;
import com.proyecto.servicios.exceptions.ExternalServiceException;
import com.proyecto.servicios.exceptions.ExternalServiceTimeoutException;
import com.proyecto.servicios.model.gestopago.GestoPagoTxResult;
import com.proyecto.servicios.model.gestopago.GestoPagoTxXmlResponse;
import com.proyecto.servicios.service.GestoPagoTokenService;
import com.proyecto.servicios.util.DataMaskingUtils;
import com.proyecto.servicios.util.XmlSecurityUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
@Slf4j
public class GestoPagoTxClientImpl implements GestoPagoTxClient {

    private final GestoPagoTokenService tokenService;
    private final RestTemplate restTemplate;

    @Value("${gestopago.service.send-tx.url:https://gestopago.portalventas.net/sistema/service/sendTx.do}")
    private String sendTxUrl;

    @Value("${gestopago.service.send-tx.token:}")
    private String configuredToken;

    @Value("${gestopago.auth.id-distribuidor:83}")
    private Integer idDistribuidor;

    @Value("${gestopago.auth.codigo-dispositivo:GPS83-TPV-17}")
    private String codigoDispositivo;

    @Autowired
    public GestoPagoTxClientImpl(
            GestoPagoTokenService tokenService,
            @Value("${gestopago.service.send-tx.timeout-connect:5000}") int connectTimeoutMs,
            @Value("${gestopago.service.send-tx.timeout-read:8000}") int readTimeoutMs) {
        this.tokenService = tokenService;
        this.restTemplate = crearRestTemplate(connectTimeoutMs, readTimeoutMs);
    }

    public GestoPagoTxClientImpl(GestoPagoTokenService tokenService) {
        this(tokenService, 5000, 8000);
    }

    private static RestTemplate crearRestTemplate(int connectTimeoutMs, int readTimeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);
        return new RestTemplate(factory);
    }

    @Override
    public GestoPagoTxResult enviarTransaccion(String idServicio, String idProducto, BigDecimal monto,
                                              String referencia, String folio) {
        String token = resolverToken();
        log.info("Iniciando llamada a Gestopago sendTx.do [folio={}, servicio={}, producto={}, monto={}, ref={}, token={}]",
                folio, idServicio, idProducto, monto, DataMaskingUtils.maskReferencia(referencia), DataMaskingUtils.maskToken(token));

        try {
            return ejecutarLlamadaSendTx(idServicio, idProducto, monto, referencia, folio, token);
        } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.Forbidden e) {
            log.warn("Token de Gestopago expirado o denegado (HTTP {}). Intentando renovación automática y reintento único...", e.getStatusCode());
            tokenService.forzarRenovacionToken();
            String nuevoToken = resolverToken();
            try {
                return ejecutarLlamadaSendTx(idServicio, idProducto, monto, referencia, folio, nuevoToken);
            } catch (ResourceAccessException timeoutEx) {
                log.error("Timeout en reintento con Gestopago sendTx.do para folio={}", folio);
                throw new ExternalServiceTimeoutException(
                        "Tiempo de espera agotado al comunicar con Gestopago tras renovación de token. La transacción pasa a estado EN_CONCILIACION.");
            } catch (Exception ex) {
                log.error("Falla persistente de autenticación con el proveedor externo Gestopago: {}", ex.getMessage());
                throw new ExternalServiceException("Error de autenticación o acceso denegado por el proveedor externo Gestopago.", false);
            }
        } catch (ResourceAccessException timeoutEx) {
            log.error("Timeout de conexión o lectura con Gestopago sendTx.do para folio={}", folio);
            throw new ExternalServiceTimeoutException(
                    "Tiempo de espera agotado al conectar con el servicio externo Gestopago. La transacción no se asume fallida y pasa a estado EN_CONCILIACION.");
        } catch (RestClientResponseException ex) {
            log.error("Respuesta no exitosa HTTP {} recibida de Gestopago para folio={}", ex.getStatusCode(), folio);
            if (ex.getStatusCode().is4xxClientError()) {
                throw new ExternalServiceException(
                        "El proveedor externo Gestopago rechazó la solicitud (HTTP " + ex.getStatusCode().value() + ").",
                        false
                );
            }
            throw new ExternalServiceException("Falla en respuesta del servicio externo (HTTP " + ex.getStatusCode() + ")");
        } catch (ExternalServiceTimeoutException timeoutEx) {
            throw timeoutEx;
        } catch (Exception ex) {
            log.error("Error inesperado en comunicación con Gestopago: {}", ex.getMessage(), ex);
            throw new ExternalServiceException("Error inesperado al conectar con el proveedor externo.");
        }
    }

    private GestoPagoTxResult ejecutarLlamadaSendTx(String idServicio, String idProducto, BigDecimal monto,
                                                    String referencia, String folio, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        headers.setBearerAuth(token);
        headers.setAccept(List.of(MediaType.APPLICATION_XML, MediaType.TEXT_XML, MediaType.APPLICATION_JSON));

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("idServicio", idServicio);
        body.add("idProducto", idProducto);
        body.add("monto", monto.setScale(2, RoundingMode.HALF_UP).toString());
        body.add("referencia", referencia);
        body.add("telefono", referencia);
        body.add("folio", folio);

        HttpEntity<MultiValueMap<String, String>> requestEntity = new HttpEntity<>(body, headers);
        ResponseEntity<String> response = restTemplate.exchange(sendTxUrl, HttpMethod.POST, requestEntity, String.class);

        if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
            String xmlBody = response.getBody().trim();
            log.info("Respuesta recibida de Gestopago para folio={} (Longitud: {} caracteres)", folio, xmlBody.length());
            return parsearRespuesta(xmlBody);
        } else {
            throw new ExternalServiceException("Respuesta no exitosa del proveedor: HTTP " + response.getStatusCode());
        }
    }

    GestoPagoTxResult parsearRespuesta(String xmlBody) {
        GestoPagoTxXmlResponse xml = null;
        try {
            xml = XmlSecurityUtils.unmarshalSecure(xmlBody, GestoPagoTxXmlResponse.class);
        } catch (Exception e) {
            log.warn("Falla al parsear XML con JAXB, aplicando extractor regex de respaldo: {}", e.getMessage());
        }

        if (xml != null && ((xml.getNumAutorizacion() != null && !xml.getNumAutorizacion().isBlank())
                || (xml.getCodigoMensaje() != null && !xml.getCodigoMensaje().isBlank()))) {
            if (xml.isExitoso()) {
                return GestoPagoTxResult.exitoso(xml.getNumAutorizacion(), xml.getCodigoMensaje(), xml.getMensaje());
            }
            return GestoPagoTxResult.fallido(xml.getCodigoMensaje(), xml.getMensaje());
        }

        String numAutorizacion = extraerCampo(xmlBody, "NUM_AUTORIZACION");
        String codigoMensaje = extraerCampo(xmlBody, "CODIGO_MENSAJE");
        if (codigoMensaje == null || codigoMensaje.isBlank()) {
            codigoMensaje = extraerCampo(xmlBody, "CODIGO");
        }
        String texto = extraerCampo(xmlBody, "TEXTO");
        String mensaje = (texto != null && !texto.isBlank()) ? texto : extraerCampo(xmlBody, "MENSAJE");
        if (mensaje != null) {
            mensaje = mensaje.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
            if (mensaje.isEmpty()) {
                mensaje = null;
            }
        }

        // Si la respuesta ni siquiera contiene etiquetas válidas de GestoPago (ej. HTML de proxy o respuesta truncada),
        // NO asumimos rechazo definitivo ni reembolsamos automáticamente: pasa a conciliación.
        if ((numAutorizacion == null || numAutorizacion.isBlank())
                && (codigoMensaje == null || codigoMensaje.isBlank())) {
            log.error("Respuesta ambigua o malformada recibida de Gestopago; se requiere conciliación manual.");
            throw new ExternalServiceException(
                    "Se recibió una respuesta ambigua o incompleta del proveedor Gestopago. La operación pasa a verificación.",
                    true
            );
        }

        boolean exitoso = numAutorizacion != null
                && !numAutorizacion.isBlank()
                && !"-1".equals(numAutorizacion.trim())
                && ("00".equals(codigoMensaje) || "01".equals(codigoMensaje));

        return GestoPagoTxResult.builder()
                .exitoso(exitoso)
                .numAutorizacion(numAutorizacion)
                .codigoMensaje(codigoMensaje)
                .mensaje(mensaje != null ? mensaje : "Respuesta procesada")
                .build();
    }

    private String extraerCampo(String xml, String tag) {
        Pattern pattern = Pattern.compile("<" + tag + ">(.*?)</" + tag + ">", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(xml);
        if (matcher.find()) {
            return matcher.group(1).trim();
        }
        return null;
    }

    private String resolverToken() {
        if (configuredToken != null && !configuredToken.isBlank()) {
            return configuredToken.trim();
        }
        return tokenService.obtenerTokenActivo(idDistribuidor, codigoDispositivo)
                .map(GestoPagoToken::getToken)
                .orElseGet(() -> {
                    tokenService.forzarRenovacionToken();
                    return tokenService.obtenerTokenActivo(idDistribuidor, codigoDispositivo)
                            .map(GestoPagoToken::getToken)
                            .orElseThrow(() -> new ExternalServiceException(
                                    "No se encontró token activo de Gestopago antes de enviar la operación.",
                                    false
                            ));
                });
    }
}
