# Hệ Thống Quản Lý Quán Cà Phê & Bán Hàng Tại Quầy (Coffee Shop POS)

Ứng dụng quản lý bán hàng tại quầy (POS) xây dựng bằng **Java thuần (Core Java & JDBC)** cho đồ án môn **MOB1024 — Lập trình Java 2** (Lớp **SD22203**). Hệ thống hỗ trợ vận hành đồng thời trên **3 cơ chế lưu trữ**: Bộ nhớ RAM (`InMemory`), Tệp nhị phân (`File .dat`) và Cơ sở dữ liệu **Microsoft SQL Server (`JDBC`)**, tích hợp công cụ di trú dữ liệu từ File sang SQL Server và bộ kiểm thử tự động 22 ca.

---

## 1. Thành Viên Nhóm & Phân Công Công Việc

Dự án được phát triển bởi nhóm **5 thành viên**, quản lý mã nguồn theo nhánh tính năng và theo dõi đóng góp tự động bằng Reflection thông qua annotation `@Author`:

| STT | Họ và Tên | Mã NV Mẫu | Nhánh Git | Vai Trò & Phân Công Chuyên Môn | Lớp / Tệp Tiêu Biểu |
| :-: | :--- | :---: | :---: | :--- | :--- |
| 1 | **Nguyễn Lương Hoàng Nam** | `NV01` | `feat/sales` | **Nhóm trưởng** — Thiết kế kiến trúc 4 tầng & Dependency Injection; Bán hàng, tính chiết khấu & lập hóa đơn (`FR-05`); Hủy đơn & hoàn kho (`FR-06`); Di trú dữ liệu File → SQL Server (`FR-14`) | `Main`, `SalesService`, `MigrationService`, `JdbcInvoiceRepository`, `ConsoleUI` |
| 2 | **Nguyễn Thanh Bình** | `NV02` | `feat/report` | Thống kê 7 chỉ số doanh thu & vận hành (`FR-08`–`FR-10`); Xuất báo cáo HTML chuẩn UTF-8 (`FR-11`); Thiết kế annotation `@Author` & bộ quét Reflection | `ReportService`, `ReportMenu`, `Author`, `AuthorInspector` |
| 3 | **Linh Quang Thiện** | `NV03` | `feat/catalog` | Quản lý Danh mục (`FR-01`); Quản lý Sản phẩm: tìm kiếm đa tiêu chí, sắp xếp & phân trang (`FR-02`, `FR-08`); Nhập kho theo lô bằng JDBC Batch (`FR-07`) | `CatalogService`, `CatalogMenu`, `JdbcProductRepository`, `JdbcCategoryRepository`, `FileProductRepository` |
| 4 | **Nguyễn Văn Tuấn** | `NV04` | `feat/staff-ui` | Quản lý Nhân viên & Phân ca/Đổi ca làm việc (`FR-03`, `FR-04`); Chuẩn hóa nhập liệu Console chống lỗi kiểu dữ liệu; Dữ liệu mẫu & Bộ kiểm thử tự động 22 ca | `StaffService`, `StaffMenu`, `JdbcStaffRepository`, `Input`, `SampleData`, `SystemTestRunner` |
| 5 | **Nguyễn Trung Tín** | `NV05` | `feat/db-core` | Lưu trữ tệp nhị phân `.dat` & tự động sao lưu `.bak` khi tệp hỏng (`FR-12`, `NFR-05`); Thiết kế CSDL SQL Server (`sql/`); Kết nối JDBC & bộ lọc truy vấn động (`FR-13`) | `FileRepository`, `DBConnect`, `SqlFilter`, `sql/01_schema.sql`, `sql/02_sample_data.sql` |

---

## 2. Kiến Trúc Hệ Thống & Điểm Nhấn Kỹ Thuật

Hệ thống tổ chức theo **kiến trúc 4 tầng (Layered Architecture)** với luồng phụ thuộc một chiều từ trên xuống dưới:

```text
[ UI (ConsoleUI, *Menu, Input) ]
               │
               ▼
[ Service (Catalog, Staff, Sales, Report, Migration) ]
               │
               ▼
[ Repository Interfaces (GenericRepository, Repositories) ]
       ├──► InMemory*Repository   (Lưu trữ trên RAM)
       ├──► File*Repository       (Tuần tự hóa tệp nhị phân data/*.dat)
       └──► Jdbc*Repository       (Truy vấn Microsoft SQL Server qua JDBC)
               │
               ▼
[ Model (Entity, Enum, Criteria, Page) ]
```

* **Tách biệt lưu trữ bằng Dependency Injection:** Lớp `app.Main` khởi tạo bộ `Repository` tương ứng với chế độ người dùng chọn lúc khởi động rồi truyền vào constructor của các lớp `Service`. Toàn bộ tầng nghiệp vụ và giao diện chạy chung một bộ mã nguồn mà không phụ thuộc vào công nghệ lưu trữ bên dưới.
* **Giao dịch nguyên tử (ACID Transaction):** Lập hóa đơn (`createInvoice`), hủy hóa đơn (`cancelInvoice`) và nhập kho theo lô (`addStock`) trên SQL Server đều tắt `autoCommit` để gom các thao tác vào một Transaction duy nhất (`commit` khi hoàn tất toàn bộ, `rollback` ngay khi gặp lỗi).
* **Bảo toàn doanh thu lịch sử & Chống âm kho:** Đơn giá tại thời điểm bán được lưu cứng vào cột `unit_price` của bảng `invoice_details` để không bị ảnh hưởng khi menu thay đổi giá sau này. Khi trừ kho trên SQL Server, câu lệnh cập nhật kiểm tra điều kiện `stock >= ?` trực tiếp tại database nhằm ngăn chặn tranh chấp đồng thời.
* **Phân trang & Lọc động tại tầng dữ liệu:** Tìm kiếm sản phẩm và hóa đơn sử dụng lớp `SqlFilter` để ghép điều kiện `WHERE` an toàn với `PreparedStatement` kết hợp mệnh đề `OFFSET ... FETCH NEXT` trên SQL Server.
* **Phục hồi lỗi tệp & Di trú lũy đẳng:** `FileRepository` tự động đổi tên tệp `.dat` sang `.bak` nếu phát hiện tệp hỏng (`IOException` / `ClassNotFoundException`) để tránh treo ứng dụng. `MigrationService` nạp dữ liệu theo thứ tự bảng cha trước (`categories` → `staff` → `products` → `invoices` & `invoice_details`) và kiểm tra `existsById` để không gây trùng lặp khi chạy lại.

---

## 3. Danh Sách Chức Năng & Quy Tắc Nghiệp Vụ

### Các nhóm chức năng (`FR-01` – `FR-14`)
1. **Quản lý Danh mục & Sản phẩm (`FR-01`, `FR-02`, `FR-07`):** Thêm, sửa, xóa, bật/tắt trạng thái bán (`SELLING` / `STOPPED`), tìm kiếm kết hợp lọc danh mục/khoảng giá, phân trang và nhập kho theo lô qua JDBC Batch.
2. **Quản lý Nhân viên & Ca làm việc (`FR-03`, `FR-04`):** Thêm, sửa, xóa nhân viên (`MANAGER`, `CASHIER`), phân công và đổi ca làm việc (`MORNING`, `AFTERNOON`, `EVENING`).
3. **Bán hàng & Hủy hóa đơn (`FR-05`, `FR-06`):** Tạo giỏ hàng nhiều món, tự động cộng dồn món trùng mã, áp dụng chiết khấu (`0% – 50%`), chọn phương thức thanh toán (`CASH`, `TRANSFER`, `CARD`), xem chi tiết hóa đơn kèm tên đầy đủ nhân viên và hủy đơn hoàn kho (`CANCELLED`).
4. **Tra cứu & Phân trang Hóa đơn (`FR-08`, `FR-09`):** Lọc hóa đơn theo mã đơn, mã nhân viên, trạng thái, khoảng ngày và phân trang danh sách.
5. **Thống kê & Xuất Báo cáo HTML (`FR-10`, `FR-11`):** Tổng hợp 7 chỉ số (doanh thu theo ngày, top sản phẩm bán chạy, doanh thu theo nhân viên, tỷ trọng phương thức thanh toán, khung giờ cao điểm, doanh thu theo danh mục, cảnh báo tồn kho thấp `< 10`), tự động loại trừ đơn `CANCELLED` và xuất tệp báo cáo `.html` vào thư mục `reports/`.
6. **Đa chế độ lưu trữ & Di trú dữ liệu (`FR-12`, `FR-13`, `FR-14`):** Chuyển đổi linh hoạt giữa RAM, File `.dat` và SQL Server; di trú dữ liệu từ File lên SQL Server.

### Ràng buộc nghiệp vụ cốt lõi (`BR-01` – `BR-08`)
* **Định dạng dữ liệu:** Mã danh mục `DMxx`, sản phẩm `SPxx`, nhân viên `NVxx`; số điện thoại đủ 10 chữ số bắt đầu bằng `0`; giá bán `> 0`, tồn kho `>= 0`, chiết khấu từ `0%` đến `50%`.
* **Toàn vẹn tham chiếu:** Chặn xóa danh mục đang còn sản phẩm; chặn xóa sản phẩm đã từng xuất hiện trong hóa đơn; chặn xóa nhân viên đã từng lập hóa đơn.
* **Toàn vẹn giao dịch:** Chặn hủy lại hóa đơn đã ở trạng thái `CANCELLED` (tránh cộng hoàn kho 2 lần); hủy toàn bộ lô nhập kho nếu có bất kỳ mã sản phẩm nào không tồn tại.

---

## 4. Thiết Kế Cơ Sở Dữ Liệu (`cafe_pos`)

CSDL SQL Server gồm **5 bảng quan hệ** khởi tạo trong `sql/01_schema.sql`:

| Tên bảng | Khóa chính (`PK`) | Khóa ngoại (`FK`) | Mô tả & Ràng buộc chính |
| :--- | :--- | :--- | :--- |
| `categories` | `id` (`VARCHAR(10)`) | — | Danh mục đồ uống/bánh (`name` `NVARCHAR`, `NOT NULL`) |
| `staff` | `id` (`VARCHAR(10)`) | — | Nhân viên (`full_name`, `phone` 10 số, `role`, `shift`) |
| `products` | `id` (`VARCHAR(10)`) | `category_id` → `categories(id)` | Sản phẩm (`name`, `price > 0`, `stock >= 0`, `status`) |
| `invoices` | `id` (`VARCHAR(20)`) | `staff_id` → `staff(id)` | Hóa đơn (`created_at`, `discount_percent` 0–50, `total_amount`, `payment_method`, `status`) |
| `invoice_details` | `id` (`INT IDENTITY`) | `invoice_id` → `invoices(id)`<br>`product_id` → `products(id)` | Chi tiết từng dòng món (`quantity > 0`, `unit_price` chốt tại thời điểm bán) |

---

## 5. Cấu Trúc Thư Mục Dự Án

```text
coffee-shop-management-system/
├── docs/                       # Tài liệu đặc tả yêu cầu (01-dac-ta.md) & thiết kế hệ thống
├── lib/                        # Thư viện JDBC Driver cho SQL Server (mssql-jdbc-*.jar)
├── sql/
│   ├── 01_schema.sql           # Script tạo CSDL cafe_pos, 5 bảng & ràng buộc PK/FK/CHECK
│   └── 02_sample_data.sql      # Script nạp dữ liệu mẫu chuẩn khớp với SampleData.java
├── src/
│   ├── annotation/             # Annotation @Author & lớp AuthorInspector (Reflection)
│   ├── app/                    # Điểm khởi chạy chính (Main.java)
│   ├── exception/              # Ngoại lệ nghiệp vụ & dữ liệu (BusinessException, NotFoundException...)
│   ├── model/                  # Thực thể (Category, Product, Staff, Invoice, InvoiceDetail), Criteria & Page
│   ├── repository/
│   │   ├── memory/             # Triển khai lưu trữ trên RAM (InMemory*Repository)
│   │   ├── file/               # Triển khai lưu trữ tệp nhị phân (File*Repository)
│   │   └── jdbc/               # Triển khai SQL Server (DBConnect, SqlFilter, Jdbc*Repository)
│   ├── service/                # Xử lý nghiệp vụ (Catalog, Staff, Sales, Report, Migration, SampleData)
│   ├── test/                   # Bộ kiểm thử tự động 22 ca (SystemTestRunner.java)
│   └── ui/                     # Giao diện dòng lệnh (ConsoleUI, *Menu, Input)
├── db.properties.example       # Tệp cấu hình mẫu kết nối SQL Server
└── README.md                   # Tài liệu hướng dẫn tổng quan dự án
```

---

## 6. Dữ Liệu Mẫu Mặc Định (`SampleData`)

Hệ thống khởi tạo sẵn bộ dữ liệu đồng nhất giữa RAM, File `.dat` và SQL Server để phục vụ demo và kiểm thử:

* **4 Danh mục (`DM01`–`DM04`):** Cà phê, Trà, Sinh tố và nước ép, Bánh ngọt.
* **5 Nhân viên (`NV01`–`NV05`):** Nguyễn Lương Hoàng Nam (`MANAGER`), Nguyễn Thanh Bình, Linh Quang Thiện, Nguyễn Văn Tuấn, Nguyễn Trung Tín (`CASHIER`).
* **15 Sản phẩm (`SP01`–`SP15`):** Gồm 12 món đang bán (`SELLING`, trong đó có 3 món tồn kho thấp `< 10` để kiểm thử cảnh báo kho: `SP03`, `SP06`, `SP10`) và 3 món ngừng bán (`STOPPED`: `SP04`, `SP08`, `SP15`).
* **30 Hóa đơn lịch sử:** Phân bổ trên nhiều ngày, nhiều nhân viên và bao gồm cả đơn đã thanh toán (`PAID`) lẫn đơn đã hủy (`CANCELLED`).

---

## 7. Hướng Dẫn Cài Đặt, Chạy & Kiểm Thử

### Yêu cầu môi trường
* **JDK 17** trở lên.
* **Microsoft SQL Server** (tùy chọn cho chế độ 3 - JDBC) cùng driver `mssql-jdbc-*.jar` đặt sẵn trong thư mục `lib/`.

### Bước 1: Cấu hình SQL Server (Nếu chạy chế độ JDBC)
1. Mở SQL Server Management Studio (SSMS), chạy lần lượt `sql/01_schema.sql` và `sql/02_sample_data.sql`.
2. Sao chép tệp `db.properties.example` thành `db.properties` tại thư mục gốc dự án và cập nhật thông tin kết nối:
   ```properties
   db.url=jdbc:sqlserver://localhost:1433;databaseName=cafe_pos;encrypt=true;trustServerCertificate=true
   db.user=sa
   db.password=YourPasswordHere
   ```

### Bước 2: Biên dịch và khởi chạy ứng dụng

**Trên Windows (PowerShell):**
```powershell
Remove-Item -Recurse -Force bin -ErrorAction SilentlyContinue
mkdir bin
$files = (Get-ChildItem -Path src -Recurse -Filter *.java).FullName
javac -encoding UTF-8 -d bin -cp "lib/*" $files
java -cp "bin;lib/*" app.Main
```

**Trên Windows (Command Prompt):**
```cmd
mkdir bin
dir /s /B src\*.java > sources.txt
javac -encoding UTF-8 -d bin -cp "lib/*" @sources.txt
del sources.txt
java -cp "bin;lib/*" app.Main
```

**Trên macOS / Linux:**
```bash
mkdir -p bin
find src -name "*.java" > sources.txt
javac -encoding UTF-8 -d bin -cp "lib/*" @sources.txt
rm sources.txt
java -cp "bin:lib/*" app.Main
```

### Bước 3: Chạy bộ kiểm thử tự động & Kiểm tra `@Author`
Chạy lệnh sau để thực thi toàn bộ **22 ca kiểm thử tự động** (bao phủ đầy đủ Mốc 1 & Mốc 2) và in bảng thống kê đóng góp bằng Reflection:

```powershell
java -cp "bin;lib/*" app.Main --test
```
*(Thay dấu `;` bằng `:` nếu chạy trên macOS/Linux).*

---

## 8. Quy Ước Git & Đóng Gói Nộp Bài

* **Nhánh làm việc:** Mỗi thành viên phát triển trên nhánh riêng (`feat/sales`, `feat/catalog`, `feat/staff-ui`, `feat/report`, `feat/db-core`) trước khi gộp về `main`.
* **Thông điệp Commit:** Tuân thủ chuẩn **Conventional Commits** (`feat:`, `fix:`, `refactor:`, `docs:`, `chore:`).
* **Bảo mật cấu hình:** Tệp `db.properties` chứa mật khẩu kết nối cá nhân được loại trừ khỏi Git và gói nộp bài; người dùng mới cấu hình dựa trên `db.properties.example`.