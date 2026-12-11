package test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import annotation.Author;
import annotation.AuthorInspector;
import exception.BusinessException;
import exception.DuplicateIdException;
import exception.NotFoundException;
import model.Category;
import model.Criteria.DailyRevenue;
import model.Criteria.InvoiceCriteria;
import model.Criteria.InvoiceSort;
import model.Criteria.InvoiceSummary;
import model.Criteria.ProductCriteria;
import model.Criteria.ProductSales;
import model.Criteria.ProductSort;
import model.Invoice;
import model.InvoiceStatus;
import model.Page;
import model.PaymentMethod;
import model.Product;
import model.ProductStatus;
import model.Staff;
import model.StaffRole;
import repository.Repositories.CategoryRepository;
import repository.Repositories.InvoiceRepository;
import repository.Repositories.ProductRepository;
import repository.Repositories.StaffRepository;
import repository.file.FileCategoryRepository;
import repository.file.FileInvoiceRepository;
import repository.file.FileProductRepository;
import repository.file.FileStaffRepository;
import repository.jdbc.DBConnect;
import repository.jdbc.JdbcCategoryRepository;
import repository.jdbc.JdbcInvoiceRepository;
import repository.jdbc.JdbcProductRepository;
import repository.jdbc.JdbcStaffRepository;
import repository.memory.InMemoryCategoryRepository;
import repository.memory.InMemoryInvoiceRepository;
import repository.memory.InMemoryProductRepository;
import repository.memory.InMemoryStaffRepository;
import service.CatalogService;
import service.MigrationService;
import service.ReportService;
import service.ReportService.PaymentMethodStat;
import service.ReportService.PeakHourStat;
import service.SalesService;
import service.SampleData;
import service.StaffService;
@Author(
        name = "Tuấn",
        branch = "feat/staff-ui",
        task = "Quản lý Nhân viên & Đổi ca (FR-03, FR-04), SampleData & SystemTestRunner"
)
/**
 * Bộ kiểm thử tự động toàn diện cho Coffee Shop Management & POS System (Mốc
 * 1).
 * Bao phủ đầy đủ FR-01..FR-12, BR-01..BR-08, NFR-05 và các kịch bản nghiệm thu
 * Giai đoạn 1.
 */
public class SystemTestRunner {

    private static int totalTests = 0;
    private static int passedTests = 0;
    private static int failedTests = 0;

    private static class TestContext {
        final CategoryRepository categoryRepo = new InMemoryCategoryRepository();
        final ProductRepository productRepo = new InMemoryProductRepository();
        final StaffRepository staffRepo = new InMemoryStaffRepository();
        final InvoiceRepository invoiceRepo = new InMemoryInvoiceRepository(productRepo, staffRepo);

        final CatalogService catalogService = new CatalogService(categoryRepo, productRepo, invoiceRepo);
        final StaffService staffService = new StaffService(staffRepo, invoiceRepo);
        final SalesService salesService = new SalesService(invoiceRepo, productRepo, staffRepo);
        final ReportService reportService = new ReportService(invoiceRepo, productRepo, categoryRepo, staffRepo);

        TestContext() throws DuplicateIdException {
            SampleData.seed(categoryRepo, staffRepo, productRepo, invoiceRepo);
        }
    }
    

    @FunctionalInterface
    private interface TestCase {
        void run() throws Exception;
    }

    public static void main(String[] args) {
        totalTests = 0;
        passedTests = 0;
        failedTests = 0;

        System.out.println("=========================================================================");
        System.out.println("   KIỂM THỬ TỰ ĐỘNG HỆ THỐNG QUẢN LÝ QUÁN CÀ PHÊ (POS)");
        System.out.println("=========================================================================");

        // 1. SampleData
        runTest("SD-01: Nạp dữ liệu mẫu SampleData (4 DM, 5 NV, 15 SP, 30 HĐ)", () -> {
            TestContext ctx = new TestContext();
            assertEquals(4, ctx.catalogService.getAllCategories().size(), "Số lượng danh mục");
            assertEquals(5, ctx.staffService.getAllStaff().size(), "Số lượng nhân viên");
            assertEquals(15, ctx.catalogService.getAllProducts().size(), "Số lượng sản phẩm");
            assertEquals(30, ctx.invoiceRepo.findAll().size(), "Số lượng hóa đơn lịch sử");
            assertEquals(6, ctx.catalogService.findProductById("SP03").orElseThrow().getStock(),
                    "Tồn kho SP03 giữ nguyên");
        });

        // 2. Model Validation (BR-01, BR-02, BR-05)
        runTest("BR-02a: Kiểm tra ràng buộc đầu vào Category, Product, Staff", () -> {
            assertThrows(IllegalArgumentException.class, () -> new Category("ABC", "Sai mã"),
                    "Mã danh mục phải dạng DM01");
            assertThrows(IllegalArgumentException.class, () -> new Category("DM09", "   "), "Tên danh mục rỗng");
            assertThrows(IllegalArgumentException.class,
                    () -> new Product("SP1", "Lỗi", "DM01", 10000, 5, ProductStatus.SELLING), "Mã SP phải >= 4 ký tự");
            assertThrows(IllegalArgumentException.class,
                    () -> new Product("SP99", "Giá âm", "DM01", 0, 5, ProductStatus.SELLING), "Giá phải > 0");
            assertThrows(IllegalArgumentException.class,
                    () -> new Product("SP99", "Tồn âm", "DM01", 10000, -1, ProductStatus.SELLING), "Tồn kho >= 0");
            assertThrows(IllegalArgumentException.class, () -> new Staff("NV1", "An", "0901234567", StaffRole.CASHIER),
                    "Mã NV phải dạng NV01");
            assertThrows(IllegalArgumentException.class, () -> new Staff("NV99", "An", "1901234567", StaffRole.CASHIER),
                    "SĐT phải bắt đầu bằng 0");
            assertThrows(IllegalArgumentException.class, () -> new Staff("NV99", "An", "090123456", StaffRole.CASHIER),
                    "SĐT phải đủ 10 số");
        });

        runTest("BR-02b: Kiểm tra Invoice giảm giá (0-50%) và cộng dồn món trùng", () -> {
            Invoice inv = new Invoice("HD-TEST-01", "NV01", java.time.LocalDateTime.now(), PaymentMethod.CASH, 10,
                    InvoiceStatus.PAID);
            assertThrows(IllegalArgumentException.class, () -> inv.setDiscountPercent(-1), "Giảm giá < 0%");
            assertThrows(IllegalArgumentException.class, () -> inv.setDiscountPercent(51), "Giảm giá > 50%");

            inv.addItem("sp01", 2, 25000);
            inv.addItem("SP01", 3, 25000);
            assertEquals(1, inv.getDetails().size(), "Gộp cùng 1 dòng chi tiết");
            assertEquals(5, inv.getDetails().get(0).getQuantity(), "Số lượng cộng dồn = 5");
            assertEquals(125000.0, inv.subtotal(), "Tạm tính = 125,000");
            assertEquals(112500.0, inv.total(), "Sau giảm 10% = 112,500");
        });

        // 3. FR-01 & FR-02: Danh mục & Sản phẩm
        runTest("FR-01 & BR-06: CRUD Danh mục, chặn trùng mã & chặn xóa DM còn sản phẩm", () -> {
            TestContext ctx = new TestContext();
            assertThrows(DuplicateIdException.class,
                    () -> ctx.catalogService.addCategory(new Category("DM01", "Trùng")), "Trùng mã DM01");
            assertThrows(BusinessException.class, () -> ctx.catalogService.deleteCategory("DM01"),
                    "Không được xóa DM đang có SP");

            ctx.catalogService.addCategory(new Category("DM05", "Đá xay"));
            ctx.catalogService.updateCategory(new Category("DM05", "Đồ uống đá xay"));
            assertEquals("Đồ uống đá xay", ctx.catalogService.findCategoryById("dm05").orElseThrow().getName(),
                    "Tìm không phân biệt hoa/thường");
            ctx.catalogService.deleteCategory("DM05");
            assertTrue(ctx.catalogService.findCategoryById("DM05").isEmpty(), "Đã xóa DM05");
        });

        runTest("FR-02 & BR-06: CRUD Sản phẩm, đổi trạng thái, chặn xóa SP đã bán & cho phép xóa SP mới", () -> {
            TestContext ctx = new TestContext();
            assertThrows(NotFoundException.class,
                    () -> ctx.catalogService
                            .addProduct(new Product("SP99", "Món lạ", "DM99", 20000, 10, ProductStatus.SELLING)),
                    "Danh mục DM99 không tồn tại");
            assertThrows(BusinessException.class, () -> ctx.catalogService.deleteProduct("SP01"),
                    "SP01 đã có trong HĐ không được xóa");

            ctx.catalogService
                    .addProduct(new Product("SP20", "Matcha Latte", "DM02", 45000, 20, ProductStatus.SELLING));
            ctx.catalogService.toggleProductStatus("SP20");
            assertEquals(ProductStatus.STOPPED, ctx.catalogService.findProductById("SP20").orElseThrow().getStatus(),
                    "Chuyển sang STOPPED");

            ctx.catalogService.updateProduct(new Product("SP20", "Matcha Uji", "DM02", 49000, 20, ProductStatus.STOPPED));
            assertEquals(49000.0, ctx.catalogService.findProductById("SP20").orElseThrow().getPrice(),
                    "Cập nhật giá mới");

            ctx.catalogService.deleteProduct("SP20");
            assertTrue(ctx.catalogService.findProductById("SP20").isEmpty(), "Xóa SP chưa bán thành công");
        });

        // 4. FR-03: Quản lý Nhân viên
        runTest("FR-03 & BR-06: CRUD Nhân viên, chặn xóa NV đã lập hóa đơn", () -> {
            TestContext ctx = new TestContext();
            assertThrows(DuplicateIdException.class,
                    () -> ctx.staffService.addStaff(new Staff("NV01", "Trùng", "0909999999", StaffRole.CASHIER)),
                    "Trùng mã NV01");
            assertThrows(BusinessException.class, () -> ctx.staffService.deleteStaff("NV01"),
                    "NV01 đã lập HĐ không được xóa");

            ctx.staffService.addStaff(new Staff("NV06", "Lê Minh Khoa", "0987654321", StaffRole.MANAGER));
            ctx.staffService.updateStaff(new Staff("NV06", "Lê Minh Khoa (Quản lý)", "0987654321", StaffRole.MANAGER));
            assertEquals("Lê Minh Khoa (Quản lý)", ctx.staffService.findStaffById("nv06").orElseThrow().getName(),
                    "Cập nhật tên NV06");
            ctx.staffService.deleteStaff("NV06");
            assertTrue(ctx.staffService.findStaffById("NV06").isEmpty(), "Xóa NV06 chưa có hóa đơn");
        });

        // 5. FR-05: Bán hàng & Lập hóa đơn
        runTest("FR-05 & TC-02: Lập hóa đơn nhiều món, giảm giá 10%, trừ tồn kho chính xác", () -> {
            TestContext ctx = new TestContext();
            int stockSp01Before = ctx.salesService.getProduct("SP01").getStock();
            int stockSp02Before = ctx.salesService.getProduct("SP02").getStock();

            Map<String, Integer> cart = new LinkedHashMap<>();
            cart.put("SP01", 2);
            cart.put("SP02", 1);

            Invoice created = ctx.salesService.checkout("NV02", cart, PaymentMethod.E_WALLET, 10);
            String expectedPrefix = "HD" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd")) + "-";
            assertTrue(created.getId().startsWith(expectedPrefix), "Định dạng mã HĐ HDyyyyMMdd-nnnn");
            assertEquals(InvoiceStatus.PAID, created.getStatus(), "Trạng thái PAID");
            assertEquals(71100.0, created.total(), "Tổng thanh toán sau giảm 10%");
            assertEquals(stockSp01Before - 2, ctx.salesService.getProduct("SP01").getStock(), "SP01 bị trừ 2");
            assertEquals(stockSp02Before - 1, ctx.salesService.getProduct("SP02").getStock(), "SP02 bị trừ 1");
        });

        runTest("FR-05 & BR-04: Rollback toàn bộ giao dịch nếu 1 món thiếu tồn kho", () -> {
            TestContext ctx = new TestContext();
            int stockSp01Before = ctx.salesService.getProduct("SP01").getStock();
            int stockSp10Before = ctx.salesService.getProduct("SP10").getStock();
            int invoiceCountBefore = ctx.invoiceRepo.findAll().size();

            Map<String, Integer> cart = new LinkedHashMap<>();
            cart.put("SP01", 5);
            cart.put("SP10", 10);

            assertThrows(BusinessException.class,
                    () -> ctx.salesService.checkout("NV02", cart, PaymentMethod.CASH, 0),
                    "Thiếu hàng ở món thứ 2");
            assertEquals(stockSp01Before, ctx.salesService.getProduct("SP01").getStock(), "Món 1 không bị trừ kho");
            assertEquals(stockSp10Before, ctx.salesService.getProduct("SP10").getStock(), "Món 2 không bị trừ kho");
            assertEquals(invoiceCountBefore, ctx.invoiceRepo.findAll().size(), "Không sinh hóa đơn lỗi");
        });

        runTest("FR-05 & BR-03: Chặn bán sản phẩm đã ngừng kinh doanh STOPPED", () -> {
            TestContext ctx = new TestContext();
            Product stopped = ctx.salesService.getProduct("SP04");
            assertTrue(ctx.salesService.warning(stopped, 1) != null, "Hàm warning cảnh báo STOPPED");

            Map<String, Integer> cart = Map.of("SP04", 1);
            assertThrows(BusinessException.class,
                    () -> ctx.salesService.checkout("NV02", cart, PaymentMethod.CARD, 0),
                    "Không thể thanh toán sản phẩm STOPPED");
        });

        runTest("Lịch sử giá: Bảo toàn đơn giá trong hóa đơn khi sản phẩm đổi giá mới", () -> {
            TestContext ctx = new TestContext();
            Map<String, Integer> cart = Map.of("SP01", 2);
            Invoice inv = ctx.salesService.checkout("NV01", cart, PaymentMethod.CASH, 0);
            assertEquals(50000.0, inv.total(), "Tổng tiền lúc bán = 50,000");

            Product sp01 = ctx.salesService.getProduct("SP01");
            ctx.catalogService.updateProduct(new Product(sp01.getId(), sp01.getName(), sp01.getCategoryId(), 35000,
                    sp01.getStock(), sp01.getStatus()));

            Invoice savedInv = ctx.salesService.get(inv.getId());
            assertEquals(25000.0, savedInv.getDetails().get(0).getUnitPrice(), "Đơn giá trong HĐ cũ vẫn là 25,000");
            assertEquals(50000.0, savedInv.total(), "Tổng tiền HĐ cũ không đổi");
        });

        // 6. FR-06: Hủy hóa đơn & Hoàn kho
        runTest("FR-06 & TC-04: Hủy hóa đơn PAID hoàn kho, chặn hủy lần 2 (BR-07)", () -> {
            TestContext ctx = new TestContext();
            int initialStock = ctx.salesService.getProduct("SP05").getStock();
            Invoice inv = ctx.salesService.checkout("NV03", Map.of("SP05", 4), PaymentMethod.CASH, 0);
            assertEquals(initialStock - 4, ctx.salesService.getProduct("SP05").getStock(), "Đã trừ 4 sau khi bán");

            ctx.salesService.cancel(inv.getId());
            assertEquals(InvoiceStatus.CANCELLED, ctx.salesService.get(inv.getId()).getStatus(),
                    "Chuyển sang CANCELLED");
            assertEquals(initialStock, ctx.salesService.getProduct("SP05").getStock(), "Hoàn trả đủ 4 vào tồn kho");

            assertThrows(BusinessException.class, () -> ctx.salesService.cancel(inv.getId()),
                    "Không cho hủy đơn đã CANCELLED");
            assertEquals(initialStock, ctx.salesService.getProduct("SP05").getStock(), "Không cộng trùng tồn kho");
        });

        // 7. FR-07: Nhập kho theo lô
        runTest("FR-07 & TC-06: Nhập kho theo lô thành công và Rollback toàn lô nếu có mã sai", () -> {
            TestContext ctx = new TestContext();
            int s1 = ctx.salesService.getProduct("SP03").getStock();
            int s2 = ctx.salesService.getProduct("SP06").getStock();

            Map<String, Integer> badBatch = new LinkedHashMap<>();
            badBatch.put("SP03", 10);
            badBatch.put("SP06", 12);
            badBatch.put("SP99", 5);
            assertThrows(NotFoundException.class, () -> ctx.catalogService.addStock(badBatch), "Mã SP99 không tồn tại");
            assertEquals(s1, ctx.salesService.getProduct("SP03").getStock(), "SP03 không bị cộng kho khi lô lỗi");
            assertEquals(s2, ctx.salesService.getProduct("SP06").getStock(), "SP06 không bị cộng kho khi lô lỗi");

            Map<String, Integer> goodBatch = new LinkedHashMap<>();
            goodBatch.put("SP03", 10);
            goodBatch.put("SP06", 12);
            ctx.catalogService.addStock(goodBatch);
            assertEquals(s1 + 10, ctx.salesService.getProduct("SP03").getStock(), "SP03 cộng thêm 10");
            assertEquals(s2 + 12, ctx.salesService.getProduct("SP06").getStock(), "SP06 cộng thêm 12");
        });

        // 8. FR-08 & FR-09: Tìm kiếm, Sắp xếp & Phân trang
        runTest("FR-08: Tìm kiếm sản phẩm đa tiêu chí, sắp xếp & phân trang", () -> {
            TestContext ctx = new TestContext();
            ProductCriteria lowStockCrit = new ProductCriteria(null, null, null, null, ProductStatus.SELLING, true);
            Page<Product> page1 = ctx.catalogService.searchProducts(lowStockCrit, ProductSort.STOCK_ASC, 1, 2);
            assertEquals(3L, page1.totalItems(), "Tổng 3 sản phẩm tồn kho thấp");
            assertEquals(2, page1.totalPages(), "2 trang (mỗi trang 2 SP)");
            assertEquals("SP10", page1.items().get(0).getId(), "SP10 tồn ít nhất (4) đứng đầu");
            assertTrue(page1.hasNext(), "Có trang tiếp theo");

            Page<Product> page2 = ctx.catalogService.searchProducts(lowStockCrit, ProductSort.STOCK_ASC, 2, 2);
            assertEquals(1, page2.items().size(), "Trang 2 có 1 sản phẩm");
            assertEquals("SP06", page2.items().get(0).getId(), "SP06 tồn 8 ở trang 2");
        });

        runTest("FR-09: Tra cứu hóa đơn đa tiêu chí, hiển thị tên nhân viên & phân trang", () -> {
            TestContext ctx = new TestContext();
            InvoiceCriteria criteria = new InvoiceCriteria(
                    LocalDate.now().minusDays(14),
                    LocalDate.now(),
                    "NV01",
                    InvoiceStatus.PAID,
                    null,
                    InvoiceSort.TOTAL_DESC);
            Page<InvoiceSummary> res = ctx.salesService.search(criteria, 1, 5);
            assertTrue(res.totalItems() > 0, "Tìm thấy hóa đơn PAID của NV01");
            InvoiceSummary first = res.items().get(0);
            assertEquals("Nguyễn Lương Hoàng Nam", first.staffName(), "Map đúng tên nhân viên NV01");
            assertEquals(InvoiceStatus.PAID, first.status(), "Đúng trạng thái PAID");
            if (res.items().size() >= 2) {
                assertTrue(res.items().get(0).total() >= res.items().get(1).total(), "Sắp xếp tổng tiền giảm dần");
            }
        });

        // 9. FR-10, FR-11 & BR-08: Thống kê doanh thu & Xuất báo cáo HTML
        runTest("TC-08 (FR-10, FR-11 & BR-08): 7 chỉ số thống kê (TK-01..TK-07), loại trừ đơn hủy & xuất HTML", () -> {
            TestContext ctx = new TestContext();

            List<DailyRevenue> last7 = ctx.reportService.revenueLastDays(7);
            assertEquals(7, last7.size(), "TK-01 trả về đủ 7 ngày");

            List<ProductSales> top5 = ctx.reportService.topProducts(5);
            assertTrue(top5.size() <= 5 && !top5.isEmpty(), "TK-02 Top 5 bán chạy");

            Map<String, Double> byStaff = ctx.reportService.revenueByStaff();
            assertFalse(byStaff.isEmpty(), "TK-03 Doanh thu theo nhân viên");

            Map<PaymentMethod, PaymentMethodStat> byMethod = ctx.reportService.countByPaymentMethod();
            assertEquals(3, byMethod.size(), "TK-04 Đủ 3 phương thức thanh toán");

            Optional<PeakHourStat> peak = ctx.reportService.peakHour();
            assertTrue(peak.isPresent(), "TK-05 Xác định được giờ cao điểm");

            Map<String, Double> byCat = ctx.reportService.revenueByCategory();
            assertFalse(byCat.isEmpty(), "TK-06 Doanh thu theo danh mục");

            assertEquals(3, ctx.reportService.lowStock(10).size(), "TK-07a Có 3 sản phẩm tồn < 10");
            assertTrue(ctx.reportService.notSoldInDays(7) != null, "TK-07b Danh sách món chậm bán");

            // Kiểm tra BR-08: Bán -> doanh thu tăng; Hủy -> doanh thu hoàn về như cũ
            double totalBefore = ctx.reportService.revenueByStaff().values().stream().mapToDouble(Double::doubleValue)
                    .sum();
            Invoice newInv = ctx.salesService.checkout("NV01", Map.of("SP01", 2), PaymentMethod.CASH, 0);
            double totalAfterSale = ctx.reportService.revenueByStaff().values().stream()
                    .mapToDouble(Double::doubleValue).sum();
            assertEquals(totalBefore + 50000.0, totalAfterSale, "Doanh thu tăng 50,000 sau khi bán");

            ctx.salesService.cancel(newInv.getId());
            double totalAfterCancel = ctx.reportService.revenueByStaff().values().stream()
                    .mapToDouble(Double::doubleValue).sum();
            assertEquals(totalBefore, totalAfterCancel, "BR-08: Đơn hủy không được tính vào doanh thu");

            // Kiểm tra FR-11: Xuất báo cáo HTML chuẩn UTF-8
            Path testDir = Path.of("data-test");
            try {
                Path htmlFile = ctx.reportService.exportHtmlReport("data-test/test-report.html", 7);
                assertTrue(Files.exists(htmlFile), "Tạo được tệp báo cáo HTML");
                String content = Files.readString(htmlFile);
                assertTrue(content.contains("BÁO CÁO DOANH THU QUẦY CÀ PHÊ"),
                        "Nội dung HTML hiển thị tiếng Việt UTF-8");
            } finally {
                deleteDirectoryRecursively(testDir);
            }
        });

        // 10. TC-09: Lưu & đọc bền vững qua tệp nhị phân data/*.dat (FR-12)
        runTest("TC-09 (FR-12): Lưu và đọc bền vững dữ liệu lập & hủy hóa đơn qua FileRepository (*.dat)", () -> {
            Path testDir = Path.of("data-test");
            deleteDirectoryRecursively(testDir);
            try {
                CategoryRepository catFile1 = new FileCategoryRepository("data-test/categories.dat");
                ProductRepository prodFile1 = new FileProductRepository("data-test/products.dat");
                StaffRepository staffFile1 = new FileStaffRepository("data-test/staff.dat");
                InvoiceRepository invFile1 = new FileInvoiceRepository("data-test/invoices.dat", prodFile1, staffFile1);

                SampleData.seed(catFile1, staffFile1, prodFile1, invFile1);
                SalesService sales1 = new SalesService(invFile1, prodFile1, staffFile1);
                int stockInitial = sales1.getProduct("SP01").getStock();
                Invoice created = sales1.checkout("NV01", Map.of("SP01", 3), PaymentMethod.CASH, 0);

                // Phiên 2: Đọc lại dữ liệu từ file trên đĩa
                CategoryRepository catFile2 = new FileCategoryRepository("data-test/categories.dat");
                ProductRepository prodFile2 = new FileProductRepository("data-test/products.dat");
                StaffRepository staffFile2 = new FileStaffRepository("data-test/staff.dat");
                InvoiceRepository invFile2 = new FileInvoiceRepository("data-test/invoices.dat", prodFile2, staffFile2);

                assertEquals(4, catFile2.findAll().size(), "Đọc lại 4 danh mục từ file");
                assertEquals(5, staffFile2.findAll().size(), "Đọc lại 5 nhân viên từ file");
                assertEquals(15, prodFile2.findAll().size(), "Đọc lại 15 sản phẩm từ file");
                assertEquals(31, invFile2.findAll().size(), "Đọc lại 31 hóa đơn từ file");
                assertEquals(stockInitial - 3, prodFile2.findById("SP01").orElseThrow().getStock(),
                        "Tồn kho đã trừ được lưu bền vững");
                assertTrue(invFile2.findById(created.getId()).isPresent(), "Hóa đơn mới tồn tại trong invoices.dat");

                // Hủy hóa đơn ở phiên 2 và xác minh trạng thái + hoàn kho được lưu xuống đĩa
                SalesService sales2 = new SalesService(invFile2, prodFile2, staffFile2);
                sales2.cancel(created.getId());

                ProductRepository prodFile3 = new FileProductRepository("data-test/products.dat");
                StaffRepository staffFile3 = new FileStaffRepository("data-test/staff.dat");
                InvoiceRepository invFile3 = new FileInvoiceRepository("data-test/invoices.dat", prodFile3, staffFile3);

                assertEquals(stockInitial, prodFile3.findById("SP01").orElseThrow().getStock(),
                        "Hoàn kho sau khi hủy được lưu xuống file");
                assertEquals(InvoiceStatus.CANCELLED, invFile3.findById(created.getId()).orElseThrow().getStatus(),
                        "Trạng thái CANCELLED được lưu xuống file");
            } finally {
                deleteDirectoryRecursively(testDir);
            }
        });

        // 11. TC-10: Phục hồi an toàn khi tệp .dat bị hỏng (NFR-05)
        runTest("TC-10 (NFR-05): Sao lưu tệp .dat hỏng sang .bak và khởi tạo rỗng an toàn", () -> {
            Path testDir = Path.of("data-test");
            deleteDirectoryRecursively(testDir);
            try {
                Files.createDirectories(testDir);
                Path brokenFile = testDir.resolve("categories.dat");
                Files.writeString(brokenFile, "DU_LIEU_NHI_PHAN_BI_HONG_12345");

                CategoryRepository catRepo = new FileCategoryRepository(brokenFile.toString());
                assertEquals(0, catRepo.findAll().size(), "Khởi tạo danh sách rỗng an toàn");
                assertTrue(Files.exists(testDir.resolve("categories.dat.bak")), "Tự động đổi tên tệp lỗi sang .bak");
                assertFalse(Files.exists(brokenFile), "Tệp gốc bị lỗi đã được di chuyển");
            } finally {
                deleteDirectoryRecursively(testDir);
            }
        });

        // 12. Kiểm thử tích hợp JDBC & TC-11 (chỉ chạy khi có db.properties hợp lệ)
        runJdbcTests();

        System.out.println("=========================================================================");
        System.out.printf("   TỔNG KẾT: %d/%d TEST PASS | %d FAIL%n", passedTests, totalTests, failedTests);
        System.out.println("=========================================================================");

        if (failedTests > 0) {
            System.exit(1);
        }
    }

    private static void runTest(String name, TestCase tc) {
        totalTests++;
        try {
            tc.run();
            passedTests++;
            System.out.println("[PASS] " + name);
        } catch (Throwable t) {
            failedTests++;
            System.out.println("[FAIL] " + name + " -> " + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        if (expected instanceof Double d1 && actual instanceof Double d2) {
            if (Math.abs(d1 - d2) > 0.001) {
                throw new AssertionError(msg + " (mong đợi: " + d1 + ", thực tế: " + d2 + ")");
            }
            return;
        }
        if ((expected instanceof Integer || expected instanceof Long)
                && (actual instanceof Integer || actual instanceof Long)) {
            if (((Number) expected).longValue() != ((Number) actual).longValue()) {
                throw new AssertionError(msg + " (mong đợi: " + expected + ", thực tế: " + actual + ")");
            }
            return;
        }
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(msg + " (mong đợi: " + expected + ", thực tế: " + actual + ")");
        }
    }

    private static void assertTrue(boolean condition, String msg) {
        if (!condition) {
            throw new AssertionError(msg);
        }
    }

    private static void assertFalse(boolean condition, String msg) {
        if (condition) {
            throw new AssertionError(msg);
        }
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Throwable;
    }

    private static <T extends Throwable> void assertThrows(Class<T> expectedType, ThrowingRunnable action, String msg) {
        try {
            action.run();
        } catch (Throwable t) {
            if (expectedType.isInstance(t)) {
                return;
            }
            throw new AssertionError(msg + " (mong đợi exception " + expectedType.getSimpleName()
                    + " nhưng ném " + t.getClass().getSimpleName() + ": " + t.getMessage() + ")");
        }
        throw new AssertionError(msg + " (mong đợi ném " + expectedType.getSimpleName() + " nhưng không có lỗi)");
    }

    private static void deleteDirectoryRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (var stream = Files.walk(dir)) {
            stream.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException e) {
                    throw new RuntimeException("Không thể xóa tệp kiểm thử: " + path, e);
                }
            });
        }
    }

    private static class JdbcFixture {
        final CategoryRepository cat = new JdbcCategoryRepository();
        final StaffRepository staff = new JdbcStaffRepository();
        final ProductRepository prod = new JdbcProductRepository();
        final InvoiceRepository inv = new JdbcInvoiceRepository();
        final SalesService sales = new SalesService(inv, prod, staff);

        void seed() throws Exception {
            cleanup(); // dọn rác nếu lần chạy trước bị ngắt giữa chừng
            cat.insert(new Category("DM99", "Danh mục kiểm thử"));
            staff.insert(new Staff("NV99", "Nhân viên kiểm thử", "0999999999", StaffRole.CASHIER));
            prod.insert(new Product("SP98", "SP kiểm thử A", "DM99", 20000, 10, ProductStatus.SELLING));
            prod.insert(new Product("SP99", "SP kiểm thử B", "DM99", 30000, 5, ProductStatus.SELLING));
        }

        /** Xóa theo thứ tự khóa ngoại: hóa đơn -> sản phẩm -> nhân viên -> danh mục. */
        void cleanup() {
            try {
                for (Invoice i : inv.findAll()) {
                    if ("NV99".equalsIgnoreCase(i.getStaffId())) {
                        inv.deleteById(i.getId());
                    }
                }
            } catch (Exception ignored) {
            }
            deleteQuietly(() -> prod.deleteById("SP98"));
            deleteQuietly(() -> prod.deleteById("SP99"));
            deleteQuietly(() -> staff.deleteById("NV99"));
            deleteQuietly(() -> cat.deleteById("DM99"));
        }
    }

    @FunctionalInterface
    private interface Action {
        void run() throws Exception;
    }

    private static void deleteQuietly(Action a) {
        try {
            a.run();
        } catch (Exception ignored) {
        }
    }

    private static boolean jdbcAvailable() {
        if (!Files.exists(Path.of("db.properties"))) {
            return false;
        }
        try (var c = DBConnect.getConnection()) {
            return c != null;
        } catch (Exception e) {
            return false;
        }
    }

    @FunctionalInterface
    private interface FixtureCase {
        void run(JdbcFixture fx) throws Exception;
    }

    /**
     * Mỗi test: nạp dữ liệu riêng -> chạy -> luôn dọn dẹp, nên các test độc lập với
     * nhau.
     */
    private static void runJdbcTest(String name, FixtureCase tc) {
        runTest(name, () -> {
            JdbcFixture fx = new JdbcFixture();
            try {
                fx.seed();
                tc.run(fx);
            } finally {
                fx.cleanup();
            }
        });
    }

    private static void runJdbcTests() {
        if (!jdbcAvailable()) {
            System.out.println(
                    "[SKIP] Kiểm thử tích hợp JDBC: không có db.properties hợp lệ hoặc không kết nối được SQL Server");
            return;
        }

        // JDBC-01: CRUD trên SQL Server (FR-01, FR-02, FR-03)
        runJdbcTest("JDBC-01 (FR-01..03): CRUD Danh mục, Sản phẩm, Nhân viên trên SQL Server", fx -> {
            assertTrue(fx.cat.existsById("DM99"), "Danh mục DM99 đã được lưu vào SQL Server");
            assertEquals(20000.0, fx.prod.findById("SP98").orElseThrow().getPrice(), "Đọc lại đúng giá SP98");

            Product p = fx.prod.findById("SP98").orElseThrow();
            p.setPrice(22000);
            assertTrue(fx.prod.update(p), "Cập nhật sản phẩm thành công");
            assertEquals(22000.0, fx.prod.findById("SP98").orElseThrow().getPrice(), "Giá mới được lưu xuống CSDL");

            boolean duplicated = false;
            try {
                fx.staff.insert(new Staff("NV99", "Trùng mã", "0988888888", StaffRole.CASHIER));
            } catch (DuplicateIdException e) {
                duplicated = true;
            }
            assertTrue(duplicated, "Chặn thêm nhân viên trùng mã (DuplicateIdException)");

            assertTrue(fx.prod.deleteById("SP99"), "Xóa sản phẩm chưa phát sinh hóa đơn");
            assertFalse(fx.prod.existsById("SP99"), "SP99 không còn trong CSDL");
        });

        // JDBC-02: Transaction lập đơn (commit/rollback) & hủy đơn hoàn kho (FR-05,
        // FR-06, BR-04, BR-07)
        runJdbcTest("JDBC-02 (FR-05, FR-06): Transaction lập đơn, rollback khi thiếu hàng, hủy đơn hoàn kho", fx -> {
            Invoice inv = fx.sales.checkout("NV99", Map.of("SP98", 3, "SP99", 2), PaymentMethod.CASH, 10);
            assertEquals(108000.0, inv.total(), "Tổng sau giảm 10% = (60.000 + 60.000) x 0,9");
            assertEquals(7, fx.prod.findById("SP98").orElseThrow().getStock(), "Trừ tồn SP98: 10 - 3");
            assertEquals(3, fx.prod.findById("SP99").orElseThrow().getStock(), "Trừ tồn SP99: 5 - 2");

            // Đơn thứ 2: SP98 đủ nhưng SP99 thiếu -> phải rollback TOÀN BỘ (kể cả SP98)
            Map<String, Integer> cart = new LinkedHashMap<>();
            cart.put("SP98", 1);
            cart.put("SP99", 99);
            boolean failed = false;
            try {
                fx.sales.checkout("NV99", cart, PaymentMethod.CARD, 0);
            } catch (BusinessException e) {
                failed = true;
            }
            assertTrue(failed, "Đơn thiếu hàng bị từ chối");
            assertEquals(7, fx.prod.findById("SP98").orElseThrow().getStock(), "Rollback: SP98 không bị trừ");
            assertEquals(3, fx.prod.findById("SP99").orElseThrow().getStock(), "Rollback: SP99 không bị trừ");

            fx.sales.cancel(inv.getId());
            assertEquals(10, fx.prod.findById("SP98").orElseThrow().getStock(), "Hủy đơn hoàn kho SP98");
            assertEquals(5, fx.prod.findById("SP99").orElseThrow().getStock(), "Hủy đơn hoàn kho SP99");
            assertEquals(InvoiceStatus.CANCELLED, fx.inv.findById(inv.getId()).orElseThrow().getStatus(),
                    "Trạng thái CANCELLED");

            boolean cancelTwice = false;
            try {
                fx.sales.cancel(inv.getId());
            } catch (BusinessException e) {
                cancelTwice = true;
            }
            assertTrue(cancelTwice, "BR-07: chặn hủy đơn lần 2");
        });

        // JDBC-03: Nhập kho theo lô bằng JDBC Batch (FR-07)
        runJdbcTest("JDBC-03 (FR-07): Nhập kho theo lô (Batch) & Rollback toàn lô nếu có mã sai", fx -> {
            fx.prod.addStock(Map.of("SP98", 5, "SP99", 5));
            assertEquals(15, fx.prod.findById("SP98").orElseThrow().getStock(), "SP98: 10 + 5");
            assertEquals(10, fx.prod.findById("SP99").orElseThrow().getStock(), "SP99: 5 + 5");

            Map<String, Integer> batch = new LinkedHashMap<>();
            batch.put("SP98", 100); // hợp lệ, nhưng phải bị hoàn tác theo cả lô
            batch.put("SP00", 1); // mã không tồn tại
            boolean failed = false;
            try {
                fx.prod.addStock(batch);
            } catch (NotFoundException e) {
                failed = true;
            }
            assertTrue(failed, "Lô có mã sai bị từ chối");
            assertEquals(15, fx.prod.findById("SP98").orElseThrow().getStock(), "Rollback toàn lô: SP98 giữ nguyên");
        });

        // JDBC-04: Tìm kiếm & phân trang bằng SQL, JOIN hóa đơn - nhân viên (FR-08,
        // FR-09)
        runJdbcTest("JDBC-04 (FR-08, FR-09): Tìm kiếm sản phẩm & tra cứu hóa đơn JOIN + phân trang SQL", fx -> {
            Page<Product> all = fx.prod.search(new ProductCriteria("kiểm thử", "DM99", null, null, null, false), 1, 10);
            assertEquals(2L, all.totalItems(), "Lọc từ khóa + danh mục ra 2 sản phẩm");
            Page<Product> low = fx.prod.search(new ProductCriteria(null, "DM99", null, null, null, true), 1, 10);
            assertEquals(1L, low.totalItems(), "Chỉ SP99 (tồn 5 < 10) là tồn thấp");

            fx.sales.checkout("NV99", Map.of("SP98", 1), PaymentMethod.CASH, 0); // 20.000
            fx.sales.checkout("NV99", Map.of("SP99", 1), PaymentMethod.CARD, 0); // 30.000
            fx.sales.checkout("NV99", Map.of("SP98", 2), PaymentMethod.E_WALLET, 0); // 40.000

            InvoiceCriteria byStaff = new InvoiceCriteria(null, null, "NV99", InvoiceStatus.PAID, null,
                    InvoiceSort.TOTAL_DESC);
            Page<InvoiceSummary> p1 = fx.inv.search(byStaff, 1, 2);
            assertEquals(3L, p1.totalItems(), "Tổng 3 hóa đơn PAID của NV99");
            assertEquals(2, p1.items().size(), "Trang 1 có 2 dòng");
            assertEquals("Nhân viên kiểm thử", p1.items().get(0).staffName(), "JOIN staff lấy đúng tên nhân viên");
            assertEquals(40000.0, p1.items().get(0).total(), "Sắp xếp tổng tiền giảm dần: 40.000 đứng đầu");
            assertEquals(1, fx.inv.search(byStaff, 2, 2).items().size(), "Trang 2 có 1 dòng");

            LocalDate today = LocalDate.now();
            InvoiceCriteria cardToday = new InvoiceCriteria(today, today, "NV99", null, PaymentMethod.CARD,
                    InvoiceSort.DATE_DESC);
            assertEquals(1L, fx.inv.search(cardToday, 1, 10).totalItems(), "Lọc khoảng ngày + phương thức CARD");
        });

        // TC-11: Di trú File -> SQL Server, chạy 2 lần không trùng bản ghi (FR-14)
        runTest("TC-11 (FR-14): Di trú File -> SQL Server, chạy lần 2 bỏ qua toàn bộ bản ghi đã có", () -> {
            Path testDir = Path.of("data-test");
            deleteDirectoryRecursively(testDir);

            CategoryRepository dstCat = new JdbcCategoryRepository();
            StaffRepository dstStaff = new JdbcStaffRepository();
            ProductRepository dstProd = new JdbcProductRepository();
            InvoiceRepository dstInv = new JdbcInvoiceRepository();
            try {
                // Nguồn: bộ File repository với dữ liệu riêng (mã khác hẳn dữ liệu thật)
                CategoryRepository srcCat = new FileCategoryRepository("data-test/categories.dat");
                StaffRepository srcStaff = new FileStaffRepository("data-test/staff.dat");
                ProductRepository srcProd = new FileProductRepository("data-test/products.dat");
                InvoiceRepository srcInv = new FileInvoiceRepository("data-test/invoices.dat", srcProd, srcStaff);

                srcCat.insert(new Category("DM98", "Danh mục di trú"));
                srcStaff.insert(new Staff("NV98", "Nhân viên di trú", "0977777777", StaffRole.CASHIER));
                srcProd.insert(new Product("SP96", "SP di trú A", "DM98", 20000, 10, ProductStatus.SELLING));
                srcProd.insert(new Product("SP97", "SP di trú B", "DM98", 30000, 5, ProductStatus.SELLING));
                Invoice inv = new Invoice("HDZZ0001", "NV98", LocalDateTime.now(), PaymentMethod.CASH, 0,
                        InvoiceStatus.PAID);
                inv.addItem("SP96", 2, 20000);
                srcInv.insert(inv);

                MigrationService migration = new MigrationService();

                // Lần 1: di trú đủ 1 DM + 1 NV + 2 SP + 1 HĐ
                MigrationService.MigrationReport first = migration.migrate(
                        srcCat, srcStaff, srcProd, srcInv, dstCat, dstStaff, dstProd, dstInv);
                assertEquals(5, first.totalMigrated(), "Lần 1 di trú 5 bản ghi (1+1+2+1)");
                assertTrue(dstCat.existsById("DM98") && dstStaff.existsById("NV98"),
                        "Danh mục & nhân viên đã sang SQL Server");
                assertEquals(10, dstProd.findById("SP96").orElseThrow().getStock(), "Giữ nguyên tồn kho khi di trú");
                assertEquals(40000.0, dstInv.findById("HDZZ0001").orElseThrow().total(), "Hóa đơn + chi tiết sang đủ");

                // Lần 2: mọi mã đã tồn tại -> bỏ qua hết, không trùng
                MigrationService.MigrationReport second = migration.migrate(
                        srcCat, srcStaff, srcProd, srcInv, dstCat, dstStaff, dstProd, dstInv);
                assertEquals(0, second.totalMigrated(), "Lần 2 không di trú thêm bản ghi nào");
                long copies = dstProd.findAll().stream()
                        .filter(p -> p.getId().equals("SP96") || p.getId().equals("SP97")).count();
                assertEquals(2L, copies, "Không bị nhân đôi sản phẩm sau khi chạy di trú 2 lần");
            } finally {
                deleteQuietly(() -> dstInv.deleteById("HDZZ0001"));
                deleteQuietly(() -> dstProd.deleteById("SP96"));
                deleteQuietly(() -> dstProd.deleteById("SP97"));
                deleteQuietly(() -> dstStaff.deleteById("NV98"));
                deleteQuietly(() -> dstCat.deleteById("DM98"));
                deleteDirectoryRecursively(testDir);
            }
        });
    }
}