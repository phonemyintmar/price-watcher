-- Price Watcher schema (PostgreSQL 15+; uses UNIQUE NULLS NOT DISTINCT).
-- Plain DDL, no migration tool. Idempotent: safe to re-run; it never drops or alters existing objects.
-- Apply (from backend/):
--   docker exec -i -e PGPASSWORD=postgres my-postgres psql -U postgres -d price_watcher -v ON_ERROR_STOP=1 < src/main/resources/db/schema.sql
-- Hibernate only validates against this schema (spring.jpa.hibernate.ddl-auto=validate); it never creates or alters it.
-- Enum-like columns hold the Java enum names (UPPER_CASE) and are guarded by CHECK constraints.
-- Money columns are baht (THB), not satang.

-- A product (or Shein size/variant) being watched. One shared watchlist for web and Telegram.
CREATE TABLE IF NOT EXISTS watched_item (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    platform          VARCHAR(16)   NOT NULL CHECK (platform IN ('LAZADA', 'SHOPEE', 'SHEIN')),
    url               TEXT          NOT NULL,  -- canonical url (short links resolved, query dropped)
    variant           TEXT,                    -- Shein size; null for other platforms
    title             TEXT          NOT NULL,
    image_url         TEXT,
    shop              TEXT,
    category          VARCHAR(16)   NOT NULL CHECK (category IN ('CLOTHING', 'ELECTRONICS', 'HOME', 'BEAUTY', 'OTHER')),
    current_price     NUMERIC(12, 2),          -- null until the first successful check
    original_price    NUMERIC(12, 2),          -- advertised "was" price
    target_price      NUMERIC(12, 2) CHECK (target_price > 0),
    in_stock          BOOLEAN       NOT NULL DEFAULT TRUE,
    listing_status    VARCHAR(16)   NOT NULL DEFAULT 'ACTIVE' CHECK (listing_status IN ('ACTIVE', 'REMOVED', 'PARSER_BROKEN')),
    removal_dismissed BOOLEAN       NOT NULL DEFAULT FALSE,
    notes             TEXT          NOT NULL DEFAULT '',
    last_checked_at   TIMESTAMPTZ,
    last_success_at   TIMESTAMPTZ,
    last_error        TEXT,
    snoozed_until     TIMESTAMPTZ,             -- may be in the past (expired snooze)
    muted             BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    -- 409 "already watching": same canonical url and same variant (two null variants count as equal)
    CONSTRAINT uq_watched_item_url_variant UNIQUE NULLS NOT DISTINCT (url, variant)
);

-- One row per check result. price is null when the check found no price (feeds the scraper-broken streak);
-- the history API only returns rows with a price.
CREATE TABLE IF NOT EXISTS price_observation (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    item_id     BIGINT         NOT NULL REFERENCES watched_item (id) ON DELETE CASCADE,
    observed_at TIMESTAMPTZ    NOT NULL,
    price       NUMERIC(12, 2),
    in_stock    BOOLEAN        NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_price_observation_item_time ON price_observation (item_id, observed_at);

-- Alert rules of an item, kept in saved order (position). Several rules of one kind are allowed.
CREATE TABLE IF NOT EXISTS alert_rule (
    id       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    item_id  BIGINT           NOT NULL REFERENCES watched_item (id) ON DELETE CASCADE,
    position INT              NOT NULL,
    kind     VARCHAR(32)      NOT NULL CHECK (kind IN ('AT_OR_BELOW_TARGET', 'PERCENT_DROP', 'ALL_TIME_LOW', 'BACK_IN_STOCK', 'PRICE_INCREASE')),
    enabled  BOOLEAN          NOT NULL,
    percent  DOUBLE PRECISION,  -- PERCENT_DROP only, 1..90 (fractions allowed by the contract)
    CONSTRAINT ck_alert_rule_percent CHECK (
        (kind = 'PERCENT_DROP' AND percent BETWEEN 1 AND 90) OR (kind <> 'PERCENT_DROP' AND percent IS NULL)),
    CONSTRAINT uq_alert_rule_item_position UNIQUE (item_id, position)
);

-- Alert engine memory per item, so alerts fire on transitions only (dedup). Not exposed by the API.
CREATE TABLE IF NOT EXISTS item_alert_state (
    item_id                   BIGINT         PRIMARY KEY REFERENCES watched_item (id) ON DELETE CASCADE,
    target_condition_active   BOOLEAN        NOT NULL DEFAULT FALSE,  -- price <= target at last check; re-arms when above
    last_alerted_all_time_low NUMERIC(12, 2),                         -- ATL alert fires only for a strictly lower price
    last_in_stock             BOOLEAN,                                -- back-in-stock fires on false -> true
    last_observed_price       NUMERIC(12, 2),                         -- previous check's price (PERCENT_DROP / PRICE_INCREASE)
    consecutive_no_price      INT            NOT NULL DEFAULT 0 CHECK (consecutive_no_price >= 0),
    scraper_broken_alerted    BOOLEAN        NOT NULL DEFAULT FALSE   -- once per no-price streak
);

CREATE TABLE IF NOT EXISTS compare_group (
    id   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name TEXT NOT NULL CHECK (btrim(name) <> '')
);

-- Group membership in group order (cheapest ties are listed in this order).
-- Deleting an item removes it from every group; groups may then hold fewer than 2 items.
CREATE TABLE IF NOT EXISTS compare_group_item (
    group_id BIGINT NOT NULL REFERENCES compare_group (id) ON DELETE CASCADE,
    item_id  BIGINT NOT NULL REFERENCES watched_item (id) ON DELETE CASCADE,
    position INT    NOT NULL,
    PRIMARY KEY (group_id, item_id)
);
CREATE INDEX IF NOT EXISTS ix_compare_group_item_item ON compare_group_item (item_id);

-- Backend browser login session per platform; always exactly one row per platform.
CREATE TABLE IF NOT EXISTS platform_session (
    platform         VARCHAR(16) PRIMARY KEY CHECK (platform IN ('LAZADA', 'SHOPEE', 'SHEIN')),
    status           VARCHAR(32) NOT NULL DEFAULT 'NOT_LOGGED_IN'
                     CHECK (status IN ('LOGGED_IN', 'EXPIRED', 'NOT_LOGGED_IN', 'LOGIN_IN_PROGRESS')),
    last_verified_at TIMESTAMPTZ,
    account_label    TEXT,
    login_started_at TIMESTAMPTZ  -- when the current LOGIN_IN_PROGRESS began
);
INSERT INTO platform_session (platform) VALUES ('LAZADA'), ('SHOPEE'), ('SHEIN') ON CONFLICT DO NOTHING;

-- Singleton (id = 1). Limits mirror the API validation.
CREATE TABLE IF NOT EXISTS schedule_settings (
    id                 SMALLINT         PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    interval_hours     DOUBLE PRECISION NOT NULL DEFAULT 5 CHECK (interval_hours BETWEEN 4 AND 6),
    jitter_seconds_min INT              NOT NULL DEFAULT 30 CHECK (jitter_seconds_min >= 0),
    jitter_seconds_max INT              NOT NULL DEFAULT 300 CHECK (jitter_seconds_max <= 900),
    sale_mode          BOOLEAN          NOT NULL DEFAULT FALSE,
    sale_mode_until    TIMESTAMPTZ,
    CONSTRAINT ck_schedule_jitter_order CHECK (jitter_seconds_min <= jitter_seconds_max)
);
INSERT INTO schedule_settings (id) VALUES (1) ON CONFLICT DO NOTHING;

-- Singleton (id = 1): Telegram long-poll offset. The chat allow-list lives in config, not here.
CREATE TABLE IF NOT EXISTS telegram_state (
    id             SMALLINT PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    last_update_id BIGINT   NOT NULL DEFAULT 0  -- highest Telegram update_id handled; next poll uses +1
);
INSERT INTO telegram_state (id) VALUES (1) ON CONFLICT DO NOTHING;
