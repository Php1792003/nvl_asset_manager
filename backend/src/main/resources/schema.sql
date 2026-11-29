-- backend/src/main/resources/schema.sql
-- =====================================================================================
-- School Asset Manager - SQL Server schema
-- Idempotent: every object is created only if it does not exist yet, so the script can
-- safely run at every application start (spring.sql.init.mode=always).
-- Each statement is a single T-SQL statement terminated by ';' (Spring ScriptUtils splits on ';').
--
-- The database itself must exist before the application starts, e.g.:
--   CREATE DATABASE school_asset COLLATE Vietnamese_CI_AS;
-- Time columns store local time of Asia/Ho_Chi_Minh (UTC+7).
-- =====================================================================================

-- ---------------------------------------------------------------- departments
IF OBJECT_ID(N'dbo.departments', N'U') IS NULL
CREATE TABLE dbo.departments (
    id           BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_departments PRIMARY KEY,
    name         NVARCHAR(150) NOT NULL,
    code         VARCHAR(30)   NOT NULL CONSTRAINT uq_departments_code UNIQUE,
    description  NVARCHAR(500) NULL,
    created_at   DATETIME2     NOT NULL CONSTRAINT df_departments_created DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    updated_at   DATETIME2     NOT NULL CONSTRAINT df_departments_updated DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00'))
);

-- ---------------------------------------------------------------- locations
IF OBJECT_ID(N'dbo.locations', N'U') IS NULL
CREATE TABLE dbo.locations (
    id           BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_locations PRIMARY KEY,
    name         NVARCHAR(150) NOT NULL CONSTRAINT uq_locations_name UNIQUE,
    building     NVARCHAR(50)  NULL,
    floor        INT           NULL,
    description  NVARCHAR(500) NULL,
    created_at   DATETIME2     NOT NULL CONSTRAINT df_locations_created DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    updated_at   DATETIME2     NOT NULL CONSTRAINT df_locations_updated DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00'))
);

-- ---------------------------------------------------------------- categories
IF OBJECT_ID(N'dbo.categories', N'U') IS NULL
CREATE TABLE dbo.categories (
    id                          BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_categories PRIMARY KEY,
    name                        NVARCHAR(100)  NOT NULL CONSTRAINT uq_categories_name UNIQUE,
    default_lifespan_years      INT            NOT NULL CONSTRAINT df_categories_lifespan DEFAULT 5,
    default_loan_days           INT            NOT NULL CONSTRAINT df_categories_loan_days DEFAULT 7,
    is_loanable                 BIT            NOT NULL CONSTRAINT df_categories_loanable DEFAULT 1,
    estimated_replacement_cost  DECIMAL(18,2)  NULL,
    description                 NVARCHAR(500)  NULL,
    created_at                  DATETIME2      NOT NULL CONSTRAINT df_categories_created DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    updated_at                  DATETIME2      NOT NULL CONSTRAINT df_categories_updated DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    CONSTRAINT ck_categories_lifespan  CHECK (default_lifespan_years > 0),
    CONSTRAINT ck_categories_loan_days CHECK (default_loan_days BETWEEN 1 AND 90)
);

-- ---------------------------------------------------------------- users
IF OBJECT_ID(N'dbo.users', N'U') IS NULL
CREATE TABLE dbo.users (
    id                            BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_users PRIMARY KEY,
    username                      VARCHAR(50)   NOT NULL CONSTRAINT uq_users_username UNIQUE,
    password_hash                 VARCHAR(100)  NOT NULL,
    full_name                     NVARCHAR(150) NOT NULL,
    email                         VARCHAR(150)  NULL,
    phone                         VARCHAR(20)   NULL,
    campus                        NVARCHAR(100) NULL,
    teaching_subject              NVARCHAR(150) NULL,
    department_id                 BIGINT        NULL CONSTRAINT fk_users_department REFERENCES dbo.departments(id),
    role                          VARCHAR(20)   NOT NULL,
    enabled                       BIT           NOT NULL CONSTRAINT df_users_enabled DEFAULT 1,
    email_verified                BIT           NOT NULL CONSTRAINT df_users_email_verified DEFAULT 1,
    email_verification_code       VARCHAR(10)   NULL,
    email_verification_expires_at DATETIME2     NULL,
    email_verification_sent_at    DATETIME2     NULL,
    approval_status               VARCHAR(20)   NOT NULL CONSTRAINT df_users_approval_status DEFAULT 'APPROVED',
    approved_by_id                BIGINT        NULL CONSTRAINT fk_users_approved_by REFERENCES dbo.users(id),
    approved_at                   DATETIME2     NULL,
    last_login_at                 DATETIME2     NULL,
    created_at                    DATETIME2     NOT NULL CONSTRAINT df_users_created DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    updated_at                    DATETIME2     NOT NULL CONSTRAINT df_users_updated DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    CONSTRAINT ck_users_role CHECK (role IN ('ADMIN', 'MANAGER', 'TEACHER')),
    CONSTRAINT ck_users_approval_status CHECK (approval_status IN ('PENDING_EMAIL', 'PENDING_APPROVAL', 'APPROVED', 'REJECTED'))
);

-- Idempotent column upgrades for existing databases
IF COL_LENGTH(N'dbo.users', N'campus') IS NULL
ALTER TABLE dbo.users ADD campus NVARCHAR(100) NULL;

IF COL_LENGTH(N'dbo.users', N'teaching_subject') IS NULL
ALTER TABLE dbo.users ADD teaching_subject NVARCHAR(150) NULL;

IF COL_LENGTH(N'dbo.users', N'email_verified') IS NULL
ALTER TABLE dbo.users ADD email_verified BIT NOT NULL CONSTRAINT df_users_email_verified_mig DEFAULT 1;

IF COL_LENGTH(N'dbo.users', N'email_verification_code') IS NULL
ALTER TABLE dbo.users ADD email_verification_code VARCHAR(10) NULL;

IF COL_LENGTH(N'dbo.users', N'email_verification_expires_at') IS NULL
ALTER TABLE dbo.users ADD email_verification_expires_at DATETIME2 NULL;

IF COL_LENGTH(N'dbo.users', N'email_verification_sent_at') IS NULL
ALTER TABLE dbo.users ADD email_verification_sent_at DATETIME2 NULL;

IF COL_LENGTH(N'dbo.users', N'approval_status') IS NULL
ALTER TABLE dbo.users ADD approval_status VARCHAR(20) NOT NULL CONSTRAINT df_users_approval_status_mig DEFAULT 'APPROVED';

IF COL_LENGTH(N'dbo.users', N'approved_by_id') IS NULL
ALTER TABLE dbo.users ADD approved_by_id BIGINT NULL;

IF COL_LENGTH(N'dbo.users', N'approved_at') IS NULL
ALTER TABLE dbo.users ADD approved_at DATETIME2 NULL;

IF NOT EXISTS (SELECT 1 FROM sys.check_constraints WHERE name = N'ck_users_approval_status')
ALTER TABLE dbo.users ADD CONSTRAINT ck_users_approval_status CHECK (approval_status IN ('PENDING_EMAIL', 'PENDING_APPROVAL', 'APPROVED', 'REJECTED'));

-- ---------------------------------------------------------------- code_sequences (asset_code / inventory code generator)
IF OBJECT_ID(N'dbo.code_sequences', N'U') IS NULL
CREATE TABLE dbo.code_sequences (
    id             BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_code_sequences PRIMARY KEY,
    seq_name       VARCHAR(50)  NOT NULL CONSTRAINT uq_code_sequences_name UNIQUE,
    current_value  BIGINT       NOT NULL CONSTRAINT df_code_sequences_value DEFAULT 0,
    version        BIGINT       NOT NULL CONSTRAINT df_code_sequences_version DEFAULT 0,
    created_at     DATETIME2    NOT NULL CONSTRAINT df_code_sequences_created DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    updated_at     DATETIME2    NOT NULL CONSTRAINT df_code_sequences_updated DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00'))
);

-- ---------------------------------------------------------------- assets
IF OBJECT_ID(N'dbo.assets', N'U') IS NULL
CREATE TABLE dbo.assets (
    id                     BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_assets PRIMARY KEY,
    asset_code             VARCHAR(30)    NOT NULL CONSTRAINT uq_assets_code UNIQUE,
    name                   NVARCHAR(200)  NOT NULL,
    category_id            BIGINT         NOT NULL CONSTRAINT fk_assets_category REFERENCES dbo.categories(id),
    location_id            BIGINT         NULL CONSTRAINT fk_assets_location REFERENCES dbo.locations(id),
    brand                  NVARCHAR(100)  NULL,
    model                  NVARCHAR(100)  NULL,
    serial_number          VARCHAR(100)   NULL,
    purchase_date          DATE           NULL,
    purchase_price         DECIMAL(18,2)  NULL,
    funding_source         NVARCHAR(150)  NULL,
    warranty_until         DATE           NULL,
    qr_token               VARCHAR(36)    NOT NULL,
    status                 VARCHAR(20)    NOT NULL CONSTRAINT df_assets_status DEFAULT 'AVAILABLE',
    condition_level        VARCHAR(20)    NOT NULL CONSTRAINT df_assets_condition DEFAULT 'GOOD',
    health_score           INT            NULL,
    health_level           VARCHAR(30)    NULL,
    health_updated_at      DATETIME2      NULL,
    failure_probability    DECIMAL(5,4)   NULL,
    risk_level             VARCHAR(10)    NULL,
    risk_factors           NVARCHAR(2000) NULL,
    prediction_source      VARCHAR(10)    NULL,
    prediction_updated_at  DATETIME2      NULL,
    image_url              VARCHAR(300)   NULL,
    note                   NVARCHAR(1000) NULL,
    deleted                BIT            NOT NULL CONSTRAINT df_assets_deleted DEFAULT 0,
    deleted_at             DATETIME2      NULL,
    version                BIGINT         NOT NULL CONSTRAINT df_assets_version DEFAULT 0,
    created_at             DATETIME2      NOT NULL CONSTRAINT df_assets_created DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    updated_at             DATETIME2      NOT NULL CONSTRAINT df_assets_updated DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    CONSTRAINT ck_assets_status       CHECK (status IN ('AVAILABLE', 'ON_LOAN', 'MAINTENANCE', 'BROKEN', 'RETIRED')),
    CONSTRAINT ck_assets_condition    CHECK (condition_level IN ('GOOD', 'FAIR', 'POOR', 'DAMAGED')),
    CONSTRAINT ck_assets_health_score CHECK (health_score IS NULL OR health_score BETWEEN 0 AND 100),
    CONSTRAINT ck_assets_health_level CHECK (health_level IS NULL OR health_level IN ('GOOD', 'WATCH', 'NEEDS_MAINTENANCE', 'RETIRE')),
    CONSTRAINT ck_assets_failure_prob CHECK (failure_probability IS NULL OR failure_probability BETWEEN 0 AND 1),
    CONSTRAINT ck_assets_risk_level   CHECK (risk_level IS NULL OR risk_level IN ('LOW', 'MEDIUM', 'HIGH')),
    CONSTRAINT ck_assets_pred_source  CHECK (prediction_source IS NULL OR prediction_source IN ('AI', 'RULE'))
);

-- ---------------------------------------------------------------- loans
IF OBJECT_ID(N'dbo.loans', N'U') IS NULL
CREATE TABLE dbo.loans (
    id                   BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_loans PRIMARY KEY,
    asset_id             BIGINT         NOT NULL CONSTRAINT fk_loans_asset REFERENCES dbo.assets(id),
    borrower_id          BIGINT         NOT NULL CONSTRAINT fk_loans_borrower REFERENCES dbo.users(id),
    issued_by_id         BIGINT         NOT NULL CONSTRAINT fk_loans_issued_by REFERENCES dbo.users(id),
    issued_at            DATETIME2      NOT NULL,
    due_date             DATE           NOT NULL,
    returned_at          DATETIME2      NULL,
    received_by_id       BIGINT         NULL CONSTRAINT fk_loans_received_by REFERENCES dbo.users(id),
    status               VARCHAR(20)    NOT NULL CONSTRAINT df_loans_status DEFAULT 'ACTIVE',
    condition_on_issue   VARCHAR(20)    NOT NULL,
    condition_on_return  VARCHAR(20)    NULL,
    return_note          NVARCHAR(1000) NULL,
    return_image_url     VARCHAR(300)   NULL,
    purpose              NVARCHAR(500)  NULL,
    extended_count       INT            NOT NULL CONSTRAINT df_loans_extended DEFAULT 0,
    late_days            INT            NULL,
    version              BIGINT         NOT NULL CONSTRAINT df_loans_version DEFAULT 0,
    created_at           DATETIME2      NOT NULL CONSTRAINT df_loans_created DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    updated_at           DATETIME2      NOT NULL CONSTRAINT df_loans_updated DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    CONSTRAINT ck_loans_status        CHECK (status IN ('ACTIVE', 'RETURNED', 'OVERDUE')),
    CONSTRAINT ck_loans_cond_issue    CHECK (condition_on_issue IN ('GOOD', 'FAIR', 'POOR', 'DAMAGED')),
    CONSTRAINT ck_loans_cond_return   CHECK (condition_on_return IS NULL OR condition_on_return IN ('GOOD', 'FAIR', 'POOR', 'DAMAGED')),
    CONSTRAINT ck_loans_extended      CHECK (extended_count BETWEEN 0 AND 10),
    CONSTRAINT ck_loans_returned_cons CHECK ((status = 'RETURNED' AND returned_at IS NOT NULL) OR (status <> 'RETURNED' AND returned_at IS NULL))
);

-- ---------------------------------------------------------------- loan_extension_requests
IF OBJECT_ID(N'dbo.loan_extension_requests', N'U') IS NULL
CREATE TABLE dbo.loan_extension_requests (
    id                  BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_loan_ext PRIMARY KEY,
    loan_id             BIGINT         NOT NULL CONSTRAINT fk_loan_ext_loan REFERENCES dbo.loans(id),
    requested_by_id     BIGINT         NOT NULL CONSTRAINT fk_loan_ext_requested_by REFERENCES dbo.users(id),
    requested_days      INT            NOT NULL,
    current_due_date    DATE           NOT NULL,
    requested_due_date  DATE           NOT NULL,
    reason              NVARCHAR(500)  NULL,
    status              VARCHAR(20)    NOT NULL CONSTRAINT df_loan_ext_status DEFAULT 'PENDING',
    reviewed_by_id      BIGINT         NULL CONSTRAINT fk_loan_ext_reviewed_by REFERENCES dbo.users(id),
    reviewed_at         DATETIME2      NULL,
    review_note         NVARCHAR(500)  NULL,
    created_at          DATETIME2      NOT NULL CONSTRAINT df_loan_ext_created DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    updated_at          DATETIME2      NOT NULL CONSTRAINT df_loan_ext_updated DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    CONSTRAINT ck_loan_ext_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT ck_loan_ext_days   CHECK (requested_days BETWEEN 1 AND 7)
);

-- ---------------------------------------------------------------- damage_reports
IF OBJECT_ID(N'dbo.damage_reports', N'U') IS NULL
CREATE TABLE dbo.damage_reports (
    id               BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_damage_reports PRIMARY KEY,
    asset_id         BIGINT         NOT NULL CONSTRAINT fk_damage_asset REFERENCES dbo.assets(id),
    reported_by_id   BIGINT         NOT NULL CONSTRAINT fk_damage_reported_by REFERENCES dbo.users(id),
    loan_id          BIGINT         NULL CONSTRAINT fk_damage_loan REFERENCES dbo.loans(id),
    description      NVARCHAR(1000) NOT NULL,
    image_url        VARCHAR(300)   NULL,
    severity         VARCHAR(10)    NOT NULL CONSTRAINT df_damage_severity DEFAULT 'MEDIUM',
    status           VARCHAR(20)    NOT NULL CONSTRAINT df_damage_status DEFAULT 'OPEN',
    ai_label         VARCHAR(20)    NULL,
    ai_confidence    DECIMAL(5,4)   NULL,
    handled_by_id    BIGINT         NULL CONSTRAINT fk_damage_handled_by REFERENCES dbo.users(id),
    resolution_note  NVARCHAR(1000) NULL,
    resolved_at      DATETIME2      NULL,
    created_at       DATETIME2      NOT NULL CONSTRAINT df_damage_created DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    updated_at       DATETIME2      NOT NULL CONSTRAINT df_damage_updated DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    CONSTRAINT ck_damage_severity CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH')),
    CONSTRAINT ck_damage_status   CHECK (status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED')),
    CONSTRAINT ck_damage_ai_label CHECK (ai_label IS NULL OR ai_label IN ('NORMAL', 'DAMAGED'))
);

-- ---------------------------------------------------------------- maintenance_records
IF OBJECT_ID(N'dbo.maintenance_records', N'U') IS NULL
CREATE TABLE dbo.maintenance_records (
    id                BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_maintenance PRIMARY KEY,
    asset_id          BIGINT         NOT NULL CONSTRAINT fk_maintenance_asset REFERENCES dbo.assets(id),
    damage_report_id  BIGINT         NULL CONSTRAINT fk_maintenance_damage REFERENCES dbo.damage_reports(id),
    type              VARCHAR(20)    NOT NULL,
    status            VARCHAR(20)    NOT NULL CONSTRAINT df_maintenance_status DEFAULT 'IN_PROGRESS',
    description       NVARCHAR(1000) NOT NULL,
    cost              DECIMAL(18,2)  NULL,
    performed_at      DATETIME2      NOT NULL,
    completed_at      DATETIME2      NULL,
    performed_by      NVARCHAR(150)  NULL,
    result_condition  VARCHAR(20)    NULL,
    recorded_by_id    BIGINT         NULL CONSTRAINT fk_maintenance_recorded_by REFERENCES dbo.users(id),
    created_at        DATETIME2      NOT NULL CONSTRAINT df_maintenance_created DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    updated_at        DATETIME2      NOT NULL CONSTRAINT df_maintenance_updated DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    CONSTRAINT ck_maintenance_type   CHECK (type IN ('REPAIR', 'INSPECTION', 'UPGRADE')),
    CONSTRAINT ck_maintenance_status CHECK (status IN ('IN_PROGRESS', 'COMPLETED')),
    CONSTRAINT ck_maintenance_result CHECK (result_condition IS NULL OR result_condition IN ('GOOD', 'FAIR', 'POOR', 'DAMAGED')),
    CONSTRAINT ck_maintenance_cost   CHECK (cost IS NULL OR cost >= 0)
);

-- ---------------------------------------------------------------- notifications
IF OBJECT_ID(N'dbo.notifications', N'U') IS NULL
CREATE TABLE dbo.notifications (
    id          BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_notifications PRIMARY KEY,
    user_id     BIGINT         NOT NULL CONSTRAINT fk_notifications_user REFERENCES dbo.users(id),
    type        VARCHAR(20)    NOT NULL,
    title       NVARCHAR(200)  NOT NULL,
    content     NVARCHAR(1000) NULL,
    loan_id     BIGINT         NULL CONSTRAINT fk_notifications_loan REFERENCES dbo.loans(id),
    asset_id    BIGINT         NULL CONSTRAINT fk_notifications_asset REFERENCES dbo.assets(id),
    link_url    VARCHAR(300)   NULL,
    is_read     BIT            NOT NULL CONSTRAINT df_notifications_read DEFAULT 0,
    read_at     DATETIME2      NULL,
    sent_email  BIT            NOT NULL CONSTRAINT df_notifications_email DEFAULT 0,
    created_at  DATETIME2      NOT NULL CONSTRAINT df_notifications_created DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    updated_at  DATETIME2      NOT NULL CONSTRAINT df_notifications_updated DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    CONSTRAINT ck_notifications_type CHECK (type IN ('DUE_SOON', 'OVERDUE', 'DAMAGE', 'SYSTEM', 'LOAN', 'EXTENSION'))
);

-- ---------------------------------------------------------------- audit_logs
IF OBJECT_ID(N'dbo.audit_logs', N'U') IS NULL
CREATE TABLE dbo.audit_logs (
    id          BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_audit_logs PRIMARY KEY,
    user_id     BIGINT         NULL CONSTRAINT fk_audit_user REFERENCES dbo.users(id),
    username    VARCHAR(50)    NULL,
    action      VARCHAR(50)    NOT NULL,
    entity      VARCHAR(50)    NOT NULL,
    entity_id   BIGINT         NULL,
    detail      NVARCHAR(2000) NULL,
    ip_address  VARCHAR(45)    NULL,
    created_at  DATETIME2      NOT NULL CONSTRAINT df_audit_created DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    updated_at  DATETIME2      NOT NULL CONSTRAINT df_audit_updated DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00'))
);

-- ---------------------------------------------------------------- health_history
IF OBJECT_ID(N'dbo.health_history', N'U') IS NULL
CREATE TABLE dbo.health_history (
    id                   BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_health_history PRIMARY KEY,
    asset_id             BIGINT        NOT NULL CONSTRAINT fk_health_asset REFERENCES dbo.assets(id),
    score                INT           NOT NULL,
    level                VARCHAR(30)   NOT NULL,
    failure_probability  DECIMAL(5,4)  NULL,
    source               VARCHAR(10)   NOT NULL CONSTRAINT df_health_source DEFAULT 'RULE',
    computed_at          DATETIME2     NOT NULL,
    created_at           DATETIME2     NOT NULL CONSTRAINT df_health_created DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    updated_at           DATETIME2     NOT NULL CONSTRAINT df_health_updated DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    CONSTRAINT ck_health_score  CHECK (score BETWEEN 0 AND 100),
    CONSTRAINT ck_health_level  CHECK (level IN ('GOOD', 'WATCH', 'NEEDS_MAINTENANCE', 'RETIRE')),
    CONSTRAINT ck_health_source CHECK (source IN ('AI', 'RULE'))
);

-- ---------------------------------------------------------------- inventory_sessions
IF OBJECT_ID(N'dbo.inventory_sessions', N'U') IS NULL
CREATE TABLE dbo.inventory_sessions (
    id                    BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_inventory_sessions PRIMARY KEY,
    code                  VARCHAR(30)    NOT NULL CONSTRAINT uq_inventory_sessions_code UNIQUE,
    name                  NVARCHAR(200)  NOT NULL,
    location_id           BIGINT         NOT NULL CONSTRAINT fk_inventory_session_location REFERENCES dbo.locations(id),
    status                VARCHAR(20)    NOT NULL CONSTRAINT df_inventory_session_status DEFAULT 'IN_PROGRESS',
    started_by_id         BIGINT         NOT NULL CONSTRAINT fk_inventory_session_started_by REFERENCES dbo.users(id),
    started_at            DATETIME2      NOT NULL,
    completed_at          DATETIME2      NULL,
    note                  NVARCHAR(1000) NULL,
    expected_count        INT            NOT NULL CONSTRAINT df_inv_expected DEFAULT 0,
    present_count         INT            NOT NULL CONSTRAINT df_inv_present DEFAULT 0,
    missing_count         INT            NOT NULL CONSTRAINT df_inv_missing DEFAULT 0,
    extra_count           INT            NOT NULL CONSTRAINT df_inv_extra DEFAULT 0,
    wrong_location_count  INT            NOT NULL CONSTRAINT df_inv_wrong DEFAULT 0,
    created_at            DATETIME2      NOT NULL CONSTRAINT df_inventory_session_created DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    updated_at            DATETIME2      NOT NULL CONSTRAINT df_inventory_session_updated DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    CONSTRAINT ck_inventory_session_status CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'CANCELLED'))
);

-- ---------------------------------------------------------------- inventory_items
IF OBJECT_ID(N'dbo.inventory_items', N'U') IS NULL
CREATE TABLE dbo.inventory_items (
    id                      BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_inventory_items PRIMARY KEY,
    session_id              BIGINT        NOT NULL CONSTRAINT fk_inventory_item_session REFERENCES dbo.inventory_sessions(id),
    asset_id                BIGINT        NOT NULL CONSTRAINT fk_inventory_item_asset REFERENCES dbo.assets(id),
    registered_location_id  BIGINT        NULL CONSTRAINT fk_inventory_item_reg_location REFERENCES dbo.locations(id),
    expected                BIT           NOT NULL CONSTRAINT df_inventory_item_expected DEFAULT 1,
    scanned                 BIT           NOT NULL CONSTRAINT df_inventory_item_scanned DEFAULT 0,
    scanned_at              DATETIME2     NULL,
    scanned_by_id           BIGINT        NULL CONSTRAINT fk_inventory_item_scanned_by REFERENCES dbo.users(id),
    result                  VARCHAR(20)   NOT NULL CONSTRAINT df_inventory_item_result DEFAULT 'PENDING',
    note                    NVARCHAR(500) NULL,
    created_at              DATETIME2     NOT NULL CONSTRAINT df_inventory_item_created DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    updated_at              DATETIME2     NOT NULL CONSTRAINT df_inventory_item_updated DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    CONSTRAINT uq_inventory_item_session_asset UNIQUE (session_id, asset_id),
    CONSTRAINT ck_inventory_item_result CHECK (result IN ('PENDING', 'PRESENT', 'MISSING', 'EXTRA', 'WRONG_LOCATION'))
);

-- ---------------------------------------------------------------- procurement_requests (purchase / disposal / maintenance proposals, approved by ADMIN)
IF OBJECT_ID(N'dbo.procurement_requests', N'U') IS NULL
CREATE TABLE dbo.procurement_requests (
    id               BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_procurement PRIMARY KEY,
    type             VARCHAR(20)    NOT NULL,
    title            NVARCHAR(200)  NOT NULL,
    asset_id         BIGINT         NULL CONSTRAINT fk_procurement_asset REFERENCES dbo.assets(id),
    category_id      BIGINT         NULL CONSTRAINT fk_procurement_category REFERENCES dbo.categories(id),
    quantity         INT            NOT NULL CONSTRAINT df_procurement_qty DEFAULT 1,
    estimated_cost   DECIMAL(18,2)  NULL,
    reason           NVARCHAR(1000) NULL,
    status           VARCHAR(20)    NOT NULL CONSTRAINT df_procurement_status DEFAULT 'PENDING',
    requested_by_id  BIGINT         NOT NULL CONSTRAINT fk_procurement_requested_by REFERENCES dbo.users(id),
    reviewed_by_id   BIGINT         NULL CONSTRAINT fk_procurement_reviewed_by REFERENCES dbo.users(id),
    reviewed_at      DATETIME2      NULL,
    review_note      NVARCHAR(500)  NULL,
    created_at       DATETIME2      NOT NULL CONSTRAINT df_procurement_created DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    updated_at       DATETIME2      NOT NULL CONSTRAINT df_procurement_updated DEFAULT CONVERT(DATETIME2, SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00')),
    CONSTRAINT ck_procurement_type   CHECK (type IN ('PURCHASE', 'DISPOSAL', 'MAINTENANCE')),
    CONSTRAINT ck_procurement_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT ck_procurement_qty    CHECK (quantity > 0)
);

-- =====================================================================================
-- Indexes
-- =====================================================================================
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ux_assets_qr_token' AND object_id = OBJECT_ID(N'dbo.assets'))
CREATE UNIQUE INDEX ux_assets_qr_token ON dbo.assets(qr_token);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_assets_status' AND object_id = OBJECT_ID(N'dbo.assets'))
CREATE INDEX ix_assets_status ON dbo.assets(status) INCLUDE (deleted);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_assets_category' AND object_id = OBJECT_ID(N'dbo.assets'))
CREATE INDEX ix_assets_category ON dbo.assets(category_id);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_assets_location' AND object_id = OBJECT_ID(N'dbo.assets'))
CREATE INDEX ix_assets_location ON dbo.assets(location_id);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_assets_health_level' AND object_id = OBJECT_ID(N'dbo.assets'))
CREATE INDEX ix_assets_health_level ON dbo.assets(health_level);

-- Business rule: at most one open (ACTIVE / OVERDUE) loan per asset.
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ux_loans_open_asset' AND object_id = OBJECT_ID(N'dbo.loans'))
CREATE UNIQUE INDEX ux_loans_open_asset ON dbo.loans(asset_id) WHERE returned_at IS NULL;

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_loans_status_due' AND object_id = OBJECT_ID(N'dbo.loans'))
CREATE INDEX ix_loans_status_due ON dbo.loans(status, due_date);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_loans_borrower' AND object_id = OBJECT_ID(N'dbo.loans'))
CREATE INDEX ix_loans_borrower ON dbo.loans(borrower_id);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_loans_asset' AND object_id = OBJECT_ID(N'dbo.loans'))
CREATE INDEX ix_loans_asset ON dbo.loans(asset_id, issued_at);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_loans_issued_at' AND object_id = OBJECT_ID(N'dbo.loans'))
CREATE INDEX ix_loans_issued_at ON dbo.loans(issued_at);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_loan_ext_loan_status' AND object_id = OBJECT_ID(N'dbo.loan_extension_requests'))
CREATE INDEX ix_loan_ext_loan_status ON dbo.loan_extension_requests(loan_id, status);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_damage_asset_status' AND object_id = OBJECT_ID(N'dbo.damage_reports'))
CREATE INDEX ix_damage_asset_status ON dbo.damage_reports(asset_id, status);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_maintenance_asset' AND object_id = OBJECT_ID(N'dbo.maintenance_records'))
CREATE INDEX ix_maintenance_asset ON dbo.maintenance_records(asset_id, performed_at);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_notifications_user_read' AND object_id = OBJECT_ID(N'dbo.notifications'))
CREATE INDEX ix_notifications_user_read ON dbo.notifications(user_id, is_read, created_at);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_notifications_loan_type' AND object_id = OBJECT_ID(N'dbo.notifications'))
CREATE INDEX ix_notifications_loan_type ON dbo.notifications(loan_id, type, created_at);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_audit_entity' AND object_id = OBJECT_ID(N'dbo.audit_logs'))
CREATE INDEX ix_audit_entity ON dbo.audit_logs(entity, entity_id);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_audit_created' AND object_id = OBJECT_ID(N'dbo.audit_logs'))
CREATE INDEX ix_audit_created ON dbo.audit_logs(created_at);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_health_asset_time' AND object_id = OBJECT_ID(N'dbo.health_history'))
CREATE INDEX ix_health_asset_time ON dbo.health_history(asset_id, computed_at);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_inventory_items_session' AND object_id = OBJECT_ID(N'dbo.inventory_items'))
CREATE INDEX ix_inventory_items_session ON dbo.inventory_items(session_id, result);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'ix_procurement_status' AND object_id = OBJECT_ID(N'dbo.procurement_requests'))
CREATE INDEX ix_procurement_status ON dbo.procurement_requests(status, created_at);
