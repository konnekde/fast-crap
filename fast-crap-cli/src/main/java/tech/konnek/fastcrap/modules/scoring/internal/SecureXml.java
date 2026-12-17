package tech.konnek.fastcrap.modules.scoring.internal;

import java.io.ByteArrayInputStream;

import javax.xml.stream.*;

/** Opens an XML coverage report with the DTD ignored and no entity expanded, so nothing is fetched or read. */
public final class SecureXml {

    private static final XMLInputFactory FACTORY = newFactory();

    private SecureXml() {
    }

    private static XMLInputFactory newFactory() {
        final XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        return factory;
    }

    public static boolean startsWithAnElement(byte[] report) {
        for (byte next : report) {
            if (!Character.isWhitespace(next)) {
                return next == '<';
            }
        }
        return false;
    }

    public static XMLStreamReader open(byte[] report) throws XMLStreamException {
        return FACTORY.createXMLStreamReader(new ByteArrayInputStream(report));
    }
}
