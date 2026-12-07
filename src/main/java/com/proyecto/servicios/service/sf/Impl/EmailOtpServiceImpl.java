package com.proyecto.servicios.service.sf.Impl;

import com.proyecto.servicios.exceptions.BusinessException;
import com.proyecto.servicios.service.sf.EmailOtpService;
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

import java.nio.charset.StandardCharsets;
import java.util.Map;

@Service
@Slf4j
public class EmailOtpServiceImpl implements EmailOtpService {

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

    @Value("${app.mail.strict:false}")
    private boolean mailStrict;

    @Override
    public boolean enviarCodigoOtp(String correoDestino, String codigoOtp, String plataforma, int minutosVigencia) {
        String correoMask = DataMaskingUtils.maskCorreo(correoDestino);
        String asunto = "Tu código de verificación GestoPago (6 dígitos)";
        String cuerpoHtml = construirHtmlOtp(codigoOtp, plataforma, minutosVigencia);

        if (mailWebhookUrl != null && !mailWebhookUrl.isBlank()) {
            if (enviarViaWebhookHttps(correoDestino, correoMask, asunto, cuerpoHtml, codigoOtp, plataforma)) {
                return true;
            }
        }

        if (mailSender == null || mailHost == null || mailHost.isBlank()
                || mailUsername == null || mailUsername.isBlank()) {
            log.warn("[DEV-OTP-EMAIL] SMTP/Webhook no configurado; OTP 2FA para {} (plataforma={}): {} (válido {} min)",
                    correoMask, plataforma, codigoOtp, minutosVigencia);
            if (mailStrict) {
                throw new BusinessException("El servidor de correo SMTP/Webhook no está configurado para enviar códigos OTP.");
            }
            return false;
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            String fromAddress = (mailFrom != null && !mailFrom.isBlank()) ? mailFrom : mailUsername;
            helper.setFrom(fromAddress);
            helper.setTo(correoDestino);
            helper.setSubject(asunto);
            helper.setText(cuerpoHtml, true);
            mailSender.send(message);
            log.info("Código OTP de 6 dígitos enviado por correo SMTP a {} (plataforma={})", correoMask, plataforma);
            return true;
        } catch (Exception e) {
            log.error("No fue posible enviar el correo OTP por SMTP a {}: {}", correoMask, e.getMessage());
            if (mailStrict) {
                throw new BusinessException("No fue posible enviar el código OTP al correo electrónico. Intente nuevamente.");
            }
            return false;
        }
    }

    private boolean enviarViaWebhookHttps(String correoDestino, String correoMask, String asunto,
                                          String cuerpoHtml, String codigoOtp, String plataforma) {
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
                    "code", codigoOtp,
                    "platform", plataforma != null ? plataforma : "WEB"
            );

            ResponseEntity<String> response = rt.postForEntity(
                    mailWebhookUrl.trim(),
                    new HttpEntity<>(payload, headers),
                    String.class
            );
            int code = response.getStatusCode().value();
            if (code >= 200 && code < 400) {
                log.info("Código OTP de 6 dígitos enviado por Mail Webhook HTTPS a {} (status={})", correoMask, code);
                return true;
            }
            log.warn("Mail Webhook HTTPS devolvió status {} para {}", code, correoMask);
        } catch (Exception e) {
            log.warn("Falla en Mail Webhook HTTPS para {} ({}); intentando fallback SMTP si existe.", correoMask, e.getMessage());
        }
        return false;
    }

    private String construirHtmlOtp(String codigoOtp, String plataforma, int minutosVigencia) {
        return "<div style='font-family:Arial,sans-serif;max-width:480px;margin:0 auto;padding:24px;"
                + "border:1px solid #e2e8f0;border-radius:12px;background:#ffffff;color:#0f172a'>"
                + "<h2 style='margin:0 0 12px;color:#1d4ed8'>Verificación en dos pasos - GestoPago</h2>"
                + "<p style='font-size:14px;line-height:1.5'>Se solicitó un acceso desde la plataforma "
                + "<strong>" + escaparHtml(plataforma) + "</strong>. Ingresa el siguiente código de 6 dígitos:</p>"
                + "<div style='margin:20px 0;padding:16px;text-align:center;background:#eff6ff;border-radius:10px;"
                + "font-family:monospace;font-size:32px;font-weight:bold;letter-spacing:8px;color:#1e3a8a'>"
                + escaparHtml(codigoOtp)
                + "</div>"
                + "<p style='font-size:13px;color:#475569'>Este código caduca en <strong>" + minutosVigencia
                + " minutos</strong> y admite un máximo de 3 intentos. Nunca compartas este código.</p>"
                + "</div>";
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
