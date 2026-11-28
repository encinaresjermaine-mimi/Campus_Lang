-- =====================================================================
-- Campus LostLink — MySQL Database Setup Script
-- Database Name: campus_lostlink
-- =====================================================================

-- 1. Create the database if it does not already exist
CREATE DATABASE IF NOT EXISTS campus_lostlink
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE campus_lostlink;

-- 2. Create the items table (Single-Table JPA Inheritance for LostItem & FoundItem)
-- Note: Spring Boot / Hibernate also creates and updates this schema automatically
-- via spring.jpa.hibernate.ddl-auto=update.
CREATE TABLE IF NOT EXISTS items (
    item_type      VARCHAR(31)   NOT NULL,
    item_id        BIGINT        NOT NULL AUTO_INCREMENT,
    item_name      VARCHAR(255)  NOT NULL,
    category       VARCHAR(255)  DEFAULT NULL,
    description    VARCHAR(1000) DEFAULT NULL,
    location       VARCHAR(255)  DEFAULT NULL,
    date_reported  DATE          DEFAULT NULL,
    status         VARCHAR(255)  DEFAULT 'OPEN',
    image_path     VARCHAR(255)  DEFAULT NULL,
    contact        VARCHAR(500)  DEFAULT NULL,
    PRIMARY KEY (item_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
