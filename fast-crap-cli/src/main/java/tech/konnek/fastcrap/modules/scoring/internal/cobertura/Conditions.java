package tech.konnek.fastcrap.modules.scoring.internal.cobertura;

import java.util.Optional;
import java.util.regex.*;

/** The "(covered/total)" of a condition-coverage attribute: how many of a line's branches ran. */
record Conditions(long covered, long total) {

    // 66.66666666666667% (2/3)
    private static final Pattern TEXT = Pattern.compile(".*\\((\\d{1,18})/(\\d{1,18})\\)");

    static Optional<Conditions> of(String text) {
        final Matcher matcher = TEXT.matcher(text);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        final Conditions conditions = new Conditions(Long.parseLong(matcher.group(1)),
                Long.parseLong(matcher.group(2)));
        return conditions.covered <= conditions.total ? Optional.of(conditions) : Optional.empty();
    }
}
