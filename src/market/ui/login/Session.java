package market.ui.login;

/**
 * 로그인한 관리자를 화면에 넘길 때 쓰는 값입니다. {@code Admin}에는 비밀번호 해시와 솔트가 있으므로 화면은 ID와 아이디만 들고 있습니다.
 *
 * @param adminId 관리자 ID
 * @param username 아이디
 */
public record Session(int adminId, String username) {}
