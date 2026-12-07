package com.proyecto.servicios.service.sf.Impl;

import com.proyecto.servicios.entity.sf.EstadoTransaccion;
import com.proyecto.servicios.entity.sf.Transaccion;
import com.proyecto.servicios.service.sf.TicketEmailService;
import com.proyecto.servicios.util.DataMaskingUtils;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

@Service
@Slf4j
public class TicketEmailServiceImpl implements TicketEmailService {

    private static final DateTimeFormatter FECHA_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${spring.mail.host:}")
    private String mailHost;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${spring.mail.webhook.url:}")
    private String mailWebhookUrl;

    @Value("${app.mail.from:no-reply@gestopago.local}")
    private String mailFrom;

    @Override
    public boolean enviarTicketTransaccion(Transaccion transaccion, String correoDestino) {
        if (transaccion == null || correoDestino == null || correoDestino.isBlank()) {
            log.warn("No es posible enviar ticket: transacción o correo destino vacío.");
            return false;
        }

        String correoLimpio = correoDestino.trim();
        String correoMask = DataMaskingUtils.maskCorreo(correoLimpio);
        String producto = nonBlankOr(transaccion.getNombreProducto(), transaccion.getNombreServicio(), "Servicio GestoPago");
        boolean rechazada = esRechazada(transaccion.getEstatus());
        String asunto = (rechazada ? "Ticket de compra rechazada GestoPago - " : "Ticket de compra GestoPago - ")
                + producto + " (" + nonBlankOr(transaccion.getFolio(), "N/A") + ")";
        String cuerpoHtml = construirHtmlTicket(transaccion);

        if (mailWebhookUrl != null && !mailWebhookUrl.isBlank()) {
            if (enviarViaWebhookHttps(correoLimpio, correoMask, asunto, cuerpoHtml, transaccion.getFolio())) {
                return true;
            }
        }

        if (mailSender == null || mailHost == null || mailHost.isBlank()
                || mailUsername == null || mailUsername.isBlank()) {
            log.info("[DEV-TICKET-EMAIL] Ticket para {} | Folio={} | Producto={} | Monto=${} | Leyenda={}",
                    correoMask,
                    transaccion.getFolio(),
                    producto,
                    formatearMonto(transaccion.getMonto()),
                    nonBlankOr(transaccion.getLeyendaProducto(), "Sin leyenda"));
            return false;
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            String fromAddress = (mailFrom != null && !mailFrom.isBlank()) ? mailFrom : mailUsername;
            helper.setFrom(fromAddress);
            helper.setTo(correoLimpio);
            helper.setSubject(asunto);
            helper.setText(cuerpoHtml, true);
            mailSender.send(message);
            log.info("Ticket de compra enviado por SMTP a {} (folio={})", correoMask, transaccion.getFolio());
            return true;
        } catch (Exception e) {
            log.warn("No fue posible enviar el ticket por SMTP a {} (folio={}): {}",
                    correoMask, transaccion.getFolio(), e.getMessage());
            return false;
        }
    }

    private boolean enviarViaWebhookHttps(String correoDestino, String correoMask, String asunto,
                                          String cuerpoHtml, String folio) {
        try {
            SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(5000);
            factory.setReadTimeout(8000);
            RestTemplate rt = new RestTemplate(factory);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> payload = Map.of(
                    "to", correoDestino,
                    "subject", asunto,
                    "html", cuerpoHtml,
                    "folio", folio != null ? folio : "",
                    "type", "TICKET"
            );

            ResponseEntity<String> response = rt.postForEntity(
                    mailWebhookUrl.trim(),
                    new HttpEntity<>(payload, headers),
                    String.class
            );
            int code = response.getStatusCode().value();
            if (code >= 200 && code < 400) {
                log.info("Ticket de compra enviado por Mail Webhook HTTPS a {} (folio={}, status={})",
                        correoMask, folio, code);
                return true;
            }
            log.warn("Mail Webhook HTTPS devolvió status {} al enviar ticket para {}", code, correoMask);
        } catch (Exception e) {
            log.warn("Falla en Mail Webhook HTTPS al enviar ticket para {} ({}); intentando fallback SMTP si existe.",
                    correoMask, e.getMessage());
        }
        return false;
    }

    public String construirHtmlTicket(Transaccion tx) {
        String folio = nonBlankOr(tx.getFolio(), "N/A");
        String servicio = nonBlankOr(tx.getNombreServicio(), tx.getIdServicio(), "Servicio");
        String producto = nonBlankOr(tx.getNombreProducto(), tx.getIdProducto(), "Producto GestoPago");
        String autorizacion = nonBlankOr(tx.getNumAutorizacionProveedor(), "N/A");
        String cuentaMask = nonBlankOr(DataMaskingUtils.maskNumeroCuenta(tx.getNumeroCuenta()), "N/A");
        String refMask = nonBlankOr(DataMaskingUtils.maskReferencia(tx.getReferencia()), "N/A");
        String monto = formatearMonto(tx.getMonto());

        LocalDateTime fechaRef = tx.getFechaActualizacion() != null
                ? tx.getFechaActualizacion()
                : (tx.getFechaCreacion() != null ? tx.getFechaCreacion() : LocalDateTime.now());
        String fechaTexto = fechaRef.format(FECHA_FMT);

        EstadoTransaccion est = tx.getEstatus();
        boolean rechazada = esRechazada(est);
        String estatusLabel;
        if (est == EstadoTransaccion.CONCILIADA_EXITOSA) {
            estatusLabel = "CONCILIADA EXITOSA";
        } else if (est == EstadoTransaccion.CONCILIADA_REEMBOLSADA) {
            estatusLabel = "CONCILIADA REEMBOLSADA";
        } else if (est == EstadoTransaccion.FALLIDA) {
            estatusLabel = "RECHAZADA · SALDO REEMBOLSADO";
        } else {
            estatusLabel = est != null ? est.name() : "EXITOSA";
        }

        String badgeStyle = rechazada
                ? "background:#fee2e2;color:#b91c1c"
                : "background:#dcfce7;color:#15803d";
        String importeTitulo = rechazada ? "Importe Reembolsado a tu Cuenta" : "Importe Total Pagado";
        String motivoRechazo = rechazada ? nonBlankOr(tx.getMotivoFallo(), tx.getMensajeProveedor()) : "";
        String bloqueMotivoHtml = rechazada && !motivoRechazo.isEmpty()
                ? "<div style='margin-top:16px;padding:12px 16px;background:#fef2f2;border-left:4px solid #dc2626;border-radius:8px'>"
                        + "<div style='font-size:12px;font-weight:700;color:#b91c1c;text-transform:uppercase;margin-bottom:4px'>"
                        + "Motivo del rechazo</div>"
                        + "<p style='margin:0;font-size:13px;line-height:1.5;color:#7f1d1d'>" + escaparHtml(motivoRechazo) + "</p>"
                        + "</div>"
                : "";

        String leyenda = nonBlankOr(
                tx.getLeyendaProducto(),
                "Conserva tu comprobante de pago para cualquier aclaración con " + servicio + "."
        );

        return "<div style='font-family:Arial,Helvetica,sans-serif;max-width:560px;margin:0 auto;padding:0;"
                + "border:1px solid #cbd5e1;border-radius:14px;overflow:hidden;background:#ffffff;color:#0f172a'>"
                + "<div style='background:#0f172a;padding:22px 24px;color:#ffffff'>"
                + "<div style='font-size:12px;letter-spacing:1px;text-transform:uppercase;color:#93c5fd;font-weight:700'>Comprobante Digital</div>"
                + "<h1 style='margin:6px 0 4px;font-size:21px;color:#ffffff'>GestoPago Digital - Ticket de Compra</h1>"
                + "<span style='display:inline-block;margin-top:6px;padding:4px 10px;border-radius:999px;"
                + badgeStyle + ";font-size:12px;font-weight:700'>" + escaparHtml(estatusLabel) + "</span>"
                + "</div>"
                + "<div style='padding:22px 24px'>"
                + "<div style='background:#f8fafc;border:1px solid #e2e8f0;border-radius:10px;padding:14px 18px;margin-bottom:18px'>"
                + "<div style='font-size:11px;font-weight:700;color:#64748b;text-transform:uppercase'>" + importeTitulo + "</div>"
                + "<div style='font-size:26px;font-weight:800;color:#0f172a;margin-top:4px'>$" + escaparHtml(monto) + " MXN</div>"
                + "</div>"
                + "<table style='width:100%;border-collapse:collapse;font-size:13px'>"
                + filaHtml("Folio de operación", folio)
                + filaHtml("Fecha y hora", fechaTexto)
                + filaHtml("Servicio / Proveedor", servicio)
                + filaHtml("Producto adquirido", producto)
                + filaHtml("Referencia / Teléfono", refMask)
                + filaHtml("Cuenta de cargo", cuentaMask)
                + filaHtml("Autorización GestoPago", autorizacion)
                + filaHtml("Estatus", estatusLabel)
                + "</table>"
                + bloqueMotivoHtml
                + "<div style='margin-top:20px;padding:14px 16px;background:#eff6ff;border-left:4px solid #2563eb;border-radius:8px'>"
                + "<div style='font-size:12px;font-weight:700;color:#1d4ed8;text-transform:uppercase;margin-bottom:6px'>"
                + "Leyenda e instrucciones del producto"
                + "</div>"
                + "<p style='margin:0;font-size:13px;line-height:1.55;color:#1e293b'>" + escaparHtml(leyenda) + "</p>"
                + "</div>"
                + "<p style='margin:18px 0 0;font-size:11px;color:#64748b;text-align:center'>"
                + "Este ticket fue generado automáticamente por GestoPago Digital. Conserva este comprobante."
                + "</p>"
                + "</div>"
                + "</div>";
    }

    private boolean esRechazada(EstadoTransaccion estatus) {
        return estatus == EstadoTransaccion.FALLIDA || estatus == EstadoTransaccion.CONCILIADA_REEMBOLSADA;
    }

    private String filaHtml(String etiqueta, String valor) {
        return "<tr>"
                + "<td style='padding:8px 4px;border-bottom:1px solid #f1f5f9;color:#475569;font-weight:600'>" + escaparHtml(etiqueta) + "</td>"
                + "<td style='padding:8px 4px;border-bottom:1px solid #f1f5f9;color:#0f172a;font-weight:700;text-align:right'>" + escaparHtml(valor) + "</td>"
                + "</tr>";
    }

    private String formatearMonto(BigDecimal monto) {
        if (monto == null) {
            return "0.00";
        }
        return monto.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private String nonBlankOr(String... values) {
        if (values == null) {
            return "";
        }
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return "";
    }

    private String escaparHtml(String texto) {
        if (texto == null) {
            return "";
        }
        return texto.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
