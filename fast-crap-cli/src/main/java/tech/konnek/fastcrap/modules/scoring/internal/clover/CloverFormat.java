package tech.konnek.fastcrap.modules.scoring.internal.clover;

import tech.konnek.fastcrap.modules.scoring.internal.*;

import java.nio.file.Path;
import java.util.*;

import javax.xml.stream.*;

public final class CloverFormat implements CoverageReader {

    private static final String FILE = "file";

    private static final String TOO_MANY_BRANCHES = "a line has truecount=\"%s\" and falsecount=\"%s\", which "
            + "count more than %d branches";

    @Override
    public Optional<CoverageFiles> read(byte[] report, Path base) throws UnreadableReport {
        if (!SecureXml.startsWithAnElement(report)) {
            return Optional.empty();
        }
        try {
            final XMLStreamReader xml = SecureXml.open(report);
            try {
                return isClover(xml) ? Optional.of(CoverageFiles.ofStatements(files(xml, base))) : Optional.empty();
            } finally {
                xml.close();
            }
        } catch (XMLStreamException | NumberFormatException e) {
            throw new UnreadableReport(e.getMessage(), e);
        }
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

    private static List<FileCoverage> files(XMLStreamReader xml, Path base)
            throws XMLStreamException, UnreadableReport {
        final Map<Path, Collected> byFile = new LinkedHashMap<>();
        Optional<Collected> current = Optional.empty();
        while (xml.hasNext()) {
            final int event = xml.next();
            if (event == XMLStreamConstants.START_ELEMENT) {
                current = started(xml, byFile, current, base);
            } else if (event == XMLStreamConstants.END_ELEMENT && FILE.equals(xml.getLocalName())) {
                current = Optional.empty();
            }
        }
        return byFile.entrySet().stream().map(entry -> entry.getValue().coverage(entry.getKey())).toList();
    }

    private static Optional<Collected> started(XMLStreamReader xml, Map<Path, Collected> byFile,
            Optional<Collected> current, Path base) throws UnreadableReport {
        return switch (xml.getLocalName()) {
            case FILE -> Optional.of(byFile.computeIfAbsent(named(xml, base), name -> new Collected()));
            case "line" -> {
                current.orElseThrow().add(xml);
                yield current;
            }
            default -> current;
        };
    }

    private static Path named(XMLStreamReader xml, Path base) throws UnreadableReport {
        final String path = xml.getAttributeValue(null, "path");
        final String name = path == null ? xml.getAttributeValue(null, "name") : path;
        if (name == null) {
            throw new UnreadableReport("a file element has no name");
        }
        return base.resolve(name).normalize();
    }

    private static final class Collected {

        private final Map<Position, Long> statements = new TreeMap<>();

        private final Map<Position, Long> calls = new TreeMap<>();

        private final Map<Branch.Id, Long> branches = new LinkedHashMap<>();

        void add(XMLStreamReader xml) throws UnreadableReport {
            final Position at = new Position(Integer.parseInt(xml.getAttributeValue(null, "num")), 0);
            final long hits = Long.parseLong(xml.getAttributeValue(null, "count"));
            switch (String.valueOf(xml.getAttributeValue(null, "type"))) {
                case "stmt" -> statements.merge(at, hits, Math::max);
                case "method" -> calls.merge(at, hits, Math::max);
                case "cond" -> {
                    statements.merge(at, hits, Math::max);
                    conditions(xml, at);
                }
                default -> { }
            }
        }

        private void conditions(XMLStreamReader xml, Position at) throws UnreadableReport {
            final String truecount = xml.getAttributeValue(null, "truecount");
            final String falsecount = xml.getAttributeValue(null, "falsecount");
            final long covered = Long.parseLong(truecount);
            final long total = covered + Long.parseLong(falsecount);
            if (total > Branch.MOST_ARMS_ON_A_LINE) {
                throw new UnreadableReport(TOO_MANY_BRANCHES.formatted(truecount, falsecount,
                        Branch.MOST_ARMS_ON_A_LINE));
            }
            Branch.armsOnLine(at, covered, total).forEach((arm, hits) -> branches.merge(arm, hits, Math::max));
        }

        FileCoverage coverage(Path file) {
            return new FileCoverage(file, Count.of(statements), Count.of(calls), Branch.of(branches));
        }
    }
}
