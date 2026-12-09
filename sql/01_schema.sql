/* ============================================================
   01_schema.sql - Khoi tao CSDL cafe_pos (SQL Server)
   Nguoi viet: Tin (feat/db-core)
   Chay trong SSMS. Script co the chay lai nhieu lan (xoa DB cu).
   ============================================================ */
USE master;
GO

IF DB_ID(N'cafe_pos') IS NOT NULL
BEGIN
    ALTER DATABASE cafe_pos SET SINGLE_USER WITH ROLLBACK IMMEDIATE;
    DROP DATABASE cafe_pos;
END
GO

CREATE DATABASE cafe_pos COLLATE Vietnamese_100_CI_AS;
GO

USE cafe_pos;
GO

/* ---------- 1. categories ---------- */
CREATE TABLE categories (
    id   VARCHAR(10)   NOT NULL,
    name NVARCHAR(100) NOT NULL,
    CONSTRAINT PK_categories PRIMARY KEY (id)
);
GO

/* ---------- 2. staff ---------- */
CREATE TABLE staff (
    id    VARCHAR(10)   NOT NULL,
    name  NVARCHAR(100) NOT NULL,
    phone VARCHAR(10)   NOT NULL,
    role  VARCHAR(20)   NOT NULL,
    CONSTRAINT PK_staff PRIMARY KEY (id),
    CONSTRAINT CK_staff_phone CHECK (phone LIKE '0[0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9][0-9]'),
    CONSTRAINT CK_staff_role CHECK (role IN ('MANAGER', 'CASHIER'))
);
GO

/* ---------- 3. products ---------- */
CREATE TABLE products (
    id          VARCHAR(10)   NOT NULL,
    name        NVARCHAR(150) NOT NULL,
    price       DECIMAL(18,0) NOT NULL,
    stock       INT           NOT NULL,
    status      VARCHAR(20)   NOT NULL,
    category_id VARCHAR(10)   NOT NULL,
    CONSTRAINT PK_products PRIMARY KEY (id),
    CONSTRAINT FK_products_category FOREIGN KEY (category_id) REFERENCES categories(id),
    CONSTRAINT CK_products_price  CHECK (price > 0),
    CONSTRAINT CK_products_stock  CHECK (stock >= 0),
    CONSTRAINT CK_products_status CHECK (status IN ('SELLING', 'STOPPED'))
);
GO

/* ---------- 4. invoices ---------- */
CREATE TABLE invoices (
    id               VARCHAR(20)  NOT NULL,
    invoice_date     DATETIME2    NOT NULL DEFAULT SYSDATETIME(),
    staff_id         VARCHAR(10)  NOT NULL,
    payment_method   VARCHAR(20)  NOT NULL,
    discount_percent INT          NOT NULL DEFAULT 0,
    status           VARCHAR(20)  NOT NULL DEFAULT 'PAID',
    CONSTRAINT PK_invoices PRIMARY KEY (id),
    CONSTRAINT FK_invoices_staff FOREIGN KEY (staff_id) REFERENCES staff(id),
    CONSTRAINT CK_invoices_payment  CHECK (payment_method IN ('CASH', 'CARD', 'E_WALLET')),
    CONSTRAINT CK_invoices_discount CHECK (discount_percent BETWEEN 0 AND 50),
    CONSTRAINT CK_invoices_status   CHECK (status IN ('PAID', 'CANCELLED'))
);
GO

/* ---------- 5. invoice_details ---------- */
CREATE TABLE invoice_details (
    invoice_id VARCHAR(20)   NOT NULL,
    product_id VARCHAR(10)   NOT NULL,
    quantity   INT           NOT NULL,
    unit_price DECIMAL(18,0) NOT NULL,
    CONSTRAINT PK_invoice_details PRIMARY KEY (invoice_id, product_id),
    CONSTRAINT FK_details_invoice FOREIGN KEY (invoice_id) REFERENCES invoices(id),
    CONSTRAINT FK_details_product FOREIGN KEY (product_id) REFERENCES products(id),
    CONSTRAINT CK_details_quantity CHECK (quantity >= 1),
    CONSTRAINT CK_details_price    CHECK (unit_price > 0)
);
GO

/* Index ho tro tim kiem / loc hoa don (FR-08, FR-09) */
CREATE INDEX IX_products_category ON products(category_id);
CREATE INDEX IX_invoices_date     ON invoices(invoice_date);
CREATE INDEX IX_invoices_staff    ON invoices(staff_id);
GO