package com.proyecto.servicios.util;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Unmarshaller;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;

import javax.xml.XMLConstants;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.transform.sax.SAXSource;
import java.io.StringReader;

/**
 * Utilidad segura para deserialización XML siguiendo las recomendaciones OWASP XXE Prevention:
 * deshabilita por completo DOCTYPE, entidades externas y DTDs externos antes de invocar JAXB.
 */
public final class XmlSecurityUtils {

    private XmlSecurityUtils() {
    }

    public static <T> T unmarshalSecure(String xmlContent, Class<T> targetClass)
            throws JAXBException, ParserConfigurationException, SAXException {
        if (xmlContent == null || xmlContent.isBlank()) {
            throw new IllegalArgumentException("El contenido XML recibido está vacío.");
        }
        String cleanXml = xmlContent.replace("\uFEFF", "").trim();

        SAXParserFactory spf = SAXParserFactory.newInstance();
        spf.setNamespaceAware(true);
        spf.setXIncludeAware(false);
        spf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        spf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        spf.setFeature("http://xml.org/sax/features/external-general-entities", false);
        spf.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        spf.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);

        XMLReader xmlReader = spf.newSAXParser().getXMLReader();
        SAXSource source = new SAXSource(xmlReader, new InputSource(new StringReader(cleanXml)));

        JAXBContext context = JAXBContext.newInstance(targetClass);
        Unmarshaller unmarshaller = context.createUnmarshaller();
        return unmarshaller.unmarshal(source, targetClass).getValue();
    }
}
