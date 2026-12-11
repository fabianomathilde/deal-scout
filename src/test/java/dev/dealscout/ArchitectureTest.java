package dev.dealscout;

import static com.tngtech.archunit.base.DescribedPredicate.alwaysTrue;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.onionArchitecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/** Keeps the hexagon honest: the core never depends on adapters, frameworks or configuration. */
class ArchitectureTest {

  private static final JavaClasses CLASSES = new ClassFileImporter()
      .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
      .importPackages("dev.dealscout");

  @Test
  void dependenciesPointInwards() {
    onionArchitecture()
        .domainModels("dev.dealscout.domain")
        .domainServices("dev.dealscout.domain.scoring..", "dev.dealscout.domain.post..")
        .applicationServices("dev.dealscout.application..")
        .adapter("shopee", "dev.dealscout.adapter.out.shopee..")
        .adapter("firestore", "dev.dealscout.adapter.out.firestore..")
        .adapter("memory", "dev.dealscout.adapter.out.memory..")
        .adapter("notification", "dev.dealscout.adapter.out.notification..")
        // The composition root (App) and its configuration loading may wire everything together.
        .ignoreDependency(resideInAnyPackage("dev.dealscout", "dev.dealscout.config.."), alwaysTrue())
        .check(CLASSES);
  }

  @Test
  void coreUsesNoFrameworks() {
    noClasses()
        .that().resideInAnyPackage("dev.dealscout.domain..", "dev.dealscout.application..")
        .should().dependOnClassesThat().resideInAnyPackage(
            "com.google..", "com.fasterxml..", "java.net.http..", "dev.dealscout.config..")
        .check(CLASSES);
  }
}
