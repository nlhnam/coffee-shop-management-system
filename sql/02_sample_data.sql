/* ============================================================
   02_sample_data.sql - Du lieu mau cafe_pos
   Nguoi viet: Tin (feat/db-core)
   Da dong bo 100% voi SampleData.java
   (ma, ten, sdt, chuc vu, gia, ton kho, trang thai)
   ============================================================ */
USE cafe_pos;
GO

/* ---------- 4 danh muc ---------- */
INSERT INTO categories (id, name) VALUES
('DM01', N'Cà phê'),
('DM02', N'Trà'),
('DM03', N'Sinh tố và nước ép'),
('DM04', N'Bánh ngọt');
GO

/* ---------- 5 nhan vien ---------- */
INSERT INTO staff (id, name, phone, role) VALUES
('NV01', N'Nguyễn Lương Hoàng Nam', '0901234567', 'MANAGER'),
('NV02', N'Nguyễn Thanh Bình',      '0912345678', 'CASHIER'),
('NV03', N'Linh Quang Thiện',       '0923456789', 'CASHIER'),
('NV04', N'Nguyễn Văn Tuấn',        '0934567890', 'CASHIER'),
('NV05', N'Nguyễn Trung Tín',       '0934567891', 'CASHIER');
GO

/* ---------- 15 san pham ---------- */
INSERT INTO products (id, name, price, stock, status, category_id) VALUES
('SP01', N'Cà phê đen',        25000, 50, 'SELLING', 'DM01'),
('SP02', N'Cà phê sữa',        29000, 40, 'SELLING', 'DM01'),
('SP03', N'Bạc xỉu',           32000,  6, 'SELLING', 'DM01'),
('SP04', N'Cappuccino',        45000, 30, 'STOPPED', 'DM01'),
('SP05', N'Trà đào',           38000, 45, 'SELLING', 'DM02'),
('SP06', N'Trà vải',           38000,  8, 'SELLING', 'DM02'),
('SP07', N'Trà sữa trân châu', 42000, 60, 'SELLING', 'DM02'),
('SP08', N'Trà xanh',          30000, 20, 'STOPPED', 'DM02'),
('SP09', N'Sinh tố xoài',      48000, 25, 'SELLING', 'DM03'),
('SP10', N'Sinh tố bơ',        55000,  4, 'SELLING', 'DM03'),
('SP11', N'Sinh tố dâu',       50000, 22, 'SELLING', 'DM03'),
('SP12', N'Nước cam',          35000, 35, 'SELLING', 'DM03'),
('SP13', N'Bánh tiramisu',     55000, 15, 'SELLING', 'DM04'),
('SP14', N'Bánh croissant',    28000, 18, 'SELLING', 'DM04'),
('SP15', N'Bánh flan',         15000, 12, 'STOPPED', 'DM04');
GO

/* Kiem tra nhanh */
SELECT COUNT(*) AS so_danh_muc FROM categories;      -- 4
SELECT COUNT(*) AS so_nhan_vien FROM staff;          -- 5
SELECT COUNT(*) AS so_san_pham FROM products;        -- 15
GO