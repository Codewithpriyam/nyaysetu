import BookingCenter from '@/components/BookingCenter';
import { Link } from 'react-router-dom';
import { ROUTES } from '@/constants/routes';
/**
 * NyayaSetu — AdminDashboardPage Component
 * Full Platform Administration, Role Management, & Advocate Onboarding Portal.
 * Driven strictly by Real Clerk Registrations and Spring Boot Backend APIs.
 */

import { useState, useEffect } from 'react';
import {
  HiUserGroup,
  HiCurrencyRupee,
  HiRefresh,
} from 'react-icons/hi';
import { MdOutlineSecurity } from 'react-icons/md';
import apiClient from '@/services/api';

import { formatCurrency } from '@/utils';
import AdminPaymentsPage from '@/pages/admin/AdminPaymentsPage';

const AdminDashboardPage = ({ initialTab = 'ANALYTICS' }) => {
  const [activeTab, setActiveTab]         = useState(initialTab); // ANALYTICS, PAYMENTS, ONBOARDING, USERS, SETTINGS
  const [stats, setStats]                 = useState({
    registeredUsers: 0,
    registeredLawyers: 0,
    totalConsultations: 0,
    completedConsultations: 0,
    totalCases: 0,
    totalPayments: 0,
    verifiedPayments: 0,
    totalRevenue: 0,
    totalAiRequests: 0,
    mostActiveLawyer: '—',
    topCategory: '—',
  });
  const [unlinkedLawyers, setUnlinkedLawyers] = useState([]);
  const [users, setUsers]                 = useState([]);
  const [selectedLawyerId, setSelectedLawyerId] = useState('');
  const [selectedClerkUserId, setSelectedClerkUserId] = useState('');
  const [actionAlert, setActionAlert]     = useState('');
  const [isMapping, setIsMapping]         = useState(false);

  // Load real registered users from Clerk registry & API on mount
  useEffect(() => {
    // Fetch API stats & users from Spring Boot backend if connected
    apiClient.get('/admin/stats')
      .then((res) => {
        if (res) setStats((prev) => ({ ...prev, ...res }));
      })
      .catch(err => setActionAlert(err.message));

    apiClient.get('/admin/lawyers/unlinked')
      .then((res) => {
        if (Array.isArray(res)) setUnlinkedLawyers(res);
      })
      .catch(err => setActionAlert(err.message));

    apiClient.get('/admin/users')
      .then((res) => {
        if (Array.isArray(res) && res.length > 0) {
          setUsers(res);
          setStats((prev) => ({
            ...prev,
            registeredUsers: res.length,
            registeredLawyers: res.filter((u) => u.role === 'LAWYER').length,
          }));
        }
      })
      .catch(err => setActionAlert(err.message));
  }, []);

  const handleRefreshUsers = () => apiClient.get('/admin/users').then(setUsers)
    .catch(err => setActionAlert(err.message));

  const handleMapLawyer = async (e) => {
    e.preventDefault();
    if (!selectedLawyerId || !selectedClerkUserId) return;

    setIsMapping(true);
    try {
      const params = selectedClerkUserId.includes('@') ? { email: selectedClerkUserId } : { clerkUserId: selectedClerkUserId };
      await apiClient.post('/admin/lawyers/' + selectedLawyerId + '/map-user', null, { params });
      setActionAlert('Lawyer linked successfully.');
      setUnlinkedLawyers(prev => prev.filter(l => String(l.id) !== selectedLawyerId));
      handleRefreshUsers();
    } catch (err) {
      setActionAlert(err.message);
    } finally {
      setIsMapping(false);
      setSelectedLawyerId('');
      setSelectedClerkUserId('');
      setTimeout(() => setActionAlert(''), 5000);
    }
  };

  return (
    <div className="min-h-screen bg-ct-void text-ct-ivory pt-28 pb-20">
      <div className="section-container max-w-6xl mx-auto">
        <BookingCenter role="admin" />

        <nav className="flex flex-wrap gap-5 text-sm text-ct-gold mb-6" aria-label="Dashboard links">
          <Link className="underline" to={ROUTES.ADMIN_CONSULTATIONS}>Consultations</Link>
          <Link className="underline" to="/transactions">Personal transactions</Link>
        </nav>

        {/* Feedback Alert */}
        {actionAlert && (
          <div className="mb-6 rounded-2xl border border-emerald-400/40 bg-emerald-400/10 p-4 text-center text-xs font-bold text-emerald-400 shadow-md animate-in fade-in">
            {actionAlert}
          </div>
        )}

        {/* Header Banner */}
        <div className="court-card-surface p-8 sm:p-10 border border-ct-gold/40 shadow-court-hover mb-10">
          <div className="flex flex-wrap items-center justify-between gap-6">
            <div>
              <div className="flex items-center gap-2 mb-2">
                <span className="rounded-full border border-red-500/40 bg-red-500/10 px-3 py-1 font-inter text-[9px] uppercase tracking-widest text-red-400 font-bold flex items-center gap-1">
                  <MdOutlineSecurity size={14} /> PLATFORM ADMINISTRATOR
                </span>
                <span className="font-inter text-[9px] uppercase tracking-widest text-emerald-400 font-bold">
                  ● REAL USER OVERSIGHT
                </span>
              </div>

              <h1 className="font-calluna text-4xl sm:text-5xl font-bold text-ct-ivory">
                NyayaSetu <span className="text-ct-gold">Admin Portal</span>
              </h1>
              <p className="font-inter text-xs text-ct-muted mt-1">
                Full platform control: Real Registered User Oversight, Role Management (USER/LAWYER/ADMIN), & Advocate Onboarding.
              </p>
            </div>
          </div>
        </div>

        {/* Navigation Tabs */}
        <div className="flex items-center gap-2 border-b border-ct-gold/20 pb-4 overflow-x-auto no-scrollbar mb-10">
          {[
            { id: 'ANALYTICS',  label: '📊 Platform Analytics' },
            { id: 'PAYMENTS',   label: '💳 Payment Records' },
            { id: 'ONBOARDING', label: '👨‍⚖️ Lawyer Onboarding' },
            { id: 'USERS',      label: `👥 Real Registered Users (${users.length})` },
            { id: 'SETTINGS',   label: '⚙️ Settings' },
          ].map((tab) => (
            <button
              key={tab.id}
              onClick={() => setActiveTab(tab.id)}
              className={`rounded-xl px-5 py-2.5 font-inter text-[10px] uppercase font-bold tracking-widest transition-all whitespace-nowrap ${
                activeTab === tab.id
                  ? 'bg-gradient-to-r from-[#FE7F2D] to-[#E86B1A] text-ct-void shadow-gold-glow'
                  : 'text-ct-muted hover:text-ct-gold border border-ct-gold/20 bg-ct-void/60'
              }`}
            >
              {tab.label}
            </button>
          ))}
        </div>

        {/* ─── TAB 1: ANALYTICS ─────────────────────────────────────────────── */}
        {activeTab === 'ANALYTICS' && (
          <div className="space-y-6">
            <div className="grid grid-cols-2 md:grid-cols-4 gap-6">
              <div className="court-card-surface p-6 text-center border border-ct-gold/30">
                <span className="font-inter text-[9px] uppercase tracking-widest text-ct-muted block">Real Registered Users</span>
                <span className="font-zentry text-4xl font-black text-ct-gold mt-2 block">{users.length}</span>
              </div>
              <div className="court-card-surface p-6 text-center border border-ct-gold/30">
                <span className="font-inter text-[9px] uppercase tracking-widest text-ct-muted block">Registered Advocates</span>
                <span className="font-zentry text-4xl font-black text-emerald-400 mt-2 block">
                  {users.filter((u) => u.role === 'LAWYER').length}
                </span>
              </div>
              <div className="court-card-surface p-6 text-center border border-ct-gold/30">
                <span className="font-inter text-[9px] uppercase tracking-widest text-ct-muted block">Total Consultations</span>
                <span className="font-zentry text-4xl font-black text-ct-ivory mt-2 block">{stats.totalConsultations}</span>
              </div>
              <div className="court-card-surface p-6 text-center border border-ct-gold/30 cursor-pointer hover:border-ct-gold transition-all" onClick={() => setActiveTab('PAYMENTS')}>
                <span className="font-inter text-[9px] uppercase tracking-widest text-ct-muted block">Total Volume Processed</span>
                <span className="font-zentry text-4xl font-black text-ct-gold mt-2 block">{formatCurrency(stats.totalRevenue ?? 0)}</span>
                <span className="font-inter text-[8px] uppercase tracking-widest text-emerald-400 mt-1 block">View Payment Records →</span>
              </div>
            </div>

            {/* Quick Banner to Payment Records */}
            <div className="court-card-surface p-6 border border-emerald-400/40 bg-emerald-400/5 flex flex-wrap items-center justify-between gap-4">
              <div className="flex items-center gap-3">
                <div className="h-10 w-10 rounded-xl border border-emerald-400/40 bg-emerald-400/10 flex items-center justify-center text-emerald-400">
                  <HiCurrencyRupee size={24} />
                </div>
                <div>
                  <h4 className="font-calluna text-xl font-bold text-ct-ivory">Razorpay payments</h4>
                  <p className="font-inter text-xs text-ct-muted">
                    Review submitted payments, recorded fees and advocate settlements.
                  </p>
                </div>
              </div>
              <button
                onClick={() => setActiveTab('PAYMENTS')}
                className="rounded-xl bg-gradient-to-r from-[#FE7F2D] to-[#E86B1A] px-5 py-2.5 font-inter text-xs font-bold uppercase tracking-widest text-ct-void shadow-gold-glow hover:opacity-90 transition-all"
              >
                Inspect payment ledger →
              </button>
            </div>
          </div>
        )}

        {/* ─── TAB 2: PAYMENT RECORDS ───────────────────────────────────────── */}
        {activeTab === 'PAYMENTS' && (
          <div className="animate-in fade-in duration-200">
            <AdminPaymentsPage embedded={true} />
          </div>
        )}

        {/* ─── TAB 3: LAWYER ONBOARDING ─────────────────────────────────────── */}
        {activeTab === 'ONBOARDING' && (
          <div className="court-card-surface p-8 border border-ct-gold/40">
            <h3 className="font-calluna text-2xl font-bold text-ct-ivory mb-2">Link Advocate Profile to Clerk User Account</h3>
            <p className="font-inter text-xs text-ct-muted mb-6">Map unlinked Bar Council advocate profiles to their authenticated Clerk user IDs.</p>

            <form onSubmit={handleMapLawyer} className="space-y-4 max-w-xl">
              <div>
                <label className="font-inter text-[10px] uppercase text-ct-gold block mb-1">Select Advocate Profile:</label>
                <select
                  value={selectedLawyerId}
                  onChange={(e) => setSelectedLawyerId(e.target.value)}
                  className="w-full rounded-xl border border-ct-gold/30 bg-ct-void p-3 font-inter text-xs text-ct-ivory focus:border-ct-gold focus:outline-none"
                >
                  <option value="">-- Choose Unlinked Advocate --</option>
                  {unlinkedLawyers.map((l) => (
                    <option key={l.id} value={l.id}>
                      {l.fullName} ({l.district || 'Jharkhand'})
                    </option>
                  ))}


                </select>
              </div>

              <div>
                <label className="font-inter text-[10px] uppercase text-ct-gold block mb-1">Target User Email / Clerk ID:</label>
                <input
                  type="text"
                  placeholder="Clerk user ID or verified email"
                  value={selectedClerkUserId}
                  onChange={(e) => setSelectedClerkUserId(e.target.value)}
                  className="w-full rounded-xl border border-ct-gold/30 bg-ct-void p-3 font-mono text-xs text-ct-ivory focus:border-ct-gold focus:outline-none"
                />
              </div>

              <button
                type="submit"
                disabled={isMapping}
                className="rounded-xl bg-gradient-to-r from-[#FE7F2D] to-[#E86B1A] px-6 py-2.5 font-inter text-xs font-bold uppercase tracking-widest text-ct-void shadow-gold-glow hover:opacity-90 transition-all"
              >
                {isMapping ? 'Mapping Account...' : 'Link Advocate Account'}
              </button>
            </form>
          </div>
        )}

        {/* ─── TAB 4: REAL REGISTERED USERS LIST ───────────────────────────── */}
        {activeTab === 'USERS' && (
          <div className="court-card-surface p-7 border border-ct-gold/40">
            <div className="flex flex-wrap items-center justify-between gap-4 mb-6">
              <div>
                <h3 className="font-calluna text-2xl font-bold text-ct-ivory">Real Registered User Accounts</h3>
                <p className="font-inter text-xs text-ct-muted mt-0.5">
                  Live Clerk authenticated accounts. Manage role (USER, LAWYER, ADMIN) for registered accounts.
                </p>
              </div>

              <div className="flex items-center gap-3">
                <button
                  onClick={handleRefreshUsers}
                  className="flex items-center gap-1.5 rounded-xl border border-ct-gold/30 bg-ct-void px-4 py-1.5 font-inter text-[10px] uppercase tracking-widest text-ct-gold font-bold hover:bg-ct-gold hover:text-ct-void transition-all"
                  title="Refresh registered accounts list"
                >
                  <HiRefresh size={14} />
                  <span>Refresh List</span>
                </button>

                <span className="rounded-full border border-ct-gold/40 bg-ct-gold/10 px-3.5 py-1 font-inter text-[9px] uppercase tracking-widest text-ct-gold font-bold">
                  Total Real Accounts: {users.length}
                </span>
              </div>
            </div>

            {users.length === 0 ? (
              <div className="rounded-2xl border border-ct-gold/20 bg-ct-void p-10 text-center">
                <HiUserGroup className="mx-auto text-ct-gold/40 mb-3" size={44} />
                <h4 className="font-calluna text-xl font-bold text-ct-ivory">No Real User Registrations Captured Yet</h4>
                <p className="font-inter text-xs text-ct-muted mt-1 max-w-md mx-auto leading-relaxed">
                  As soon as users or lawyers sign up / log in via Clerk (Google Login or Email OTP), their real account details and role will automatically appear in this table!
                </p>
              </div>
            ) : (
              <div className="space-y-3">
                {users.map((u) => (
                  <div key={u.id} className="flex flex-wrap items-center justify-between gap-4 p-4 rounded-xl border border-ct-gold/20 bg-ct-void">
                    <div>
                      <div className="flex items-center gap-2">
                        <h4 className="font-inter text-xs font-bold text-ct-ivory">{u.fullName}</h4>
                        <span className={`rounded-full px-2.5 py-0.5 font-inter text-[8px] uppercase tracking-widest font-bold ${
                          u.role === 'LAWYER' ? 'bg-ct-gold/20 text-ct-gold border border-ct-gold/40' : u.role === 'ADMIN' ? 'bg-red-500/20 text-red-400 border border-red-500/40' : 'bg-emerald-400/10 text-emerald-400 border border-emerald-400/30'
                        }`}>
                          ROLE: {u.role}
                        </span>
                      </div>
                      <p className="font-inter text-xs text-ct-muted mt-0.5">
                        📧 {u.email} · Clerk ID: <span className="font-mono text-[10px] text-ct-gold">{u.clerkUserId}</span>
                      </p>
                      {u.createdAt && (
                        <span className="font-inter text-[8px] text-ct-muted block mt-0.5">
                          Registered: {u.createdAt}
                        </span>
                      )}
                    </div>

                    <div className="flex items-center gap-2">
                      {u.role}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        )}

        {/* ─── TAB 5: SETTINGS ──────────────────────────────────────────────── */}
        {activeTab === 'SETTINGS' && (
          <div className="court-card-surface p-8 border border-ct-gold/40 max-w-2xl mx-auto space-y-4">
            <h3 className="font-calluna text-2xl font-bold text-ct-ivory">Platform Settings</h3>
            <div>
              <label className="font-inter text-[10px] uppercase text-ct-gold block mb-1">Platform Name</label>
              <input type="text" defaultValue="NyayaSetu" className="w-full rounded-xl border border-ct-gold/30 bg-ct-void px-4 py-2 font-inter text-xs text-ct-ivory" />
            </div>
            <div>
              <label className="font-inter text-[10px] uppercase text-ct-gold block mb-1">Support Email</label>
              <input type="email" defaultValue="support@nyaysetu.in" className="w-full rounded-xl border border-ct-gold/30 bg-ct-void px-4 py-2 font-inter text-xs text-ct-ivory" />
            </div>
            <div>
              <label className="font-inter text-[10px] uppercase text-ct-gold block mb-1">Toll-Free Legal Helpline</label>
              <input type="text" defaultValue="+91 1800 123 4900" className="w-full rounded-xl border border-ct-gold/30 bg-ct-void px-4 py-2 font-inter text-xs text-ct-ivory" />
            </div>
          </div>
        )}

      </div>
    </div>
  );
};

export default AdminDashboardPage;
