package tech.konnek.fastcrap.modules.scoring.internal.vue;

import tech.konnek.fastcrap.modules.scoring.internal.*;

import java.util.*;

/** Lists the functions of a Vue single-file component's script blocks with the lister of their language. */
public final class VueScripts implements FunctionLister {

    private final FunctionLister javaScript;

    private final FunctionLister typeScript;

    private final FunctionLister tsx;

    public VueScripts(FunctionLister javaScript, FunctionLister typeScript, FunctionLister tsx) {
        this.javaScript = javaScript;
        this.typeScript = typeScript;
        this.tsx = tsx;
    }

    @Override
    public boolean reads(String path) {
        return path.endsWith(".vue");
    }

    @Override
    public boolean generated(String path, String text) throws UnparseableSource {
        final ScriptBlocks blocks = ScriptBlocks.of(text);
        final Optional<FunctionLister> lister = soleLister(blocks.languages());
        return lister.isPresent() && lister.get().generated(path, blocks.blanked());
    }

    @Override
    public List<SourceFunction> functions(String path, String text) throws UnparseableSource, SkippedSource {
        final ScriptBlocks blocks = ScriptBlocks.of(text);
        if (blocks.languages().isEmpty()) {
            return List.of();
        }
        if (blocks.languages().size() > 1) {
            throw new SkippedSource("its script blocks use different languages");
        }
        final String language = blocks.languages().iterator().next();
        return listerOf(language).orElseThrow(() -> new SkippedSource(
                "script lang \"%s\" is not JavaScript or TypeScript".formatted(language)))
                .functions(path, blocks.blanked());
    }

    private Optional<FunctionLister> soleLister(Set<String> languages) {
        return languages.size() == 1 ? listerOf(languages.iterator().next()) : Optional.empty();
    }

    private Optional<FunctionLister> listerOf(String language) {
        return switch (language) {
            case "js", "jsx" -> Optional.of(javaScript);
            case "ts" -> Optional.of(typeScript);
            case "tsx" -> Optional.of(tsx);
            default -> Optional.empty();
        };
    }
}
