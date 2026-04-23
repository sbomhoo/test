package com.example.thirteenf.model;

public record MarketIndex(
    String id,
    String name,
    String symbol,
    double value,
    double change,
    double changePercent
) {
}
