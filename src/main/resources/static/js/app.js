const appContext = window.__APP_CONTEXT__ || "/";

const statusLabels = {
  new: "신규",
  added: "확대",
  reduced: "축소",
  hold: "유지",
};

const state = {
  investors: [],
  selectedInvestorId: "",
  query: "",
  sector: "all",
  isLoading: true,
  error: "",
};

const dashboardRoot = document.querySelector("#dashboard");
const searchInput = document.querySelector("#searchInput");
const sectorFilter = document.querySelector("#sectorFilter");
const marketTickerTrack = document.querySelector("#marketTickerTrack");

function money(value) {
  return `$${value.toFixed(1)}B`;
}

function number(value) {
  return value.toLocaleString("en-US", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  });
}

function signedNumber(value) {
  const sign = value > 0 ? "+" : "";
  return `${sign}${number(value)}`;
}

function direction(value) {
  if (value > 0) return "up";
  if (value < 0) return "down";
  return "flat";
}

function directionIcon(value) {
  if (value > 0) return "▲";
  if (value < 0) return "▼";
  return "•";
}

function matchesQuery(query, investor, holding) {
  const normalizedQuery = query.trim().toLowerCase();
  if (!normalizedQuery) return true;

  return [investor.name, investor.manager, holding.name, holding.ticker, holding.sector]
    .join(" ")
    .toLowerCase()
    .includes(normalizedQuery);
}

function matchesSector(sector, holding) {
  return sector === "all" || holding.sector === sector;
}

function getFilteredHoldings(query, sector, investor) {
  return investor.holdings.filter(
    (holding) => matchesQuery(query, investor, holding) && matchesSector(sector, holding),
  );
}

function createElement(tagName, options = {}, children = []) {
  const element = document.createElement(tagName);
  const { className, text, attrs = {}, events = {} } = options;

  if (className) element.className = className;
  if (text !== undefined) element.textContent = text;

  Object.entries(attrs).forEach(([name, value]) => {
    if (value !== undefined && value !== null) {
      element.setAttribute(name, value);
    }
  });

  Object.entries(events).forEach(([name, handler]) => {
    element.addEventListener(name, handler);
  });

  children.forEach((child) => {
    if (child !== null && child !== undefined) {
      element.append(child);
    }
  });

  return element;
}

function renderInvestorCards(investors, selectedInvestorId, query, sector) {
  const cards = investors.map((investor) => {
    const visibleCount = getFilteredHoldings(query, sector, investor).length;

    return createElement(
      "button",
      {
        className: `investor-card ${investor.id === selectedInvestorId ? "active" : ""}`.trim(),
        attrs: { type: "button" },
        events: {
          click: () => {
            state.selectedInvestorId = investor.id;
            render();
          },
        },
      },
      [
        createElement("h3", { text: investor.name }),
        createElement("div", { className: "investor-meta" }, [
          createElement("span", { text: investor.manager }),
          createElement("strong", { text: `${visibleCount}/${investor.holdings.length}` }),
        ]),
      ],
    );
  });

  return createElement(
    "section",
    {
      className: "investor-list investor-strip",
      attrs: { id: "investors", "aria-labelledby": "investor-title" },
    },
    [
      createElement("div", { className: "section-heading" }, [
        createElement("p", { text: "투자자" }),
        createElement("h2", { text: "기관별 포트폴리오", attrs: { id: "investor-title" } }),
      ]),
      createElement("div", { className: "investor-cards" }, cards),
    ],
  );
}

function renderMetrics(investor) {
  const topHolding = investor.holdings.reduce((largest, holding) =>
    holding.weight > largest.weight ? holding : largest,
  );
  const activeBuys = investor.holdings.filter(
    (holding) => holding.status === "new" || holding.status === "added",
  ).length;

  return createElement(
    "section",
    { className: "metrics", attrs: { "aria-label": "요약 지표" } },
    [
      createElement("article", {}, [
        createElement("span", { text: money(investor.value) }),
        createElement("p", { text: "선택 투자자 보고 가치" }),
      ]),
      createElement("article", {}, [
        createElement("span", { text: investor.holdings.length }),
        createElement("p", { text: "선택 투자자 보유 종목" }),
      ]),
      createElement("article", {}, [
        createElement("span", { className: "metric-positive", text: activeBuys }),
        createElement("p", { text: "신규 또는 확대" }),
      ]),
      createElement("article", {}, [
        createElement("span", { text: topHolding.ticker }),
        createElement("p", { text: "최대 비중 종목" }),
      ]),
    ],
  );
}

function renderHoldingsTable(investor, holdings) {
  const tableBody = createElement("tbody");

  if (holdings.length === 0) {
    tableBody.append(
      createElement("tr", {}, [
        createElement("td", {
          text: "조건에 맞는 종목이 없습니다.",
          attrs: { colspan: "6" },
        }),
      ]),
    );
  }

  holdings.forEach((holding) => {
    const changeClass =
      holding.change > 0 ? "positive" : holding.change < 0 ? "negative" : "neutral";
    const changeText =
      holding.change > 0 ? `+${holding.change.toFixed(1)}%p` : `${holding.change.toFixed(1)}%p`;

    tableBody.append(
      createElement("tr", {}, [
        createElement("td", {}, [
          createElement("span", { className: "holding-name" }, [
            document.createTextNode(holding.name),
            createElement("span", { text: holding.sector }),
          ]),
        ]),
        createElement("td", {}, [createElement("span", { className: "ticker", text: holding.ticker })]),
        createElement("td", { text: holding.sector }),
        createElement("td", { text: `${holding.weight.toFixed(1)}%` }),
        createElement("td", { className: changeClass, text: changeText }),
        createElement("td", {}, [
          createElement("span", {
            className: `badge ${holding.status}`,
            text: statusLabels[holding.status],
          }),
        ]),
      ]),
    );
  });

  const table = createElement("table", {}, [
    createElement("thead", {}, [
      createElement("tr", {}, [
        createElement("th", { text: "종목", attrs: { scope: "col" } }),
        createElement("th", { text: "티커", attrs: { scope: "col" } }),
        createElement("th", { text: "섹터", attrs: { scope: "col" } }),
        createElement("th", { text: "비중", attrs: { scope: "col" } }),
        createElement("th", { text: "변화", attrs: { scope: "col" } }),
        createElement("th", { text: "상태", attrs: { scope: "col" } }),
      ]),
    ]),
    tableBody,
  ]);

  return createElement("section", { className: "content-grid" }, [
    createElement(
      "section",
      {
        className: "holdings-panel",
        attrs: { id: "holdings", "aria-labelledby": "holding-title" },
      },
      [
        createElement("div", { className: "section-heading" }, [
          createElement("p", { text: investor.period }),
          createElement("h2", { text: "주요 보유 종목", attrs: { id: "holding-title" } }),
        ]),
        createElement("div", { className: "selected-investor" }, [
          createElement("div", {}, [
            createElement("p", { className: "label", text: "선택 투자자" }),
            createElement("h3", { text: investor.name }),
          ]),
          createElement("div", {}, [
            createElement("p", { className: "label", text: "보고 가치" }),
            createElement("strong", { text: money(investor.value) }),
          ]),
        ]),
        createElement("div", { className: "table-wrap" }, [table]),
      ],
    ),
  ]);
}

function renderChangeBoard(investors) {
  const changes = investors
    .flatMap((investor) =>
      investor.holdings
        .filter((holding) => holding.status === "new" || Math.abs(holding.change) >= 3)
        .map((holding) => ({ investor, holding })),
    )
    .sort((a, b) => Math.abs(b.holding.change) - Math.abs(a.holding.change))
    .slice(0, 3);

  const cards = changes.map(({ investor, holding }) => {
    const changeText =
      holding.change > 0 ? `+${holding.change.toFixed(1)}%p` : `${holding.change.toFixed(1)}%p`;

    return createElement("article", { className: "change-card" }, [
      createElement("span", {
        className: `badge ${holding.status}`,
        text: statusLabels[holding.status],
      }),
      createElement("h3", { text: `${investor.name} - ${holding.ticker}` }),
      createElement("p", {
        text: `${holding.name} 비중 ${holding.weight.toFixed(1)}%, 직전 분기 대비 ${changeText}`,
      }),
    ]);
  });

  return createElement(
    "section",
    {
      className: "change-board",
      attrs: { id: "changes", "aria-labelledby": "change-title" },
    },
    [
      createElement("div", { className: "section-heading" }, [
        createElement("p", { text: "변화 감지" }),
        createElement("h2", { text: "이번 분기에 보이는 움직임", attrs: { id: "change-title" } }),
      ]),
      createElement("div", { className: "change-cards" }, cards),
    ],
  );
}

function selectFirstMatchingInvestor() {
  if (!state.investors.length) return;

  const matchingInvestor = state.investors.find(
    (investor) => getFilteredHoldings(state.query, state.sector, investor).length > 0,
  );

  if (matchingInvestor) {
    state.selectedInvestorId = matchingInvestor.id;
  }
}

function render() {
  dashboardRoot.replaceChildren();

  if (state.isLoading) {
    dashboardRoot.append(createElement("p", { className: "loading", text: "투자자 데이터를 불러오는 중입니다." }));
    return;
  }

  if (state.error) {
    dashboardRoot.append(createElement("p", { className: "loading", text: state.error }));
    return;
  }

  const selectedInvestor =
    state.investors.find((investor) => investor.id === state.selectedInvestorId) || state.investors[0];

  if (!selectedInvestor) {
    dashboardRoot.append(createElement("p", { className: "loading", text: "표시할 투자자 데이터가 없습니다." }));
    return;
  }

  const selectedHoldings = getFilteredHoldings(state.query, state.sector, selectedInvestor);

  dashboardRoot.append(
    renderInvestorCards(state.investors, selectedInvestor.id, state.query, state.sector),
    renderMetrics(selectedInvestor),
    renderHoldingsTable(selectedInvestor, selectedHoldings),
    renderChangeBoard(state.investors),
  );
}

function bindFilters() {
  searchInput.addEventListener("input", (event) => {
    state.query = event.target.value;
    selectFirstMatchingInvestor();
    render();
  });

  sectorFilter.addEventListener("change", (event) => {
    state.sector = event.target.value;
    selectFirstMatchingInvestor();
    render();
  });
}

function loadInvestors() {
  fetch(`${appContext}api/investors`)
    .then((response) => {
      if (!response.ok) {
        throw new Error("투자자 데이터를 불러오지 못했습니다.");
      }
      return response.json();
    })
    .then((data) => {
      state.investors = data;
      state.selectedInvestorId = data[0]?.id || "";
    })
    .catch((error) => {
      state.error = error.message;
    })
    .finally(() => {
      state.isLoading = false;
      render();
    });
}

function renderMarketTicker(indices) {
  const groups = [false, true].map((isDuplicate) => {
    const items = indices.map((index) => {
      const moveClass = direction(index.change);
      const changeText = `${directionIcon(index.change)}${Math.abs(index.change).toLocaleString("en-US", {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2,
      })} ${signedNumber(index.changePercent)}%`;

      return createElement("span", { className: "ticker-item" }, [
        createElement("strong", { text: index.name }),
        createElement("b", { text: number(index.value) }),
        createElement("small", {
          className: moveClass,
          text: `(${changeText})`,
        }),
      ]);
    });

    return createElement(
      "div",
      {
        className: "ticker-group",
        attrs: isDuplicate ? { "aria-hidden": "true" } : {},
      },
      items,
    );
  });

  marketTickerTrack.replaceChildren(...groups);
}

function renderMarketTickerMessage(message) {
  marketTickerTrack.replaceChildren(
    createElement("div", { className: "ticker-group" }, [
      createElement("span", { className: "ticker-item ticker-message" }, [
        createElement("strong", { text: "Market" }),
        createElement("small", { text: message }),
      ]),
    ]),
  );
}

function loadMarketIndices() {
  fetch(`${appContext}api/market-indices`)
    .then((response) => {
      if (!response.ok) {
        throw new Error("시장 지수 데이터를 불러오지 못했습니다.");
      }
      return response.json();
    })
    .then((indices) => {
      if (indices.length) {
        renderMarketTicker(indices);
        return;
      }
      renderMarketTickerMessage("시장 지수 데이터를 불러오지 못했습니다.");
    })
    .catch(() => {
      renderMarketTickerMessage("시장 지수 데이터를 불러오지 못했습니다.");
    });
}

bindFilters();
render();
loadInvestors();
loadMarketIndices();
