import BookingCenter from '@/components/BookingCenter';
import download from '@/services/download';
import { useState, useEffect } from 'react';
import BentoTilt from '@/components/common/BentoTilt';
import { HiCheck, HiX, HiVideoCamera } from 'react-icons/hi';
import { formatCurrency } from '@/utils';
import apiClient from '@/services/api';

const LawyerRequestsPage = () => {
  const [payments, setPayments]               = useState([]);
  const [activeModal, setActiveModal]         = useState(null);
  const [scheduledAt, setScheduledAt]         = useState('');
  const [meetLink, setMeetLink]               = useState('');
  const [provider, setProvider]               = useState('GOOGLE_MEET');
  const [actionAlert, setActionAlert]         = useState('');

  useEffect(() => {
    let isMounted = true;
    apiClient.get('/lawyer/payments')
      .then((res) => {
        if (isMounted && Array.isArray(res)) {
          setPayments(res.filter(row => !row.bookingId));
        }
      })
      .catch(() => {});
    return () => { isMounted = false; };
  }, []);

  const handleScheduleMeeting = async (e) => {
    e.preventDefault();
    if (!activeModal || !scheduledAt) return;

    try {
      const path = '/lawyer/consultations/' + activeModal.consultationId;
      await apiClient.patch(path + '/schedule', { scheduledAt });
      await apiClient.patch(path + '/meet-link', { meetLink, provider });
      setActionAlert('Meeting link saved.');
    } catch (err) {
      setActionAlert(err.message);
      return;
    }

    setActiveModal(null);
    setTimeout(() => setActionAlert(''), 5000);
  };

  return (
    <div className="min-h-screen bg-ct-void text-ct-ivory pt-28 pb-20">
      <div className="section-container max-w-5xl mx-auto">
        <BookingCenter role="lawyer" initial="PENDING" />


        {/* Action Feedback Alert */}
        {actionAlert && (
          <div className="mb-6 rounded-2xl border border-emerald-400/40 bg-emerald-400/10 p-4 text-center text-xs font-bold text-emerald-400 shadow-md">
            {actionAlert}
          </div>
        )}

        {payments.length > 0 && (
          <div className="space-y-6">
            <h2 className="font-calluna text-2xl text-ct-ivory">Earlier consultations</h2>
            {payments.map((p) => (
              <BentoTilt key={p.id} tiltAmount={3}>
                <div className="court-card-surface p-7 border border-ct-gold/30 flex flex-wrap items-center justify-between gap-6">
                  <div>
                    <div className="flex items-center gap-2 mb-1">
                      {p.paymentScreenshot && <button className="underline" onClick={() => download('/payments/' + p.id + '/screenshot', p.paymentScreenshot)}>Download proof</button>}
                      <span className="font-mono text-xs font-bold text-ct-gold">Payment #{p.id}</span>
                      <span className={`rounded-full px-2.5 py-0.5 font-inter text-[8px] uppercase tracking-widest font-bold ${
                        p.status === 'VERIFIED' ? 'bg-emerald-400/10 text-emerald-400 border border-emerald-400/30' : 'bg-amber-400/10 text-amber-400 border border-amber-400/30'
                      }`}>
                        STATUS: {p.status}
                      </span>
                    </div>

                    <h3 className="font-calluna text-2xl font-bold text-ct-ivory mt-1">{p.userName || 'Client User'}</h3>
                    <p className="font-inter text-xs text-ct-muted">{p.userEmail}</p>

                    <div className="flex flex-wrap items-center gap-4 mt-3 font-inter text-[10px] uppercase tracking-wider text-ct-ivory/80">
                      <span>💰 Amount: {formatCurrency(p.amount)}</span>
                      <span>📅 Submitted: {p.createdAt ? p.createdAt.substring(0, 10) : 'Today'}</span>
                    </div>
                  </div>

                  <div className="flex flex-wrap items-center gap-3">
                    <button
                      disabled={p.status !== 'VERIFIED'} onClick={() => setActiveModal(p)}
                      className="flex items-center gap-1.5 rounded-xl bg-ct-gold px-4 py-2.5 font-inter text-xs font-bold uppercase tracking-widest text-ct-void shadow-gold-glow hover:bg-ct-gold-light transition-all"
                    >
                      <HiVideoCamera size={16} />
                      <span>Schedule Call</span>
                    </button>
                  </div>
                </div>
              </BentoTilt>
            ))}
          </div>
        )}

      </div>

      {/* ─── MEETING SCHEDULING MODAL ───────────────────────────────────────── */}
      {activeModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/80 p-4 backdrop-blur-md">
          <div className="court-card-surface max-w-lg w-full p-7 border border-ct-gold/50 shadow-2xl relative animate-in fade-in zoom-in duration-200">
            <button
              onClick={() => setActiveModal(null)}
              className="absolute top-4 right-4 text-ct-muted hover:text-ct-ivory"
            >
              <HiX size={20} />
            </button>

            <div className="mb-5">
              <span className="rounded-full border border-ct-gold/40 bg-ct-gold/10 px-3 py-1 font-inter text-[9px] uppercase tracking-widest text-ct-gold font-bold">
                SCHEDULE VIDEO CONSULTATION
              </span>
              <h3 className="font-calluna text-2xl font-bold text-ct-ivory mt-2">
                Consultation Call with {activeModal.userName}
              </h3>
              <p className="font-inter text-xs text-ct-muted mt-1">
                Enter scheduled date/time and provide Google Meet join link.
              </p>
            </div>

            <form onSubmit={handleScheduleMeeting} className="space-y-4">
              <div>
                <label className="font-inter text-[10px] uppercase tracking-widest text-ct-gold font-bold block mb-1">
                  Meeting Provider
                </label>
                <select
                  value={provider}
                  onChange={(e) => setProvider(e.target.value)}
                  className="w-full rounded-xl border border-ct-gold/30 bg-ct-void px-4 py-2.5 font-inter text-xs text-ct-ivory focus:border-ct-gold focus:outline-none"
                >
                  <option value="GOOGLE_MEET">Google Meet</option>
                  <option value="ZOOM">Zoom Cloud Meetings</option>
                  <option value="TEAMS">Microsoft Teams</option>
                  <option value="JITSI">Jitsi Meet</option>
                </select>
              </div>

              <div>
                <label className="font-inter text-[10px] uppercase tracking-widest text-ct-gold font-bold block mb-1">
                  Scheduled Date & Time <span className="text-red-400">*</span>
                </label>
                <input
                  type="datetime-local"
                  required
                  value={scheduledAt}
                  onChange={(e) => setScheduledAt(e.target.value)}
                  className="w-full rounded-xl border border-ct-gold/40 bg-ct-void px-4 py-2.5 font-mono text-xs text-ct-ivory focus:border-ct-gold focus:outline-none"
                />
              </div>

              <div>
                <label className="font-inter text-[10px] uppercase tracking-widest text-ct-gold font-bold block mb-1">
                  Meeting Join Link
                </label>
                <input
                  type="url"
                  required
                  value={meetLink}
                  onChange={(e) => setMeetLink(e.target.value)}
                  placeholder="https://meet.google.com/..."
                  className="w-full rounded-xl border border-ct-gold/30 bg-ct-void px-4 py-2.5 font-inter text-xs text-ct-ivory focus:border-ct-gold focus:outline-none"
                />
              </div>

              <button
                type="submit"
                className="w-full flex items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-[#FE7F2D] to-[#E86B1A] py-3 font-inter text-xs font-bold uppercase tracking-widest text-black shadow-gold-glow hover:opacity-90 transition-all"
              >
                <HiCheck size={18} />
                <span>Confirm & Activate Meeting Link</span>
              </button>
            </form>

          </div>
        </div>
      )}

    </div>
  );
};

export default LawyerRequestsPage;
