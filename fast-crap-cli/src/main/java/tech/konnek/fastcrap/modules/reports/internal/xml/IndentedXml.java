package tech.konnek.fastcrap.modules.reports.internal.xml;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

/** Writes elements one per line, two spaces per level; {@code XMLStreamWriter} has no indenting of its own. */
final class IndentedXml {

    private static final String INDENT = "  ";

    private static final String NEWLINE = "\n";

    private final XMLStreamWriter out;

    private int depth;

    IndentedXml(XMLStreamWriter out) {
        this.out = out;
    }

    void begin() throws XMLStreamException {
        out.writeStartDocument("UTF-8", "1.0");
    }

    void end() throws XMLStreamException {
        out.writeCharacters(NEWLINE);
        out.writeEndDocument();
        out.flush();
    }

    void open(String name) throws XMLStreamException {
        lineBreak();
        out.writeStartElement(name);
        depth++;
    }

    void close() throws XMLStreamException {
        depth--;
        lineBreak();
        out.writeEndElement();
    }

    void leaf(String name, String text) throws XMLStreamException {
        lineBreak();
        out.writeStartElement(name);
        out.writeCharacters(text);
        out.writeEndElement();
    }

    private void lineBreak() throws XMLStreamException {
        out.writeCharacters(NEWLINE + INDENT.repeat(depth));
    }
}
