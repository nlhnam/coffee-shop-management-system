package app;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

import exception.DataAccessException;
import exception.DuplicateIdException;
import repository.Repositories.CategoryRepository;
import repository.Repositories.InvoiceRepository;
import repository.Repositories.ProductRepository;
import repository.Repositories.StaffRepository;
import repository.file.FileInvoiceRepository;
import repository.file.FileStaffRepository; 
import repository.file.FileProductRepository;
import repository.file.FileCategoryRepository;
import repository.memory.InMemoryCategoryRepository;
import repository.memory.InMemoryInvoiceRepository;
import repository.memory.InMemoryProductRepository;
import repository.memory.InMemoryStaffRepository;
import service.CatalogService;
import service.MigrationService;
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
import repository.jdbc.JdbcCategoryRepository;
import repository.jdbc.JdbcInvoiceRepository;
import repository.jdbc.JdbcProductRepository;
import repository.jdbc.JdbcStaffRepository;
import service.MigrationService;
import service.MigrationService.MigrationReport;

public class Main {
    public static void main(String[] args) {
        System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(System.err, true, StandardCharsets.UTF_8));

        if (args != null && args.length > 0 && "--test".equalsIgnoreCase(args[0])) {
            SystemTestRunner.main(args);
            return;
        }

        System.out.println("==================================================");
        System.out.println("   HỆ THỐNG QUẢN LÝ QUÁN CÀ PHÊ & POS (GIAI ĐOẠN 1)");
        System.out.println("==================================================");
        int storageMode = Input.integer(
                "Chọn nguồn dữ liệu (1. File data/*.dat | 2. RAM In-Memory): ", 1, 2);

        CategoryRepository categoryRepo;
        ProductRepository productRepo;
        StaffRepository staffRepo;
        InvoiceRepository invoiceRepo;

        try {
            if (storageMode == 1) {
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
            } else {
                categoryRepo = new InMemoryCategoryRepository();
                productRepo = new InMemoryProductRepository();
                staffRepo = new InMemoryStaffRepository();
                invoiceRepo = new InMemoryInvoiceRepository(productRepo, staffRepo);
                SampleData.seed(categoryRepo, staffRepo, productRepo, invoiceRepo);
            }
        } catch (DuplicateIdException | DataAccessException e) {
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
        MigrationService migrationService = new MigrationService();
        ConsoleUI consoleUI = new ConsoleUI(staffRepo, salesService, catalogMenu, staffMenu, reportMenu);
        consoleUI.start();
    }
}