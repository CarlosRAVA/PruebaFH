package com.proyecto.servicios.security;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;

@Component
public class TotpUtil {

    private static final long TIME_STEP_SECONDS = 30L;
    private static final int DIGITS = 6;
    private static final int SECRET_BYTES = 20;
    private static final int MODULUS = 1_000_000;
    private static final String BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final String HMAC_ALGORITHM = "HmacSHA1";

    private final SecureRandom secureRandom = new SecureRandom();

    public String generarSecretoBase32() {
        byte[] buffer = new byte[SECRET_BYTES];
        secureRandom.nextBytes(buffer);
        return encodeBase32(buffer);
    }

    public String generarOtpAuthUrl(String correo, String issuer, String secretBase32) {
        String encodedIssuer = urlEncode(issuer);
        String encodedAccount = urlEncode(correo);
        return "otpauth://totp/" + encodedIssuer + ":" + encodedAccount
                + "?secret=" + secretBase32
                + "&issuer=" + encodedIssuer
                + "&algorithm=SHA1&digits=" + DIGITS + "&period=" + TIME_STEP_SECONDS;
    }

    public String generarCodigoActual(String secretBase32) {
        long timeStep = Instant.now().getEpochSecond() / TIME_STEP_SECONDS;
        return generarCodigoEnPaso(secretBase32, timeStep);
    }

    public String generarCodigoEnPaso(String secretBase32, long timeStep) {
        byte[] keyBytes = decodeBase32(secretBase32);
        byte[] counterBytes = ByteBuffer.allocate(8).putLong(timeStep).array();
        byte[] hash = hmacSha1(keyBytes, counterBytes);
        int offset = hash[hash.length - 1] & 0x0F;
        int binary = ((hash[offset] & 0x7F) << 24)
                | ((hash[offset + 1] & 0xFF) << 16)
                | ((hash[offset + 2] & 0xFF) << 8)
                | (hash[offset + 3] & 0xFF);
        int otp = binary % MODULUS;
        return String.format("%0" + DIGITS + "d", otp);
    }

    public Long verificarCodigoYObtenerPaso(String secretBase32, String codigoIngresado, long epochSeconds) {
        if (secretBase32 == null || secretBase32.isBlank() || codigoIngresado == null) {
            return null;
        }
        String codigoLimpio = codigoIngresado.trim();
        if (!codigoLimpio.matches("^[0-9]{6}$")) {
            return null;
        }
        long pasoActual = epochSeconds / TIME_STEP_SECONDS;
        long[] offsets = {0L, -1L, 1L};
        for (long offset : offsets) {
            long pasoEvaluado = pasoActual + offset;
            if (pasoEvaluado < 0) {
                continue;
            }
            String esperado = generarCodigoEnPaso(secretBase32, pasoEvaluado);
            if (constantTimeEquals(esperado, codigoLimpio)) {
                return pasoEvaluado;
            }
        }
        return null;
    }

    private byte[] hmacSha1(byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(key, HMAC_ALGORITHM));
            return mac.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No fue posible calcular HMAC-SHA1 para TOTP", e);
        }
    }

    private String encodeBase32(byte[] data) {
        StringBuilder result = new StringBuilder((data.length * 8 + 4) / 5);
        int buffer = 0;
        int bitsLeft = 0;
        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xFF);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                int index = (buffer >> (bitsLeft - 5)) & 0x1F;
                result.append(BASE32_ALPHABET.charAt(index));
                bitsLeft -= 5;
            }
        }
        if (bitsLeft > 0) {
            int index = (buffer << (5 - bitsLeft)) & 0x1F;
            result.append(BASE32_ALPHABET.charAt(index));
        }
        return result.toString();
    }

    private byte[] decodeBase32(String base32) {
        String clean = base32.trim().replace("=", "").replace(" ", "").toUpperCase(Locale.ROOT);
        byte[] output = new byte[clean.length() * 5 / 8];
        int buffer = 0;
        int bitsLeft = 0;
        int count = 0;
        for (int i = 0; i < clean.length(); i++) {
            int val = BASE32_ALPHABET.indexOf(clean.charAt(i));
            if (val < 0) {
                throw new IllegalArgumentException("Carácter Base32 inválido en secreto TOTP");
            }
            buffer = (buffer << 5) | val;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                output[count++] = (byte) ((buffer >> (bitsLeft - 8)) & 0xFF);
                bitsLeft -= 8;
            }
        }
        if (count == output.length) {
            return output;
        }
        byte[] trimmed = new byte[count];
        System.arraycopy(output, 0, trimmed, 0, count);
        return trimmed;
    }

    private boolean constantTimeEquals(String a, String b) {
        if (a.length() != b.length()) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= a.charAt(i) ^ b.charAt(i);
        }
        return diff == 0;
    }

    private String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}

