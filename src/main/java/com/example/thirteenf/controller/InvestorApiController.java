package com.example.thirteenf.controller;

import com.example.thirteenf.model.Investor;
import com.example.thirteenf.service.InvestorService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/investors")
public class InvestorApiController {

  private final InvestorService investorService;

  public InvestorApiController(InvestorService investorService) {
    this.investorService = investorService;
  }

  @GetMapping
  public List<Investor> findAll() {
    return investorService.findAll();
  }
}
