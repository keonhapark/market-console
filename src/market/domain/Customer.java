package market.domain;

import java.time.LocalDateTime;

/** 고객(A11). */
public record Customer(
    int id, String name, String email, String phone, String address, LocalDateTime createdAt) {}
