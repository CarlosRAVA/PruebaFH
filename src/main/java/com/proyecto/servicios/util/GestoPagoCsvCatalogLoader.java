package com.proyecto.servicios.util;

import com.proyecto.servicios.entity.mongo.CatProductMongo;
import com.proyecto.servicios.model.gestopago.CatProductXmlDto;
import com.proyecto.servicios.model.gestopago.ProductStatusEnum;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Carga y parsea el catálogo completo de GestoPago desde {@code classpath:data/gestopago_catalogo.csv}
 * bajo estándar RFC 4180 (comillas, comas internas y saltos de línea).
 */
@Slf4j
public final class GestoPagoCsvCatalogLoader {

    private static final String CATALOGO_CSV_PATH = "data/gestopago_catalogo.csv";
    private static volatile List<CsvRow> cachedRows;

    private record CsvRow(
            String servicio,
            String nombreProducto,
            String idServicio,
            String idProducto,
            String idCatTipoServicio,
            String tipoFront,
            Boolean hasDigitoVerificador,
            String precio,
            Boolean showAyuda,
            String tipoReferencia,
            String legend,
            String urlLogo
    ) {
    }

    private GestoPagoCsvCatalogLoader() {
    }

    public static List<CatProductMongo> cargarComoDocumentosMongo() {
        List<CsvRow> rows = obtenerFilas();
        if (rows.isEmpty()) {
            return List.of();
        }
        List<CatProductMongo> docs = new ArrayList<>(rows.size());
        for (CsvRow r : rows) {
            CatProductMongo doc = new CatProductMongo();
            doc.setProductId(r.idProducto());
            doc.setName(r.nombreProducto());
            doc.setStatus(ProductStatusEnum.ACTIVE);
            doc.setIdServicio(r.idServicio());
            doc.setServicio(r.servicio());
            doc.setIdProducto(r.idProducto());
            doc.setNombreProducto(r.nombreProducto());
            doc.setPrecio(r.precio());
            doc.setTipoFront(r.tipoFront());
            doc.setTipoReferencia(r.tipoReferencia());
            doc.setIdCatTipoServicio(r.idCatTipoServicio());
            doc.setLegend(r.legend());
            doc.setHasDigitoVerificador(r.hasDigitoVerificador());
            doc.setShowAyuda(r.showAyuda());
            doc.setUrlLogo(r.urlLogo());
            docs.add(doc);
        }
        return docs;
    }

    public static List<CatProductXmlDto.ProductXmlItem> cargarComoXmlItems() {
        List<CsvRow> rows = obtenerFilas();
        if (rows.isEmpty()) {
            return List.of();
        }
        List<CatProductXmlDto.ProductXmlItem> items = new ArrayList<>(rows.size());
        for (CsvRow r : rows) {
            CatProductXmlDto.ProductXmlItem item = new CatProductXmlDto.ProductXmlItem();
            item.setServicio(r.servicio());
            item.setNombreProducto(r.nombreProducto());
            item.setIdServicio(r.idServicio());
            item.setIdProducto(r.idProducto());
            item.setIdCatTipoServicio(r.idCatTipoServicio());
            item.setTipoFront(r.tipoFront());
            item.setPrecio(r.precio());
            item.setTipoReferencia(r.tipoReferencia());
            item.setLegend(r.legend());
            items.add(item);
        }
        return items;
    }

    private static List<CsvRow> obtenerFilas() {
        List<CsvRow> current = cachedRows;
        if (current != null) {
            return current;
        }
        synchronized (GestoPagoCsvCatalogLoader.class) {
            if (cachedRows != null) {
                return cachedRows;
            }
            cachedRows = leerDesdeClasspath();
            return cachedRows;
        }
    }

    private static List<CsvRow> leerDesdeClasspath() {
        ClassPathResource resource = new ClassPathResource(CATALOGO_CSV_PATH);
        if (!resource.exists()) {
            log.warn("No se encontró el archivo {} en classpath.", CATALOGO_CSV_PATH);
            return List.of();
        }
        try (InputStream is = resource.getInputStream()) {
            String raw = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            if (!raw.isEmpty() && raw.charAt(0) == '\uFEFF') {
                raw = raw.substring(1);
            }
            List<List<String>> parsedRecords = parseRfc4180Csv(raw);
            if (parsedRecords.size() < 2) {
                return List.of();
            }

            List<String> headers = parsedRecords.get(0);
            Map<String, Integer> colIndex = new HashMap<>();
            for (int i = 0; i < headers.size(); i++) {
                colIndex.put(headers.get(i).trim(), i);
            }

            List<CsvRow> rows = new ArrayList<>(parsedRecords.size() - 1);
            for (int i = 1; i < parsedRecords.size(); i++) {
                List<String> record = parsedRecords.get(i);
                if (record.isEmpty() || (record.size() == 1 && record.get(0).isBlank())) {
                    continue;
                }
                String idProducto = val(record, colIndex, "idProducto");
                String servicio = val(record, colIndex, "servicio");
                String nombreProducto = val(record, colIndex, "nombreProducto");
                if (idProducto.isEmpty() || nombreProducto.isEmpty()) {
                    continue;
                }
                rows.add(new CsvRow(
                        servicio,
                        nombreProducto,
                        val(record, colIndex, "idServicio"),
                        idProducto,
                        val(record, colIndex, "idCatTipoServicio"),
                        val(record, colIndex, "tipoFront"),
                        parseBool(val(record, colIndex, "hasDigitoVerificador")),
                        defaultIfBlank(val(record, colIndex, "precio"), "0.0"),
                        parseBool(val(record, colIndex, "showAyuda")),
                        val(record, colIndex, "tipoReferencia"),
                        cleanLegend(val(record, colIndex, "legend")),
                        val(record, colIndex, "urlLogo")
                ));
            }
            return Collections.unmodifiableList(rows);
        } catch (IOException e) {
            log.error("Error leyendo {}: {}", CATALOGO_CSV_PATH, e.getMessage());
            return List.of();
        }
    }

    private static List<List<String>> parseRfc4180Csv(String content) {
        List<List<String>> records = new ArrayList<>();
        List<String> currentRow = new ArrayList<>();
        StringBuilder currentField = new StringBuilder();
        boolean inQuotes = false;

        int len = content.length();
        for (int i = 0; i < len; i++) {
            char c = content.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < len && content.charAt(i + 1) == '"') {
                        currentField.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    currentField.append(c);
                }
            } else {
                if (c == '"') {
                    inQuotes = true;
                } else if (c == ',') {
                    currentRow.add(currentField.toString());
                    currentField.setLength(0);
                } else if (c == '\r') {
                    if (i + 1 < len && content.charAt(i + 1) == '\n') {
                        i++;
                    }
                    currentRow.add(currentField.toString());
                    currentField.setLength(0);
                    records.add(currentRow);
                    currentRow = new ArrayList<>();
                } else if (c == '\n') {
                    currentRow.add(currentField.toString());
                    currentField.setLength(0);
                    records.add(currentRow);
                    currentRow = new ArrayList<>();
                } else {
                    currentField.append(c);
                }
            }
        }

        if (currentField.length() > 0 || !currentRow.isEmpty()) {
            currentRow.add(currentField.toString());
            records.add(currentRow);
        }
        return records;
    }

    private static String val(List<String> row, Map<String, Integer> colIndex, String column) {
        Integer idx = colIndex.get(column);
        if (idx == null || idx < 0 || idx >= row.size()) {
            return "";
        }
        String raw = row.get(idx);
        return raw != null ? raw.trim() : "";
    }

    private static Boolean parseBool(String value) {
        if (value == null || value.isBlank()) {
            return Boolean.FALSE;
        }
        return "true".equalsIgnoreCase(value.trim());
    }

    private static String defaultIfBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String cleanLegend(String legend) {
        if (legend == null || legend.isBlank() || ".".equals(legend.trim())) {
            return "";
        }
        return legend
                .replace("<br>", " ")
                .replace("<BR>", " ")
                .replace("\\n", " ")
                .replaceAll("\\s{2,}", " ")
                .trim();
    }
}
