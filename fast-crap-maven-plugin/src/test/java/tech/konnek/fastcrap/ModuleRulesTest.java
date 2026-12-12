package tech.konnek.fastcrap;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "tech.konnek.fastcrap", importOptions = ImportOption.DoNotIncludeTests.class)
final class ModuleRulesTest {

    private static final String BASE = "tech.konnek.fastcrap";

    private static final String MODULES = BASE + ".modules.";

    private static final Set<String> RESERVED = Set.of("internal", "plugin");

    private static final int MAX_MODULE_LEVELS = 3;

    private static final Set<String> ENTRY_POINTS = Set.of("FastCrapCommand");

    private static final List<String> GENERATED_BY_ANTLR = List.of("PhpLexer", "PhpParser", "PhpParserVisitor",
            "PhpParserBaseVisitor", "JavaScriptLexer", "JavaScriptParser", "JavaScriptParserVisitor",
            "JavaScriptParserBaseVisitor", "TypeScriptLexer", "TypeScriptParser", "TypeScriptParserVisitor",
            "TypeScriptParserBaseVisitor");

    private static final String PACKAGE_LAYOUT =
            "^" + BASE.replace(".", "\\.") + "\\.modules(\\.(?!internal\\b|plugin\\b)[a-z][a-z0-9]*)+"
                    + "(\\.internal(\\.[a-z][a-z0-9]*)?|\\.plugin)?$";

    private ModuleRulesTest() {
    }

    @ArchTest
    static final ArchRule utility_packages_name_no_module =
            noClasses().that().resideInAPackage(BASE + ".utils..")
                    .should().dependOnClassesThat().resideInAPackage(BASE + ".modules..")
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule the_public_package_carries_no_framework =
            noClasses().that(areInAPublicPackage())
                    .should().dependOnClassesThat().resideInAnyPackage(
                            "org.apache.maven..", "com.fasterxml..", "jakarta..", "javax.inject..",
                            "org.springframework..", "io.quarkus..");

    @ArchTest
    static final ArchRule the_public_package_never_names_its_own_internal_but_for_the_factory =
            classes().that(areInAPublicPackage())
                    .should(noDependency("names its own internal",
                            (from, to) -> !isFactory(from) && inInternal(to)
                                    && modulePath(from).equals(modulePath(to))));

    @ArchTest
    static final ArchRule internal_is_named_only_from_inside_its_module =
            classes().that(areInInternal())
                    .should(beNamedOnly("from inside its module",
                            (from, to) -> modulePath(from).equals(modulePath(to))))
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule internal_never_names_an_adapter =
            classes().that(areInTheInternalRoot())
                    .should(noDependency("names an adapter", (from, to) -> adapter(to) != null))
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule an_adapter_never_names_another_adapter =
            classes().that(areInAnAdapter())
                    .should(noDependency("names another adapter",
                            (from, to) -> adapter(to) != null && !adapter(to).equals(adapter(from))))
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule a_port_in_internal_has_two_production_implementations =
            classes().that().areInterfaces().and(areInInternal())
                    .should(haveTwoImplementationsOrBeNamedOutsideTheModule())
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule at_most_three_module_levels =
            classes().that(areInAModule())
                    .should(new ArchCondition<JavaClass>("sit at most three module levels deep") {
                        @Override
                        public void check(JavaClass item, ConditionEvents events) {
                            if (levels(item) > MAX_MODULE_LEVELS) {
                                events.add(SimpleConditionEvent.violated(item,
                                        item.getName() + " is " + levels(item) + " module levels deep"));
                            }
                        }
                    });

    @ArchTest
    static final ArchRule a_parent_never_names_a_child =
            classes().that(areInAModule())
                    .should(noDependency("names a child module",
                            (from, to) -> modulePath(to).startsWith(modulePath(from) + ".")));

    @ArchTest
    static final ArchRule only_the_children_of_a_module_name_its_plugin_package =
            classes().that(areInAPlugin())
                    .should(beNamedOnly("by its module or the module's children",
                            (from, to) -> modulePath(from).equals(modulePath(to))
                                    || modulePath(from).startsWith(modulePath(to) + ".")))
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule neighbours_name_each_other_one_way_only =
            SlicesRuleDefinition.slices().matching(MODULES + "(*)..").should().beFreeOfCycles();

    @ArchTest
    static final ArchRule scoring_names_no_other_module =
            noClasses().that().resideInAPackage(MODULES + "scoring..")
                    .should().dependOnClassesThat().resideInAnyPackage(
                            MODULES + "reports..", MODULES + "cli..", MODULES + "maven..");

    @ArchTest
    static final ArchRule reports_names_only_scoring =
            noClasses().that().resideInAPackage(MODULES + "reports..")
                    .should().dependOnClassesThat().resideInAnyPackage(MODULES + "cli..", MODULES + "maven..")
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule every_package_under_modules_follows_the_layout =
            classes().that().resideInAPackage(BASE + ".modules..")
                    .should(new ArchCondition<JavaClass>("sit in a package of the module layout") {
                        @Override
                        public void check(JavaClass item, ConditionEvents events) {
                            if (!item.getPackageName().matches(PACKAGE_LAYOUT)) {
                                events.add(SimpleConditionEvent.violated(item,
                                        item.getName() + " sits in " + item.getPackageName()));
                            }
                        }
                    });

    private static String modulePath(JavaClass javaClass) {
        final String name = javaClass.getPackageName() + ".";
        if (!name.startsWith(MODULES)) {
            return "";
        }
        return Arrays.stream(name.substring(MODULES.length()).split("\\."))
                .takeWhile(segment -> !RESERVED.contains(segment))
                .reduce((path, segment) -> path + "." + segment)
                .orElse("");
    }

    private static int levels(JavaClass javaClass) {
        return modulePath(javaClass).split("\\.").length;
    }

    private static List<String> segmentsAfterModule(JavaClass javaClass) {
        final String path = modulePath(javaClass);
        if (path.isEmpty() || javaClass.getPackageName().length() <= MODULES.length() + path.length()) {
            return List.of();
        }
        return List.of(javaClass.getPackageName().substring(MODULES.length() + path.length() + 1).split("\\."));
    }

    private static boolean inInternal(JavaClass javaClass) {
        return segmentsAfterModule(javaClass).stream().findFirst().filter("internal"::equals).isPresent();
    }

    private static String adapter(JavaClass javaClass) {
        final List<String> segments = segmentsAfterModule(javaClass);
        if (segments.size() < 2 || !"internal".equals(segments.get(0))) {
            return null;
        }
        return modulePath(javaClass) + ".internal." + segments.get(1);
    }

    private static boolean generatedByAntlr(JavaClass javaClass) {
        return GENERATED_BY_ANTLR.contains(javaClass.getSimpleName());
    }

    private static boolean isFactory(JavaClass javaClass) {
        return javaClass.getSimpleName().endsWith("Factory") || ENTRY_POINTS.contains(javaClass.getSimpleName());
    }

    private static DescribedPredicate<JavaClass> areInAPublicPackage() {
        return DescribedPredicate.describe("are in a public package of a module",
                javaClass -> !modulePath(javaClass).isEmpty() && segmentsAfterModule(javaClass).isEmpty());
    }

    private static DescribedPredicate<JavaClass> areInAModule() {
        return DescribedPredicate.describe("are in a module", javaClass -> !modulePath(javaClass).isEmpty());
    }

    private static DescribedPredicate<JavaClass> areInInternal() {
        return DescribedPredicate.describe("are in an internal package", ModuleRulesTest::inInternal);
    }

    private static DescribedPredicate<JavaClass> areInTheInternalRoot() {
        return DescribedPredicate.describe("are in the root of an internal package",
                javaClass -> segmentsAfterModule(javaClass).equals(List.of("internal")));
    }

    private static DescribedPredicate<JavaClass> areInAnAdapter() {
        return DescribedPredicate.describe("are in an adapter package", javaClass -> adapter(javaClass) != null);
    }

    private static DescribedPredicate<JavaClass> areInAPlugin() {
        return DescribedPredicate.describe("are in a plugin package",
                javaClass -> segmentsAfterModule(javaClass).equals(List.of("plugin")));
    }

    private static ArchCondition<JavaClass> noDependency(String what, BiPredicate<JavaClass, JavaClass> forbidden) {
        return new ArchCondition<>("never " + what) {
            @Override
            public void check(JavaClass item, ConditionEvents events) {
                item.getDirectDependenciesFromSelf().stream()
                        .filter(dependency -> forbidden.test(item, dependency.getTargetClass()))
                        .forEach(dependency -> events.add(SimpleConditionEvent.violated(item,
                                dependency.getDescription())));
            }
        };
    }

    private static ArchCondition<JavaClass> beNamedOnly(String by, BiPredicate<JavaClass, JavaClass> allowed) {
        return new ArchCondition<>("be named only " + by) {
            @Override
            public void check(JavaClass item, ConditionEvents events) {
                item.getDirectDependenciesToSelf().stream()
                        .filter(dependency -> !allowed.test(dependency.getOriginClass(), item))
                        .forEach(dependency -> events.add(SimpleConditionEvent.violated(item,
                                dependency.getDescription())));
            }
        };
    }

    private static ArchCondition<JavaClass> haveTwoImplementationsOrBeNamedOutsideTheModule() {
        return new ArchCondition<>("have two production implementations or be named outside its module") {
            @Override
            public void check(JavaClass item, ConditionEvents events) {
                if (item.isAnnotation() || item.reflect().isSealed()
                        || item.isAnnotatedWith(FunctionalInterface.class) || generatedByAntlr(item)) {
                    return;
                }
                final long implementations = item.getSubclasses().stream()
                        .filter(subclass -> !subclass.isInterface()).count();
                final boolean namedOutside = item.getDirectDependenciesToSelf().stream()
                        .map(Dependency::getOriginClass)
                        .anyMatch(origin -> !modulePath(origin).equals(modulePath(item)));
                if (implementations == 1 && !namedOutside) {
                    events.add(SimpleConditionEvent.violated(item,
                            item.getName() + " has one implementation and nothing outside its module names it"));
                }
            }
        };
    }
}
