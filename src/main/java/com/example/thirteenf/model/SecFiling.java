package com.example.thirteenf.model;

public record SecFiling(
    String accessionNumber,
    String filingDate,
    String reportDate,
    String primaryDocument
) {

  public String accessionNumberWithoutDashes() {
    return accessionNumber.replace("-", "");
  }
}
