-- Keep historical payment methods intact.
ALTER TABLE payments ALTER COLUMN payment_method SET DEFAULT 'RAZORPAY';
