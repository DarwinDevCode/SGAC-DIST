package ec.edu.uteq.sgac.ayudantias;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "ec.edu.uteq.sgac", importOptions = ImportOption.DoNotIncludeTests.class)
class ArquitecturaTest {

  @ArchTest
  static final ArchRule modulosSinCiclos = slices().matching("ec.edu.uteq.sgac.ayudantias.(*)..").should().beFreeOfCycles();

  @ArchTest
  static final ArchRule comunNoConoceServicios = noClasses().that().resideInAPackage("..sgac.comun..").should().dependOnClassesThat().resideInAPackage("..sgac.ayudantias..");

  @ArchTest
  static final ArchRule controladoresSinSql = noClasses().that().haveSimpleNameEndingWith("Controller").should().dependOnClassesThat().resideInAPackage("org.springframework.jdbc..").allowEmptyShould(true);
}
