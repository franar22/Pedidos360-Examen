-- Base de datos de audit-service (opcional: Hibernate ddl-auto=update tambien la crea sola).
-- Linea de tiempo: quien / que / cuando / desde donde. Poblada SOLO por el consumidor Kafka.
CREATE DATABASE IF NOT EXISTS db_audit;
USE db_audit;

CREATE TABLE IF NOT EXISTS audit_event (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  event_id VARCHAR(64) NOT NULL UNIQUE,
  order_id BIGINT NOT NULL,
  event_type VARCHAR(40) NOT NULL,
  previous_status VARCHAR(20),
  status VARCHAR(20) NOT NULL,
  actor_id VARCHAR(100),
  actor_email VARCHAR(255),
  customer_email VARCHAR(255),
  source VARCHAR(60) NOT NULL,
  kafka_topic VARCHAR(120),
  kafka_partition INT,
  kafka_offset BIGINT,
  occurred_at DATETIME(6) NOT NULL,
  recorded_at DATETIME(6) NOT NULL,
  INDEX idx_audit_order (order_id),
  INDEX idx_audit_occurred (occurred_at)
);
