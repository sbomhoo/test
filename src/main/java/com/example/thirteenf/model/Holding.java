package com.example.thirteenf.model;

public record Holding(
    String name,
    String ticker,
    String sector,
    double weight,
    double change,
    String status
) {
}
