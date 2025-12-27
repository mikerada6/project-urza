package com.urza.market.service;

import com.urza.market.dto.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import com.urza.market.entity.CardRegistry;
import com.urza.market.entity.LatestPrice;
import com.urza.market.entity.PriceHistory;
import com.urza.market.repository.CardRegistryRepository;
import com.urza.market.repository.LatestPriceRepository;
import com.urza.market.repository.PriceHistoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Service for querying price data (read-only operations).
 * Separated from PriceService (write operations) for clarity.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PriceQueryService {

    private final PriceHistoryRepository priceHistoryRepository;
    private final LatestPriceRepository latestPriceRepository;
    private final CardRegistryRepository cardRegistryRepository;

    /**
     * Get price history for a specific card and price type.
     */
    @Transactional(readOnly = true)
    public List<PriceHistoryResponse> getPriceHistory(
            UUID printingId,
            String priceType,
            LocalDate startDate,
            LocalDate endDate) {

        List<PriceHistory> historyData;

        if (startDate != null && endDate != null) {
            // Query with date range
            LocalDateTime startDateTime = startDate.atStartOfDay();
            LocalDateTime endDateTime = endDate.atTime(LocalTime.MAX);

            historyData = priceHistoryRepository.findPriceHistoryInRange(
                    printingId, priceType, startDateTime, endDateTime);
        } else {
            // Query all history for this card/price type
            historyData = priceHistoryRepository
                    .findByPrintingIdAndPriceTypeOrderByPriceDateDesc(printingId, priceType);
        }

        // Convert to DTOs and calculate price changes
        return calculatePriceChanges(historyData);
    }

    /**
     * Get chart-optimized price data (daily aggregates, all price types).
     */
    @Transactional(readOnly = true)
    public PriceChartResponse getPriceChartData(
            UUID printingId,
            LocalDate startDate,
            LocalDate endDate) {

        LocalDateTime startDateTime = startDate.atStartOfDay();
        LocalDateTime endDateTime = endDate.atTime(LocalTime.MAX);

        // Get card name from registry
        String cardName = cardRegistryRepository.findById(printingId)
                .map(CardRegistry::getCardName)
                .orElse("Unknown Card");

        // Fetch all price data for this card in the date range (all price types)
        List<PriceHistory> allPrices = fetchAllPriceTypesInRange(
                printingId, startDateTime, endDateTime);

        // Group by date and pivot price types
        List<PriceChartResponse.ChartDataPoint> dataPoints = groupByDateAndPivot(allPrices);

        return PriceChartResponse.builder()
                .printingId(printingId)
                .cardName(cardName)
                .startDate(startDate)
                .endDate(endDate)
                .dataPoints(dataPoints)
                .build();
    }

    /**
     * Fetch all price history for a card (all price types) in a date range.
     */
    private List<PriceHistory> fetchAllPriceTypesInRange(
            UUID printingId,
            LocalDateTime startDate,
            LocalDateTime endDate) {

        // Since we need multiple price types, we'll query each separately
        // In a production system, you might create a custom repository method
        List<String> priceTypes = Arrays.asList("usd", "usd_foil", "eur", "eur_foil", "tix");

        return priceTypes.stream()
                .flatMap(priceType -> priceHistoryRepository
                        .findPriceHistoryInRange(printingId, priceType, startDate, endDate)
                        .stream())
                .collect(Collectors.toList());
    }

    /**
     * Group price data by date and pivot price types into columns.
     */
    private List<PriceChartResponse.ChartDataPoint> groupByDateAndPivot(
            List<PriceHistory> allPrices) {

        // Group by date (truncate to day)
        Map<LocalDate, Map<String, BigDecimal>> pricesByDate = allPrices.stream()
                .collect(Collectors.groupingBy(
                        ph -> ph.getPriceDate().toLocalDate(),
                        Collectors.toMap(
                                PriceHistory::getPriceType,
                                PriceHistory::getPrice,
                                (existing, replacement) -> replacement // Keep latest if multiple per day
                        )
                ));

        // Convert to data points and sort by date
        return pricesByDate.entrySet().stream()
                .map(entry -> {
                    LocalDate date = entry.getKey();
                    Map<String, BigDecimal> prices = entry.getValue();

                    return PriceChartResponse.ChartDataPoint.builder()
                            .date(date)
                            .usd(prices.get("usd"))
                            .usdFoil(prices.get("usd_foil"))
                            .eur(prices.get("eur"))
                            .eurFoil(prices.get("eur_foil"))
                            .tix(prices.get("tix"))
                            .build();
                })
                .sorted(Comparator.comparing(PriceChartResponse.ChartDataPoint::getDate))
                .collect(Collectors.toList());
    }

    /**
     * Calculate price changes between consecutive data points.
     */
    private List<PriceHistoryResponse> calculatePriceChanges(List<PriceHistory> historyData) {
        List<PriceHistoryResponse> responses = new ArrayList<>();

        for (int i = 0; i < historyData.size(); i++) {
            PriceHistory current = historyData.get(i);
            PriceHistoryResponse response = PriceHistoryResponse.builder()
                    .printingId(current.getPrintingId())
                    .priceType(current.getPriceType())
                    .price(current.getPrice())
                    .priceDate(current.getPriceDate())
                    .build();

            // Calculate change from previous data point
            if (i < historyData.size() - 1) {
                PriceHistory previous = historyData.get(i + 1); // DESC order, so next is previous
                BigDecimal priceChange = current.getPrice().subtract(previous.getPrice());
                BigDecimal priceChangePct = calculatePercentageChange(
                        previous.getPrice(), current.getPrice());

                response.setPriceChange(priceChange);
                response.setPriceChangePct(priceChangePct);
            }

            responses.add(response);
        }

        return responses;
    }

    /**
     * Calculate percentage change between two prices.
     */
    private BigDecimal calculatePercentageChange(BigDecimal oldPrice, BigDecimal newPrice) {
        if (oldPrice.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }

        return newPrice.subtract(oldPrice)
                .divide(oldPrice, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100))
                .setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Get latest prices for a specific card (all price types).
     */
    @Transactional(readOnly = true)
    public LatestPriceResponse getLatestPrices(UUID printingId) {
        // Get card name from registry
        String cardName = cardRegistryRepository.findById(printingId)
                .map(CardRegistry::getCardName)
                .orElse("Unknown Card");

        // Get all latest prices for this card
        List<LatestPrice> latestPrices = latestPriceRepository.findAllByPrintingId(printingId);

        if (latestPrices.isEmpty()) {
            log.warn("No latest prices found for card: {}", printingId);
        }

        // Convert to price data map
        Map<String, LatestPriceResponse.PriceData> pricesMap = latestPrices.stream()
                .collect(Collectors.toMap(
                        lp -> lp.getId().getPriceType(),
                        this::convertToLatestPriceData
                ));

        // Find most recent update timestamp
        LocalDateTime lastUpdated = latestPrices.stream()
                .map(LatestPrice::getUpdatedAt)
                .max(Comparator.naturalOrder())
                .orElse(null);

        return LatestPriceResponse.builder()
                .printingId(printingId)
                .cardName(cardName)
                .lastUpdated(lastUpdated)
                .prices(pricesMap)
                .build();
    }

    /**
     * Get latest prices for multiple cards (bulk query).
     */
    @Transactional(readOnly = true)
    public List<LatestPriceResponse> getBulkLatestPrices(List<UUID> printingIds) {
        // Get all card names from registry
        Map<UUID, String> cardNames = cardRegistryRepository.findAllById(printingIds)
                .stream()
                .collect(Collectors.toMap(
                        CardRegistry::getPrintingId,
                        CardRegistry::getCardName
                ));

        // Get all latest prices for these cards
        List<LatestPrice> allLatestPrices = latestPriceRepository.findAllByPrintingIdIn(printingIds);

        // Group by printing_id
        Map<UUID, List<LatestPrice>> pricesByCard = allLatestPrices.stream()
                .collect(Collectors.groupingBy(lp -> lp.getId().getPrintingId()));

        // Build response for each card
        return printingIds.stream()
                .map(printingId -> {
                    List<LatestPrice> cardPrices = pricesByCard.getOrDefault(printingId, List.of());

                    // Convert to price data map
                    Map<String, LatestPriceResponse.PriceData> pricesMap = cardPrices.stream()
                            .collect(Collectors.toMap(
                                    lp -> lp.getId().getPriceType(),
                                    this::convertToLatestPriceData
                            ));

                    // Find most recent update timestamp
                    LocalDateTime lastUpdated = cardPrices.stream()
                            .map(LatestPrice::getUpdatedAt)
                            .max(Comparator.naturalOrder())
                            .orElse(null);

                    return LatestPriceResponse.builder()
                            .printingId(printingId)
                            .cardName(cardNames.getOrDefault(printingId, "Unknown Card"))
                            .lastUpdated(lastUpdated)
                            .prices(pricesMap)
                            .build();
                })
                .collect(Collectors.toList());
    }

    /**
     * Convert LatestPrice entity to PriceData DTO.
     */
    private LatestPriceResponse.PriceData convertToLatestPriceData(LatestPrice latestPrice) {
        BigDecimal priceChange = latestPrice.getPreviousPrice() != null
                ? latestPrice.getPrice().subtract(latestPrice.getPreviousPrice())
                : null;

        return LatestPriceResponse.PriceData.builder()
                .price(latestPrice.getPrice())
                .previousPrice(latestPrice.getPreviousPrice())
                .priceChange(priceChange)
                .priceChangePct(latestPrice.getPriceChangePct())
                .priceDate(latestPrice.getPriceDate())
                .build();
    }

    /**
     * Get top market movers (gainers or losers).
     */
    @Transactional(readOnly = true)
    public MoversResponse getMovers(String period, String direction, String priceType, int limit) {
        // For now, we use latest_prices which tracks the most recent change
        // TODO: In future, calculate period-based changes from price_history

        Pageable pageable = PageRequest.of(0, limit);
        List<LatestPrice> movers;

        if ("losers".equalsIgnoreCase(direction)) {
            movers = latestPriceRepository.findTopLosers(priceType, pageable);
        } else {
            movers = latestPriceRepository.findTopGainers(priceType, pageable);
        }

        // Get card names
        List<UUID> printingIds = movers.stream()
                .map(lp -> lp.getId().getPrintingId())
                .toList();

        Map<UUID, String> cardNames = cardRegistryRepository.findAllById(printingIds)
                .stream()
                .collect(Collectors.toMap(
                        CardRegistry::getPrintingId,
                        CardRegistry::getCardName
                ));

        // Convert to response
        List<MoversResponse.MoverCard> moverCards = movers.stream()
                .map(lp -> {
                    BigDecimal priceChange = lp.getPreviousPrice() != null
                            ? lp.getPrice().subtract(lp.getPreviousPrice())
                            : BigDecimal.ZERO;

                    return MoversResponse.MoverCard.builder()
                            .printingId(lp.getId().getPrintingId())
                            .cardName(cardNames.getOrDefault(lp.getId().getPrintingId(), "Unknown"))
                            .priceType(lp.getId().getPriceType())
                            .currentPrice(lp.getPrice())
                            .previousPrice(lp.getPreviousPrice())
                            .priceChange(priceChange)
                            .priceChangePct(lp.getPriceChangePct())
                            .priceDate(lp.getPriceDate())
                            .build();
                })
                .collect(Collectors.toList());

        return MoversResponse.builder()
                .period(period)
                .direction(direction)
                .totalResults(moverCards.size())
                .cards(moverCards)
                .build();
    }

    /**
     * Get price trend analysis for a card.
     */
    @Transactional(readOnly = true)
    public TrendAnalysisResponse getTrendAnalysis(UUID printingId, String period, String priceType) {
        // Parse period to days
        int days = parsePeriodToDays(period);
        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(days);

        // Get price history
        LocalDateTime startDateTime = startDate.atStartOfDay();
        LocalDateTime endDateTime = endDate.atTime(LocalTime.MAX);

        List<PriceHistory> history = priceHistoryRepository.findPriceHistoryInRange(
                printingId, priceType, startDateTime, endDateTime);

        if (history.isEmpty()) {
            log.warn("No price history found for trend analysis: {}, {}", printingId, priceType);
            return buildEmptyTrendResponse(printingId, period, priceType, startDate, endDate);
        }

        // Get card name
        String cardName = cardRegistryRepository.findById(printingId)
                .map(CardRegistry::getCardName)
                .orElse("Unknown Card");

        // Calculate statistics
        List<BigDecimal> prices = history.stream()
                .map(PriceHistory::getPrice)
                .collect(Collectors.toList());

        BigDecimal currentPrice = history.get(0).getPrice(); // DESC order
        BigDecimal oldestPrice = history.get(history.size() - 1).getPrice();
        BigDecimal avgPrice = calculateAverage(prices);
        BigDecimal medianPrice = calculateMedian(prices);

        // Find high/low
        PriceHistory highPriceEntry = history.stream()
                .max(Comparator.comparing(PriceHistory::getPrice))
                .orElse(history.get(0));
        PriceHistory lowPriceEntry = history.stream()
                .min(Comparator.comparing(PriceHistory::getPrice))
                .orElse(history.get(0));

        // Calculate trend
        BigDecimal priceChange = currentPrice.subtract(oldestPrice);
        BigDecimal priceChangePct = calculatePercentageChange(oldestPrice, currentPrice);
        BigDecimal volatility = calculateVolatility(prices, avgPrice);
        String trend = determineTrend(priceChangePct, volatility);

        return TrendAnalysisResponse.builder()
                .printingId(printingId)
                .cardName(cardName)
                .priceType(priceType)
                .period(period)
                .startDate(startDate)
                .endDate(endDate)
                .currentPrice(currentPrice)
                .averagePrice(avgPrice)
                .medianPrice(medianPrice)
                .highPrice(highPriceEntry.getPrice())
                .lowPrice(lowPriceEntry.getPrice())
                .highPriceDate(highPriceEntry.getPriceDate().toLocalDate())
                .lowPriceDate(lowPriceEntry.getPriceDate().toLocalDate())
                .priceChange(priceChange)
                .priceChangePct(priceChangePct)
                .volatility(volatility)
                .trend(trend)
                .dataPoints(history.size())
                .build();
    }

    /**
     * Parse period string to number of days.
     */
    private int parsePeriodToDays(String period) {
        return switch (period.toLowerCase()) {
            case "7d" -> 7;
            case "30d" -> 30;
            case "90d" -> 90;
            case "1y" -> 365;
            default -> 30; // Default to 30 days
        };
    }

    /**
     * Calculate average of a list of prices.
     */
    private BigDecimal calculateAverage(List<BigDecimal> prices) {
        if (prices.isEmpty()) return BigDecimal.ZERO;

        BigDecimal sum = prices.stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return sum.divide(BigDecimal.valueOf(prices.size()), 2, RoundingMode.HALF_UP);
    }

    /**
     * Calculate median of a list of prices.
     */
    private BigDecimal calculateMedian(List<BigDecimal> prices) {
        if (prices.isEmpty()) return BigDecimal.ZERO;

        List<BigDecimal> sorted = prices.stream()
                .sorted()
                .collect(Collectors.toList());

        int size = sorted.size();
        if (size % 2 == 0) {
            return sorted.get(size / 2 - 1).add(sorted.get(size / 2))
                    .divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
        } else {
            return sorted.get(size / 2);
        }
    }

    /**
     * Calculate volatility (standard deviation as percentage of average).
     */
    private BigDecimal calculateVolatility(List<BigDecimal> prices, BigDecimal average) {
        if (prices.size() < 2 || average.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }

        // Calculate variance
        BigDecimal variance = prices.stream()
                .map(price -> price.subtract(average).pow(2))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(prices.size()), 4, RoundingMode.HALF_UP);

        // Standard deviation
        double stdDev = Math.sqrt(variance.doubleValue());

        // As percentage of average
        return BigDecimal.valueOf(stdDev)
                .divide(average, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100))
                .setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Determine trend direction based on price change and volatility.
     */
    private String determineTrend(BigDecimal priceChangePct, BigDecimal volatility) {
        BigDecimal threshold = BigDecimal.valueOf(5); // 5% threshold

        if (priceChangePct.abs().compareTo(threshold) < 0) {
            return "STABLE";
        } else if (priceChangePct.compareTo(BigDecimal.ZERO) > 0) {
            return "RISING";
        } else {
            return "FALLING";
        }
    }

    /**
     * Build empty trend response when no data is available.
     */
    private TrendAnalysisResponse buildEmptyTrendResponse(
            UUID printingId, String period, String priceType,
            LocalDate startDate, LocalDate endDate) {

        String cardName = cardRegistryRepository.findById(printingId)
                .map(CardRegistry::getCardName)
                .orElse("Unknown Card");

        return TrendAnalysisResponse.builder()
                .printingId(printingId)
                .cardName(cardName)
                .priceType(priceType)
                .period(period)
                .startDate(startDate)
                .endDate(endDate)
                .trend("NO_DATA")
                .dataPoints(0)
                .build();
    }
}
