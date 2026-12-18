package tech.konnek.fastcrap.modules.scoring.internal;

import java.util.List;

/** Lists the functions of the source files of one language, each with its complexity. */
public interface FunctionLister {

    boolean reads(String path);

    boolean generated(String path, String text) throws UnparseableSource;

    List<SourceFunction> functions(String path, String text) throws UnparseableSource, SkippedSource;
}
