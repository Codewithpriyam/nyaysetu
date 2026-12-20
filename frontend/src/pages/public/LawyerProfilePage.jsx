import { useState, useEffect } from 'react';
import { useParams } from 'react-router-dom';
import { MOCK_LAWYERS } from '@/data/mockLawyers';
import BentoTilt from '@/components/common/BentoTilt';
import { HiCheckCircle } from 'react-icons/hi';
import {
  formatCurrency,
  formatPerMinuteRate,
  formatDuration,
  initials,
} from '@/utils';
import apiClient from '@/services/api';
import BookingWizard from '@/components/payment/BookingWizard';

const LawyerAvatar = ({ lawyer }) => (
  <div
    className="flex h-20 w-20 flex-shrink-0 items-center justify-center rounded-full border-2 border-ct-gold/50 font-zentry text-2xl font-black text-ct-gold shadow-gold-glow"
    style={{ background: `linear-gradient(135deg, ${lawyer.accentColor || '#FE7F2D'}22, ${lawyer.accentColor || '#FE7F2D'}44)` }}
    aria-hidden
  >
    {initials(lawyer.name.replace('Adv. ', ''))}
  </div>
);

const LawyerProfilePage = () => {
  const { id } = useParams();


  const featured = MOCK_LAWYERS.find(l => l.slug === id || l.id === id);
  const slug = featured?.profileSlug || featured?.slug || id;
  const [profile, setProfile] = useState(null);
  const [error, setError] = useState('');
  useEffect(() => {
    let active = true;
    setProfile(null);
    setBooking(false);
    setError('');
    apiClient.get('/lawyers/profiles/' + encodeURIComponent(slug))
      .then(data => { if (active) setProfile(data); })
      .catch(() => { if (active) setError('This advocate is unavailable for online booking.'); });
    return () => { active = false; };
  }, [slug]);
  const lawyer = { ...featured, ...profile };
  const pricePerMinute = profile?.pricePerMinute;
  const selectedDuration = profile?.minutes;
  const totalPayable = pricePerMinute * selectedDuration;

  const [booking, setBooking] = useState(false);
  if (!profile || profile.slug !== slug) return <p className="p-32 text-white">{error || 'Loading profile...'}</p>;
  if (booking) return <BookingWizard key={profile.id} profile={profile} close={() => setBooking(false)} />;

  return (
    <div className="min-h-screen bg-ct-void text-ct-ivory pt-28 pb-20">
      <div className="section-container max-w-5xl mx-auto">

        {/* Advocate Header Bento */}
        <BentoTilt className="mb-10" tiltAmount={4}>
          <div className="court-card-surface p-8 sm:p-10 border border-ct-gold/40 shadow-court-hover">
            <div className="flex flex-wrap items-start justify-between gap-6">

              <div className="flex items-start gap-6">
                <LawyerAvatar lawyer={lawyer} />

                <div>
                  <div className="flex items-center gap-2">
                    <h1 className="font-calluna text-3xl sm:text-4xl font-bold text-ct-ivory leading-tight">
                      {lawyer.name}
                    </h1>
                    <HiCheckCircle className="text-emerald-400 flex-shrink-0" size={22} title="Verified Bar Council Advocate" />
                  </div>

                  <p className="font-inter text-sm text-ct-gold font-medium mt-1">
                    {profile.specialization || (lawyer.specializations ? lawyer.specializations.join(' · ') : lawyer.specialization)}
                  </p>

                  <div className="flex flex-wrap items-center gap-4 mt-2 font-inter text-[10px] uppercase tracking-wider text-ct-muted">
                    <span>📍 {lawyer.location || lawyer.district || 'India'}</span>
                    <span>⚖️ {lawyer.experience} Years Experience</span>
                    <span>🗣️ {lawyer.languages || 'Languages not listed'}</span>
                  </div>
                </div>
              </div>

              {/* Consultation Pricing Badge */}
              <div className="text-right flex sm:flex-col items-center sm:items-end justify-between w-full sm:w-auto border-t sm:border-t-0 pt-4 sm:pt-0 border-ct-gold/15">
                <div>
                  <span className="font-inter text-[9px] uppercase tracking-widest text-ct-gold font-bold block">
                    Per-Minute Consultation Rate
                  </span>
                  <div className="font-zentry text-3xl font-black text-ct-ivory mt-0.5">
                    {formatPerMinuteRate(pricePerMinute)}
                  </div>
                </div>
                <div className="flex items-center gap-1 text-emerald-400 font-inter text-[10px] font-bold uppercase tracking-wider mt-2 bg-emerald-400/10 px-3 py-1 rounded-full border border-emerald-400/30">
                  <span className="h-1.5 w-1.5 rounded-full bg-emerald-400 animate-pulse" />
                  <span>Available Now</span>
                </div>
              </div>

            </div>
          </div>
        </BentoTilt>

        {/* Content Layout */}
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-8">

          {/* Left Column: Bio & Specializations */}
          <div className="lg:col-span-2 space-y-8">
            {/* Bio Box */}
            <div className="court-card-surface p-7 border border-ct-gold/30">
              <h2 className="font-calluna text-2xl font-bold text-ct-ivory mb-3">
                About Advocate
              </h2>
              <p className="font-inter text-sm text-ct-ivory/80 leading-relaxed">
                {lawyer.bio}
              </p>
            </div>

            {/* Practice Areas */}
            <div className="court-card-surface p-7 border border-ct-gold/30">
              <h2 className="font-calluna text-2xl font-bold text-ct-ivory mb-4">
                Primary Practice Areas
              </h2>
              <div className="flex flex-wrap gap-2.5">
                {(profile.specialization ? [profile.specialization] : lawyer.specializations || []).map((spec, i) => (
                  <span
                    key={i}
                    className="rounded-xl border border-ct-gold/30 bg-ct-gold/10 px-4 py-2 font-inter text-xs text-ct-gold font-medium"
                  >
                    ⚖️ {spec}
                  </span>
                ))}
              </div>
            </div>
          </div>

          {/* Right Column: Booking Calculator & Action */}
          <div>
            <div className="court-card-surface p-7 border border-ct-gold/40 shadow-court-hover sticky top-28">
              <h3 className="font-calluna text-2xl font-bold text-ct-ivory mb-1">
                Book Video Consultation
              </h3>
              <p className="font-inter text-xs text-ct-muted mb-6">
                Review your details and fee before paying with Razorpay.
              </p>

              <p className="text-ct-gold">{error}</p>
              {/* Pricing Breakdown Card */}
              <div className="rounded-xl border border-ct-gold/20 bg-ct-void/60 p-4 mb-6 space-y-2">
                <div className="flex justify-between text-xs font-inter text-ct-muted">
                  <span>Rate Per Minute</span>
                  <span>{formatPerMinuteRate(pricePerMinute)}</span>
                </div>
                <div className="flex justify-between text-xs font-inter text-ct-muted">
                  <span>Selected Duration</span>
                  <span>{formatDuration(selectedDuration)}</span>
                </div>
                <div className="flex justify-between text-xs font-inter text-ct-muted">
                  <span>Platform Processing Fee</span>
                  <span className="font-bold text-emerald-400">₹0 (100% Free)</span>
                </div>
                <div className="pt-2 border-t border-ct-gold/10 flex justify-between items-center">
                  <span className="font-inter text-xs font-bold uppercase text-ct-ivory">Total Amount</span>
                  <span className="font-zentry text-2xl font-black text-ct-gold">{formatCurrency(totalPayable)}</span>
                </div>
              </div>

              {/* Booking Action / Status */}
              <button
                  disabled={booking || !profile.available || !profile.accepting} onClick={() => setBooking(true)}
                  className="w-full flex items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-[#FE7F2D] to-[#E86B1A] py-3.5 font-inter text-xs font-bold uppercase tracking-widest text-black shadow-gold-glow hover:scale-105 transition-all"
                >
                  <span>Book Consultation</span>
              </button>

            </div>
          </div>

        </div>

      </div>

    </div>
  );
};

export default LawyerProfilePage;
