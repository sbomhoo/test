package com.example.thirteenf.controller;

import com.example.thirteenf.model.MarketIndex;
import com.example.thirteenf.service.MarketIndexService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/market-indices")
public class MarketIndexApiController {

  private final MarketIndexService marketIndexService;

  public MarketIndexApiController(MarketIndexService marketIndexService) {
    this.marketIndexService = marketIndexService;
  }

  @GetMapping
  public List<MarketIndex> findAll() {
    return marketIndexService.findAll();
  }
}
