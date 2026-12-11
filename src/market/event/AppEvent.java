package market.event;

/** 데이터 변경 알림. 서비스가 쓰기를 커밋한 뒤 발행하고, 화면이 구독해 다시 읽습니다. */
public sealed interface AppEvent
    permits ProductsChanged, CategoriesChanged, CustomersChanged, OrdersChanged, StockInsChanged {}
