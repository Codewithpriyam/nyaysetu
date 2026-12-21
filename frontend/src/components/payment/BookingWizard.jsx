import { useState } from 'react';
import { useUser } from '@clerk/clerk-react';
import { Link } from 'react-router-dom';
import api from '@/services/api';
import { loadCheckout } from '@/services/checkout';
import { ALL_CATEGORIES } from '@/constants/legalCategories';
import { ROUTES } from '@/constants/routes';

const steps = ['Client details', 'Legal issue', 'Documents', 'Booking summary', 'Razorpay payment'];
const input = 'block w-full mt-2 bg-ct-void rounded-xl border border-ct-gold/30 p-3 text-ct-ivory focus:border-ct-gold';
const button = 'glass-button glass-button-primary px-6 py-3 disabled:opacity-50';

export default function BookingWizard({ profile, close }) {
  const { user } = useUser();
  const [step, setStep] = useState(0);
  const [data, setData] = useState({ name: user?.fullName || '', email: user?.primaryEmailAddress?.emailAddress || '' });
  const [files, setFiles] = useState([]);
  const [draft, setDraft] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [confirmation, setConfirmation] = useState(null);
  const [paid, setPaid] = useState(false);
  const path = '/bookings/' + draft?.id;

  function field(name, label, attrs = {}) {
    return <label>{label}<input className={input} required value={(name === 'email' && user?.primaryEmailAddress?.emailAddress) || data[name] || ''} {...attrs}
      onChange={event => setData({ ...data, [name]: event.target.value })} /></label>;
  }

  async function verify(result) {
    setBusy(true);
    setConfirmation(result);
    try {
      await api.post(path + '/confirm', result);
      setPaid(true);
    } catch {
      setError('Payment verification is pending. Check My Consultation Bookings before retrying verification. Do not pay again.');
    } finally { setBusy(false); }
  }

  async function next(event) {
    event.preventDefault();
    if (busy) return;
    setError('');
    if (step === 4 && confirmation) return verify(confirmation);
    setBusy(true);
    try {
      if (step === 2) {
        const form = new FormData();
        form.append('details', new Blob([JSON.stringify({ ...data, email: user?.primaryEmailAddress?.emailAddress || data.email, lawyerId: profile.id })], { type: 'application/json' }));
        files.forEach(file => form.append('files', file));
        setDraft(await api.post('/bookings', form, { headers: { 'Content-Type': 'multipart/form-data' }, timeout: 60000 }));
      }
      if (step === 4) {
        const order = await api.post(path + '/order');
        await loadCheckout();
        const checkout = new window.Razorpay({
          ...order, name: 'NyayaSetu', description: draft.advocate, theme: { color: '#FE7F2D' },
          prefill: { name: draft.name, email: draft.email, contact: draft.mobile },
          handler: verify, modal: { ondismiss: () => setBusy(false) },
        });
        checkout.open();
        return;
      }
      setStep(step + 1);
    } catch (err) {
      setError(err.status === 404 ? 'This checkout is no longer available. Return to Documents and review your booking again.'
        : err.status === 503 ? 'Razorpay test checkout is awaiting configuration. No payment was taken.'
        : err.status === 400 ? 'Check your verified email, contact details and document contents.' : err.message);
    }
    setBusy(false);
  }

  return <main className="min-h-screen pt-32 pb-16 px-4 bg-ct-void text-ct-ivory">
    <form onSubmit={next} className="court-card-surface mx-auto max-w-3xl p-6 md:p-10 space-y-6">
      <div className="flex gap-2">{steps.map((title,i) => <span key={title} className={'flex-1 rounded h-1 ' + (i <= step ? 'bg-ct-gold' : 'bg-white/15')} />)}</div>
      <p className="text-ct-gold text-sm">Step {step + 1} of 5 &middot; {profile.name}</p>
      <h1 className="font-calluna text-4xl">{paid ? 'Consultation requested' : steps[step]}</h1>
      {step === 0 && <div className="grid gap-5 sm:grid-cols-2">
        {field('name','Full name',{ maxLength: 100 })}
        {field('email','Verified account email',{ type: 'email', readOnly: !!user?.primaryEmailAddress })}
        {field('mobile','Mobile number',{ type: 'tel', pattern: '(\\+91)?[6-9][0-9]{9}', placeholder: '10 digits or +91 prefix' })}
        {field('city','City',{ maxLength: 100 })}
        {field('address','Complete address',{ maxLength: 255 })}
        {field('pin','PIN code',{ inputMode: 'numeric', pattern: '[1-9][0-9]{5}' })}
      </div>}
      {step === 1 && <div className="grid gap-5">
        <label>Legal category<select required className={input} value={data.category || ''} onChange={e => setData({...data,category:e.target.value})}>
          <option value="">Choose a category</option>{ALL_CATEGORIES.map(c => <option key={c.id}>{c.title}</option>)}<option>Other</option>
        </select></label>
        {field('subject','Subject of legal issue',{ maxLength: 180 })}
        <label>Detailed description<textarea className={input} required maxLength={2000} rows={6} value={data.problem || ''}
          onChange={e => setData({...data,problem:e.target.value})} /></label>
      </div>}
      {step === 2 && <div>
        <label>Optional supporting documents &middot; Up to 5 files, 5 MB each
          <input type="file" multiple accept=".pdf,.jpg,.jpeg,.png,.doc,.docx" className={input}
            onChange={e => {
              const all = [...files,...e.target.files];
              e.target.value = '';
              if (all.length > 5 || all.some(item => !item.size || item.size > 5242880)) return setError('Select up to five nonempty files of 5 MB each.');
              setError(''); setFiles(all);
            }} />
        </label>
        <p className="text-ct-muted mt-2">PDF, JPG, JPEG, PNG, DOC or DOCX</p>
        {files.map((file,i) => <button className="block mt-3 text-ct-gold break-all" key={i} type="button"
          onClick={() => setFiles(files.filter((_,j) => i !== j))}>Remove &middot; {file.name}</button>)}
      </div>}
      {step >= 3 && <div className="space-y-3 break-words">
        <p>Booking ID {draft.id}</p>
        <p>{draft.advocate} &middot; {draft.minutes} minutes &middot; Fee INR {(draft.amount/100).toFixed(2)}</p>
        {step === 3 && <>
          <p>{draft.name} &middot; {draft.email} &middot; {draft.mobile}<br/>{draft.address}, {draft.city} {draft.pin}</p>
          <strong>{draft.category} &middot; {draft.subject}</strong>
          <p className="whitespace-pre-wrap">{draft.problem}</p>
          <p>Documents &middot; {Object.values(draft.files).join(', ') || 'None'}</p>
        </>}
        <p className="text-xl text-ct-gold">{paid ? 'Payment verified' : 'Total payable'} &middot; INR {(draft.amount/100).toFixed(2)}</p>
        {step === 4 && <p>Razorpay test mode &middot; No real funds are transferred.</p>}
      </div>}
      {error && <p role="alert" className="text-orange-300">{error}</p>}
      {paid || confirmation ? <Link to={ROUTES.CONSULTATIONS} className="text-ct-gold">My Consultation Bookings &rarr;</Link> : null}
      {!paid && <div className="flex flex-wrap gap-5 justify-between">
        {!confirmation && <button disabled={busy} type="button" onClick={() => { setError(''); if (step) setStep(step-1); else close(); }}>Back</button>}
        <button disabled={busy} className={button}>{busy ? 'Please wait...' : confirmation ? 'Retry verification' :
          ['Continue','Continue','Review booking','Continue to payment','Pay with Razorpay'][step]}</button>
      </div>}
    </form>
  </main>;
}
