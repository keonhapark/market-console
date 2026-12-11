package market.util;

import java.util.function.Function;

/**
 * CSV 열 하나: 머리글과 행에서 값을 꺼내는 함수입니다(전략 패턴).
 *
 * @param <T> 행 타입
 * @param header 머리글
 * @param value 값 추출 함수(null을 돌려주면 빈 칸)
 */
public record CsvColumn<T>(String header, Function<T, String> value) {}
