package tech.konnek.fastcrap.modules.scoring.internal;

import java.util.Comparator;

/** A place in a source file: 1-based line, 1-based column, or column 0 when the report knows lines only. */
public record Position(int line, int column) implements Comparable<Position> {

    private static final Comparator<Position> ORDER =
            Comparator.comparingInt(Position::line).thenComparingInt(Position::column);

    @Override
    public int compareTo(Position other) {
        return ORDER.compare(this, other);
    }
}
