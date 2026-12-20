import { useEffect, useState } from 'react';
import apiClient from '@/services/api';

export default function Profile({ availability = false }) {
  const [profile, setProfile] = useState(null);
  const [message, setMessage] = useState('');
  useEffect(() => {
    apiClient.get('/lawyer/profile').then(setProfile).catch(err => setMessage(err.message));
  }, []);
  const fields = availability ? { available: 'Available for bookings', accepting: 'Accepting new clients' }
    : { bio: 'Professional biography', languages: 'Languages', specialization: 'Specialization', pricePerMinute: 'Consultation fee per minute (INR)' };
  async function save(event) {
    event.preventDefault();
    try {
      const changes = Object.fromEntries(Object.keys(fields).map(key => [key, profile[key]]));
      setProfile(await apiClient.patch('/lawyer/profile', changes));
      setMessage('Changes saved.');
    } catch (err) { setMessage(err.message); }
  }
  return <main className="min-h-screen bg-ct-void text-ct-ivory pt-32">
    <form className="section-container max-w-xl space-y-6" onSubmit={save}>
      <h1 className="font-calluna text-4xl">{availability ? 'Availability' : 'Edit profile'}</h1>
      <p>{profile?.name}</p>
      {profile && Object.entries(fields).map(([key,label]) => <label key={key} className="block">
        {label}
        {availability ? <input className="ml-3" type="checkbox" checked={profile[key]}
          onChange={e => setProfile({...profile, [key]: e.target.checked})} />
           : key === 'pricePerMinute' ? <input type="number" required min="1" max="10000" step="0.01"
            className="block mt-2 p-3 w-full bg-white/10 rounded-xl" value={profile[key] ?? ''}
            onChange={e => setProfile({...profile, [key]: e.target.value})} />
          : <textarea className="block mt-2 p-3 w-full bg-white/10 rounded-xl" value={profile[key] ?? ''}
            onChange={e => setProfile({...profile, [key]: e.target.value})} />}
      </label>)}
      <button disabled={!profile} className="glass-button glass-button-primary px-6 py-3">Save changes</button>
      <p role="status">{message}</p>
    </form>
  </main>;
}
