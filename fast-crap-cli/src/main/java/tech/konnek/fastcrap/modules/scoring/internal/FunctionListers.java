package tech.konnek.fastcrap.modules.scoring.internal;

import java.util.List;

/** Lists the functions of a file with the first lister that reads its extension. */
public final class FunctionListers implements FunctionLister {

    private final List<FunctionLister> listers;

    public FunctionListers(List<FunctionLister> listers) {
        this.listers = List.copyOf(listers);
    }

    @Override
    public boolean reads(String path) {
        return listers.stream().anyMatch(lister -> lister.reads(path));
    }

    @Override
    public boolean generated(String path, String text) throws UnparseableSource {
        return readerOf(path).generated(path, text);
    }

    @Override
    public List<SourceFunction> functions(String path, String text) throws UnparseableSource, SkippedSource {
        return readerOf(path).functions(path, text);
    }

    private FunctionLister readerOf(String path) {
        return listers.stream().filter(lister -> lister.reads(path)).findFirst().orElseThrow();
    }
}
