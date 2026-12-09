package tech.konnek.fastcrap.modules.scoring;

import java.util.List;

public record ClassFilter(List<String> includes, List<String> excludes) {

    public ClassFilter {
        includes = List.copyOf(includes);
        excludes = List.copyOf(excludes);
    }
}
