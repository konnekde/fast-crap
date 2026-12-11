package tech.konnek.fastcrap.modules.scoring.internal;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Tells functions that share a display name apart by the column they start in. */
public final class SameNameFunctions {

    private SameNameFunctions() {
    }

    public static List<SourceFunction> apart(List<SourceFunction> functions) {
        final Map<String, Long> sharing = functions.stream()
                .collect(Collectors.groupingBy(SourceFunction::displayName, Collectors.counting()));
        return functions.stream().map(function -> sharing.get(function.displayName()) > 1
                ? withColumn(function) : function).toList();
    }

    private static SourceFunction withColumn(SourceFunction function) {
        final String column = ":" + function.start().column();
        return new SourceFunction(function.container(), function.name() + column,
                function.displayName() + column, function.start(), function.end(), function.complexity(),
                function.file());
    }
}
