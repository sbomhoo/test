package com.example.thirteenf.service;

import com.example.thirteenf.model.SecFiling;
import com.example.thirteenf.model.SecHolding;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class SecEdgarClient {

  private static final String DATA_BASE_URL = "https://data.sec.gov";
  private static final String ARCHIVES_BASE_URL = "https://www.sec.gov/Archives/edgar/data";

  private final HttpClient httpClient;
  private final ObjectMapper objectMapper;
  private final ThirteenFParser parser;
  private final String userAgent;

  public SecEdgarClient(
      ObjectMapper objectMapper,
      ThirteenFParser parser,
      @Value("${sec.edgar.user-agent}") String userAgent
  ) {
    this.httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build();
    this.objectMapper = objectMapper;
    this.parser = parser;
    this.userAgent = userAgent;
  }

  public List<SecFiling> findRecent13FFilings(String cik) {
    try {
      JsonNode recent = getJson(DATA_BASE_URL + "/submissions/CIK" + normalizeCik(cik) + ".json")
          .path("filings")
          .path("recent");

      JsonNode forms = recent.path("form");
      JsonNode accessionNumbers = recent.path("accessionNumber");
      JsonNode filingDates = recent.path("filingDate");
      JsonNode reportDates = recent.path("reportDate");
      JsonNode primaryDocuments = recent.path("primaryDocument");

      List<SecFiling> filings = new ArrayList<>();
      for (int i = 0; i < forms.size(); i++) {
        String form = forms.path(i).asText();
        if (!form.equals("13F-HR") && !form.equals("13F-HR/A")) {
          continue;
        }

        filings.add(new SecFiling(
            accessionNumbers.path(i).asText(),
            filingDates.path(i).asText(),
            reportDates.path(i).asText(),
            primaryDocuments.path(i).asText()
        ));
      }

      filings.sort(Comparator.comparing(SecFiling::filingDate).reversed());
      return filings;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return List.of();
    } catch (IOException e) {
      return List.of();
    }
  }

  public List<SecHolding> fetchInformationTable(String cik, SecFiling filing) {
    try {
      String fileName = findInformationTableFile(cik, filing).orElse(filing.primaryDocument());
      String xml = getText(filingDocumentUrl(cik, filing, fileName));
      return parser.parse(xml);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return List.of();
    } catch (IOException e) {
      return List.of();
    }
  }

  private Optional<String> findInformationTableFile(String cik, SecFiling filing)
      throws IOException, InterruptedException {
    JsonNode items = getJson(filingDirectoryUrl(cik, filing) + "/index.json")
        .path("directory")
        .path("item");

    for (JsonNode item : items) {
      String name = item.path("name").asText();
      String lowerName = name.toLowerCase(Locale.ROOT);
      if (lowerName.endsWith(".xml") && lowerName.contains("info")) {
        return Optional.of(name);
      }
    }

    for (JsonNode item : items) {
      String name = item.path("name").asText();
      String lowerName = name.toLowerCase(Locale.ROOT);
      if (lowerName.endsWith(".xml") && !lowerName.contains("primary_doc")) {
        return Optional.of(name);
      }
    }

    return Optional.empty();
  }

  private JsonNode getJson(String url) throws IOException, InterruptedException {
    return objectMapper.readTree(getText(url));
  }

  private String getText(String url) throws IOException, InterruptedException {
    HttpRequest request = HttpRequest.newBuilder()
        .uri(URI.create(url))
        .timeout(Duration.ofSeconds(20))
        .header("User-Agent", userAgent)
        .header("Accept", "application/json, application/xml, text/xml, text/plain, */*")
        .GET()
        .build();

    HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    Thread.sleep(120);
    if (response.statusCode() < 200 || response.statusCode() >= 300) {
      throw new IOException("SEC request failed: " + response.statusCode() + " " + url);
    }
    return response.body();
  }

  private static String filingDirectoryUrl(String cik, SecFiling filing) {
    return ARCHIVES_BASE_URL
        + "/"
        + Long.parseLong(cik)
        + "/"
        + filing.accessionNumberWithoutDashes();
  }

  private static String filingDocumentUrl(String cik, SecFiling filing, String fileName) {
    return filingDirectoryUrl(cik, filing)
        + "/"
        + URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
  }

  private static String normalizeCik(String cik) {
    return String.format("%010d", Long.parseLong(cik));
  }
}
