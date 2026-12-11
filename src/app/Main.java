package app;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

import annotation.Author;
import annotation.AuthorInspector;
import exception.BusinessException;
import exception.DataAccessException;
import exception.DuplicateIdException;
import exception.NotFoundException;
import repository.Repositories.CategoryRepository;
import repository.Repositories.InvoiceRepository;
import repository.Repositories.ProductRepository;
import repository.Repositories.StaffRepository;
import repository.file.FileCategoryRepository;
import repository.file.FileInvoiceRepository;
import repository.file.FileProductRepository;
import repository.file.FileStaffRepository;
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
import service.MigrationService.MigrationReport;
import service.ReportService;
import service.SalesService;
import service.SampleData;
import service.StaffService;
import test.SystemTestRunner;
import ui.CatalogMenu;
import ui.ConsoleUI;
import ui.Input;
import ui.ReportMenu;
import ui.StaffMenu;
@Author(
        name = "Nam",
        branch = "feat/sales",
        task = "Kiến trúc hệ thống, Bán hàng/Hủy đơn (FR-05, FR-06), Di trú dữ liệu (FR-14)"
)

public class Main {
    public static void main(String[] args) {
        System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(System.err, true, StandardCharsets.UTF_8));

        if (args != null && args.length > 0 && "--test".equalsIgnoreCase(args[0])) {
            SystemTestRunner.main(args);
            return;
        }

        System.out.println("==================================================");
        System.out.println("   HỆ THỐNG QUẢN LÝ QUÁN CÀ PHÊ & POS ");
        System.out.println("==================================================");
        int storageMode = Input.integer(
                "Chọn nguồn dữ liệu (1. File data/*.dat | 2. RAM In-Memory | 3. SQL Server): ", 1, 3);

        CategoryRepository categoryRepo;
        ProductRepository productRepo;
        StaffRepository staffRepo;
        InvoiceRepository invoiceRepo;

        try {
            switch (storageMode) {
                case 1 -> {
                    categoryRepo = new FileCategoryRepository("data/categories.dat");
                    productRepo = new FileProductRepository("data/products.dat");
                    staffRepo = new FileStaffRepository("data/staff.dat");
                    invoiceRepo = new FileInvoiceRepository("data/invoices.dat", productRepo, staffRepo);

                    if (categoryRepo.findAll().isEmpty()
                            && staffRepo.findAll().isEmpty()
                            && productRepo.findAll().isEmpty()
                            && invoiceRepo.findAll().isEmpty()) {
                        SampleData.seed(categoryRepo, staffRepo, productRepo, invoiceRepo);
                        System.out.println("Đã khởi tạo dữ liệu mẫu lần đầu vào thư mục data/.");
                    } else {
                        System.out.println("Đã nạp dữ liệu hiện có từ thư mục data/.");
                    }
                }
                case 2 -> {
                    categoryRepo = new InMemoryCategoryRepository();
                    productRepo = new InMemoryProductRepository();
                    staffRepo = new InMemoryStaffRepository();
                    invoiceRepo = new InMemoryInvoiceRepository(productRepo, staffRepo);
                    SampleData.seed(categoryRepo, staffRepo, productRepo, invoiceRepo);
                }
                default -> {
                    categoryRepo = new JdbcCategoryRepository();
                    productRepo = new JdbcProductRepository();
                    staffRepo = new JdbcStaffRepository();
                    invoiceRepo = new JdbcInvoiceRepository();

                    if (Input.confirm("Bạn có muốn đồng bộ (Migration) dữ liệu từ File data/*.dat sang SQL Server không?")) {
                        CategoryRepository fileCat = new FileCategoryRepository("data/categories.dat");
                        ProductRepository fileProd = new FileProductRepository("data/products.dat");
                        StaffRepository fileStaff = new FileStaffRepository("data/staff.dat");
                        InvoiceRepository fileInv = new FileInvoiceRepository("data/invoices.dat", fileProd, fileStaff);

                        MigrationService migrationService = new MigrationService();
                        MigrationReport report = migrationService.migrate(
                                fileCat, fileStaff, fileProd, fileInv,
                                categoryRepo, staffRepo, productRepo, invoiceRepo
                        );
                        System.out.println(report);
                    }
                }
            }
        } catch (DuplicateIdException | BusinessException | NotFoundException | DataAccessException e) {
            System.out.println("Lỗi khởi tạo dữ liệu: " + e.getMessage());
            return;
        }

        CatalogService catalogService = new CatalogService(categoryRepo, productRepo, invoiceRepo);
        StaffService staffService = new StaffService(staffRepo, invoiceRepo);
        SalesService salesService = new SalesService(invoiceRepo, productRepo, staffRepo);
        ReportService reportService = new ReportService(invoiceRepo, productRepo, categoryRepo, staffRepo);

        CatalogMenu catalogMenu = new CatalogMenu(catalogService);
        StaffMenu staffMenu = new StaffMenu(staffService);
        ReportMenu reportMenu = new ReportMenu(reportService, new Scanner(System.in));

        ConsoleUI consoleUI = new ConsoleUI(staffRepo, salesService, catalogMenu, staffMenu, reportMenu);
        AuthorInspector.printAuthorTable(
        app.Main.class,
        service.SalesService.class,
        service.MigrationService.class,
        repository.jdbc.JdbcInvoiceRepository.class,
        service.CatalogService.class,
        repository.jdbc.JdbcProductRepository.class,
        service.StaffService.class,
        test.SystemTestRunner.class,
        service.ReportService.class,
        ui.ReportMenu.class,
        repository.file.FileRepository.class,
        repository.jdbc.DBConnect.class
);
        consoleUI.start();
    }
}