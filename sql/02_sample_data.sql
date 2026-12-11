/* ============================================================
   02_sample_data.sql - Du lieu mau cafe_pos
   Nguoi viet: Tin (feat/db-core)
   !!! BAT BUOC: doi chieu tung dong voi SampleData.java
       (ma, ten, gia, ton kho, trang thai) truoc khi push !!!
   ============================================================ */
USE cafe_pos;
GO

/* ---------- 4 danh muc ---------- */
INSERT INTO categories (id, name) VALUES
('DM01', N'Cà phê'),
('DM02', N'Trà'),
('DM03', N'Sinh tố & Nước ép'),
('DM04', N'Bánh ngọt');
GO

/* ---------- 4 nhan vien ---------- */
INSERT INTO staff (id, name, phone, role) VALUES
('NV01', N'Nguyễn Lương Hoàng Nam',  '0901234501', 'MANAGER'),
('NV02', N'Nguyễn Thanh Bình', '0901234502', 'CASHIER'),
('NV03', N'Nguyễn Văn Tuấn',     '0901234503', 'CASHIER'),
('NV04', N'Linh Quang Thiện', '0901234504', 'CASHIER'),
('NV05', N'Nguyễn Trung Tín', '0901234505', 'CASHIER');
GO

/* ---------- 15 san pham ---------- */
INSERT INTO products (id, name, price, stock, status, category_id) VALUES
('SP01', N'Cà phê đen',        20000, 100, 'SELLING', 'DM01'),
('SP02', N'Cà phê sữa',        25000, 100, 'SELLING', 'DM01'),
('SP03', N'Bạc xỉu',           28000,  80, 'SELLING', 'DM01'),
('SP04', N'Cappuccino',        40000,  60, 'SELLING', 'DM01'),
('SP05', N'Trà đào',           35000,  70, 'SELLING', 'DM02'),
('SP06', N'Trà vải',           35000,  70, 'SELLING', 'DM02'),
('SP07', N'Trà sữa trân châu', 38000,  90, 'SELLING', 'DM02'),
('SP08', N'Trà chanh',         22000,  50, 'SELLING', 'DM02'),
('SP09', N'Sinh tố bơ',        45000,  40, 'SELLING', 'DM03'),
('SP10', N'Sinh tố xoài',      42000,  40, 'SELLING', 'DM03'),
('SP11', N'Nước ép cam',       38000,  50, 'SELLING', 'DM03'),
('SP12', N'Nước ép dưa hấu',   32000,   5, 'SELLING', 'DM03'),
('SP13', N'Bánh tiramisu',     45000,  20, 'SELLING', 'DM04'),
('SP14', N'Bánh croissant',    30000,  25, 'SELLING', 'DM04'),
('SP15', N'Bánh cheesecake',   48000,   0, 'STOPPED', 'DM04');
GO

/* Kiem tra nhanh */
SELECT COUNT(*) AS so_danh_muc FROM categories;      -- 4
SELECT COUNT(*) AS so_nhan_vien FROM staff;          -- 4
SELECT COUNT(*) AS so_san_pham FROM products;        -- 15
GO