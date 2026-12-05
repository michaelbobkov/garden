package dev.gardenui.api.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** A-A1 · layering rules from docs/spec/services/api.md §4. */
@AnalyzeClasses(packages = "dev.gardenui.api", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

  @ArchTest
  static final ArchRule domainIsFrameworkFree =
      noClasses()
          .that()
          .resideInAPackage("..domain..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "org.springframework..",
              "tools.jackson..",
              "com.fasterxml..",
              "com.github.benmanes..",
              "..api.api..",
              "..api.infra..",
              "..api.config..");

  @ArchTest
  static final ArchRule controllersDoNotUseInfra =
      noClasses()
          .that()
          .resideInAPackage("dev.gardenui.api.api..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("dev.gardenui.api.infra..");

  @ArchTest
  static final ArchRule environmentIsReadOnlyInConfig =
      noClasses()
          .that()
          .resideOutsideOfPackage("dev.gardenui.api.config..")
          .should()
          .callMethod(System.class, "getenv")
          .orShould()
          .callMethod(System.class, "getenv", String.class)
          .orShould()
          .callMethod(System.class, "getProperty", String.class);
}
