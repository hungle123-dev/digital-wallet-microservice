package com.digitalwallet.wallet;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** Rules tolerate empty packages, because the first layers only arrive with WAL-03. */
@AnalyzeClasses(
        packages = "com.digitalwallet.wallet",
        importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String DOMAIN = "..wallet.domain..";
    private static final String APPLICATION = "..wallet.application..";
    private static final String ADAPTER = "..wallet.adapter..";

    @ArchTest
    static final ArchRule dependenciesPointInwards =
            layeredArchitecture()
                    .consideringOnlyDependenciesInLayers()
                    .withOptionalLayers(true)
                    .layer("domain")
                    .definedBy(DOMAIN)
                    .layer("application")
                    .definedBy(APPLICATION)
                    .layer("adapter")
                    .definedBy(ADAPTER)
                    .whereLayer("application")
                    .mayOnlyBeAccessedByLayers("adapter")
                    .whereLayer("adapter")
                    .mayNotBeAccessedByAnyLayer();

    @ArchTest
    static final ArchRule domainIsPlainJava =
            noClasses()
                    .that()
                    .resideInAPackage(DOMAIN)
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(
                            "org.springframework..", "jakarta..", "java.sql..", "tools.jackson..")
                    .allowEmptyShould(true);

    @ArchTest
    static final ArchRule applicationKnowsNeitherHttpNorSql =
            noClasses()
                    .that()
                    .resideInAPackage(APPLICATION)
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(
                            "org.springframework.http..",
                            "org.springframework.web..",
                            "org.springframework.jdbc..",
                            "org.springframework.kafka..",
                            "java.sql..")
                    .allowEmptyShould(true);
}
