package market.arch;

import static com.tngtech.archunit.core.domain.JavaCall.Predicates.target;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo;
import static com.tngtech.archunit.core.domain.properties.HasName.Predicates.name;
import static com.tngtech.archunit.core.domain.properties.HasOwner.Predicates.With.owner;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.core.importer.Location;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * 계층 규칙을 ArchUnit으로 강제합니다(설계 문서 11장 "린트와 정적 분석").
 *
 * <p>검사 대상은 {@code out/main}에 컴파일된 앱 코드뿐이고 테스트 클래스는 뺍니다. 아직 해당 패키지에 클래스가 없을 수 있으므로 모든 규칙에 {@code
 * allowEmptyShould(true)}를 둡니다.
 */
@AnalyzeClasses(packages = "market", importOptions = LayerRulesTest.ExcludeTestClasses.class)
class LayerRulesTest {

  /** 화면 계층은 DAO, DB 연결, JDBC를 직접 쓰지 않고 서비스만 거칩니다. */
  @ArchTest
  static final ArchRule uiDoesNotTouchPersistence =
      noClasses()
          .that()
          .resideInAPackage("market.ui..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("market.dao..", "market.db..", "java.sql..")
          .allowEmptyShould(true);

  /** DAO는 위 계층(서비스, 화면)을 모릅니다. */
  @ArchTest
  static final ArchRule daoIsolated =
      noClasses()
          .that()
          .resideInAPackage("market.dao..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("market.service..", "market.ui..")
          .allowEmptyShould(true);

  /** 도메인 타입은 JDK와 도메인 패키지에만 의존합니다. */
  @ArchTest
  static final ArchRule domainIsPure =
      classes()
          .that()
          .resideInAPackage("market.domain..")
          .should()
          .onlyDependOnClassesThat()
          .resideInAnyPackage("java..", "market.domain..")
          .allowEmptyShould(true);

  /** 서비스는 DAO 인터페이스에만 의존하고 JDBC 구현 클래스는 모릅니다(조립은 AppContext). */
  @ArchTest
  static final ArchRule servicesUseDaoInterfaces =
      noClasses()
          .that()
          .resideInAPackage("market.service..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("market.dao.jdbc..")
          .allowEmptyShould(true);

  /** 표준 출력은 콘솔 화면에서만 씁니다. */
  @ArchTest
  static final ArchRule systemOutOnlyInConsole =
      noClasses()
          .that()
          .resideOutsideOfPackage("market.console..")
          .should()
          .accessField(System.class, "out")
          .allowEmptyShould(true);

  /** 예외를 printStackTrace로 흘리지 않습니다. Throwable의 모든 하위 타입에 대한 호출을 막습니다. */
  @ArchTest
  static final ArchRule noPrintStackTrace =
      noClasses()
          .should()
          .callMethodWhere(
              target(name("printStackTrace")).and(target(owner(assignableTo(Throwable.class)))))
          .allowEmptyShould(true);

  /** 테스트(out/test)와 보조 도구(out/tools) 출력 디렉터리의 클래스를 검사 대상에서 뺍니다. */
  static final class ExcludeTestClasses implements ImportOption {
    @Override
    public boolean includes(Location location) {
      return !location.contains("/out/test/") && !location.contains("/out/tools/");
    }
  }
}
