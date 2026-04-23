package com.example.thirteenf.service;

import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class CusipTickerMapper {

  private final ListedCompanyTickerService listedCompanyTickerService;

  public CusipTickerMapper(ListedCompanyTickerService listedCompanyTickerService) {
    this.listedCompanyTickerService = listedCompanyTickerService;
  }

  private static final Map<String, String> TICKERS_BY_CUSIP = Map.ofEntries(
      Map.entry("02079K107", "GOOG"),
      Map.entry("02079K305", "GOOGL"),
      Map.entry("023135106", "AMZN"),
      Map.entry("025816109", "AXP"),
      Map.entry("037833100", "AAPL"),
      Map.entry("060505104", "BAC"),
      Map.entry("166764100", "CVX"),
      Map.entry("169656105", "CMG"),
      Map.entry("191216100", "KO"),
      Map.entry("19260Q107", "COIN"),
      Map.entry("30303M102", "META"),
      Map.entry("43300A203", "HLT"),
      Map.entry("464287200", "IVV"),
      Map.entry("478160104", "JNJ"),
      Map.entry("594918104", "MSFT"),
      Map.entry("654106103", "NKE"),
      Map.entry("67066G104", "NVDA"),
      Map.entry("69608A108", "PLTR"),
      Map.entry("742718109", "PG"),
      Map.entry("76131D103", "QSR"),
      Map.entry("77543R102", "ROKU"),
      Map.entry("81141R100", "SE"),
      Map.entry("852234103", "XYZ"),
      Map.entry("88160R101", "TSLA")
  );

  private static final Map<String, String> TICKERS_BY_ISSUER_KEYWORD = Map.ofEntries(
      Map.entry("APPLE", "AAPL"),
      Map.entry("AMERICAN EXPRESS", "AXP"),
      Map.entry("BANK OF AMERICA", "BAC"),
      Map.entry("BERKSHIRE", "BRK.B"),
      Map.entry("BLOCK", "XYZ"),
      Map.entry("CHEVRON", "CVX"),
      Map.entry("COCA COLA", "KO"),
      Map.entry("COINBASE", "COIN"),
      Map.entry("HILTON", "HLT"),
      Map.entry("JOHNSON & JOHNSON", "JNJ"),
      Map.entry("META", "META"),
      Map.entry("MICROSOFT", "MSFT"),
      Map.entry("NVIDIA", "NVDA"),
      Map.entry("PALANTIR", "PLTR"),
      Map.entry("ROKU", "ROKU"),
      Map.entry("TESLA", "TSLA")
  );

  public String tickerOrCusip(String cusip, String issuerName) {
    String normalizedCusip = normalize(cusip);
    String ticker = TICKERS_BY_CUSIP.get(normalizedCusip);
    if (ticker != null) {
      return ticker;
    }

    String normalizedIssuerName = normalizeIssuerName(issuerName);
    String keywordTicker = TICKERS_BY_ISSUER_KEYWORD.entrySet().stream()
        .filter(entry -> normalizedIssuerName.contains(entry.getKey()))
        .map(Map.Entry::getValue)
        .findFirst()
        .orElse(null);
    if (keywordTicker != null) {
      return keywordTicker;
    }

    return listedCompanyTickerService.findTickerByIssuerName(issuerName)
        .orElse(normalizedCusip);
  }

  private static String normalize(String cusip) {
    if (cusip == null) {
      return "";
    }
    return cusip.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
  }

  private static String normalizeIssuerName(String issuerName) {
    if (issuerName == null) {
      return "";
    }
    return issuerName.toUpperCase(Locale.ROOT).replace(".", "").replace(",", "");
  }
}
