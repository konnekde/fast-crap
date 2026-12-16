package tech.konnek.fastcrap.modules.scoring.internal;

import org.jacoco.core.analysis.IClassCoverage;

import java.util.*;

record Analysis(Map<String, IClassCoverage> byClass, Set<String> loadedClasses) {
}
