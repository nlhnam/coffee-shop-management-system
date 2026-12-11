package service;

import model.Category;
import model.Criteria.DailyRevenue;
import model.Criteria.ProductSales;
import model.Invoice;
import model.InvoiceDetail;
import model.InvoiceStatus;
import model.PaymentMethod;
import model.Product;
import model.ProductStatus;
import model.Staff;
import repository.Repositories.CategoryRepository;
import repository.Repositories.InvoiceRepository;
import repository.Repositories.ProductRepository;
import repository.Repositories.StaffRepository;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import annotation.Author;
@Author(
        name = "Bình",
        branch = "feat/report",
        task = "7 thống kê Stream API (FR-10, BR-08) & Xuất báo cáo HTML UTF-8 (FR-11)"
)
public class ReportService {

    public static final String DEFAULT_HTML_REPORT_PATH = "reports/bao-cao-doanh-thu.html";
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final InvoiceRepository invoiceRepo;
    private final ProductRepository productRepo;
    private final CategoryRepository categoryRepo;
    private final StaffRepository staffRepo;
    

    public record PaymentMethodStat(
            PaymentMethod method,
            long invoiceCount,
            double percentage
    ) {}

    public record PeakHourStat(
            int hour,
            long invoiceCount
    ) {}

    public ReportService(
            InvoiceRepository invoiceRepo,
            ProductRepository productRepo,
            CategoryRepository categoryRepo,
            StaffRepository staffRepo
    ) {
        this.invoiceRepo = invoiceRepo;
        this.productRepo = productRepo;
        this.categoryRepo = categoryRepo;
        this.staffRepo = staffRepo;
    }

    public static String formatCurrency(double amount) {
        return String.format(Locale.US, "%,.0f đ", amount);
    }

    public static String formatDateTime(LocalDateTime dateTime) {
        return dateTime == null ? "" : dateTime.format(DATETIME_FMT);
    }

    private List<Invoice> paidInvoices() {
        return invoiceRepo.findAll().stream()
                .filter(inv -> inv != null && inv.getStatus() == InvoiceStatus.PAID)
                .toList();
    }

    // 1. TK-01: Doanh thu từng ngày trong n ngày gần nhất (ngày không có đơn vẫn = 0)
    public List<DailyRevenue> revenueLastDays(int days) {
        if (days < 1) {
            throw new IllegalArgumentException("Số ngày thống kê phải >= 1");
        }
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(days - 1L);

        Map<LocalDate, List<Invoice>> paidByDate = paidInvoices().stream()
                .filter(inv -> inv.getCreatedAt() != null)
                .map(inv -> Map.entry(inv.getCreatedAt().toLocalDate(), inv))
                .filter(entry -> !entry.getKey().isBefore(startDate) && !entry.getKey().isAfter(today))
                .collect(Collectors.groupingBy(
                        Map.Entry::getKey,
                        Collectors.mapping(Map.Entry::getValue, Collectors.toList())
                ));

        return IntStream.range(0, days)
                .mapToObj(i -> startDate.plusDays(i))
                .map(date -> {
                    List<Invoice> dayInvoices = paidByDate.getOrDefault(date, List.of());
                    double revenue = dayInvoices.stream()
                            .mapToDouble(Invoice::total)
                            .sum();
                    return new DailyRevenue(date, dayInvoices.size(), revenue);
                })
                .toList();
    }

    // 2. TK-02: Top limit món bán chạy nhất theo tổng số lượng bán từ hóa đơn PAID
    public List<ProductSales> topProducts(int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("Số lượng top phải >= 1");
        }

        Map<String, Long> quantityByProductId = paidInvoices().stream()
                .filter(inv -> inv.getDetails() != null)
                .flatMap(inv -> inv.getDetails().stream())
                .filter(d -> d != null)
                .collect(Collectors.groupingBy(
                        InvoiceDetail::getProductId,
                        Collectors.summingLong(InvoiceDetail::getQuantity)
                ));

        Map<String, Double> revenueByProductId = paidInvoices().stream()
                .filter(inv -> inv.getDetails() != null)
                .flatMap(inv -> inv.getDetails().stream())
                .filter(d -> d != null)
                .collect(Collectors.groupingBy(
                        InvoiceDetail::getProductId,
                        Collectors.summingDouble(InvoiceDetail::amount)
                ));

        Map<String, Product> productMap = productRepo.findAll().stream()
                .collect(Collectors.toMap(Product::getId, p -> p, (a, b) -> a));

        return quantityByProductId.entrySet().stream()
                .map(entry -> {
                    String prodId = entry.getKey();
                    long qty = entry.getValue();
                    double rev = revenueByProductId.getOrDefault(prodId, 0.0);
                    Product prod = productMap.get(prodId);
                    String name = (prod != null) ? prod.getName() : prodId;
                    return new ProductSales(prodId, name, qty, rev);
                })
                .sorted(Comparator.comparingLong(ProductSales::quantitySold).reversed()
                        .thenComparing(Comparator.comparingDouble(ProductSales::revenue).reversed()))
                .limit(limit)
                .toList();
    }

    // 3. TK-03: Tổng hợp doanh thu theo tên từng nhân viên
    public Map<String, Double> revenueByStaff() {
        Map<String, Staff> staffMap = staffRepo.findAll().stream()
                .collect(Collectors.toMap(Staff::getId, s -> s, (a, b) -> a));

        return paidInvoices().stream()
                .collect(Collectors.groupingBy(
                        inv -> {
                            Staff s = staffMap.get(inv.getStaffId());
                            return (s != null) ? s.getName() : inv.getStaffId();
                        },
                        Collectors.summingDouble(Invoice::total)
                ))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        Map.Entry::getValue,
                        (a, b) -> a,
                        LinkedHashMap::new
                ));
    }

    // 4. TK-04: Đếm số hóa đơn & tỉ lệ (%) theo phương thức thanh toán
    public Map<PaymentMethod, PaymentMethodStat> countByPaymentMethod() {
        List<Invoice> paid = paidInvoices();
        long totalCount = paid.size();

        Map<PaymentMethod, Long> counts = paid.stream()
                .filter(inv -> inv.getPaymentMethod() != null)
                .collect(Collectors.groupingBy(
                        Invoice::getPaymentMethod,
                        Collectors.counting()
                ));

        return Arrays.stream(PaymentMethod.values())
                .collect(Collectors.toMap(
                        method -> method,
                        method -> {
                            long count = counts.getOrDefault(method, 0L);
                            double pct = (totalCount == 0) ? 0.0 : (count * 100.0) / totalCount;
                            return new PaymentMethodStat(method, count, pct);
                        },
                        (a, b) -> a,
                        LinkedHashMap::new
                ));
    }

    // 5. TK-05: Khung giờ (0-23) có nhiều hóa đơn PAID nhất
    public Optional<PeakHourStat> peakHour() {
        Map<Integer, Long> countByHour = paidInvoices().stream()
                .filter(inv -> inv.getCreatedAt() != null)
                .collect(Collectors.groupingBy(
                        inv -> inv.getCreatedAt().getHour(),
                        Collectors.counting()
                ));

        return countByHour.entrySet().stream()
                .max(Map.Entry.<Integer, Long>comparingByValue()
                        .thenComparing(Map.Entry.<Integer, Long>comparingByKey().reversed()))
                .map(e -> new PeakHourStat(e.getKey(), e.getValue()));
    }

    // 6. TK-06: Doanh thu trước giảm giá theo tên danh mục
    public Map<String, Double> revenueByCategory() {
        Map<String, Product> productMap = productRepo.findAll().stream()
                .collect(Collectors.toMap(Product::getId, p -> p, (a, b) -> a));
        Map<String, Category> categoryMap = categoryRepo.findAll().stream()
                .collect(Collectors.toMap(Category::getId, c -> c, (a, b) -> a));

        return paidInvoices().stream()
                .filter(inv -> inv.getDetails() != null)
                .flatMap(inv -> inv.getDetails().stream())
                .filter(d -> d != null)
                .collect(Collectors.groupingBy(
                        d -> {
                            Product p = productMap.get(d.getProductId());
                            if (p == null) {
                                return "Không xác định";
                            }
                            Category c = categoryMap.get(p.getCategoryId());
                            return (c != null) ? c.getName() : p.getCategoryId();
                        },
                        Collectors.summingDouble(InvoiceDetail::amount)
                ))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        Map.Entry::getValue,
                        (a, b) -> a,
                        LinkedHashMap::new
                ));
    }

    // 7a. TK-07: Sản phẩm sắp hết hàng (tồn kho < threshold)
    public List<Product> lowStock(int threshold) {
        if (threshold < 0) {
            throw new IllegalArgumentException("Ngưỡng tồn kho phải >= 0");
        }
        return productRepo.findAll().stream()
                .filter(p -> p != null && p.getStock() < threshold)
                .sorted(Comparator.comparingInt(Product::getStock)
                        .thenComparing(Product::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    // 7b. TK-07: Sản phẩm đang SELLING không phát sinh giao dịch trong days ngày gần đây
    public List<Product> notSoldInDays(int days) {
        if (days < 1) {
            throw new IllegalArgumentException("Số ngày phải >= 1");
        }
        LocalDateTime cutoff = LocalDateTime.now().minusDays(days);

        Set<String> soldProductIds = paidInvoices().stream()
                .filter(inv -> inv.getCreatedAt() != null && !inv.getCreatedAt().isBefore(cutoff))
                .filter(inv -> inv.getDetails() != null)
                .flatMap(inv -> inv.getDetails().stream())
                .filter(d -> d != null)
                .map(InvoiceDetail::getProductId)
                .collect(Collectors.toSet());

        return productRepo.findAll().stream()
                .filter(p -> p != null
                        && p.getStatus() == ProductStatus.SELLING
                        && !soldProductIds.contains(p.getId()))
                .sorted(Comparator.comparing(Product::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    // FR-11: Xuất báo cáo doanh thu ra file HTML chuẩn UTF-8 bằng Text Block
    public Path exportHtmlReport(String outputPath, int days) {
        String targetPath = (outputPath == null || outputPath.isBlank())
                ? DEFAULT_HTML_REPORT_PATH
                : outputPath.trim();
        Path path = Paths.get(targetPath);

        List<DailyRevenue> dailyList = revenueLastDays(days);
        List<ProductSales> top5 = topProducts(5);

        double totalRevenue = dailyList.stream()
                .mapToDouble(DailyRevenue::revenue)
                .sum();
        long totalInvoices = dailyList.stream()
                .mapToLong(DailyRevenue::invoiceCount)
                .sum();

        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(days - 1L);
        String periodText = startDate.format(DATE_FMT) + " - " + today.format(DATE_FMT);
        String generatedAt = LocalDateTime.now().format(DATETIME_FMT);

        String dailyRows = dailyList.stream()
                .map(r -> """
                        <tr>
                          <td>%s</td>
                          <td class="num">%d</td>
                          <td class="num">%s</td>
                        </tr>
                        """.formatted(
                        escapeHtml(r.date().format(DATE_FMT)),
                        r.invoiceCount(),
                        escapeHtml(formatCurrency(r.revenue()))
                ))
                .collect(Collectors.joining());

        String topRows = top5.isEmpty()
                ? """
                        <tr>
                          <td colspan="4" class="empty">Chưa có dữ liệu hóa đơn đã thanh toán</td>
                        </tr>
                        """
                : IntStream.range(0, top5.size())
                        .mapToObj(i -> {
                            ProductSales item = top5.get(i);
                            return """
                                    <tr>
                                      <td class="num">%d</td>
                                      <td>%s - %s</td>
                                      <td class="num">%d</td>
                                      <td class="num">%s</td>
                                    </tr>
                                    """.formatted(
                                    i + 1,
                                    escapeHtml(item.productId()),
                                    escapeHtml(item.productName()),
                                    item.quantitySold(),
                                    escapeHtml(formatCurrency(item.revenue()))
                            );
                        })
                        .collect(Collectors.joining());

        String html = """
                <!DOCTYPE html>
                <html lang="vi">
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <title>Báo Cáo Doanh Thu Quầy Cà Phê POS</title>
                  <style>
                    body { font-family: Arial, sans-serif; margin: 28px; color: #222; background: #fafafa; }
                    .container { max-width: 820px; margin: 0 auto; background: #fff; padding: 24px 28px; border-radius: 8px; box-shadow: 0 2px 8px rgba(0,0,0,0.06); }
                    h1 { margin: 0 0 8px; color: #4e342e; }
                    .meta { color: #666; margin-bottom: 20px; font-size: 14px; }
                    h2 { margin-top: 24px; font-size: 18px; color: #3e2723; border-bottom: 1px solid #eee; padding-bottom: 6px; }
                    table { width: 100%%; border-collapse: collapse; margin-top: 10px; }
                    th, td { border: 1px solid #e0e0e0; padding: 10px 12px; }
                    th { background: #efebe9; text-align: left; }
                    td.num, th.num { text-align: right; }
                    td.empty { text-align: center; color: #777; }
                    .summary { margin-top: 20px; padding: 14px; background: #fff8e1; border-left: 4px solid #ff8f00; font-size: 15px; }
                  </style>
                </head>
                <body>
                  <div class="container">
                    <h1>BÁO CÁO DOANH THU QUẦY CÀ PHÊ (POS)</h1>
                    <div class="meta">
                      <div><strong>Khoảng ngày thống kê:</strong> %s (%d ngày gần nhất)</div>
                      <div><strong>Thời điểm xuất báo cáo:</strong> %s</div>
                    </div>

                    <h2>1. Doanh thu theo ngày (Hóa đơn đã thanh toán)</h2>
                    <table>
                      <thead>
                        <tr>
                          <th>Ngày</th>
                          <th class="num">Số hóa đơn</th>
                          <th class="num">Doanh thu</th>
                        </tr>
                      </thead>
                      <tbody>
                        %s
                      </tbody>
                    </table>

                    <h2>2. Top 5 sản phẩm bán chạy nhất</h2>
                    <table>
                      <thead>
                        <tr>
                          <th class="num">#</th>
                          <th>Sản phẩm</th>
                          <th class="num">Số lượng bán</th>
                          <th class="num">Doanh thu</th>
                        </tr>
                      </thead>
                      <tbody>
                        %s
                      </tbody>
                    </table>

                    <div class="summary">
                      <strong>Tổng số hóa đơn đã thanh toán:</strong> %d &nbsp;|&nbsp;
                      <strong>Tổng doanh thu:</strong> %s
                    </div>
                  </div>
                </body>
                </html>
                """.formatted(
                escapeHtml(periodText),
                days,
                escapeHtml(generatedAt),
                dailyRows,
                topRows,
                totalInvoices,
                escapeHtml(formatCurrency(totalRevenue))
        );

        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            return Files.writeString(path, html, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Không thể ghi file báo cáo HTML tại: " + path, e);
        }
    }

    private static String escapeHtml(String input) {
        if (input == null) {
            return "";
        }
        return input
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}