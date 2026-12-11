package tech.konnek.fastcrap.modules.scoring.internal.clover;

import tech.konnek.fastcrap.modules.scoring.internal.Count;
import tech.konnek.fastcrap.modules.scoring.internal.CoverageReader;
import tech.konnek.fastcrap.modules.scoring.internal.FileCoverage;
import tech.konnek.fastcrap.modules.scoring.internal.Position;
import tech.konnek.fastcrap.modules.scoring.internal.UnreadableReport;

import java.io.ByteArrayInputStream;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

public final class CloverFormat implements CoverageReader {

    private static final XMLInputFactory FACTORY = factory();

    private static final String FILE = "file";

    private static XMLInputFactory factory() {
        final XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        return factory;
    }

    @Override
    public Optional<List<FileCoverage>> read(byte[] report) throws UnreadableReport {
        if (!startsWithAnElement(report)) {
            return Optional.empty();
        }
        try {
            final XMLStreamReader xml = FACTORY.createXMLStreamReader(new ByteArrayInputStream(report));
            try {
                return isClover(xml) ? Optional.of(files(xml)) : Optional.empty();
            } finally {
                xml.close();
            }
        } catch (XMLStreamException | NumberFormatException e) {
            throw new UnreadableReport(e.getMessage());
        }
    }

    private static boolean startsWithAnElement(byte[] report) {
        for (byte next : report) {
            if (!Character.isWhitespace(next)) {
                return next == '<';
            }
        }
        return false;
    }

    private static boolean isClover(XMLStreamReader xml) throws XMLStreamException {
        return nextElementIs(xml, "coverage") && nextElementIs(xml, "project");
    }

    private static boolean nextElementIs(XMLStreamReader xml, String name) throws XMLStreamException {
        while (xml.hasNext()) {
            if (xml.next() == XMLStreamConstants.START_ELEMENT) {
                return name.equals(xml.getLocalName());
            }
        }
        return false;
    }

    private static List<FileCoverage> files(XMLStreamReader xml) throws XMLStreamException, UnreadableReport {
        final Map<Path, Collected> byFile = new LinkedHashMap<>();
        Collected current = null;
        while (xml.hasNext()) {
            final int event = xml.next();
            if (event == XMLStreamConstants.START_ELEMENT) {
                current = started(xml, byFile, current);
            } else if (event == XMLStreamConstants.END_ELEMENT && FILE.equals(xml.getLocalName())) {
                current = null;
            }
        }
        return byFile.entrySet().stream().map(entry -> entry.getValue().coverage(entry.getKey())).toList();
    }

    private static Collected started(XMLStreamReader xml, Map<Path, Collected> byFile, Collected current)
            throws UnreadableReport {
        return switch (xml.getLocalName()) {
            case FILE -> byFile.computeIfAbsent(named(xml), name -> new Collected());
            case "line" -> {
                current.add(xml);
                yield current;
            }
            default -> current;
        };
    }

    private static Path named(XMLStreamReader xml) throws UnreadableReport {
        final String name = xml.getAttributeValue(null, "name");
        if (name == null) {
            throw new UnreadableReport("a file element has no name");
        }
        return Path.of(name).toAbsolutePath().normalize();
    }

    private static final class Collected {

        private final Map<Position, Long> statements = new TreeMap<>();

        private final Map<Position, Long> calls = new TreeMap<>();

        void add(XMLStreamReader xml) {
            final Position at = new Position(Integer.parseInt(xml.getAttributeValue(null, "num")), 0);
            final long hits = Long.parseLong(xml.getAttributeValue(null, "count"));
            switch (String.valueOf(xml.getAttributeValue(null, "type"))) {
                case "stmt" -> statements.merge(at, hits, Math::max);
                case "method" -> calls.merge(at, hits, Math::max);
                default -> { }
            }
        }

        FileCoverage coverage(Path file) {
            return new FileCoverage(file, Count.of(statements), Count.of(calls));
        }
    }
}
