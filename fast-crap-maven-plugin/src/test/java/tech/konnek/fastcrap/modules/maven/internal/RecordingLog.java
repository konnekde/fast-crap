package tech.konnek.fastcrap.modules.maven.internal;

import org.apache.maven.plugin.logging.SystemStreamLog;

import java.util.*;

/** Keeps the lines a run logs, each as its level and text: {@code WARN fast-crap: ...}. */
final class RecordingLog extends SystemStreamLog {

    private final List<String> lines = new ArrayList<>();

    List<String> lines() {
        return lines;
    }

    @Override
    public void info(CharSequence content) {
        lines.add("INFO " + content);
    }

    @Override
    public void warn(CharSequence content) {
        lines.add("WARN " + content);
    }

    @Override
    public void error(CharSequence content) {
        lines.add("ERROR " + content);
    }
}
