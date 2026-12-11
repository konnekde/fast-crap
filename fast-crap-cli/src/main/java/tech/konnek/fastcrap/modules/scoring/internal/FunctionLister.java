package tech.konnek.fastcrap.modules.scoring.internal;

import java.util.List;

/** Lists the functions of one source file, each with its complexity. */
@FunctionalInterface
public interface FunctionLister {

    List<SourceFunction> functions(String path, String text) throws UnparseableSource;
}
