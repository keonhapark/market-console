package market.ui.glass;

import java.awt.Graphics2D;
import java.awt.Rectangle;

/**
 * 유리 아래에 있는 것을 그리는 쪽입니다. 셸의 콘텐츠 영역이 구현합니다.
 *
 * <p>렌더러는 {@code g}를 배경 좌표계로 맞추고(이동·배율 적용) {@code areaInBackdropCoords}로 잘라서 넘깁니다. 구현은 자기 좌표 그대로 그
 * 영역을 그리면 됩니다. 유리 층 자체는 그리지 않아야 합니다(자기 자신을 비추는 되먹임이 생깁니다). 구현이 {@link java.awt.Component}이면 {@link
 * GlassSurface}가 자기 위치를 그 컴포넌트 좌표로 바꿔 넘깁니다.
 */
@FunctionalInterface
public interface Backdrop {

  /**
   * 주어진 영역의 배경을 그립니다.
   *
   * @param g 배경 좌표계로 맞춘 그래픽스
   * @param areaInBackdropCoords 그릴 영역(배경 좌표)
   */
  void paintBackdrop(Graphics2D g, Rectangle areaInBackdropCoords);
}
