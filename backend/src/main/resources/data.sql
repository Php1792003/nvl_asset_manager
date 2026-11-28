-- backend/src/main/resources/data.sql
-- =====================================================================================
-- School Asset Manager - demo seed data (SQL Server)
-- Runs only once: every statement is guarded by the marker row 'DATA_SEED_V1' in
-- code_sequences, which is inserted by the LAST statement of this script.
-- All dates are relative to "today" in Asia/Ho_Chi_Minh so overdue loans stay overdue
-- whenever the demo database is created.
--
-- Demo accounts (password for all: Demo@123):
--   admin   / Demo@123  (ADMIN   - Ban giám hiệu)
--   manager / Demo@123  (MANAGER - Quản lý thiết bị)
--   teacher / Demo@123  (TEACHER - Giáo viên)
--   gv.toan, gv.ly, gv.hoa, gv.tin, gv.van, gv.anh / Demo@123 (TEACHER)
-- =====================================================================================

-- ---------------------------------------------------------------- departments
IF NOT EXISTS (SELECT 1 FROM dbo.code_sequences WHERE seq_name = 'DATA_SEED_V1')
INSERT INTO dbo.departments (name, code, description) VALUES
 (N'Ban Giám hiệu',          'BGH',    N'Hiệu trưởng và các Phó hiệu trưởng'),
 (N'Tổ Thiết bị - Thư viện', 'TBTV',   N'Quản lý thiết bị, đồ dùng dạy học và thư viện'),
 (N'Tổ Toán',                'TOAN',   NULL),
 (N'Tổ Vật lý - Công nghệ',  'LY',     NULL),
 (N'Tổ Hóa - Sinh',          'HOA',    NULL),
 (N'Tổ Tin học',             'TIN',    NULL),
 (N'Tổ Ngữ văn',             'NGUVAN', NULL),
 (N'Tổ Ngoại ngữ',           'ANH',    NULL),
 (N'Văn phòng',              'VP',     N'Hành chính - Kế toán');

-- ---------------------------------------------------------------- locations
IF NOT EXISTS (SELECT 1 FROM dbo.code_sequences WHERE seq_name = 'DATA_SEED_V1')
INSERT INTO dbo.locations (name, building, floor, description) VALUES
 (N'Kho thiết bị',             N'Nhà A', 1, N'Kho trung tâm, nơi cấp phát và thu hồi thiết bị'),
 (N'Phòng Tin học 1',          N'Nhà B', 2, N'40 máy tính'),
 (N'Phòng Tin học 2',          N'Nhà B', 2, N'40 máy tính'),
 (N'Phòng thí nghiệm Vật lý',  N'Nhà C', 1, NULL),
 (N'Phòng thí nghiệm Hóa học', N'Nhà C', 2, NULL),
 (N'Hội trường',               N'Nhà A', 1, N'Sức chứa 300 chỗ'),
 (N'Phòng học A101',           N'Nhà A', 1, NULL),
 (N'Phòng học A201',           N'Nhà A', 2, NULL),
 (N'Thư viện',                 N'Nhà B', 1, NULL),
 (N'Phòng Hội đồng',           N'Nhà A', 2, NULL);

-- ---------------------------------------------------------------- categories
IF NOT EXISTS (SELECT 1 FROM dbo.code_sequences WHERE seq_name = 'DATA_SEED_V1')
INSERT INTO dbo.categories (name, default_lifespan_years, default_loan_days, is_loanable, estimated_replacement_cost, description) VALUES
 (N'Máy chiếu',            6, 7,  1, 10500000, N'Máy chiếu đa năng phục vụ giảng dạy'),
 (N'Laptop',               5, 14, 1, 17000000, N'Máy tính xách tay cho giáo viên'),
 (N'Loa',                  5, 7,  1, 8000000,  N'Loa kéo, loa di động, loa trợ giảng'),
 (N'Micro không dây',      4, 3,  1, 6000000,  NULL),
 (N'Máy ảnh',              6, 7,  1, 18000000, NULL),
 (N'Thiết bị thí nghiệm',  8, 7,  1, 8000000,  N'Bộ thí nghiệm, kính hiển vi, cân điện tử'),
 (N'Bàn ghế',              10, 7, 0, 3000000,  N'Không cho mượn'),
 (N'Máy tính để bàn',      6, 7,  0, 14000000, N'Lắp cố định tại phòng máy'),
 (N'Máy in',               5, 7,  0, 7000000,  NULL),
 (N'Tivi thông minh',      7, 7,  0, 16000000, N'Lắp cố định tại phòng học');

-- ---------------------------------------------------------------- users (password: Demo@123)
IF NOT EXISTS (SELECT 1 FROM dbo.code_sequences WHERE seq_name = 'DATA_SEED_V1')
INSERT INTO dbo.users (username, password_hash, full_name, email, phone, department_id, role, enabled)
SELECT v.username, '$2a$10$nhaEHOPf.rw.tFpw4o0yo.F3ikhObASO5TaYsCZ1HojGh/xoq3njG', v.full_name, v.email, v.phone, d.id, v.role, 1
FROM (VALUES
 ('admin',   N'Nguyễn Văn An',     'admin@school.edu.vn',   '0901000001', 'BGH',    'ADMIN'),
 ('manager', N'Trần Thị Bình',     'manager@school.edu.vn', '0901000002', 'TBTV',   'MANAGER'),
 ('teacher', N'Lê Văn Cường',      'teacher@school.edu.vn', '0901000003', 'TOAN',   'TEACHER'),
 ('gv.toan', N'Ngô Thanh Hải',     'hai.nt@school.edu.vn',  '0901000004', 'TOAN',   'TEACHER'),
 ('gv.ly',   N'Phạm Thị Dung',     'dung.pt@school.edu.vn', '0901000005', 'LY',     'TEACHER'),
 ('gv.hoa',  N'Hoàng Văn Em',      'em.hv@school.edu.vn',   '0901000006', 'HOA',    'TEACHER'),
 ('gv.tin',  N'Võ Thị Hoa',        'hoa.vt@school.edu.vn',  '0901000007', 'TIN',    'TEACHER'),
 ('gv.van',  N'Đặng Thị Lan',      'lan.dt@school.edu.vn',  '0901000008', 'NGUVAN', 'TEACHER'),
 ('gv.anh',  N'Bùi Minh Khoa',     'khoa.bm@school.edu.vn', '0901000009', 'ANH',    'TEACHER')
) AS v(username, full_name, email, phone, dept_code, role)
LEFT JOIN dbo.departments d ON d.code = v.dept_code;

-- ---------------------------------------------------------------- assets (40 items)
IF NOT EXISTS (SELECT 1 FROM dbo.code_sequences WHERE seq_name = 'DATA_SEED_V1')
INSERT INTO dbo.assets (asset_code, name, category_id, location_id, brand, model, serial_number, purchase_date, purchase_price,
                        funding_source, warranty_until, qr_token, status, condition_level, note, deleted, version, created_at, updated_at)
SELECT v.asset_code, v.name, c.id, l.id, v.brand, v.model, v.serial_number,
       DATEADD(MONTH, -v.age_months, t.today_vn), v.price, v.funding,
       DATEADD(MONTH, 24 - v.age_months, t.today_vn),
       LOWER(CONVERT(VARCHAR(36), NEWID())), v.status, v.cond, v.note, 0, 0,
       DATEADD(DAY, -200, t.now_vn), t.now_vn
FROM (VALUES
 ('TB-2026-00001', N'Máy chiếu Epson EB-X51 - A101',          N'Máy chiếu',           N'Phòng học A101',           N'Epson',      N'EB-X51',            'EPX51-24001',  30, 9800000,  N'Ngân sách nhà nước',      'AVAILABLE',   'GOOD',    NULL),
 ('TB-2026-00002', N'Máy chiếu Epson EB-E01',                 N'Máy chiếu',           N'Kho thiết bị',             N'Epson',      N'EB-E01',            'EPE01-23017',  40, 8500000,  N'Ngân sách nhà nước',      'AVAILABLE',   'FAIR',    NULL),
 ('TB-2026-00003', N'Laptop Dell Latitude 3420 #1',           N'Laptop',              N'Kho thiết bị',             N'Dell',       N'Latitude 3420',     'DL3420-0001',  28, 16500000, N'Ngân sách nhà nước',      'ON_LOAN',     'GOOD',    NULL),
 ('TB-2026-00004', N'Laptop Dell Latitude 3420 #2',           N'Laptop',              N'Kho thiết bị',             N'Dell',       N'Latitude 3420',     'DL3420-0002',  28, 16500000, N'Ngân sách nhà nước',      'ON_LOAN',     'GOOD',    NULL),
 ('TB-2026-00005', N'Laptop HP ProBook 440 G9',               N'Laptop',              N'Kho thiết bị',             N'HP',         N'ProBook 440 G9',    'HP440-1001',   14, 18900000, N'Xã hội hóa',              'ON_LOAN',     'GOOD',    NULL),
 ('TB-2026-00006', N'Máy chiếu Sony VPL-DX221',               N'Máy chiếu',           N'Kho thiết bị',             N'Sony',       N'VPL-DX221',         'SNDX-0451',    55, 11000000, N'Ngân sách nhà nước',      'ON_LOAN',     'FAIR',    NULL),
 ('TB-2026-00007', N'Máy chiếu ViewSonic PA503S - A201',      N'Máy chiếu',           N'Phòng học A201',           N'ViewSonic',  N'PA503S',            'VSPA-7781',    70, 7900000,  N'Ngân sách nhà nước',      'MAINTENANCE', 'POOR',    N'Tự tắt sau 15 phút, đang kiểm tra nguồn'),
 ('TB-2026-00008', N'Máy chiếu Panasonic PT-LB306',           N'Máy chiếu',           N'Kho thiết bị',             N'Panasonic',  N'PT-LB306',          'PNLB-3302',    20, 12500000, N'Ngân sách nhà nước',      'ON_LOAN',     'GOOD',    NULL),
 ('TB-2026-00009', N'Loa kéo JBL PartyBox 310',               N'Loa',                 N'Hội trường',               N'JBL',        N'PartyBox 310',      'JBL310-01',    18, 13500000, N'Xã hội hóa',              'AVAILABLE',   'GOOD',    NULL),
 ('TB-2026-00010', N'Loa di động Sony SRS-XB43',              N'Loa',                 N'Kho thiết bị',             N'Sony',       N'SRS-XB43',          'SNXB-4301',    36, 6200000,  N'Ngân sách nhà nước',      'ON_LOAN',     'FAIR',    NULL),
 ('TB-2026-00011', N'Loa hội trường Bose S1 Pro',             N'Loa',                 N'Hội trường',               N'Bose',       N'S1 Pro',            'BOSE-S1-02',   60, 15500000, N'Ngân sách nhà nước',      'BROKEN',      'DAMAGED', N'Hỏng board khuếch đại'),
 ('TB-2026-00012', N'Micro không dây Shure BLX24',            N'Micro không dây',     N'Kho thiết bị',             N'Shure',      N'BLX24',             'SHBLX-1101',   24, 7800000,  N'Ngân sách nhà nước',      'ON_LOAN',     'GOOD',    NULL),
 ('TB-2026-00013', N'Micro không dây Sennheiser XSW 1',       N'Micro không dây',     N'Hội trường',               N'Sennheiser', N'XSW 1-825',         'SNXSW-2201',   50, 8900000,  N'Ngân sách nhà nước',      'AVAILABLE',   'FAIR',    NULL),
 ('TB-2026-00014', N'Máy ảnh Canon EOS 200D II',              N'Máy ảnh',             N'Kho thiết bị',             N'Canon',      N'EOS 200D II',       'CN200D-551',   42, 17500000, N'Xã hội hóa',              'ON_LOAN',     'GOOD',    NULL),
 ('TB-2026-00015', N'Máy ảnh Sony Alpha A6400',               N'Máy ảnh',             N'Kho thiết bị',             N'Sony',       N'Alpha A6400',       'SNA64-0912',   16, 21000000, N'Xã hội hóa',              'AVAILABLE',   'GOOD',    NULL),
 ('TB-2026-00016', N'Bộ thí nghiệm Cơ học',                   N'Thiết bị thí nghiệm', N'Phòng thí nghiệm Vật lý',  N'Thiết bị Giáo dục Việt Nam', N'CH-10', 'TN-CH-001',    48, 4500000,  N'Chương trình GDPT 2018',  'AVAILABLE',   'FAIR',    NULL),
 ('TB-2026-00017', N'Bộ thí nghiệm Điện học',                 N'Thiết bị thí nghiệm', N'Phòng thí nghiệm Vật lý',  N'Thiết bị Giáo dục Việt Nam', N'DH-12', 'TN-DH-002',    48, 5200000,  N'Chương trình GDPT 2018',  'AVAILABLE',   'GOOD',    NULL),
 ('TB-2026-00018', N'Bộ thí nghiệm Quang học',                N'Thiết bị thí nghiệm', N'Phòng thí nghiệm Vật lý',  N'Thiết bị Giáo dục Việt Nam', N'QH-08', 'TN-QH-003',    60, 4800000,  N'Chương trình GDPT 2018',  'ON_LOAN',     'FAIR',    NULL),
 ('TB-2026-00019', N'Kính hiển vi Olympus CX23',              N'Thiết bị thí nghiệm', N'Phòng thí nghiệm Hóa học', N'Olympus',    N'CX23',              'OLCX23-01',    84, 14500000, N'Ngân sách nhà nước',      'AVAILABLE',   'POOR',    NULL),
 ('TB-2026-00020', N'Cân điện tử Ohaus PA214',                N'Thiết bị thí nghiệm', N'Phòng thí nghiệm Hóa học', N'Ohaus',      N'PA214',             'OHPA-2140',    30, 12800000, N'Ngân sách nhà nước',      'AVAILABLE',   'GOOD',    NULL),
 ('TB-2026-00021', N'Tủ hút khí độc Labconco',                N'Thiết bị thí nghiệm', N'Phòng thí nghiệm Hóa học', N'Labconco',   N'Protector',         'LBC-0021',     96, 45000000, N'Ngân sách nhà nước',      'BROKEN',      'DAMAGED', N'Motor quạt hút cháy'),
 ('TB-2026-00022', N'Máy tính Dell OptiPlex 3000 - TH1-01',   N'Máy tính để bàn',     N'Phòng Tin học 1',          N'Dell',       N'OptiPlex 3000',     'DOP3K-0101',   26, 14200000, N'Ngân sách nhà nước',      'AVAILABLE',   'GOOD',    NULL),
 ('TB-2026-00023', N'Máy tính Dell OptiPlex 3000 - TH1-02',   N'Máy tính để bàn',     N'Phòng Tin học 1',          N'Dell',       N'OptiPlex 3000',     'DOP3K-0102',   26, 14200000, N'Ngân sách nhà nước',      'AVAILABLE',   'GOOD',    NULL),
 ('TB-2026-00024', N'Máy tính Dell OptiPlex 3000 - TH1-03',   N'Máy tính để bàn',     N'Phòng Tin học 1',          N'Dell',       N'OptiPlex 3000',     'DOP3K-0103',   26, 14200000, N'Ngân sách nhà nước',      'MAINTENANCE', 'POOR',    N'Thay bàn phím, chuột'),
 ('TB-2026-00025', N'Máy tính HP ProDesk 400 G7 - TH2-01',    N'Máy tính để bàn',     N'Phòng Tin học 2',          N'HP',         N'ProDesk 400 G7',    'HPPD-2201',    62, 13500000, N'Ngân sách nhà nước',      'AVAILABLE',   'FAIR',    NULL),
 ('TB-2026-00026', N'Máy tính HP ProDesk 400 G7 - TH2-02',    N'Máy tính để bàn',     N'Phòng Tin học 2',          N'HP',         N'ProDesk 400 G7',    'HPPD-2202',    62, 13500000, N'Ngân sách nhà nước',      'BROKEN',      'DAMAGED', N'Hỏng bộ nguồn và mainboard'),
 ('TB-2026-00027', N'Máy in Canon LBP2900 - Thư viện',        N'Máy in',              N'Thư viện',                 N'Canon',      N'LBP2900',           'CNLBP-2901',   90, 3800000,  N'Ngân sách nhà nước',      'RETIRED',     'POOR',    N'Đề xuất thanh lý do hết khấu hao'),
 ('TB-2026-00028', N'Máy in HP LaserJet Pro M404dn',          N'Máy in',              N'Phòng Hội đồng',           N'HP',         N'LaserJet Pro M404dn','HPM404-77',   22, 8900000,  N'Ngân sách nhà nước',      'AVAILABLE',   'GOOD',    NULL),
 ('TB-2026-00029', N'Tivi Samsung 65 inch - A101',            N'Tivi thông minh',     N'Phòng học A101',           N'Samsung',    N'UA65AU7000',        'SSTV-6501',    34, 16900000, N'Xã hội hóa',              'AVAILABLE',   'GOOD',    NULL),
 ('TB-2026-00030', N'Tivi Sony 55 inch - Phòng Hội đồng',     N'Tivi thông minh',     N'Phòng Hội đồng',           N'Sony',       N'KD-55X80K',         'SNTV-5502',    18, 15900000, N'Xã hội hóa',              'AVAILABLE',   'GOOD',    NULL),
 ('TB-2026-00031', N'Bàn ghế học sinh 2 chỗ - A101 (20 bộ)',  N'Bàn ghế',             N'Phòng học A101',           N'Hòa Phát',   N'BHS-109',           NULL,           46, 24000000, N'Ngân sách nhà nước',      'AVAILABLE',   'FAIR',    NULL),
 ('TB-2026-00032', N'Bàn ghế giáo viên - A201',               N'Bàn ghế',             N'Phòng học A201',           N'Hòa Phát',   N'BGV-01',            NULL,           46, 3500000,  N'Ngân sách nhà nước',      'AVAILABLE',   'GOOD',    NULL),
 ('TB-2026-00033', N'Ghế hội trường (lô 50 chiếc)',           N'Bàn ghế',             N'Hội trường',               N'Hòa Phát',   N'GHT-02',            NULL,           120, 40000000, N'Ngân sách nhà nước',     'RETIRED',     'POOR',    N'Đã thanh lý năm học trước'),
 ('TB-2026-00034', N'Laptop Lenovo ThinkPad E14',             N'Laptop',              N'Kho thiết bị',             N'Lenovo',     N'ThinkPad E14 Gen 4','LNE14-0331',   10, 19500000, N'Ngân sách nhà nước',      'AVAILABLE',   'GOOD',    NULL),
 ('TB-2026-00035', N'Laptop Asus VivoBook 15',                N'Laptop',              N'Kho thiết bị',             N'Asus',       N'VivoBook 15 X1502', 'ASVB-1502',    58, 12900000, N'Xã hội hóa',              'AVAILABLE',   'POOR',    N'Pin đã thay, máy chậm'),
 ('TB-2026-00036', N'Máy chiếu BenQ MX560',                   N'Máy chiếu',           N'Kho thiết bị',             N'BenQ',       N'MX560',             'BQMX-5601',    8,  10900000, N'Ngân sách nhà nước',      'AVAILABLE',   'GOOD',    NULL),
 ('TB-2026-00037', N'Micro cài áo Boya BY-WM4 Pro',           N'Micro không dây',     N'Kho thiết bị',             N'Boya',       N'BY-WM4 Pro',        'BOYA-4401',    12, 2900000,  N'Ngân sách nhà nước',      'AVAILABLE',   'GOOD',    NULL),
 ('TB-2026-00038', N'Máy ảnh Nikon D5600',                    N'Máy ảnh',             N'Kho thiết bị',             N'Nikon',      N'D5600',             'NKD56-0077',   66, 15800000, N'Xã hội hóa',              'AVAILABLE',   'FAIR',    NULL),
 ('TB-2026-00039', N'Bộ thí nghiệm Hóa học lớp 11',           N'Thiết bị thí nghiệm', N'Phòng thí nghiệm Hóa học', N'Thiết bị Giáo dục Việt Nam', N'HH11-B', 'TN-HH-011',   36, 6100000,  N'Chương trình GDPT 2018',  'MAINTENANCE', 'POOR',    N'Bổ sung dụng cụ, thay giá đỡ'),
 ('TB-2026-00040', N'Loa trợ giảng Aporo T20',                N'Loa',                 N'Kho thiết bị',             N'Aporo',      N'T20',               'APR-T20-15',   20, 1200000,  N'Ngân sách nhà nước',      'AVAILABLE',   'GOOD',    NULL)
) AS v(asset_code, name, category_name, location_name, brand, model, serial_number, age_months, price, funding, status, cond, note)
JOIN dbo.categories c ON c.name = v.category_name
JOIN dbo.locations l ON l.name = v.location_name
CROSS JOIN (SELECT CONVERT(DATETIME2(0), SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')) AS now_vn,
                   CONVERT(DATE, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')) AS today_vn) t;

-- ---------------------------------------------------------------- open loans (ACTIVE / OVERDUE) - one per ON_LOAN asset
IF NOT EXISTS (SELECT 1 FROM dbo.code_sequences WHERE seq_name = 'DATA_SEED_V1')
INSERT INTO dbo.loans (asset_id, borrower_id, issued_by_id, issued_at, due_date, returned_at, received_by_id, status,
                       condition_on_issue, purpose, extended_count, late_days, version, created_at, updated_at)
SELECT a.id, b.id, i.id,
       DATEADD(HOUR, 8, CAST(DATEADD(DAY, -v.issued_days_ago, t.today_vn) AS DATETIME2)),
       DATEADD(DAY, v.due_offset_days, t.today_vn),
       NULL, NULL, v.status, v.cond_issue, v.purpose, v.extended_count, NULL, 0,
       DATEADD(HOUR, 8, CAST(DATEADD(DAY, -v.issued_days_ago, t.today_vn) AS DATETIME2)), t.now_vn
FROM (VALUES
 ('TB-2026-00003', 'gv.toan', 'manager', 20, -6,  'OVERDUE', 'GOOD', N'Dạy chuyên đề Toán ứng dụng',            0),
 ('TB-2026-00006', 'teacher', 'manager', 15, -2,  'OVERDUE', 'FAIR', N'Dạy học lớp 12A3',                       0),
 ('TB-2026-00010', 'gv.ly',   'manager', 30, -10, 'OVERDUE', 'FAIR', N'Hoạt động ngoại khóa khối 10',           1),
 ('TB-2026-00014', 'gv.anh',  'manager', 12, -3,  'OVERDUE', 'GOOD', N'Chụp ảnh hoạt động CLB Tiếng Anh',       0),
 ('TB-2026-00004', 'teacher', 'manager', 6,  1,   'ACTIVE',  'GOOD', N'Soạn giảng bài điện tử thao giảng',      0),
 ('TB-2026-00008', 'gv.hoa',  'manager', 3,  4,   'ACTIVE',  'GOOD', N'Dạy học lớp 11A2',                       0),
 ('TB-2026-00012', 'gv.van',  'admin',   1,  2,   'ACTIVE',  'GOOD', N'Tổ chức sinh hoạt dưới cờ',              0),
 ('TB-2026-00018', 'gv.ly',   'manager', 2,  5,   'ACTIVE',  'FAIR', N'Thực hành Quang học lớp 11',             0),
 ('TB-2026-00005', 'gv.tin',  'manager', 4,  10,  'ACTIVE',  'GOOD', N'Dạy lập trình Python cho đội tuyển',     0)
) AS v(asset_code, borrower, issuer, issued_days_ago, due_offset_days, status, cond_issue, purpose, extended_count)
JOIN dbo.assets a ON a.asset_code = v.asset_code
JOIN dbo.users b ON b.username = v.borrower
JOIN dbo.users i ON i.username = v.issuer
CROSS JOIN (SELECT CONVERT(DATETIME2(0), SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')) AS now_vn,
                   CONVERT(DATE, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')) AS today_vn) t;

-- ---------------------------------------------------------------- returned loans (history over ~6 months, some late)
IF NOT EXISTS (SELECT 1 FROM dbo.code_sequences WHERE seq_name = 'DATA_SEED_V1')
INSERT INTO dbo.loans (asset_id, borrower_id, issued_by_id, issued_at, due_date, returned_at, received_by_id, status,
                       condition_on_issue, condition_on_return, return_note, purpose, extended_count, late_days, version, created_at, updated_at)
SELECT a.id, b.id, i.id,
       DATEADD(HOUR, 8, CAST(DATEADD(DAY, -v.issued_days_ago, t.today_vn) AS DATETIME2)),
       DATEADD(DAY, v.loan_days - v.issued_days_ago, t.today_vn),
       DATEADD(HOUR, 16, CAST(DATEADD(DAY, v.held_days - v.issued_days_ago, t.today_vn) AS DATETIME2)),
       i.id, 'RETURNED', v.cond_issue, v.cond_return, v.return_note, v.purpose, 0,
       CASE WHEN v.held_days > v.loan_days THEN v.held_days - v.loan_days ELSE 0 END,
       0,
       DATEADD(HOUR, 8, CAST(DATEADD(DAY, -v.issued_days_ago, t.today_vn) AS DATETIME2)),
       DATEADD(HOUR, 16, CAST(DATEADD(DAY, v.held_days - v.issued_days_ago, t.today_vn) AS DATETIME2))
FROM (VALUES
 ('TB-2026-00001', 'teacher', 'manager', 170, 7,  6,  'GOOD', 'GOOD',    NULL,                                   N'Dạy học lớp 10A1'),
 ('TB-2026-00002', 'gv.toan', 'manager', 160, 7,  9,  'GOOD', 'FAIR',    N'Điều khiển từ xa mất nút nguồn',      N'Hội giảng cấp trường'),
 ('TB-2026-00003', 'gv.tin',  'manager', 150, 14, 14, 'GOOD', 'GOOD',    NULL,                                   N'Bồi dưỡng học sinh giỏi Tin'),
 ('TB-2026-00006', 'gv.ly',   'manager', 140, 7,  12, 'GOOD', 'FAIR',    N'Hình ảnh có sọc ngang',               N'Dạy học lớp 12A1'),
 ('TB-2026-00007', 'gv.hoa',  'manager', 135, 7,  10, 'FAIR', 'POOR',    N'Bóng đèn yếu, hình mờ',               N'Dạy học lớp 11A3'),
 ('TB-2026-00009', 'gv.van',  'manager', 125, 7,  3,  'GOOD', 'GOOD',    NULL,                                   N'Văn nghệ chào mừng 20/11'),
 ('TB-2026-00010', 'gv.anh',  'manager', 118, 7,  7,  'GOOD', 'FAIR',    NULL,                                   N'Ngày hội Tiếng Anh'),
 ('TB-2026-00011', 'gv.ly',   'manager', 110, 7,  11, 'FAIR', 'DAMAGED', N'Loa rè, không lên nguồn',             N'Hoạt động ngoại khóa'),
 ('TB-2026-00012', 'teacher', 'admin',   100, 3,  3,  'GOOD', 'GOOD',    NULL,                                   N'Hội nghị cha mẹ học sinh'),
 ('TB-2026-00014', 'gv.anh',  'manager', 95,  7,  6,  'GOOD', 'GOOD',    NULL,                                   N'Chụp ảnh kỷ yếu'),
 ('TB-2026-00015', 'gv.van',  'manager', 88,  7,  8,  'GOOD', 'GOOD',    NULL,                                   N'Chụp ảnh hội thi'),
 ('TB-2026-00004', 'gv.toan', 'manager', 80,  14, 13, 'GOOD', 'GOOD',    NULL,                                   N'Soạn đề kiểm tra'),
 ('TB-2026-00005', 'teacher', 'manager', 75,  14, 20, 'GOOD', 'FAIR',    N'Vỏ máy trầy xước',                    N'Công tác chủ nhiệm'),
 ('TB-2026-00007', 'gv.tin',  'manager', 70,  7,  7,  'POOR', 'POOR',    NULL,                                   N'Dạy học lớp 10A4'),
 ('TB-2026-00016', 'gv.ly',   'manager', 62,  7,  5,  'FAIR', 'FAIR',    NULL,                                   N'Thực hành Cơ học lớp 10'),
 ('TB-2026-00018', 'gv.ly',   'manager', 55,  7,  9,  'FAIR', 'FAIR',    NULL,                                   N'Thực hành Quang học lớp 11'),
 ('TB-2026-00003', 'teacher', 'manager', 50,  14, 15, 'GOOD', 'GOOD',    NULL,                                   N'Soạn giáo án điện tử'),
 ('TB-2026-00019', 'gv.hoa',  'manager', 50,  7,  7,  'FAIR', 'POOR',    N'Núm chỉnh tiêu cự bị kẹt',            N'Thực hành Sinh học lớp 10'),
 ('TB-2026-00034', 'gv.tin',  'manager', 45,  14, 10, 'GOOD', 'GOOD',    NULL,                                   N'Tập huấn chuyển đổi số'),
 ('TB-2026-00035', 'teacher', 'manager', 40,  14, 18, 'FAIR', 'POOR',    N'Pin chai, chỉ dùng được 30 phút',     N'Dạy học trực tuyến'),
 ('TB-2026-00006', 'gv.tin',  'manager', 35,  7,  8,  'FAIR', 'FAIR',    NULL,                                   N'Dạy học lớp 10A2'),
 ('TB-2026-00036', 'gv.toan', 'manager', 34,  7,  7,  'GOOD', 'GOOD',    NULL,                                   N'Dạy học lớp 12A2'),
 ('TB-2026-00038', 'gv.anh',  'manager', 28,  7,  9,  'GOOD', 'FAIR',    NULL,                                   N'Chụp ảnh ngoại khóa'),
 ('TB-2026-00002', 'gv.hoa',  'manager', 25,  7,  6,  'FAIR', 'FAIR',    NULL,                                   N'Dạy học lớp 11A1'),
 ('TB-2026-00013', 'gv.van',  'manager', 20,  3,  4,  'FAIR', 'FAIR',    NULL,                                   N'Cuộc thi kể chuyện'),
 ('TB-2026-00009', 'teacher', 'manager', 15,  7,  2,  'GOOD', 'GOOD',    NULL,                                   N'Sinh hoạt lớp ngoài trời'),
 ('TB-2026-00001', 'gv.ly',   'manager', 10,  7,  5,  'GOOD', 'GOOD',    NULL,                                   N'Dạy học lớp 10A3'),
 ('TB-2026-00040', 'gv.van',  'manager', 9,   7,  3,  'GOOD', 'GOOD',    NULL,                                   N'Dạy học lớp 12A4')
) AS v(asset_code, borrower, issuer, issued_days_ago, loan_days, held_days, cond_issue, cond_return, return_note, purpose)
JOIN dbo.assets a ON a.asset_code = v.asset_code
JOIN dbo.users b ON b.username = v.borrower
JOIN dbo.users i ON i.username = v.issuer
CROSS JOIN (SELECT CONVERT(DATETIME2(0), SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')) AS now_vn,
                   CONVERT(DATE, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')) AS today_vn) t;

-- ---------------------------------------------------------------- damage reports
IF NOT EXISTS (SELECT 1 FROM dbo.code_sequences WHERE seq_name = 'DATA_SEED_V1')
INSERT INTO dbo.damage_reports (asset_id, reported_by_id, description, severity, status, handled_by_id, resolution_note, resolved_at, created_at, updated_at)
SELECT a.id, r.id, v.description, v.severity, v.status,
       CASE WHEN v.status = 'OPEN' THEN NULL ELSE m.id END,
       v.resolution_note,
       CASE WHEN v.resolved_days_ago IS NULL THEN NULL ELSE DATEADD(DAY, -v.resolved_days_ago, t.now_vn) END,
       DATEADD(DAY, -v.days_ago, t.now_vn), t.now_vn
FROM (VALUES
 ('TB-2026-00011', 'gv.ly',   N'Loa rè, không lên nguồn sau buổi ngoại khóa',     'HIGH',   'OPEN',        99,  NULL, NULL),
 ('TB-2026-00007', 'gv.hoa',  N'Bóng đèn yếu, hình chiếu mờ và nhòe màu',          'MEDIUM', 'RESOLVED',    125, 118,  N'Đã thay bóng đèn mới'),
 ('TB-2026-00007', 'gv.tin',  N'Máy chiếu tự tắt sau khoảng 15 phút sử dụng',      'HIGH',   'IN_PROGRESS', 8,   NULL, NULL),
 ('TB-2026-00021', 'manager', N'Quạt hút không hoạt động, có mùi khét',            'HIGH',   'OPEN',        20,  NULL, NULL),
 ('TB-2026-00026', 'gv.tin',  N'Máy không khởi động, nghi hỏng nguồn',             'HIGH',   'OPEN',        6,   NULL, NULL),
 ('TB-2026-00024', 'gv.tin',  N'Bàn phím liệt nhiều phím, chuột chập chờn',        'LOW',    'IN_PROGRESS', 12,  NULL, NULL),
 ('TB-2026-00039', 'gv.hoa',  N'Thiếu ống nghiệm, giá đỡ bị gãy',                  'MEDIUM', 'IN_PROGRESS', 15,  NULL, NULL),
 ('TB-2026-00035', 'teacher', N'Pin chai, chỉ dùng được 30 phút',                  'MEDIUM', 'RESOLVED',    38,  30,   N'Đã thay pin mới'),
 ('TB-2026-00019', 'gv.hoa',  N'Núm chỉnh tiêu cự bị kẹt',                         'LOW',    'RESOLVED',    48,  41,   N'Đã bảo dưỡng cơ cấu tiêu cự'),
 ('TB-2026-00002', 'gv.toan', N'Điều khiển từ xa mất nút nguồn',                   'LOW',    'RESOLVED',    158, 150,  N'Đã thay điều khiển mới'),
 ('TB-2026-00006', 'gv.ly',   N'Hình ảnh có sọc ngang',                            'MEDIUM', 'RESOLVED',    128, 120,  N'Đã thay cáp tín hiệu')
) AS v(asset_code, reporter, description, severity, status, days_ago, resolved_days_ago, resolution_note)
JOIN dbo.assets a ON a.asset_code = v.asset_code
JOIN dbo.users r ON r.username = v.reporter
JOIN dbo.users m ON m.username = 'manager'
CROSS JOIN (SELECT CONVERT(DATETIME2(0), SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')) AS now_vn) t;

-- ---------------------------------------------------------------- maintenance records
IF NOT EXISTS (SELECT 1 FROM dbo.code_sequences WHERE seq_name = 'DATA_SEED_V1')
INSERT INTO dbo.maintenance_records (asset_id, type, status, description, cost, performed_at, completed_at, performed_by, result_condition, recorded_by_id, created_at, updated_at)
SELECT a.id, v.type, v.status, v.description, v.cost,
       DATEADD(DAY, -v.performed_days_ago, t.now_vn),
       CASE WHEN v.completed_days_ago IS NULL THEN NULL ELSE DATEADD(DAY, -v.completed_days_ago, t.now_vn) END,
       v.performed_by, v.result_condition, m.id,
       DATEADD(DAY, -v.performed_days_ago, t.now_vn), t.now_vn
FROM (VALUES
 ('TB-2026-00007', 'REPAIR',     'COMPLETED',   N'Thay bóng đèn máy chiếu',                      1800000, 122, 118,  N'Công ty TNHH Tin học Sao Mai',  'FAIR'),
 ('TB-2026-00007', 'INSPECTION', 'COMPLETED',   N'Kiểm tra định kỳ học kỳ I',                    0,       60,  60,   N'Tổ Thiết bị',                   'POOR'),
 ('TB-2026-00007', 'REPAIR',     'IN_PROGRESS', N'Kiểm tra mạch nguồn, vệ sinh quạt tản nhiệt',  NULL,    7,   NULL, N'Công ty TNHH Tin học Sao Mai',  NULL),
 ('TB-2026-00006', 'REPAIR',     'COMPLETED',   N'Thay cáp tín hiệu VGA, căn chỉnh màu',         650000,  125, 120,  N'Công ty TNHH Tin học Sao Mai',  'FAIR'),
 ('TB-2026-00002', 'REPAIR',     'COMPLETED',   N'Thay điều khiển từ xa',                        350000,  152, 150,  N'Tổ Thiết bị',                   'GOOD'),
 ('TB-2026-00011', 'INSPECTION', 'COMPLETED',   N'Kiểm tra sơ bộ: hỏng board khuếch đại',        0,       95,  95,   N'Tổ Thiết bị',                   'DAMAGED'),
 ('TB-2026-00024', 'REPAIR',     'IN_PROGRESS', N'Thay bàn phím và chuột',                       450000,  10,  NULL, N'Tổ Thiết bị',                   NULL),
 ('TB-2026-00039', 'REPAIR',     'IN_PROGRESS', N'Bổ sung dụng cụ, thay giá đỡ',                 NULL,    14,  NULL, N'Thiết bị Giáo dục Việt Nam',    NULL),
 ('TB-2026-00035', 'REPAIR',     'COMPLETED',   N'Thay pin laptop',                              1200000, 35,  30,   N'Trung tâm bảo hành Asus',       'POOR'),
 ('TB-2026-00019', 'REPAIR',     'COMPLETED',   N'Bảo dưỡng, tra dầu cơ cấu tiêu cự',            500000,  44,  41,   N'Tổ Thiết bị',                   'POOR'),
 ('TB-2026-00026', 'INSPECTION', 'COMPLETED',   N'Kiểm tra: hỏng bộ nguồn và mainboard',         0,       5,   5,    N'Tổ Thiết bị',                   'DAMAGED'),
 ('TB-2026-00025', 'UPGRADE',    'COMPLETED',   N'Nâng cấp RAM 8GB lên 16GB, thay SSD',          1500000, 90,  89,   N'Tổ Thiết bị',                   'FAIR'),
 ('TB-2026-00022', 'INSPECTION', 'COMPLETED',   N'Kiểm tra định kỳ phòng Tin học 1',             0,       60,  60,   N'Tổ Thiết bị',                   'GOOD'),
 ('TB-2026-00021', 'INSPECTION', 'COMPLETED',   N'Kiểm tra: motor quạt hút bị cháy',             0,       18,  18,   N'Tổ Thiết bị',                   'DAMAGED')
) AS v(asset_code, type, status, description, cost, performed_days_ago, completed_days_ago, performed_by, result_condition)
JOIN dbo.assets a ON a.asset_code = v.asset_code
JOIN dbo.users m ON m.username = 'manager'
CROSS JOIN (SELECT CONVERT(DATETIME2(0), SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')) AS now_vn) t;

-- ---------------------------------------------------------------- health history (sample trend for charts; recomputed by HealthScoreJob)
IF NOT EXISTS (SELECT 1 FROM dbo.code_sequences WHERE seq_name = 'DATA_SEED_V1')
INSERT INTO dbo.health_history (asset_id, score, level, source, computed_at, created_at, updated_at)
SELECT a.id, v.score, v.level, 'RULE', DATEADD(MONTH, -v.months_ago, t.now_vn), DATEADD(MONTH, -v.months_ago, t.now_vn), DATEADD(MONTH, -v.months_ago, t.now_vn)
FROM (VALUES
 ('TB-2026-00007', 5, 72, 'WATCH'), ('TB-2026-00007', 4, 66, 'WATCH'), ('TB-2026-00007', 3, 58, 'NEEDS_MAINTENANCE'),
 ('TB-2026-00007', 2, 55, 'NEEDS_MAINTENANCE'), ('TB-2026-00007', 1, 50, 'NEEDS_MAINTENANCE'), ('TB-2026-00007', 0, 41, 'NEEDS_MAINTENANCE'),
 ('TB-2026-00011', 5, 68, 'WATCH'), ('TB-2026-00011', 4, 62, 'WATCH'), ('TB-2026-00011', 3, 35, 'RETIRE'),
 ('TB-2026-00011', 2, 33, 'RETIRE'), ('TB-2026-00011', 1, 32, 'RETIRE'), ('TB-2026-00011', 0, 30, 'RETIRE'),
 ('TB-2026-00003', 5, 92, 'GOOD'), ('TB-2026-00003', 4, 90, 'GOOD'), ('TB-2026-00003', 3, 89, 'GOOD'),
 ('TB-2026-00003', 2, 88, 'GOOD'), ('TB-2026-00003', 1, 86, 'GOOD'), ('TB-2026-00003', 0, 84, 'GOOD'),
 ('TB-2026-00009', 5, 96, 'GOOD'), ('TB-2026-00009', 4, 95, 'GOOD'), ('TB-2026-00009', 3, 95, 'GOOD'),
 ('TB-2026-00009', 2, 94, 'GOOD'), ('TB-2026-00009', 1, 93, 'GOOD'), ('TB-2026-00009', 0, 92, 'GOOD'),
 ('TB-2026-00035', 5, 74, 'WATCH'), ('TB-2026-00035', 4, 70, 'WATCH'), ('TB-2026-00035', 3, 62, 'WATCH'),
 ('TB-2026-00035', 2, 55, 'NEEDS_MAINTENANCE'), ('TB-2026-00035', 1, 52, 'NEEDS_MAINTENANCE'), ('TB-2026-00035', 0, 49, 'NEEDS_MAINTENANCE')
) AS v(asset_code, months_ago, score, level)
JOIN dbo.assets a ON a.asset_code = v.asset_code
CROSS JOIN (SELECT CONVERT(DATETIME2(0), SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')) AS now_vn) t;

-- Copy the latest sample score to the asset row (the full recompute runs at startup / nightly).
IF NOT EXISTS (SELECT 1 FROM dbo.code_sequences WHERE seq_name = 'DATA_SEED_V1')
UPDATE a
SET a.health_score = h.score,
    a.health_level = h.level,
    a.health_updated_at = h.computed_at,
    a.prediction_source = 'RULE'
FROM dbo.assets a
JOIN dbo.health_history h ON h.asset_id = a.id
WHERE h.computed_at = (SELECT MAX(h2.computed_at) FROM dbo.health_history h2 WHERE h2.asset_id = a.id);

-- ---------------------------------------------------------------- pending extension request (teacher, laptop due tomorrow)
IF NOT EXISTS (SELECT 1 FROM dbo.code_sequences WHERE seq_name = 'DATA_SEED_V1')
INSERT INTO dbo.loan_extension_requests (loan_id, requested_by_id, requested_days, current_due_date, requested_due_date, reason, status)
SELECT l.id, l.borrower_id, 5, l.due_date, DATEADD(DAY, 5, l.due_date), N'Cần thêm thời gian hoàn thiện bài giảng thao giảng cấp cụm', 'PENDING'
FROM dbo.loans l
JOIN dbo.assets a ON a.id = l.asset_id
WHERE a.asset_code = 'TB-2026-00004' AND l.returned_at IS NULL;

-- ---------------------------------------------------------------- procurement / disposal proposals
IF NOT EXISTS (SELECT 1 FROM dbo.code_sequences WHERE seq_name = 'DATA_SEED_V1')
INSERT INTO dbo.procurement_requests (type, title, asset_id, category_id, quantity, estimated_cost, reason, status, requested_by_id)
SELECT 'DISPOSAL', N'Thanh lý máy in Canon LBP2900 - Thư viện', a.id, a.category_id, 1, NULL,
       N'Thiết bị đã sử dụng hơn 7 năm, hỏng nhiều lần, chi phí sửa chữa cao hơn giá trị còn lại', 'PENDING', u.id
FROM dbo.assets a
JOIN dbo.users u ON u.username = 'manager'
WHERE a.asset_code = 'TB-2026-00027';

IF NOT EXISTS (SELECT 1 FROM dbo.code_sequences WHERE seq_name = 'DATA_SEED_V1')
INSERT INTO dbo.procurement_requests (type, title, asset_id, category_id, quantity, estimated_cost, reason, status, requested_by_id)
SELECT 'PURCHASE', N'Mua bổ sung 2 máy chiếu cho khối 10', NULL, c.id, 2, 21000000,
       N'Thay thế máy chiếu xuống cấp tại các phòng học, đáp ứng nhu cầu mượn tăng cao', 'PENDING', u.id
FROM dbo.categories c
JOIN dbo.users u ON u.username = 'manager'
WHERE c.name = N'Máy chiếu';

-- ---------------------------------------------------------------- welcome notifications
IF NOT EXISTS (SELECT 1 FROM dbo.code_sequences WHERE seq_name = 'DATA_SEED_V1')
INSERT INTO dbo.notifications (user_id, type, title, content, link_url, is_read, sent_email)
SELECT u.id, 'SYSTEM', N'Chào mừng đến với hệ thống quản lý thiết bị',
       N'Bạn có thể quét mã QR trên thiết bị để xem thông tin, báo hỏng hoặc theo dõi thiết bị đang mượn.',
       '/dashboard', 0, 0
FROM dbo.users u
WHERE u.username IN ('admin', 'manager', 'teacher');

-- ---------------------------------------------------------------- audit log
IF NOT EXISTS (SELECT 1 FROM dbo.code_sequences WHERE seq_name = 'DATA_SEED_V1')
INSERT INTO dbo.audit_logs (user_id, username, action, entity, entity_id, detail, ip_address)
VALUES (NULL, 'system', 'SEED_DATA', 'SYSTEM', NULL, N'Khởi tạo dữ liệu demo', '127.0.0.1');

-- ---------------------------------------------------------------- code sequences (asset_code TB-2026-00040 already used)
IF NOT EXISTS (SELECT 1 FROM dbo.code_sequences WHERE seq_name = 'DATA_SEED_V1')
INSERT INTO dbo.code_sequences (seq_name, current_value) VALUES ('ASSET_2026', 40), ('INVENTORY_2026', 0);

-- ---------------------------------------------------------------- seed marker (MUST be the last statement)
IF NOT EXISTS (SELECT 1 FROM dbo.code_sequences WHERE seq_name = 'DATA_SEED_V1')
INSERT INTO dbo.code_sequences (seq_name, current_value) VALUES ('DATA_SEED_V1', 1);
