# Hệ Thống Quản Lý Quán Cà Phê & Bán Hàng Tại Quầy (Coffee Shop POS)

Ứng dụng quản lý bán hàng tại quầy (POS) viết bằng **Java thuần (Core Java & JDBC)**, hỗ trợ vận hành đồng thời trên **3 chế độ lưu trữ**: Bộ nhớ RAM (`InMemory`), Tệp nhị phân (`File .dat`) và Cơ sở dữ liệu **Microsoft SQL Server (`JDBC`)**, kèm công cụ di trú dữ liệu từ File sang SQL Server.

---

## 1. Thành Viên Nhóm Phát Triển (5 Thành Viên)

| STT | Họ và Tên | Mã NV Mẫu | Vai Trò & Phân Công Chính |
| :-: | :--- | :---: | :--- |
| 1 | **Nguyễn Lương Hoàng Nam** | `NV01` | **Leader** — Kiến trúc hệ thống, tầng `Service` (Bán hàng, Hủy đơn, Thống kê), `SampleData` & Bộ kiểm thử tự động (`SystemTestRunner`) |
| 2 | **Nguyễn Thanh Bình** | `NV02` | Thiết kế `Model`, kiểm tra ràng buộc dữ liệu đầu vào (`Validation`) & xử lý ngoại lệ (`Exception`) |
| 3 | **Linh Quang Thiện** | `NV03` | Giao diện dòng lệnh (`UI / Console`), luồng thao tác thu ngân & quản lý menu |
| 4 | **Nguyễn Văn Tuấn** | `NV04` | Tầng lưu trữ tệp nhị phân (`FileRepository`), tuần tự hóa dữ liệu & cơ chế sao lưu phục hồi (`.bak`) |
| 5 | **Nguyễn Trung Tín** | `NV05` | Thiết kế CSDL SQL Server (`sql/`), tầng `JdbcRepository`, phân trang SQL & công cụ di trú (`MigrationService`) |

---

## 2. Chức Năng Cốt Lõi

* **Quản lý Danh mục & Sản phẩm (`FR-01`, `FR-02`, `FR-07`):** Thêm, sửa, xóa (chặn xóa nếu còn sản phẩm hoặc đã phát sinh hóa đơn), bật/tắt trạng thái kinh doanh (`SELLING` / `STOPPED`) và nhập kho theo lô có hỗ trợ rollback toàn lô khi gặp mã lỗi.
* **Quản lý Nhân viên (`FR-03`):** Quản lý thông tin thu ngân/quản lý (`MANAGER`, `CASHIER`), ràng buộc định dạng mã `NVxx` và số điện thoại 10 chữ số.
* **Bán hàng & Hủy hóa đơn (`FR-05`, `FR-06`):** Tạo giỏ hàng nhiều món, tự động cộng dồn món trùng, áp dụng chiết khấu (`0% – 50%`), trừ tồn kho nguyên tử (atomic transaction) và hoàn kho khi hủy đơn (`CANCELLED`).
* **Tìm kiếm, Sắp xếp & Phân trang (`FR-08`, `FR-09`):** Tra cứu sản phẩm và hóa đơn theo nhiều tiêu chí kết hợp phân trang.
* **Thống kê Doanh thu & Xuất Báo cáo (`FR-10`, `FR-11`):** 7 chỉ số phân tích doanh thu (theo ngày, top sản phẩm, theo nhân viên, phương thức thanh toán, giờ cao điểm, danh mục, cảnh báo tồn kho thấp `< 10`), tự động loại trừ hóa đơn đã hủy và xuất báo cáo **HTML chuẩn UTF-8**.
* **Đa chế độ lưu trữ & Di trú dữ liệu (`FR-12`, `FR-13`, `FR-14`):** Chuyển đổi linh hoạt giữa RAM, File `.dat` (tự động sao lưu sang `.bak` nếu tệp hỏng) và SQL Server; hỗ trợ di trú dữ liệu từ File sang SQL Server an toàn, không trùng lặp bản ghi.

---

## 3. Cấu Trúc Thư Mục Dự Án

```text
coffee-shop-management-system/
├── docs/                       # Tài liệu đặc tả yêu cầu (SRS), kiến trúc & phân công
├── lib/                        # Thư viện driver SQL Server (mssql-jdbc-*.jar)
├── sql/
│   ├── 01_schema.sql           # Script khởi tạo CSDL cafe_pos, bảng & khóa ngoại
│   └── 02_sample_data.sql      # Script nạp dữ liệu mẫu chuẩn cho SQL Server
├── src/
│   ├── app/                    # Điểm khởi chạy chính (Main.java)
│   ├── exception/              # Hệ thống ngoại lệ nghiệp vụ & truy cập dữ liệu
│   ├── model/                  # Thực thể nghiệp vụ, Enum, Criteria & Page
│   ├── repository/
│   │   ├── memory/             # Lưu trữ trên RAM (InMemory)
│   │   ├── file/               # Lưu trữ tệp nhị phân (*.dat)
│   │   └── jdbc/               # Lưu trữ SQL Server qua JDBC
│   ├── service/                # Xử lý nghiệp vụ (Catalog, Staff, Sales, Report, Migration, SampleData)
│   ├── test/                   # Bộ kiểm thử tự động (SystemTestRunner.java)
│   └── ui/                     # Giao diện tương tác Console
├── db.properties.example       # Tệp cấu hình mẫu kết nối SQL Server
└── README.md                   # Tài liệu hướng dẫn tổng quan dự án
```

---

## 4. Dữ Liệu Mẫu Mặc Định (`SampleData`)

Khi khởi tạo lần đầu, hệ thống cung cấp sẵn bộ dữ liệu mẫu đồng nhất giữa bộ nhớ RAM, tệp `.dat` và SQL Server:

* **4 Danh mục:** `DM01` (Cà phê), `DM02` (Trà), `DM03` (Sinh tố và nước ép), `DM04` (Bánh ngọt).
* **5 Nhân viên:** `NV01` (Nguyễn Lương Hoàng Nam – Quản lý), `NV02` (Nguyễn Thanh Bình – Thu ngân), `NV03` (Linh Quang Thiện – Thu ngân), `NV04` (Nguyễn Văn Tuấn – Thu ngân), `NV05` (Nguyễn Trung Tín – Thu ngân).
* **15 Sản phẩm (`SP01`–`SP15`):** Gồm 12 món đang bán (`SELLING`, trong đó có 3 món tồn kho thấp `< 10` là `SP03` Bạc xỉu, `SP06` Trà vải, `SP10` Sinh tố bơ) và 3 món ngừng bán (`STOPPED` là `SP04` Cappuccino, `SP08` Trà xanh, `SP15` Bánh flan).
* **30 Hóa đơn lịch sử:** Phân bổ trên nhiều ngày, nhiều nhân viên và bao gồm cả đơn `PAID` lẫn `CANCELLED` để kiểm thử tìm kiếm, phân trang và thống kê doanh thu.

---

## 5. Hướng Dẫn Cài Đặt & Chạy Chương Trình

### Yêu cầu môi trường
* **JDK 17** trở lên.
* **Microsoft SQL Server** (nếu chạy chế độ 3 - JDBC) và tệp driver `mssql-jdbc-*.jar` đặt trong thư mục `lib/`.

### Bước 1: Thiết lập SQL Server (Tùy chọn cho chế độ JDBC)
1. Mở SQL Server Management Studio (SSMS), chạy lần lượt `sql/01_schema.sql` và `sql/02_sample_data.sql`.
2. Sao chép tệp `db.properties.example` thành `db.properties` tại thư mục gốc dự án và điền thông tin kết nối của bạn:
   ```properties
   db.url=jdbc:sqlserver://localhost:1433;databaseName=cafe_pos;encrypt=true;trustServerCertificate=true
   db.user=sa
   db.password=YourPasswordHere
   ```

### Bước 2: Biên dịch và chạy ứng dụng (Terminal / Command Prompt)

**Trên Windows:**
```cmd
mkdir bin
dir /s /B src\*.java > sources.txt
javac -encoding UTF-8 -d bin -cp "lib/*" @sources.txt
java -cp "bin;lib/*" app.Main
```

**Trên macOS / Linux:**
```bash
mkdir -p bin
find src -name "*.java" > sources.txt
javac -encoding UTF-8 -d bin -cp "lib/*" @sources.txt
java -cp "bin:lib/*" app.Main
```

### Bước 3: Chạy bộ kiểm thử tự động (`SystemTestRunner`)
Để xác minh toàn bộ các ca kiểm thử nghiệp vụ, lưu trữ File và tích hợp JDBC:

```cmd
java -cp "bin;lib/*" test.SystemTestRunner
```
*(Thay dấu `;` bằng `:` nếu chạy trên macOS/Linux).*