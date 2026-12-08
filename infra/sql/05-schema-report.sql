-- Base de datos de report-service (opcional: Hibernate ddl-auto=update tambien la crea sola).
-- Proyeccion de pedidos construida SOLO con eventos de Kafka.
CREATE DATABASE IF NOT EXISTS db_report;
USE db_report;

CREATE TABLE IF NOT EXISTS report_order (
  order_id BIGINT PRIMARY KEY,
  customer_email VARCHAR(255),
  status VARCHAR(20) NOT NULL,
  total DECIMAL(12,2) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  delivered_at DATETIME(6),
  INDEX idx_report_order_created (created_at)
);

CREATE TABLE IF NOT EXISTS report_order_item (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  order_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  product_name VARCHAR(120),
  quantity INT NOT NULL,
  unit_price DECIMAL(10,2),
  INDEX idx_report_item_order (order_id)
);

CREATE TABLE IF NOT EXISTS report_processed_event (
  event_id VARCHAR(64) PRIMARY KEY,
  processed_at DATETIME(6) NOT NULL
);
