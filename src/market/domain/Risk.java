package market.domain;

/** 재고 위험도. CRITICAL은 남은 일수 3일 이하, WARNING은 7일 이하입니다. */
public enum Risk {
  CRITICAL,
  WARNING,
  OK,
  NO_SALES
}
