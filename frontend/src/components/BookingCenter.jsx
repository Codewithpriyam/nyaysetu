import { HiOutlineDownload } from 'react-icons/hi';
import { useCallback, useEffect, useState } from 'react';
import { useClerk } from '@clerk/clerk-react';
import { Link } from 'react-router-dom';
import { ROUTES } from '@/constants/routes';
import api from '@/services/api';
import download from '@/services/download';

const money = value => (value / 100).toLocaleString('en-IN',{ style:'currency', currency:'INR' });
const time = value => value?.replace('T',' ').slice(0,16) + ' IST';
const button = 'rounded-xl border border-ct-gold/40 text-ct-gold px-4 py-2 hover:bg-ct-gold/10 disabled:opacity-50';
const field = 'block w-full mt-1 rounded-xl bg-ct-void border border-white/20 p-3 text-ct-ivory';
const labels = { PENDING: 'Pending review', ACCEPTED: 'Accepted', SCHEDULED: 'Meeting scheduled', COMPLETED: 'Completed', REJECTED: 'Rejected', CANCELLED: 'Cancelled' };
const upcoming = b => b.status === 'SCHEDULED' && Date.parse(b.scheduledAt + '+05:30') + b.minutes * 60000 > Date.now();

function Message({ label, submit, disabled }) {
  return <details className="py-2"><summary className="cursor-pointer text-ct-gold">{label}</summary>
    <form onSubmit={e => { e.preventDefault(); submit({text:e.target.elements.message.value}); }}>
      <textarea required maxLength={1500} className={field+' mb-2'} name="message" aria-label={label}/>
      <button disabled={disabled} className={button}>Submit</button>
    </form>
  </details>;
}

function Schedule({ booking, submit, disabled }) {
  return <form className="grid gap-4 sm:grid-cols-2 border-t border-white/10 pt-5" onSubmit={e => {
    e.preventDefault();
    const {date,clock,minutes,meeting,instructions} = Object.fromEntries(new FormData(e.target));
    submit({scheduledAt:date+'T'+clock, minutes:Number(minutes), meeting, instructions});
  }}>
    <label>Meeting date<input className={field} required type="date" name="date" defaultValue={booking.scheduledAt?.slice(0,10)}/></label>
    <label>Meeting time (IST)<input className={field} required type="time" name="clock" defaultValue={booking.scheduledAt?.slice(11,16)}/></label>
    <label>Duration in minutes<input className={field} required min="1" max="480" type="number" name="minutes" defaultValue={booking.minutes}/></label>
    <label>Google Meet link<input className={field} required type="url" pattern="https://meet\.google\.com/[a-z]{3}-[a-z]{4}-[a-z]{3}" placeholder="https://meet.google.com/abc-defg-hij" name="meeting" defaultValue={booking.meeting || ''} /></label>
    <label className="sm:col-span-2">Additional instructions<textarea className={field} maxLength={1500} name="instructions" defaultValue={booking.instructions || ''} /></label>
    <button disabled={disabled} className={button}>SEND MEETING DETAILS</button>
  </form>;
}

function EmailHistory({ id, refresh }) {
  const [entries,setEntries] = useState([]);
  const [error,setError] = useState('');
  const path = '/admin/bookings/'+id+'/emails';
  const load = useCallback(async () => {
    try { setEntries(await api.get(path)); setError(''); }
    catch (err) { setError(err.message); }
  },[path]);
  async function retry(event) {
    try {
      await api.post(path+'/'+event+'/retry');
      await load();
      await refresh();
    } catch (err) { setError(err.status === 409 ? 'This notification is no longer eligible for retry.' : err.message); }
  }
  return <details onToggle={e => { if (e.currentTarget.open) load(); }}>
    <summary className="cursor-pointer text-ct-gold">Email delivery log</summary>
    {entries.map(entry => <div key={entry.id} className="py-2 text-sm border-t border-white/10">
      <p>{entry.kind.replaceAll('_',' ')} &middot; {entry.state.replaceAll('_',' ')} &middot; Attempts {entry.attempts}</p>
      <p>{entry.state === 'QUEUED' ? 'Due '+time(entry.dueAt) : time(entry.updatedAt)} {entry.errorCode} {entry.providerId}</p>
      {['FAILED','TEST_BLOCKED'].includes(entry.state) &&
        <button className={button} onClick={() => retry(entry.id)}>Retry this email</button>}
    </div>)}
    <button className="underline" onClick={load}>Refresh log</button>
    {error && <p role="alert">{error}</p>}
  </details>;
}

function BookingCard({ b, role, refresh, view, setView }) {
  const [busy,setBusy] = useState(false);
  const [error,setError] = useState('');
  const path = '/bookings/'+b.id;
  const future = b.status === 'SCHEDULED' && Date.parse(b.scheduledAt + '+05:30') > Date.now();
  useEffect(() => {
    if (window.location.hash === '#booking-'+b.id) document.getElementById('booking-'+b.id)?.scrollIntoView();
  },[b.id]);
  const lawyer = role === 'lawyer', admin = role === 'admin';
  async function act(action,body) {
    setBusy(true);
    setError('');
    try {
      await api.post((role === 'user' ? '' : '/'+role)+path+'/'+action,body);
      await refresh();
      if (action === 'accept') setView('ACCEPTED');
      if (action === 'cancel') setView('CANCELLED');
      if (action === 'schedule' || action === 'reschedule') setView('upcoming');
      if (action === 'reject') setView('REJECTED');
      if (action === 'complete') setView('COMPLETED');
    } catch (err) {
      setError(err.status === 409 ? 'Check the current booking status and choose a non-overlapping time.' :
        err.status === 400 ? 'Check required fields, future date, duration and Google Meet URL.' : err.message);
    } finally { setBusy(false); }
  }
  return <article id={'booking-'+b.id} className="scroll-mt-28 border-t border-white/15 py-5 space-y-3 break-words">
    <div className="flex flex-wrap justify-between gap-2">
      <h3 className="text-xl font-calluna">{lawyer ? b.name : b.advocate}{admin && ' / '+b.name}</h3>
      <span className="text-ct-gold">{labels[b.status]} &middot; {money(b.amount)}</span>
    </div>
    <p>{b.category} &middot; {b.subject}</p>
    <p className="text-xs text-ct-muted break-all">Booking {b.id} &middot; {time(b.paidAt)}</p>
    {b.scheduledAt && b.status !== 'CANCELLED' && <div className="rounded-xl bg-white/5 p-4 space-y-2">
      <p>{time(b.scheduledAt)} &middot; {b.minutes} min</p>
      <p>{b.instructions}</p>
      {b.status === 'SCHEDULED' && <a className="inline-block glass-button glass-button-primary px-5 py-3" href={b.meeting} target="_blank" rel="noreferrer">Join meeting</a>}
      {lawyer && b.status === 'SCHEDULED' && !upcoming(b) && <button className={button} disabled={busy} onClick={() => act('complete')}>Mark completed</button>}
    </div>}
    {lawyer && future && <details key={b.scheduleVersion}>
      <summary className="cursor-pointer text-ct-gold">Reschedule meeting</summary>
      <Schedule booking={b} disabled={busy} submit={data => act('reschedule',data)}/>
    </details>}
    {!admin && (future || b.status === 'ACCEPTED' || (role === 'user' && b.status === 'PENDING')) &&
      <Message label="Cancel consultation with reason" disabled={busy} submit={data => {
        if (window.confirm('Cancel this consultation and request a refund review?')) act('cancel',data);
      }}/>}
    {role === 'user' && b.status === 'COMPLETED' && !b.feedback &&
      <Message label="Give feedback" disabled={busy} submit={data => act('feedback',data)}/>}
    {b.feedback && <p>Feedback &middot; {b.feedback}</p>}
    {b.reason && <p>{b.status === 'CANCELLED' ? 'Cancellation reason' : 'Rejection reason'} &middot; {b.reason}</p>}
    {b.refund && <p>Refund &middot; {b.refund} {b.refundId}</p>}
    {b.complaint && <p>Complaint &middot; {b.complaint}<br/>Resolution &middot; {b.resolution || 'Awaiting review'}</p>}
    <details open={['PENDING','ACCEPTED','clients','history','documents','payments','advocates','earnings'].includes(view)}>
      <summary className="cursor-pointer text-ct-gold">Consultation details and documents</summary>
      <div className="grid gap-3 mt-3 text-sm">
        <p>{b.advocate} &middot; {b.specialization || 'Specialization not listed'} &middot; {b.minutes} minutes</p>
        <p>{b.name} &middot; {b.email} &middot; {b.mobile}<br/>{b.address}, {b.city} {b.pin}</p>
        <p className="whitespace-pre-wrap">{b.problem}</p>
        <p>Booking started {time(b.createdAt)}<br/>Razorpay {b.paymentId} &middot; Paid {time(b.paidAt)}</p>
        {b.decidedAt && <p>Decision {time(b.decidedAt)}</p>}
        {b.completedAt && <p>Completed {time(b.completedAt)}</p>}
        {role !== 'user' && !b.refund && <p>Commission {money(b.commission)} &middot; {b.completedAt ? 'Earned' : 'Held'} {money(b.amount-b.commission)}</p>}
        {Object.entries(b.files).map(([id,name]) => <button key={id} className="text-left underline break-all" onClick={() => download(path+'/files/'+id,name)}>{name}</button>)}
        {role === 'user' && !b.complaint && <Message disabled={busy} label="Report a problem" submit={data => act('complaint',data)}/>}
      </div>
    </details>
    <ReceiptButton bookingId={b.id} className="text-sm" />
    {lawyer && b.status === 'PENDING' && <div className="flex flex-wrap gap-4 items-start">
      <button className={button} disabled={busy} onClick={() => act('accept')}>Accept consultation</button>
      <Message disabled={busy} label="Reject consultation with reason" submit={data => act('reject',data)}/>
    </div>}
    {lawyer && b.status === 'ACCEPTED' && <Schedule booking={b} disabled={busy} submit={data => act('schedule',data)}/>}
    {admin && <div className="space-y-2">
      <p>Order {b.orderId}</p>
      <EmailHistory id={b.id} refresh={refresh}/>
      {b.refund && b.refund !== 'PROCESSED' && <button disabled={busy} className={button}
        onClick={() => { if (b.refund === 'PROCESSING' || window.confirm('Refund '+money(b.amount)+' to this payment?')) act('refund'); }}>
        {b.refund === 'PROCESSING' ? 'Refresh refund' : 'Issue full refund'}</button>}
      {b.complaint && !b.resolution && <Message disabled={busy} label="Resolve complaint" submit={data => act('resolve',data)}/>}
    </div>}
    {error && <p role="alert" className="text-orange-300">{error}</p>}
  </article>;
}

function EmailPreview() {
  const [busy,setBusy] = useState(false);
  const [message,setMessage] = useState('');
  async function send(declined) {
    setBusy(true);
    try {
      const result = await api.post('/admin/bookings/email-preview?declined='+declined);
      setMessage({
        DISABLED:'Preview requires test mode and the configured Resend account email.',
        RESEND_ACCEPTED:'Resend accepted the preview. Check your inbox. Repeat requests for this template today use the same delivery key.',
        QUEUED:'Rate limited. Try again later.',
        FAILED:'Resend could not accept this preview. Check your sender and API key.',
      }[result.status]);
    } catch (err) { setMessage(err.message); }
    finally { setBusy(false); }
  }
  return <div className="space-y-3 mb-6">
    <p>Send a preview with sample data to your admin account. Each preview uses your Resend quota.</p>
    <div className="flex flex-wrap gap-2">
      <button className={button} disabled={busy} onClick={() => send(false)}>Send meeting preview</button>
      <button className={button} disabled={busy} onClick={() => send(true)}>Send rejection preview</button>
    </div>
    <p role="status">{message}</p>
  </div>;
}

function Commission() {
  const [value,setValue] = useState('');
  const [message,setMessage] = useState('');
  useEffect(() => { api.get('/admin/bookings/commission').then(points => setValue(points/100)).catch(e => setMessage(e.message)); },[]);
  return <form className="flex flex-wrap items-end gap-3 my-4" onSubmit={async e => {
    e.preventDefault();
    try {
      await api.put('/admin/bookings/commission?basisPoints='+Math.round(Number(value)*100));
      setMessage('Saved for new checkouts.');
    } catch (err) { setMessage(err.message); }
  }}>
    <label>Platform commission (%)<input className={field} required type="number" min="0" max="100" step="0.01" value={value} onChange={e => setValue(e.target.value)}/></label>
    <button className={button}>Save commission</button>{message}
  </form>;
}

export function ReceiptButton({ bookingId, className }) {
  const [pending, setPending] = useState(false);
  const [error, setError] = useState('');

  async function downloadReceipt() {
    setPending(true);
    setError('');
    try {
      const pdf = await api.get(`/bookings/${bookingId}/receipt`, { responseType: 'blob' });
      if (!(pdf instanceof Blob) || pdf.type.split(';')[0] !== 'application/pdf' ||
          await pdf.slice(0, 5).text() !== '%PDF-') {
        setError('The receipt was not a valid PDF. Please try again.');
        return;
      }

      const link = document.createElement('a');
      const url = URL.createObjectURL(pdf);
      try {
        link.href = url;
        link.download = `NyayaSetu_Receipt_${bookingId}.pdf`;
        link.click();
      } finally {
        // Allow the browser to start reading the file before releasing it.
        setTimeout(() => URL.revokeObjectURL(url), 30000);
      }
    } catch (err) {
      setError(err.status === 401 || err.status === 403 ? err.message :
        err.status === 404 ? 'This receipt is unavailable.' : 'Could not download the receipt. Please try again.');
    } finally {
      setPending(false);
    }
  }

  return <>
    <button type="button" className={`inline-flex items-center gap-2 underline disabled:opacity-60 ${className}`}
      disabled={pending} onClick={downloadReceipt}>
      <HiOutlineDownload aria-hidden="true" />
      {pending ? 'Downloading…' : 'Download PDF Receipt'}
    </button>
    {error && <span role="alert" className="block text-sm text-red-300">{error}</span>}
  </>;
}


export default function BookingCenter({role, initial='all', onRows}) {
  const [rows,setRows] = useState(null);
  const [view,setView] = useState(initial);
  const [month,setMonth] = useState('');
  const [person,setPerson] = useState('');
  const [error,setError] = useState('');
  const clerk = useClerk();
  const lawyer = role === 'lawyer', admin = role === 'admin';
  const refresh = useCallback(async () => {
    try {
      const data = await api.get('/bookings');
      setRows(data);
      onRows?.(data);
      setError('');
    }
    catch (err) { setError(err.message); }
  },[onRows]);
  useEffect(() => {
    refresh();
    const interval = setInterval(() => { if (!document.hidden) refresh(); },30000);
    window.addEventListener('focus', refresh);
    return () => { clearInterval(interval); window.removeEventListener('focus', refresh); };
  },[refresh]);
  const tabs = {
    all: role === 'user' ? 'My Consultation Bookings' : 'All bookings',
    PENDING: lawyer ? 'New Consultation Requests' : 'Pending Requests',
    ACCEPTED: 'Accepted Consultations', upcoming:'Upcoming Meetings', COMPLETED:'Completed Consultations',
    REJECTED: 'Rejected Requests', CANCELLED: 'Cancelled Consultations',
    ...(lawyer ? {clients:'My Clients',history:'Client Case History',calendar:'My Calendar'} : {}),
    ...(role === 'user' ? {advocates:'My Advocate'} : {}),
    documents: lawyer ? 'Documents Management' : 'Uploaded Documents',
    payments:'Payment History & Receipts',
    ...(admin ? {refund:'Refunds',complaint:'Complaints',delivery:'Email delivery'} : {}),
    ...(role !== 'user' ? {earnings:'Earnings'} : {}),
    notifications:'Notifications',
  };
  const visible = (rows || []).filter(b => {
    if (view in labels) return b.status === view;
    if (view === 'upcoming') return upcoming(b);
    if (view === 'calendar') return b.status !== 'CANCELLED' && b.scheduledAt?.startsWith(month);
    if (view === 'history' || view === 'clients') return !person || String(b.clientId) === person;
    if (view === 'documents') return Object.keys(b.files).length;
    if (view === 'earnings') return b.status === 'COMPLETED';
    if (['refund','complaint','delivery'].includes(view)) return b[view];
    return true;
  });
  if (['calendar','upcoming'].includes(view)) visible.sort((a,b) => a.scheduledAt.localeCompare(b.scheduledAt));
  const people = new Map(rows?.map(b => [b.clientId,b.name]));
  return <section className="court-card-surface p-5 sm:p-8 mb-10 text-ct-ivory">
    <div className="flex flex-wrap items-center justify-between gap-3">
      <h2 className="font-calluna text-3xl">Consultation overview</h2>
      <button className={button} onClick={refresh}>Refresh</button>
    </div>
    {rows && <p className="text-ct-muted my-3">{rows.length} bookings &middot; {rows.filter(b => b.status === 'PENDING').length} pending &middot; {rows.filter(upcoming).length} upcoming</p>}
    <div className="flex flex-wrap gap-4 items-center text-sm text-ct-gold my-4">
      <select aria-label="Consultation section" className={field+' sm:max-w-xs'} value={view} onChange={e => setView(e.target.value)}>
        {Object.entries(tabs).map(([id,label]) => <option key={id} value={id}>{label}</option>)}
      </select>
      {lawyer && <><Link to={ROUTES.LAWYER_AVAILABILITY}>Manage availability</Link>
        <Link to={ROUTES.LAWYER_PROFILE_EDIT}>Consultation fees &amp; profile settings</Link></>}
      {role === 'user' && <button onClick={() => clerk.openUserProfile()}>Profile settings</button>}
    </div>
    {admin && <Commission/>}
    {admin && view === 'delivery' && <EmailPreview/>}
    {view === 'calendar' && <label>Meeting month<input type="month" className={field} value={month} onChange={e => setMonth(e.target.value)}/></label>}
    {['clients','history'].includes(view) && <select className={field} aria-label="Client" value={person} onChange={e => setPerson(e.target.value)}>
      <option value="">All assigned clients</option>{[...people].map(([id,name]) => <option key={id} value={id}>{name} #{id}</option>)}
    </select>}
    {view === 'earnings' && <p>Completed consultation earnings {money(visible.reduce((sum,b) => sum+b.amount-b.commission,0))}</p>}
    {error && <p role="alert">{error}</p>}
    {!rows && !error && 'Loading bookings...'}
    {rows && !visible.length && <p className="py-4 text-ct-muted">No matching bookings.</p>}
    {visible.map(b => view === 'notifications' ? <p key={b.id} className="py-3 border-t border-white/10">
      {time(b.completedAt || b.decidedAt || b.paidAt)} &middot; {lawyer ? b.name : b.advocate} &middot; {labels[b.status]} {b.refund} {b.resolution}
    </p> : <BookingCard key={b.id} b={b} role={role} view={view} setView={setView} refresh={refresh}/>)}
  </section>;
}
