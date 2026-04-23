package com.example.thirteenf.model;

import java.util.List;

public record Investor(
    String id,
    String name,
    String manager,
    String period,
    double value,
    List<Holding> holdings
) {
}
