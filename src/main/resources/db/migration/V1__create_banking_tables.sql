CREATE TABLE customers (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    display_name VARCHAR(80) NOT NULL,
    email VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE accounts (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    customer_id BIGINT NOT NULL UNIQUE,
    account_number CHAR(12) NOT NULL UNIQUE,
    balance DECIMAL(15,2) NOT NULL,
    CONSTRAINT fk_account_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
    CONSTRAINT chk_account_balance CHECK (balance >= 0)
) ENGINE=InnoDB;

CREATE TABLE bank_transfers (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    sender_id BIGINT NOT NULL,
    recipient_id BIGINT NOT NULL,
    request_id CHAR(36) NOT NULL,
    amount DECIMAL(15,2) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_transfer_sender FOREIGN KEY (sender_id) REFERENCES accounts(id),
    CONSTRAINT fk_transfer_recipient FOREIGN KEY (recipient_id) REFERENCES accounts(id),
    CONSTRAINT uq_transfer_request UNIQUE (sender_id, request_id),
    CONSTRAINT chk_transfer_amount CHECK (amount > 0),
    CONSTRAINT chk_transfer_accounts CHECK (sender_id <> recipient_id),
    INDEX idx_sender_history (sender_id, id),
    INDEX idx_recipient_history (recipient_id, id)
) ENGINE=InnoDB;
