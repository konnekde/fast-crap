package tech.konnek.fastcrap.modules.maven.internal;

import org.apache.maven.plugin.logging.SystemStreamLog;

import java.util.*;

/** Keeps the lines a run logs, each as its level and text: {@code WARN fast-crap: ...}. */
final class RecordingLog extends SystemStreamLog {

    private final List<String> logged = new ArrayList<>();

    List<String> lines() {
        return logged;
    }

    @Override
    public void info(CharSequence content) {
        logged.add("INFO " + content);
    }

    @Override
    public void warn(CharSequence content) {
        logged.add("WARN " + content);
    }

    @Override
    public void error(CharSequence content) {
        logged.add("ERROR " + content);
    }
}
