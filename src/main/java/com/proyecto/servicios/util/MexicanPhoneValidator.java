package com.proyecto.servicios.util;

import com.proyecto.servicios.model.gestopago.CatProductXmlDto;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Utilidad de validación de números telefónicos de 10 dígitos en México (plan de numeración IFT)
 * y clasificación del campo de captura requerido según el tipo de producto/servicio GestoPago.
 */
public final class MexicanPhoneValidator {

    public enum TipoCampoServicio {
        TELEFONO_RECARGA,
        REFERENCIA_SERVICIO,
        REFERENCIA_GENERAL
    }

    private static final Pattern TEN_DIGITS_PATTERN = Pattern.compile("^[0-9]{10}$");
    private static final Pattern ALL_SAME_DIGIT_PATTERN = Pattern.compile("^(\\d)\\1{9}$");

    private static final Set<String> LADAS_2_DIGITOS = Set.of(
            "33", // Guadalajara
            "55", // Ciudad de México
            "56", // Ciudad de México / Área Metropolitana
            "81"  // Monterrey
    );

    // Claves LADA vigentes de 3 dígitos en los 32 estados de la República Mexicana (IFT)
    private static final Set<String> LADAS_3_DIGITOS = Set.of(
            // Puebla / Tlaxcala / Veracruz
            "220", "221", "222", "223", "224", "225", "226", "227", "228", "229",
            "231", "232", "233", "235", "236", "237", "238", "241", "243", "244",
            "245", "246", "247", "248", "249", "271", "272", "273", "274", "275",
            "276", "278", "279", "281", "282", "283", "284", "285", "287", "288",
            "294", "296", "297",
            // Colima / Jalisco / Michoacán / Nayarit / Zacatecas
            "311", "312", "313", "314", "315", "316", "317", "319", "321", "322",
            "323", "324", "325", "326", "327", "328", "329", "341", "342", "343",
            "344", "345", "346", "347", "348", "349", "351", "352", "353", "354",
            "355", "356", "357", "358", "359", "371", "372", "373", "374", "375",
            "376", "377", "378", "381", "382", "383", "384", "385", "386", "387",
            "388", "389", "391", "392", "393", "394", "395",
            // Aguascalientes / Guanajuato / Querétaro / Michoacán / SLP / Zacatecas
            "411", "412", "413", "414", "415", "417", "418", "419", "421", "422",
            "423", "424", "425", "426", "427", "428", "429", "431", "432", "433",
            "434", "435", "436", "437", "438", "440", "441", "442", "443", "444",
            "445", "446", "447", "448", "449", "451", "452", "453", "454", "455",
            "456", "457", "458", "459", "461", "462", "463", "464", "465", "466",
            "467", "468", "469", "471", "472", "473", "474", "475", "476", "477",
            "478", "479", "481", "482", "483", "485", "486", "487", "488", "489",
            "492", "493", "494", "495", "496", "498", "499",
            // Estado de México / Hidalgo / Morelos / CDMX periferia
            "588", "591", "592", "593", "594", "595", "596", "597", "599",
            // Baja California / BCS / Chihuahua / Durango / Sinaloa / Sonora
            "612", "613", "614", "615", "616", "618", "621", "622", "623", "624",
            "625", "626", "627", "628", "629", "631", "632", "633", "634", "635",
            "636", "637", "638", "639", "641", "642", "643", "644", "645", "646",
            "647", "648", "649", "651", "652", "653", "656", "658", "659", "660",
            "661", "662", "663", "664", "665", "667", "668", "669", "671", "672",
            "673", "674", "675", "676", "677", "686", "687", "694", "695", "696",
            "697", "698",
            // Guerrero / Hidalgo / Estado de México / Morelos / Querétaro / Oaxaca
            "711", "712", "713", "714", "715", "716", "717", "718", "719", "720",
            "721", "722", "723", "724", "725", "726", "727", "728", "729", "731",
            "732", "733", "734", "735", "736", "737", "738", "739", "741", "742",
            "743", "744", "745", "746", "747", "748", "749", "751", "753", "754",
            "755", "756", "757", "758", "759", "761", "762", "763", "764", "765",
            "766", "767", "768", "769", "771", "772", "773", "774", "775", "776",
            "777", "778", "779", "781", "782", "783", "784", "785", "786", "789",
            "791", "797",
            // Coahuila / Nuevo León / Tamaulipas / Durango
            "821", "823", "824", "825", "826", "828", "829", "831", "832", "833",
            "834", "835", "836", "841", "842", "844", "845", "846", "861", "862",
            "864", "866", "867", "868", "869", "870", "871", "872", "873", "877",
            "878", "891", "892", "894", "897", "899",
            // Campeche / Chiapas / Oaxaca / Quintana Roo / Tabasco / Veracruz / Yucatán
            "913", "914", "916", "917", "918", "919", "921", "922", "923", "924",
            "932", "933", "934", "936", "937", "938", "951", "953", "954", "958",
            "961", "962", "963", "964", "965", "966", "967", "968", "969", "971",
            "972", "981", "982", "983", "984", "985", "986", "987", "988", "990",
            "991", "992", "993", "994", "995", "996", "997", "998", "999"
    );

    private MexicanPhoneValidator() {
    }

    public static boolean esTelefonoMexicanoValido(String raw) {
        if (raw == null) {
            return false;
        }
        String clean = raw.trim();
        if (!TEN_DIGITS_PATTERN.matcher(clean).matches()) {
            return false;
        }
        if (ALL_SAME_DIGIT_PATTERN.matcher(clean).matches()) {
            return false;
        }
        String lada2 = clean.substring(0, 2);
        if (LADAS_2_DIGITOS.contains(lada2)) {
            return true;
        }
        String lada3 = clean.substring(0, 3);
        return LADAS_3_DIGITOS.contains(lada3);
    }

    public static TipoCampoServicio resolverTipoCampo(CatProductXmlDto.ProductXmlItem producto) {
        if (producto == null) {
            return TipoCampoServicio.REFERENCIA_GENERAL;
        }
        String tipoRef = producto.getTipoReferencia() != null
                ? producto.getTipoReferencia().trim().toLowerCase(Locale.ROOT)
                : "";
        String tipoFront = producto.getTipoFront() != null ? producto.getTipoFront().trim() : "";
        String servicio = producto.getServicio() != null
                ? producto.getServicio().toUpperCase(Locale.ROOT)
                : "";
        String nombre = producto.getNombreProducto() != null
                ? producto.getNombreProducto().toUpperCase(Locale.ROOT)
                : "";
        String texto = servicio + " " + nombre;

        boolean esMontoCero = false;
        if (producto.getPrecio() != null && !producto.getPrecio().isBlank()) {
            try {
                esMontoCero = new BigDecimal(producto.getPrecio().trim()).compareTo(BigDecimal.ZERO) == 0;
            } catch (NumberFormatException ignored) {
            }
        }

        String idCat = producto.getIdCatTipoServicio() != null
                ? producto.getIdCatTipoServicio().trim()
                : "";
        boolean esTipoReferenciaServicio = "b".equals(tipoRef) || "c".equals(tipoRef) || "bc".equals(tipoRef);
        boolean esCategoriaServicio = Set.of("5", "7", "8", "9", "15", "18", "50", "60").contains(idCat);

        boolean pareceServicioRecibo = esTipoReferenciaServicio || esCategoriaServicio
                || "2".equals(tipoFront) || esMontoCero
                || texto.contains("CFE") || texto.contains("LUZ")
                || texto.contains("AGUA") || texto.contains("SAPAL")
                || texto.contains("SACMEX") || texto.contains("SADM")
                || texto.contains("GAS") || texto.contains("NATURGY")
                || texto.contains("TELMEX") || texto.contains("IZZI")
                || texto.contains("TOTALPLAY") || texto.contains("MEGACABLE")
                || texto.contains("SKY") || texto.contains("DISH")
                || texto.contains("RECIBO");

        if (pareceServicioRecibo) {
            return TipoCampoServicio.REFERENCIA_SERVICIO;
        }

        boolean esRecargaPorTipoRef = "a".equals(tipoRef)
                || tipoRef.contains("tel") || tipoRef.contains("cel")
                || tipoRef.contains("movil") || tipoRef.contains("móvil")
                || tipoRef.contains("recarg");

        boolean esRecargaPorNombre = texto.contains("TELCEL") || texto.contains("AT&T")
                || texto.contains("AT-T") || texto.contains("ATT") || texto.contains("MOVISTAR")
                || texto.contains("UNEFON") || texto.contains("BAIT")
                || texto.contains("VIRGIN") || texto.contains("ABIB")
                || texto.contains("PILLOFON") || texto.contains("DIRI")
                || texto.contains("NEWWW") || texto.contains("BROMOVIL")
                || texto.contains("RECARGA") || texto.contains("TIEMPO AIRE")
                || texto.contains("PAQUETE") || texto.contains("AMIGO");

        if (esRecargaPorTipoRef || esRecargaPorNombre) {
            return TipoCampoServicio.TELEFONO_RECARGA;
        }

        return TipoCampoServicio.REFERENCIA_GENERAL;
    }
}
