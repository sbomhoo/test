package com.example.thirteenf.service;

import com.example.thirteenf.model.Holding;
import com.example.thirteenf.model.Investor;
import com.example.thirteenf.model.SecFiling;
import com.example.thirteenf.model.SecHolding;
import com.example.thirteenf.model.TrackedInvestor;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class InvestorService {

  private static final Duration CACHE_TTL = Duration.ofMinutes(30);

  private final SecEdgarClient secEdgarClient;
  private final CusipTickerMapper cusipTickerMapper;
  private volatile List<Investor> cachedInvestors;
  private volatile Instant cacheExpiresAt = Instant.EPOCH;

  public InvestorService(SecEdgarClient secEdgarClient, CusipTickerMapper cusipTickerMapper) {
    this.secEdgarClient = secEdgarClient;
    this.cusipTickerMapper = cusipTickerMapper;
  }

  public synchronized List<Investor> findAll() {
    if (cachedInvestors != null && Instant.now().isBefore(cacheExpiresAt)) {
      return cachedInvestors;
    }

    List<Investor> investors = trackedInvestors().stream()
        .map(this::fetchInvestor)
        .filter(investor -> !investor.holdings().isEmpty())
        .toList();

    cachedInvestors = investors.isEmpty() ? sampleInvestors() : investors;
    cacheExpiresAt = Instant.now().plus(CACHE_TTL);
    return cachedInvestors;
  }

  private Investor fetchInvestor(TrackedInvestor trackedInvestor) {
    List<SecFiling> filings = secEdgarClient.findRecent13FFilings(trackedInvestor.cik());
    if (filings.isEmpty()) {
      return sampleInvestor(trackedInvestor.id());
    }

    SecFiling latestFiling = filings.get(0);
    List<SecHolding> latestHoldings = secEdgarClient.fetchInformationTable(
        trackedInvestor.cik(),
        latestFiling
    );
    if (latestHoldings.isEmpty()) {
      return sampleInvestor(trackedInvestor.id());
    }

    List<SecHolding> previousHoldings = filings.size() > 1
        ? secEdgarClient.fetchInformationTable(trackedInvestor.cik(), filings.get(1))
        : List.of();

    return toInvestor(trackedInvestor, latestFiling, latestHoldings, previousHoldings);
  }

  private Investor toInvestor(
      TrackedInvestor trackedInvestor,
      SecFiling filing,
      List<SecHolding> latestHoldings,
      List<SecHolding> previousHoldings
  ) {
    List<SecHolding> aggregatedLatestHoldings = aggregateByCusip(latestHoldings);
    List<SecHolding> aggregatedPreviousHoldings = aggregateByCusip(previousHoldings);
    long latestTotal = aggregatedLatestHoldings.stream().mapToLong(SecHolding::value).sum();
    long previousTotal = aggregatedPreviousHoldings.stream().mapToLong(SecHolding::value).sum();
    Map<String, SecHolding> previousByCusip = aggregatedPreviousHoldings.stream()
        .collect(Collectors.toMap(
            SecHolding::cusip,
            Function.identity(),
            (first, second) -> first
        ));

    List<Holding> holdings = aggregatedLatestHoldings.stream()
        .sorted(Comparator.comparingLong(SecHolding::value).reversed())
        .limit(25)
        .map(holding -> toHolding(holding, latestTotal, previousTotal, previousByCusip))
        .toList();

    return new Investor(
        trackedInvestor.id(),
        trackedInvestor.name(),
        trackedInvestor.manager(),
        filing.reportDate().isBlank() ? filing.filingDate() : filing.reportDate(),
        latestTotal / 1_000_000.0,
        holdings
    );
  }

  private static List<SecHolding> aggregateByCusip(List<SecHolding> holdings) {
    return holdings.stream()
        .collect(Collectors.groupingBy(SecHolding::cusip))
        .values()
        .stream()
        .map(InvestorService::combineHoldings)
        .toList();
  }

  private static SecHolding combineHoldings(List<SecHolding> holdings) {
    SecHolding first = holdings.get(0);
    long totalValue = holdings.stream().mapToLong(SecHolding::value).sum();
    long totalShares = holdings.stream().mapToLong(SecHolding::shares).sum();

    return new SecHolding(
        first.issuerName(),
        first.titleOfClass(),
        first.cusip(),
        totalValue,
        totalShares
    );
  }

  private Holding toHolding(
      SecHolding holding,
      long latestTotal,
      long previousTotal,
      Map<String, SecHolding> previousByCusip
  ) {
    SecHolding previous = previousByCusip.get(holding.cusip());
    double latestWeight = percentage(holding.value(), latestTotal);
    double previousWeight = previous == null ? 0 : percentage(previous.value(), previousTotal);
    double change = latestWeight - previousWeight;

    return new Holding(
        holding.issuerName(),
        cusipTickerMapper.tickerOrCusip(holding.cusip(), holding.issuerName()),
        holding.titleOfClass().isBlank() ? "13F Holding" : holding.titleOfClass(),
        round(latestWeight),
        round(change),
        status(previous, change)
    );
  }

  private static String status(SecHolding previous, double change) {
    if (previous == null) {
      return "new";
    }
    if (change > 0.2) {
      return "added";
    }
    if (change < -0.2) {
      return "reduced";
    }
    return "hold";
  }

  private static double percentage(long value, long total) {
    if (total <= 0) {
      return 0;
    }
    return value * 100.0 / total;
  }

  private static double round(double value) {
    return Math.round(value * 10.0) / 10.0;
  }

  private static List<TrackedInvestor> trackedInvestors() {
    return List.of(
        new TrackedInvestor("berkshire", "Berkshire Hathaway", "Warren Buffett", "1067983"),
        new TrackedInvestor("pershing", "Pershing Square", "Bill Ackman", "1336528"),
        new TrackedInvestor("bridgewater", "Bridgewater Associates", "Ray Dalio legacy team", "1350694"),
        new TrackedInvestor("tiger", "Tiger Global", "Chase Coleman", "1167483"),
        new TrackedInvestor("ark", "ARK Investment Management", "Cathie Wood", "1697748")
    );
  }

  private static List<Investor> sampleInvestors() {
    return List.of(
        new Investor(
            "berkshire",
            "Berkshire Hathaway",
            "Warren Buffett",
            "2024 Q4 sample",
            267.4,
            List.of(
                holding("Apple", "AAPL", "Technology", 26.2, -7.8, "reduced"),
                holding("American Express", "AXP", "Financials", 16.8, 0, "hold"),
                holding("Bank of America", "BAC", "Financials", 11.3, -2.2, "reduced"),
                holding("Coca-Cola", "KO", "Consumer Defensive", 10.9, 0, "hold"),
                holding("Chevron", "CVX", "Energy", 6.4, 1.1, "added")
            )
        ),
        new Investor(
            "ark",
            "ARK Investment Management",
            "Cathie Wood",
            "2024 Q4 sample",
            13.8,
            List.of(
                holding("Tesla", "TSLA", "Consumer Cyclical", 10.7, 1.6, "added"),
                holding("Coinbase Global", "COIN", "Financials", 8.9, -1.1, "reduced"),
                holding("Roku", "ROKU", "Communication Services", 7.4, 0.8, "added"),
                holding("Block", "SQ", "Technology", 6.8, 0, "hold"),
                holding("Palantir Technologies", "PLTR", "Technology", 4.9, 4.9, "new")
            )
        )
    );
  }

  private static Investor sampleInvestor(String id) {
    return sampleInvestors().stream()
        .filter(investor -> investor.id().equals(id))
        .findFirst()
        .orElse(new Investor(id, id, "Sample fallback", "sample", 0, List.of()));
  }

  private static Holding holding(
      String name,
      String ticker,
      String sector,
      double weight,
      double change,
      String status
  ) {
    return new Holding(name, ticker, sector, weight, change, status);
  }
}
