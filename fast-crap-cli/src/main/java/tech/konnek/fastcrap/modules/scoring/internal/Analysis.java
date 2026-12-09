package tech.konnek.fastcrap.modules.scoring.internal;

import org.jacoco.core.analysis.IClassCoverage;

import java.util.Map;
import java.util.Set;

record Analysis(Map<String, IClassCoverage> byClass, Set<String> loadedClasses) {
}
