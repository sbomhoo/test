package com.example.thirteenf.service;

import com.example.thirteenf.model.MarketIndex;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class MarketIndexService {

  private static final Logger log = LoggerFactory.getLogger(MarketIndexService.class);
  private static final String YAHOO_CHART_URL = "https://query1.finance.yahoo.com/v8/finance/chart/";
  private static final String STOOQ_DAILY_URL = "https://stooq.com/q/d/l/";
  private static final Duration CACHE_TTL = Duration.ofMinutes(5);

  private final HttpClient httpClient;
  private final ObjectMapper objectMapper;
  private volatile List<MarketIndex> cachedIndices = List.of();
  private volatile Instant cacheExpiresAt = Instant.EPOCH;

  public MarketIndexService(ObjectMapper objectMapper) {
    this.httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(8))
        .build();
    this.objectMapper = objectMapper;
  }

  public synchronized List<MarketIndex> findAll() {
    if (Instant.now().isBefore(cacheExpiresAt)) {
      return cachedIndices;
    }

    List<MarketIndex> indices = trackedIndices()
        .stream()
        .map(this::fetchIndex)
        .flatMap(Optional::stream)
        .toList();

    cachedIndices = indices;
    cacheExpiresAt = Instant.now().plus(CACHE_TTL);
    return cachedIndices;
  }

  private Optional<MarketIndex> fetchIndex(TrackedIndex trackedIndex) {
    Optional<MarketIndex> yahooIndex = fetchYahooIndex(trackedIndex);
    if (yahooIndex.isPresent()) {
      return yahooIndex;
    }

    return fetchStooqIndex(trackedIndex);
  }

  private Optional<MarketIndex> fetchYahooIndex(TrackedIndex trackedIndex) {
    try {
      String json = getText(yahooChartUrl(trackedIndex.yahooSymbol()));
      JsonNode result = objectMapper.readTree(json)
          .path("chart")
          .path("result")
          .path(0);

      if (result.isMissingNode()) {
        return Optional.empty();
      }

      JsonNode meta = result.path("meta");
      double latest = meta.path("regularMarketPrice").asDouble(Double.NaN);
      double previous = meta.path("chartPreviousClose").asDouble(Double.NaN);

      if (!Double.isFinite(latest) || !Double.isFinite(previous) || previous == 0) {
        return Optional.empty();
      }

      double change = latest - previous;
      return Optional.of(toMarketIndex(trackedIndex, latest, change, change * 100 / previous));
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      log.warn("Interrupted while fetching Yahoo market index {}", trackedIndex.name());
      return Optional.empty();
    } catch (IOException | RuntimeException e) {
      log.warn("Failed to fetch Yahoo market index {}: {}", trackedIndex.name(), e.getMessage());
      return Optional.empty();
    }
  }

  private Optional<MarketIndex> fetchStooqIndex(TrackedIndex trackedIndex) {
    try {
      String csv = getText(stooqDailyUrl(trackedIndex.stooqSymbol()));
      List<Double> closes = parseClosePrices(csv);
      if (closes.size() < 2) {
        return Optional.empty();
      }

      double previous = closes.get(closes.size() - 2);
      double latest = closes.get(closes.size() - 1);
      double change = latest - previous;
      return Optional.of(toMarketIndex(trackedIndex, latest, change, previous == 0 ? 0 : change * 100 / previous));
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      log.warn("Interrupted while fetching Stooq market index {}", trackedIndex.name());
      return Optional.empty();
    } catch (IOException | RuntimeException e) {
      log.warn("Failed to fetch Stooq market index {}: {}", trackedIndex.name(), e.getMessage());
      return Optional.empty();
    }
  }

  private static MarketIndex toMarketIndex(
      TrackedIndex trackedIndex,
      double latest,
      double change,
      double changePercent
  ) {
    return new MarketIndex(
        trackedIndex.id(),
        trackedIndex.name(),
        trackedIndex.yahooSymbol(),
        round(latest),
        round(change),
        round(changePercent)
    );
  }

  private String getText(String url) throws IOException, InterruptedException {
    HttpRequest request = HttpRequest.newBuilder()
        .uri(URI.create(url))
        .timeout(Duration.ofSeconds(12))
        .header("User-Agent", "Mozilla/5.0 (compatible; 13F-Radar/1.0)")
        .header("Accept", "application/json, text/csv, text/plain, */*")
        .GET()
        .build();

    HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    if (response.statusCode() < 200 || response.statusCode() >= 300) {
      throw new IOException("Market index request failed: " + response.statusCode());
    }
    return response.body();
  }

  private static String yahooChartUrl(String symbol) {
    String encodedSymbol = URLEncoder.encode(symbol, StandardCharsets.UTF_8);
    return YAHOO_CHART_URL + encodedSymbol + "?range=5d&interval=1d";
  }

  private static String stooqDailyUrl(String symbol) {
    String encodedSymbol = URLEncoder.encode(symbol, StandardCharsets.UTF_8);
    return STOOQ_DAILY_URL + "?s=" + encodedSymbol + "&i=d";
  }

  private static List<Double> parseClosePrices(String csv) {
    String[] lines = csv.split("\\R");
    List<Double> closes = new ArrayList<>();

    for (int i = 1; i < lines.length; i++) {
      String line = lines[i].trim();
      if (line.isEmpty()) {
        continue;
      }

      String[] columns = line.split(",");
      if (columns.length < 5 || "null".equalsIgnoreCase(columns[4])) {
        continue;
      }

      closes.add(Double.parseDouble(columns[4]));
    }

    return closes;
  }

  private static double round(double value) {
    return Math.round(value * 100.0) / 100.0;
  }

  private static List<TrackedIndex> trackedIndices() {
    return List.of(
        new TrackedIndex("sp500", "S&P 500", "^GSPC", "^spx"),
        new TrackedIndex("nasdaq", "NASDAQ", "^IXIC", "^ndq"),
        new TrackedIndex("dow", "Dow Jones", "^DJI", "^dji"),
        new TrackedIndex("russell", "Russell 2000", "^RUT", "^rut"),
        new TrackedIndex("vix", "VIX", "^VIX", "^vix"),
        new TrackedIndex("kospi", "KOSPI", "^KS11", "^kospi"),
        new TrackedIndex("usdkrw", "USD/KRW", "KRW=X", "usdkrw")
    );
  }

  private record TrackedIndex(
      String id,
      String name,
      String yahooSymbol,
      String stooqSymbol
  ) {
  }
}
