package com.example.thirteenf.model;

public record SecHolding(
    String issuerName,
    String titleOfClass,
    String cusip,
    long value,
    long shares
) {
}
