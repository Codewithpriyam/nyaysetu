import { useEffect, useState } from 'react';
import api from '@/services/api';
import { formatCurrency } from '@/utils';

import { loadCheckout } from '@/services/checkout';

export default function Checkout({ isOpen, consultationId, onClose, onSuccess, amount }) {
  return isOpen && consultationId ? <Payment key={consultationId} {...{ consultationId, onClose, onSuccess, amount }} /> : null;
}

function Payment({ consultationId, onClose, onSuccess, amount }) {
  const [existing, setExisting] = useState();
  const [enabled, setEnabled] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [order, setOrder] = useState(null);
  const [receipt, setReceipt] = useState(null);
  const path = '/payments/razorpay/' + consultationId;

  useEffect(() => {
    api.get('/me/payments').then(rows => {
      const current = rows.find(p => p.consultationId === consultationId);
      setExisting(current || null);
    }).catch(err => setError(err.message));
    api.get('/payments/razorpay').then(setEnabled).catch(() => setEnabled(false));
  }, [consultationId]);

  async function run(action) {
    setError('');
    setBusy(true);
    try { await action(); }
    catch (err) { setError(err.raw?.response?.data?.message || err.message); }
    finally { setBusy(false); }
  }

  async function confirm(result) {
    setReceipt(result);
    await api.post(path + '/confirm', result);
    onSuccess();
  }

  async function razorpay() {
    await loadCheckout();
    const data = order || await api.post(path + '/order');
    setOrder(data);
    new window.Razorpay({ ...data, handler: result => run(() => confirm(result)) }).open();
  }

  const archived = existing && existing.paymentMethod !== 'RAZORPAY';
  return <div className="fixed inset-0 z-50 bg-black/70 grid place-items-center p-4">
    <section role="dialog" aria-modal="true" aria-label="Razorpay checkout"
      className="court-card-surface bg-ct-void max-w-md w-full p-7 text-ct-ivory space-y-5">
      <h2 className="font-calluna text-3xl">Razorpay test checkout</h2>
      <p>Consultation #{consultationId} &middot; {formatCurrency(amount)}</p>
      {error && <p role="alert">{error}</p>}
      {archived ? <p>This earlier payment is archived. Please contact support before making another booking.</p>
        : existing?.status === 'VERIFIED' ? <p>Payment already verified.</p>
        : !enabled ? <p>Test checkout is unavailable.</p>
        : <button className="glass-button glass-button-primary px-5 py-3" disabled={busy || existing === undefined}
          onClick={() => run(receipt ? () => confirm(receipt) : razorpay)}>
          {receipt ? 'Retry verification' : 'Pay with Razorpay'}
        </button>}
      <button className="block text-ct-gold" disabled={busy} onClick={onClose}>Close</button>
    </section>
  </div>;
}
