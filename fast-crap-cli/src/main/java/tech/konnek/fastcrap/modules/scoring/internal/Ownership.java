package tech.konnek.fastcrap.modules.scoring.internal;

import java.util.*;
import java.util.function.Function;

final class Ownership {

    private Ownership() {
    }

    static Map<SourceFunction, FileCoverage> split(List<SourceFunction> functions, FileCoverage file) {
        final Map<SourceFunction, List<Count>> statements = distributed(functions, file.statements(), Count::at,
                false);
        final Map<SourceFunction, List<Count>> calls = distributed(functions, file.calls(), Count::at, true);
        final Map<SourceFunction, List<Branch>> branches = distributed(functions, file.branches(), Branch::at, true);
        final Map<SourceFunction, FileCoverage> owned = new LinkedHashMap<>();
        functions.forEach(function -> owned.put(function, new FileCoverage(file.file(), statements.get(function),
                calls.get(function), branches.get(function))));
        return owned;
    }

    private static <T> Map<SourceFunction, List<T>> distributed(List<SourceFunction> functions, List<T> counts,
            Function<T, Position> position, boolean atStart) {
        final Map<SourceFunction, List<T>> byFunction = new LinkedHashMap<>();
        functions.forEach(function -> byFunction.put(function, new ArrayList<>()));
        counts.forEach(count -> owners(functions, position.apply(count), atStart).forEach(function ->
                byFunction.get(function).add(count)));
        return byFunction;
    }

    private static List<SourceFunction> owners(List<SourceFunction> functions, Position at, boolean atStart) {
        final List<SourceFunction> holders = functions.stream().filter(function -> holds(function, at, atStart))
                .toList();
        return holders.stream().filter(holder -> holders.stream().noneMatch(other -> hides(other, holder, at)))
                .toList();
    }

    private static boolean hides(SourceFunction inner, SourceFunction outer, Position at) {
        return nests(inner, outer) && (at.column() != 0 || pastStartLine(inner, at.line()));
    }

    private static boolean pastStartLine(SourceFunction function, int line) {
        return function.start().line() < line && line <= function.end().line();
    }

    private static boolean holds(SourceFunction function, Position at, boolean atStart) {
        return at.column() == 0 ? holdsLine(function, at) : holdsPosition(function, at, atStart);
    }

    private static boolean holdsLine(SourceFunction function, Position at) {
        return function.start().line() <= at.line() && at.line() <= function.end().line();
    }

    private static boolean holdsPosition(SourceFunction function, Position at, boolean atStart) {
        final int fromStart = function.start().compareTo(at);
        return (atStart ? fromStart <= 0 : fromStart < 0) && at.compareTo(function.end()) <= 0;
    }

    private static boolean nests(SourceFunction inner, SourceFunction outer) {
        return !inner.equals(outer) && outer.start().compareTo(inner.start()) <= 0
                && inner.end().compareTo(outer.end()) <= 0;
    }
}
