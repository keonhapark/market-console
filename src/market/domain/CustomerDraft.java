package market.domain;

/** 고객 등록·수정 입력값. */
public record CustomerDraft(String name, String email, String phone, String address) {}
