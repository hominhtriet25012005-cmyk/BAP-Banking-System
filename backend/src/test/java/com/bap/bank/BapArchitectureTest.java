package com.bap.bank;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.web.bind.annotation.RestController;

class BapArchitectureTest {

    private static final String ROOT = "com.bap.bank";
    private static final Set<String> FLOATING_POINT_TYPES = Set.of(
            "float", "double", Float.class.getName(), Double.class.getName(),
            "[F", "[D", "[Ljava.lang.Float;", "[Ljava.lang.Double;");

    private static final JavaClasses PRODUCTION_CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(ROOT);

    @Test
    void verifiesModulithBoundaries() {
        // Modulith checks module cycles and access to explicitly exposed interfaces.
        ApplicationModules.of(BapBankingApplication.class).verify();
    }

    @Test
    void restControllersDoNotAccessRepositories() {
        // Keep transaction boundaries and business decisions in the application layer.
        noClasses().that().areAnnotatedWith(RestController.class)
                .should().dependOnClassesThat().haveSimpleNameEndingWith("Repository")
                .check(PRODUCTION_CLASSES);
    }

    @Test
    void domainAndMonetaryFieldsDoNotUseFloatingPoint() {
        var domainOrMonetaryFields = DescribedPredicate.<JavaField>describe("domain or monetary fields",
                field -> field.getOwner().getPackageName().contains(".domain.")
                        || field.getOwner().getPackageName().endsWith(".domain")
                        || field.getOwner().getSimpleName().matches(".*(Money|Monetary|Amount|Balance|Currency).*"));
        var floatingPoint = DescribedPredicate.<JavaClass>describe("a floating-point type",
                type -> FLOATING_POINT_TYPES.contains(type.getName()));

        // Slice 0 has no financial domain yet. Check every matching field as soon as one exists.
        noFields().that(domainOrMonetaryFields).should().haveRawType(floatingPoint)
                .allowEmptyShould(true)
                .check(PRODUCTION_CLASSES);
    }

    @Test
    void modulesDoNotAccessAnotherModulesInternalPackages() {
        // Internal packages remain private even if a named interface is added in a future slice.
        classes().should(new ArchCondition<JavaClass>("avoid dependencies on other modules' internals") {
            @Override
            public void check(JavaClass origin, ConditionEvents events) {
                for (Dependency dependency : origin.getDirectDependenciesFromSelf()) {
                    JavaClass target = dependency.getTargetClass();
                    String targetPackage = target.getPackageName();
                    if (targetPackage.startsWith(ROOT + ".")
                            && (targetPackage.endsWith(".internal") || targetPackage.contains(".internal."))
                            && !moduleOf(origin).equals(moduleOf(target))) {
                        events.add(SimpleConditionEvent.violated(origin, dependency.getDescription()));
                    }
                }
            }
        }).check(PRODUCTION_CLASSES);
    }

    private static String moduleOf(JavaClass type) {
        String packageName = type.getPackageName();
        String modulePrefix = ROOT + ".";
        return packageName.startsWith(modulePrefix)
                ? packageName.substring(modulePrefix.length()).split("\\.", 2)[0]
                : "";
    }
}
