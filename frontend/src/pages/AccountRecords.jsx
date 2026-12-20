import BookingCenter from '@/components/BookingCenter';
import { useEffect, useState } from 'react';
import apiClient from '@/services/api';
import download from '@/services/download';
import { formatCurrency } from '@/utils';

export default function AccountRecords({ title, path, payments, earnings }) {
  const [rows, setRows] = useState(null);
  const [error, setError] = useState('');
  useEffect(() => {
    let active = true;
    apiClient.get(path).then(data => {
      if (active) setRows(earnings ? data.filter(p => p.status === 'VERIFIED' && p.payoutStatus !== 'HELD')
        : payments ? data : data.filter(row => !row.bookingId));
    }).catch(err => { if (active) setError(err.message); });
    return () => { active = false; };
  }, [path, earnings, payments]);

  return <main className="min-h-screen bg-ct-void text-ct-ivory pt-32 pb-20">
    <section className="section-container max-w-5xl">
      <h1 className="font-calluna text-4xl mb-8">{title}</h1>
      {!payments && <BookingCenter role={path.startsWith('/admin') ? 'admin' : 'lawyer'} />}
      {!payments && !!rows?.length && <h2>Earlier consultation records</h2>}
      {error || (!rows ? 'Loading...' : payments && !rows.length && 'No records yet.')}
      {earnings && rows && <p className="text-ct-gold text-xl mb-6">Verified earnings {formatCurrency(rows.reduce((sum,p) => sum + (p.advocatePayout ?? 0), 0))}</p>}
      {rows?.map(row => <article key={row.id} className="border-t border-white/15 py-6 grid gap-2 sm:grid-cols-3">
        <div><strong>#{row.id} {row.lawyerName}</strong><p>{row.userName}</p>
          <time className="text-ct-muted">{new Date(row.scheduledAt || row.createdAt).toLocaleString('en-IN')}</time>
        </div>
        <div className="break-words">{payments ? <>{row.paymentMethod}<p>{row.utrNumber || row.gatewayOrderId}</p></> : row.problem}</div>
        <div className="sm:text-right">{formatCurrency(earnings ? row.advocatePayout : row.amount ?? row.totalAmount)}
          <p className="text-ct-gold">{(earnings ? row.payoutStatus : row.status)?.replaceAll('_', ' ')}</p>
          {row.bookingId && payments && <button className="text-ct-gold underline"
            onClick={() => download('/bookings/'+row.bookingId+'/receipt','receipt-'+row.bookingId+'.txt')}>Download receipt</button>}
          {row.meetLink?.startsWith('https://') && <a href={row.meetLink} className="underline">Join meeting</a>}
        </div>
      </article>)}
    </section>
  </main>;
}
