package market.error;

/** 요청한 대상이 DB에 없을 때 던집니다. */
public class NotFoundException extends AppException {
  private static final long serialVersionUID = 1L;
  private final String entity;
  private final int id;

  /**
   * 대상 없음 예외를 만듭니다.
   *
   * @param entity 대상 종류(예: "상품")
   * @param id 찾은 ID
   */
  public NotFoundException(String entity, int id) {
    super(entity + " #" + id + "을(를) 찾을 수 없습니다");
    this.entity = entity;
    this.id = id;
  }

  /**
   * 대상 종류를 돌려줍니다.
   *
   * @return 대상 종류
   */
  public String entity() {
    return entity;
  }

  /**
   * 찾은 ID를 돌려줍니다.
   *
   * @return ID
   */
  public int id() {
    return id;
  }
}
