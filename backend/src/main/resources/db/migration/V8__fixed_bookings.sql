ALTER TABLE lawyer_profiles ADD COLUMN specialization VARCHAR(255);
ALTER TABLE consultations ADD COLUMN booking_id VARCHAR(36) UNIQUE;

CREATE TABLE booking_policy (
    id INT PRIMARY KEY,
    basis_points INT NOT NULL
);

CREATE TABLE booking_checkouts (
    id VARCHAR(36) PRIMARY KEY,
    client_id BIGINT NOT NULL,
    lawyer_id BIGINT NOT NULL,
    advocate VARCHAR(255) NOT NULL,
    specialization VARCHAR(255),
    name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL,
    mobile VARCHAR(255) NOT NULL,
    city VARCHAR(255) NOT NULL,
    address VARCHAR(255) NOT NULL,
    pin VARCHAR(255) NOT NULL,
    category VARCHAR(255) NOT NULL,
    subject VARCHAR(255) NOT NULL,
    problem VARCHAR(2000) NOT NULL,
    minutes INT NOT NULL,
    amount BIGINT NOT NULL,
    commission BIGINT NOT NULL,
    order_id VARCHAR(255) UNIQUE,
    payment_id VARCHAR(255) UNIQUE,
    consultation_id BIGINT UNIQUE,
    status VARCHAR(255) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    paid_at DATETIME(6),
    decided_at DATETIME(6),
    scheduled_at DATETIME(6),
    completed_at DATETIME(6),
    meeting VARCHAR(255),
    instructions VARCHAR(1500),
    reason VARCHAR(1500),
    refund VARCHAR(255),
    refund_id VARCHAR(255),
    refund_key VARCHAR(255),
    delivery VARCHAR(255),
    complaint VARCHAR(1500),
    resolution VARCHAR(1500),
    FOREIGN KEY (client_id) REFERENCES users(id),
    FOREIGN KEY (lawyer_id) REFERENCES lawyer_profiles(id),
    FOREIGN KEY (consultation_id) REFERENCES consultations(id),
    INDEX (delivery),
    INDEX (lawyer_id, paid_at),
    INDEX (client_id, paid_at)
);
CREATE TABLE booking_content (
    id VARCHAR(36) PRIMARY KEY,
    bytes LONGBLOB NOT NULL
);
CREATE TABLE booking_files (
    booking_id VARCHAR(36) NOT NULL,
    file_id VARCHAR(36) PRIMARY KEY,
    filename VARCHAR(255) NOT NULL,
    FOREIGN KEY (booking_id) REFERENCES booking_checkouts(id),
    FOREIGN KEY (file_id) REFERENCES booking_content(id)
);
