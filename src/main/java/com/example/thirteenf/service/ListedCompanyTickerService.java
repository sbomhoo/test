package com.example.thirteenf.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ListedCompanyTickerService {

  private static final Duration CACHE_TTL = Duration.ofHours(24);

  private final HttpClient httpClient;
  private final ObjectMapper objectMapper;
  private final String userAgent;
  private final String tickerMasterUrl;
  private volatile List<ListedCompany> cachedCompanies = List.of();
  private volatile Instant cacheExpiresAt = Instant.EPOCH;

  public ListedCompanyTickerService(
      ObjectMapper objectMapper,
      @Value("${sec.edgar.user-agent}") String userAgent,
      @Value("${sec.edgar.ticker-master-url}") String tickerMasterUrl
  ) {
    this.httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build();
    this.objectMapper = objectMapper;
    this.userAgent = userAgent;
    this.tickerMasterUrl = tickerMasterUrl;
  }

  public Optional<String> findTickerByIssuerName(String issuerName) {
    String normalizedIssuerName = normalizeName(issuerName);
    if (normalizedIssuerName.isBlank()) {
      return Optional.empty();
    }

    return companies().stream()
        .filter(company ->
            normalizedIssuerName.equals(company.normalizedName())
                || normalizedIssuerName.contains(company.normalizedName())
                || company.normalizedName().contains(normalizedIssuerName)
        )
        .max(Comparator.comparingInt(company -> company.normalizedName().length()))
        .map(ListedCompany::ticker);
  }

  private List<ListedCompany> companies() {
    if (Instant.now().isBefore(cacheExpiresAt) && !cachedCompanies.isEmpty()) {
      return cachedCompanies;
    }
    synchronized (this) {
      if (Instant.now().isBefore(cacheExpiresAt) && !cachedCompanies.isEmpty()) {
        return cachedCompanies;
      }
      cachedCompanies = fetchCompanies();
      cacheExpiresAt = Instant.now().plus(CACHE_TTL);
      return cachedCompanies;
    }
  }

  private List<ListedCompany> fetchCompanies() {
    try {
      HttpRequest request = HttpRequest.newBuilder()
          .uri(URI.create(tickerMasterUrl))
          .timeout(Duration.ofSeconds(20))
          .header("User-Agent", userAgent)
          .header("Accept", "application/json")
          .GET()
          .build();
      HttpResponse<String> response = httpClient.send(
          request,
          HttpResponse.BodyHandlers.ofString()
      );
      if (response.statusCode() < 200 || response.statusCode() >= 300) {
        return List.of();
      }

      JsonNode data = objectMapper.readTree(response.body()).path("data");
      List<ListedCompany> companies = new ArrayList<>();
      for (JsonNode row : data) {
        String name = row.path(1).asText();
        String ticker = row.path(2).asText();
        if (!name.isBlank() && !ticker.isBlank()) {
          companies.add(new ListedCompany(name, normalizeName(name), ticker));
        }
      }
      return companies;
    } catch (IOException e) {
      return List.of();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return List.of();
    }
  }

  private static String normalizeName(String name) {
    if (name == null) {
      return "";
    }

    return name
        .toUpperCase(Locale.ROOT)
        .replace("&", " AND ")
        .replaceAll("[^A-Z0-9 ]", " ")
        .replaceAll("\\b(INCORPORATED|INC|CORPORATION|CORP|COMPANY|CO|PLC|LTD|LIMITED|NEW|DE|THE)\\b", " ")
        .replaceAll("\\b(CLASS|CL|COM|COMMON|STOCK|ORDINARY|SHARES|ADR|ADS)\\b", " ")
        .replaceAll("\\s+", " ")
        .trim();
  }

  private record ListedCompany(String name, String normalizedName, String ticker) {
  }
}
