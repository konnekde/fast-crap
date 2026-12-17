package tech.konnek.fastcrap.modules.scoring.internal.cobertura;

import tech.konnek.fastcrap.modules.scoring.internal.*;

import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

import javax.xml.stream.*;

public final class CoberturaFormat implements CoverageReader {

    private static final byte[] BYTE_ORDER_MARK = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    private static final Pattern DIGITS = Pattern.compile("[0-9]{1,18}");

    private static final String MALFORMED_CONDITIONS = "a line has condition-coverage=\"%s\", which is not "
            + "\"<percent> (<covered>/<total>)\" with covered at most total";

    private static final String TOO_MANY_BRANCHES = "a line has condition-coverage=\"%s\", which counts more than "
            + "%d branches";

    private static final String CLASS = "class";

    private static final String METHOD = "method";

    @Override
    public Optional<CoverageFiles> read(byte[] bytes, Path base) throws UnreadableReport {
        final byte[] report = withoutByteOrderMark(bytes);
        if (!SecureXml.startsWithAnElement(report)) {
            return Optional.empty();
        }
        try {
            final XMLStreamReader xml = SecureXml.open(report);
            try {
                return isCobertura(xml) ? Optional.of(CoverageFiles.ofLines(files(xml, base))) : Optional.empty();
            } finally {
                xml.close();
            }
        } catch (XMLStreamException e) {
            throw new UnreadableReport(e.getMessage(), e);
        }
    }

    private static byte[] withoutByteOrderMark(byte[] report) {
        final boolean marked = report.length >= BYTE_ORDER_MARK.length
                && Arrays.equals(report, 0, BYTE_ORDER_MARK.length, BYTE_ORDER_MARK, 0, BYTE_ORDER_MARK.length);
        return marked ? Arrays.copyOfRange(report, BYTE_ORDER_MARK.length, report.length) : report;
    }

    private static boolean isCobertura(XMLStreamReader xml) throws XMLStreamException {
        return nextElementIn(xml, Set.of("coverage")) && nextElementIn(xml, Set.of("sources", "packages"));
    }

    private static boolean nextElementIn(XMLStreamReader xml, Set<String> names) throws XMLStreamException {
        while (xml.hasNext()) {
            if (xml.next() == XMLStreamConstants.START_ELEMENT) {
                return names.contains(xml.getLocalName());
            }
        }
        return false;
    }

    private static List<FileCoverage> files(XMLStreamReader xml, Path base)
            throws XMLStreamException, UnreadableReport {
        final Collector collector = new Collector(base);
        while (xml.hasNext()) {
            final int event = xml.next();
            if (event == XMLStreamConstants.START_ELEMENT) {
                collector.started(xml);
            } else if (event == XMLStreamConstants.END_ELEMENT) {
                collector.ended(xml);
            }
        }
        return collector.files();
    }

    private static final class Collector {

        private final Path base;

        private final List<String> sources = new ArrayList<>();

        private final Map<Path, Collected> byFile = new LinkedHashMap<>();

        private Optional<Collected> current = Optional.empty();

        private boolean inMethod;

        private boolean callRead;

        Collector(Path base) {
            this.base = base;
        }

        void started(XMLStreamReader xml) throws XMLStreamException, UnreadableReport {
            switch (xml.getLocalName()) {
                case "source" -> sources.add(xml.getElementText());
                case CLASS -> current = Optional.of(
                        byFile.computeIfAbsent(located(filename(xml)), file -> new Collected()));
                case METHOD -> {
                    inMethod = true;
                    callRead = false;
                }
                case "line" -> line(xml);
                default -> { }
            }
        }

        void ended(XMLStreamReader xml) {
            switch (xml.getLocalName()) {
                case CLASS -> current = Optional.empty();
                case METHOD -> inMethod = false;
                default -> { }
            }
        }

        List<FileCoverage> files() {
            return byFile.entrySet().stream().map(entry -> entry.getValue().coverage(entry.getKey())).toList();
        }

        private void line(XMLStreamReader xml) throws UnreadableReport {
            final Collected open = current.orElseThrow(
                    () -> new UnreadableReport("a line element is outside a class"));
            final Position at = new Position((int) counted(xml, "number", 1, Integer.MAX_VALUE, "a line number"), 0);
            final long hits = counted(xml, "hits", 0, Long.MAX_VALUE, "a count");
            if (!inMethod) {
                open.statements.merge(at, hits, Math::max);
                open.addBranches(branches(xml, at));
            } else if (!callRead) {
                open.calls.merge(at, hits, Math::max);
                callRead = true;
            }
        }

        private static Map<Branch.Id, Long> branches(XMLStreamReader xml, Position at) throws UnreadableReport {
            final String value = xml.getAttributeValue(null, "condition-coverage");
            if (value == null) {
                return Map.of();
            }
            final Conditions conditions = Conditions.of(value).orElseThrow(() -> new UnreadableReport(
                    MALFORMED_CONDITIONS.formatted(value)));
            if (conditions.total() > Branch.MOST_ARMS_ON_A_LINE) {
                throw new UnreadableReport(TOO_MANY_BRANCHES.formatted(value, Branch.MOST_ARMS_ON_A_LINE));
            }
            return Branch.armsOnLine(at, conditions.covered(), conditions.total());
        }

        private Path located(String filename) {
            final List<Path> candidates = (sources.isEmpty() ? List.of("") : sources).stream()
                    .map(source -> base.resolve(source).resolve(filename).normalize()).toList();
            return candidates.stream().filter(Files::exists).findFirst().orElse(candidates.get(0));
        }
    }

    private static String filename(XMLStreamReader xml) throws UnreadableReport {
        final String filename = xml.getAttributeValue(null, "filename");
        if (filename == null || filename.isEmpty()) {
            throw new UnreadableReport("a class element has no filename");
        }
        return filename;
    }

    private static long counted(XMLStreamReader xml, String name, long least, long most, String what)
            throws UnreadableReport {
        final String value = xml.getAttributeValue(null, name);
        if (value == null) {
            throw new UnreadableReport("a line element has no " + name);
        }
        if (DIGITS.matcher(value).matches()) {
            final long count = Long.parseLong(value);
            if (count >= least && count <= most) {
                return count;
            }
        }
        throw new UnreadableReport("a line has %s=\"%s\", which is not %s".formatted(name, value, what));
    }

    private static final class Collected {

        private final Map<Position, Long> statements = new TreeMap<>();

        private final Map<Position, Long> calls = new TreeMap<>();

        private final Map<Branch.Id, Long> branches = new LinkedHashMap<>();

        void addBranches(Map<Branch.Id, Long> arms) {
            arms.forEach((arm, hits) -> branches.merge(arm, hits, Math::max));
        }

        FileCoverage coverage(Path file) {
            return new FileCoverage(file, Count.of(statements), Count.of(calls), Branch.of(branches));
        }
    }
}
