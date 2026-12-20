ALTER TABLE booking_checkouts
    ADD COLUMN schedule_version INT NOT NULL DEFAULT 0,
    ADD COLUMN feedback VARCHAR(1500);

CREATE TABLE booking_mail (
    id VARCHAR(90) PRIMARY KEY,
    booking_id VARCHAR(36) NOT NULL,
    kind VARCHAR(64) NOT NULL,
    revision INT NOT NULL,
    state VARCHAR(64) NOT NULL,
    due_at DATETIME(6) NOT NULL,
    first_attempt DATETIME(6),
    updated_at DATETIME(6) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    error_code VARCHAR(100),
    provider_id VARCHAR(255) UNIQUE,
    recipient_hash VARCHAR(64),
    FOREIGN KEY (booking_id) REFERENCES booking_checkouts(id),
    UNIQUE (booking_id,kind,revision),
    INDEX due_mail (state,due_at)
);

-- Preserve previously unsent notifications without replaying accepted mail.
INSERT INTO booking_mail (id,booking_id,kind,revision,state,due_at,updated_at)
SELECT CONCAT(id,'-',status,'-0'),id,status,0,delivery,
       UTC_TIMESTAMP()+INTERVAL 330 MINUTE,UTC_TIMESTAMP()+INTERVAL 330 MINUTE
FROM booking_checkouts
WHERE status IN ('SCHEDULED','REJECTED') AND delivery IN ('QUEUED','FAILED','TEST_BLOCKED')
AND paid_at IS NOT NULL;

INSERT INTO booking_mail (id,booking_id,kind,revision,state,due_at,updated_at)
SELECT CONCAT(b.id,'-',r.kind,'-0'),b.id,r.kind,0,'QUEUED',
       TIMESTAMPADD(HOUR,-r.lead_hours,b.scheduled_at),UTC_TIMESTAMP()+INTERVAL 330 MINUTE
FROM booking_checkouts b CROSS JOIN
    (SELECT 'REMINDER_24H' AS kind,24 AS lead_hours UNION ALL SELECT 'REMINDER_1H',1) r
WHERE b.status='SCHEDULED' AND b.paid_at IS NOT NULL
AND TIMESTAMPADD(HOUR,-r.lead_hours,b.scheduled_at)>UTC_TIMESTAMP()+INTERVAL 330 MINUTE;
