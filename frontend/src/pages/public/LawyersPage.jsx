/**
 * NyayaSetu — LawyersPage Component
 * Real Advocate Directory Lookup:
 *  - Defaulted strictly to Jharkhand State.
 *  - Select any of the 24 Jharkhand Districts to query real Spring Boot backend data.
 *  - 2 Featured Advocates (Adv. Prince Kumar & Adv. Shruti Kirty) have "Book Consultation".
 *  - District Advocates have "Call Now" buttons that trigger native phone dialer (tel:+91...).
 */

import { useState, useEffect, useRef } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { MOCK_LAWYERS } from '@/data/mockLawyers';
import { DISTRICT_PAGE_SIZE, getDistrictCategories, searchRealDistrictAdvocates } from '@/services/googlePlacesLawyerService';
import { ROUTES, buildRoute } from '@/constants/routes';
import BentoTilt from '@/components/common/BentoTilt';
import { TiLocationArrow } from 'react-icons/ti';
import { HiStar, HiCheckCircle, HiPhone, HiLocationMarker, HiSearch, HiRefresh, HiShieldCheck } from 'react-icons/hi';
import { formatPerMinuteRate, initials } from '@/utils';

// 24 Official Districts of Jharkhand State
const JHARKHAND_DISTRICTS = [
  'Ranchi',
  'Deoghar',
  'Dhanbad',
  'East Singhbhum (Jamshedpur)',
  'Bokaro',
  'Hazaribagh',
  'Giridih',
  'Ramgarh',
  'Dumka',
  'Palamu',
  'West Singhbhum (Chaibasa)',
  'Chatra',
  'Koderma',
  'Khunti',
  'Simdega',
  'Gumla',
  'Latehar',
  'Lohardaga',
  'Jamtara',
  'Pakur',
  'Sahebganj',
  'Godda',
  'Seraikela Kharsawan',
  'Garhwa',
];

const LawyerAvatar = ({ lawyer }) => (
  <div
    className="flex h-16 w-16 flex-shrink-0 items-center justify-center rounded-full border-2 border-ct-gold/40 font-zentry text-xl font-black text-ct-gold shadow-gold-glow"
    style={{ background: `linear-gradient(135deg, ${lawyer?.accentColor || '#FE7F2D'}22, ${lawyer?.accentColor || '#FE7F2D'}44)` }}
    aria-hidden
  >
    {initials((lawyer?.name || 'Advocate').replace('Adv. ', ''))}
  </div>
);

const districtName = label => label.replace(/\s*\(.*\)$/, '');

const LawyersPage = () => {
  // 1. 2 Featured top advocates (Adv. Prince Kumar & Adv. Shruti) — Retains "Book Consultation"
  const featuredLawyers = MOCK_LAWYERS.slice(0, 2);

  // 2. Real District Search State (Jharkhand State default)
  const [selectedDistrict, setSelectedDistrict] = useState('Ranchi');
  const [selectedCategory, setSelectedCategory] = useState('');
  const [request, setRequest] = useState({ district: 'Ranchi', category: '', page: 1 });
  const { data: categories = [], isPending, isError, refetch } = useQuery({
    queryKey: ['advocate-categories', 'Jharkhand', selectedDistrict],
    queryFn: ({ signal }) => getDistrictCategories('Jharkhand', districtName(selectedDistrict), signal),
  });
  const [results, setResults] = useState(null);
  const [searchError, setSearchError] = useState('');
  const resultsHeading = useRef(null);
  const { district: activeDistrict, page } = request;
  const isLoading = !results && !searchError;
  const districtAdvocates = results?.advocates ?? [];
  const totalPages = results?.totalPages ?? 0;
  const firstIndex = (page - 1) * DISTRICT_PAGE_SIZE;

  useEffect(() => {
    const controller = new AbortController();
    const district = districtName(request.district);
    searchRealDistrictAdvocates('Jharkhand', district, request.page, request.localRows, controller.signal, request.category)
      .then(data => {
        if (!controller.signal.aborted) setResults(data);
      })
      .catch(err => {
        if (!controller.signal.aborted) setSearchError(err.message || 'Could not load advocates.');
      });
    return () => controller.abort();
  }, [request]);

  const loadPage = (number, localRows, district = activeDistrict, category = request.category) => {
    setResults(null);
    setSearchError('');
    setRequest({ district, category, page: number, localRows });
    resultsHeading.current?.focus({ preventScroll: true });
    resultsHeading.current?.scrollIntoView({ block: 'start' });
  };

  const handleDistrictSearch = (event) => {
    event.preventDefault();
    loadPage(1, undefined, selectedDistrict, selectedCategory);
  };

  return (
    <div className="min-h-screen bg-ct-void text-ct-ivory pt-28 pb-20">
      <div className="section-container max-w-6xl mx-auto">

        {/* Page Header */}
        <div className="mb-10 text-center max-w-3xl mx-auto">
          <div className="mb-3 flex items-center justify-center gap-3">
            <div className="gold-divider-sm" />
            <span className="label-text">VERIFIED JHARKHAND ADVOCATES</span>
            <div className="gold-divider-sm" />
          </div>

          <h1 className="font-calluna text-4xl sm:text-5xl font-bold text-ct-ivory leading-tight">
            Consult Verified <span className="text-ct-gold">Jharkhand Advocates</span>
          </h1>

          <p className="mt-2 font-inter text-xs sm:text-sm text-ct-muted leading-relaxed max-w-xl mx-auto">
            Book 1-on-1 legal consultations with Adv. Prince & Adv. Shruti, or directly call practitioners across all 24 districts of Jharkhand.
          </p>
        </div>

        {/* ─── 2 FEATURED LAWYER CARDS (BOOK CONSULTATION ONLY HERE) ────────── */}
        <div className="grid gap-8 grid-cols-1 md:grid-cols-2 mb-14">
          {featuredLawyers.map((lawyer) => (
            <BentoTilt key={lawyer.id} className="h-full" tiltAmount={6}>
              <div className="court-card-surface p-7 relative group flex flex-col justify-between h-full border border-ct-gold/30 hover:border-ct-gold transition-all">

                <div>
                  {/* Header Row */}
                  <div className="mb-5 flex items-start justify-between">
                    <div className="flex items-center gap-4">
                      <LawyerAvatar lawyer={lawyer} />
                      <div>
                        <div className="flex items-center gap-2">
                          <h3 className="font-calluna text-2xl font-bold text-ct-ivory leading-tight group-hover:text-ct-gold transition-colors">
                            {lawyer.name}
                          </h3>
                          <HiCheckCircle className="text-emerald-400 flex-shrink-0" size={18} title="Verified Bar Council Member" />
                        </div>
                        <p className="font-inter text-xs text-ct-gold font-medium mt-0.5">
                          {lawyer.specializations?.join(' · ') || 'Legal Consultation'}
                        </p>
                        <p className="font-inter text-[9px] uppercase tracking-wider text-ct-muted mt-1">
                          {lawyer.location} · {lawyer.experience} Years Exp.
                        </p>
                      </div>
                    </div>

                    <div className="flex items-center gap-1 rounded-full bg-ct-gold/10 px-3 py-1 text-xs font-bold text-ct-gold border border-ct-gold/20">
                      <HiStar size={14} className="text-ct-gold" />
                      <span>{lawyer.rating}</span>
                    </div>
                  </div>

                  <p className="font-inter text-xs text-ct-ivory/80 leading-relaxed mb-6 bg-ct-void/50 p-3.5 rounded-xl border border-ct-gold/10">
                    "{lawyer.bio}"
                  </p>
                </div>

                {/* Footer Pricing & CTA Button */}
                <div className="pt-4 border-t border-ct-gold/15 flex items-center justify-between gap-4">
                  <div>
                    <span className="font-inter text-[9px] uppercase tracking-widest text-ct-muted block">Per-Minute Rate</span>
                    <span className="font-zentry text-xl font-bold text-ct-gold">{formatPerMinuteRate(lawyer.pricePerMinute || 25)}</span>
                  </div>

                  <Link
                    to={buildRoute(ROUTES.LAWYER_PROFILE, { id: lawyer.slug })}
                    className="flex items-center gap-2 rounded-xl bg-gradient-to-r from-[#FE7F2D] to-[#E86B1A] px-5 py-2.5 font-inter text-xs font-bold uppercase tracking-widest text-black shadow-gold-glow hover:scale-105 transition-all shrink-0"
                  >
                    <span>Book Consultation</span>
                    <TiLocationArrow size={16} />
                  </Link>
                </div>

              </div>
            </BentoTilt>
          ))}
        </div>

        {/* ─── REAL JHARKHAND DISTRICT ADVOCATE DIRECTORY LOOKUP (CALL NOW ONLY) ─ */}
        <div className="court-card-surface p-8 sm:p-10 border border-ct-gold/40 shadow-court-hover">
          <div className="text-center max-w-2xl mx-auto mb-8">
            <div className="flex items-center justify-center gap-2 mb-2">
              <HiLocationMarker className="text-ct-gold" size={20} />
              <span className="font-inter text-[10px] uppercase tracking-[0.2em] text-ct-gold font-bold">
                JHARKHAND STATE BAR COUNCIL DIRECTORY
              </span>
            </div>
            <h2 className="font-calluna text-3xl sm:text-4xl font-bold text-ct-ivory">
              Find Real Advocates in <span className="text-ct-gold">Your District</span>
            </h2>
            <p className="font-inter text-xs text-ct-muted mt-1">
              Choose a district and optionally narrow the results by area of practice.
            </p>
          </div>

          {/* Jharkhand District Search Form */}
          <form onSubmit={handleDistrictSearch} className="mx-auto mb-10">
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-[auto_1fr_1.3fr_auto] items-end gap-3 p-3 rounded-2xl bg-ct-void border border-ct-gold/30 shadow-inner">

              {/* Fixed State Badge: Jharkhand */}
              <div className="flex sm:col-span-2 lg:col-span-1 items-center justify-center gap-2 px-4 py-3 rounded-xl bg-ct-gold/10 border border-ct-gold/30 text-ct-gold font-inter text-xs uppercase tracking-widest font-bold shrink-0">
                <HiShieldCheck size={18} />
                <span>STATE: JHARKHAND</span>
              </div>

              <label className="min-w-0 font-inter text-xs text-ct-gold">
                District
                <select
                  value={selectedDistrict}
                  onChange={event => {
                    setSelectedDistrict(event.target.value);
                    setSelectedCategory('');
                  }}
                  className="mt-2 w-full rounded-xl bg-ct-deep px-3 py-3 text-ct-ivory focus:border-ct-gold focus:outline-none border border-ct-gold/20"
                >
                  {JHARKHAND_DISTRICTS.map(dist => <option key={dist} value={dist}>{dist}</option>)}
                </select>
              </label>

              <label className="min-w-0 font-inter text-xs text-ct-gold">
                Category
                <select
                  value={selectedCategory}
                  disabled={isPending || !categories.length}
                  onChange={event => setSelectedCategory(event.target.value)}
                  title={selectedCategory || 'All categories'}
                  className="mt-2 w-full truncate rounded-xl bg-ct-deep px-3 py-3 text-ct-ivory focus:border-ct-gold focus:outline-none border border-ct-gold/20 disabled:opacity-70"
                >
                  <option value="">{isPending ? 'Loading categories...' : 'All categories'}</option>
                  {categories.map(category => <option key={category} value={category}>{category}</option>)}
                </select>
              </label>

              {/* Search Button */}
              <button
                type="submit"
                disabled={isLoading}
                className="flex sm:col-span-2 lg:col-span-1 items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-[#FE7F2D] to-[#E86B1A] px-6 py-3 font-inter text-xs font-bold uppercase tracking-widest text-black shadow-gold-glow hover:scale-105 transition-all shrink-0"
              >
                <HiSearch size={16} />
                <span>{isLoading ? 'Searching...' : 'Search Advocates'}</span>
              </button>

            </div>
            {isError && (
              <p role="alert" className="mt-2 text-xs text-ct-muted">
                Categories unavailable. <button type="button" className="underline text-ct-gold" onClick={() => refetch()}>Retry</button>
              </p>
            )}
          </form>

          <div ref={resultsHeading} tabIndex={-1} aria-live="polite"
            className="scroll-mt-28 flex flex-wrap items-center justify-between gap-3 mb-6 pb-4 border-b border-ct-gold/15 focus:outline-none">
            <h3 className="font-inter text-xs uppercase tracking-widest text-ct-gold font-bold">
              Advocates in {activeDistrict}
              {request.category && <span className="block mt-1 normal-case tracking-normal text-ct-ivory">{request.category}</span>}
              {districtAdvocates.length > 0 && (
                <span className="block mt-1 normal-case tracking-normal font-normal text-ct-muted">
                  Showing {firstIndex + 1}&ndash;{firstIndex + districtAdvocates.length} of {results.total}
                </span>
              )}
            </h3>
            {districtAdvocates[0]?.source && (
              <span className="font-inter text-[9px] uppercase tracking-widest text-ct-muted rounded-full bg-ct-void px-3 py-1 border border-ct-gold/20">
                Source: {districtAdvocates[0].source}
              </span>
            )}
          </div>

          {/* Advocates Cards Grid */}
          {searchError ? (
            <div role="alert" className="py-6 text-center">
              <p>{searchError}</p>
              <button className="mt-3 text-ct-gold underline" onClick={() => loadPage(page, request.localRows)}>
                Retry page {page}
              </button>
            </div>
          ) : isLoading ? (
            <div className="py-12 text-center text-ct-gold font-inter text-xs uppercase tracking-widest flex items-center justify-center gap-2">
              <HiRefresh size={18} className="animate-spin" />
              <span>Querying Real Advocates Database...</span>
            </div>
          ) : districtAdvocates.length === 0 ? (
            <div className="py-12 text-center text-ct-muted font-inter text-xs">
              No advocates found for this search. Try another district or choose All categories.
            </div>
          ) : (
            <div className="grid gap-6 grid-cols-1 md:grid-cols-2 lg:grid-cols-3">
              {districtAdvocates.map((adv, idx) => {
                const rawPhone = (adv.phone || '').trim();
                const dialableNumber = rawPhone.replace(/[^\d+]/g, '');

                return (
                  <div
                    key={adv.id || `${adv.name}-${idx}`}
                    className="court-card-surface p-6 rounded-2xl border border-ct-gold/20 hover:border-ct-gold/50 transition-all flex flex-col justify-between"
                  >
                    <div>
                      <div className="flex items-start justify-between gap-2 mb-3">
                        <div>
                          <div className="flex items-center gap-1.5">
                            <span className="font-inter text-[8px] uppercase tracking-widest text-emerald-400 font-bold flex items-center gap-1">
                              <HiCheckCircle size={12} /> {adv.barEnrollment ? 'BAR ENROLLED' : adv.source}
                            </span>
                          </div>
                          <h4 className="font-calluna text-xl font-bold text-ct-ivory mt-0.5 leading-snug">
                            {adv.name}
                          </h4>
                        </div>

                        <div className="flex items-center gap-1 text-xs font-bold text-ct-gold">
                          <HiStar size={14} />
                          <span>{adv.rating || 'Unrated'}</span>
                        </div>
                      </div>

                      <p className="font-inter text-xs text-ct-gold font-medium mb-3">
                        {adv.specialization || 'General Litigation & Court Practice'}
                      </p>

                      <div className="space-y-1.5 font-inter text-xs text-ct-muted mb-4">
                        <p><strong>Forum:</strong> {adv.court || 'Not listed'}</p>
                        <p><strong>Chamber:</strong> 📍 {adv.address || `${activeDistrict}, Jharkhand`}</p>
                        {adv.barEnrollment && (
                          <p className="font-mono text-[10px] text-ct-gold">
                            Bar Reg: {adv.barEnrollment}
                          </p>
                        )}
                      </div>
                    </div>

                    {/* Card Footer with Direct Phone Numpad Dialer CTA */}
                    <div className="pt-3 border-t border-ct-gold/15 flex items-center justify-between gap-2">
                      <span className="font-mono text-xs font-bold text-ct-ivory flex items-center gap-1">
                        <HiPhone size={14} className="text-ct-gold" />
                        {rawPhone || 'Phone not listed'}
                      </span>

                      {dialableNumber && <a
                        href={`tel:${dialableNumber}`}
                        className="flex items-center gap-1.5 rounded-xl bg-gradient-to-r from-[#FE7F2D] to-[#E86B1A] px-4 py-2 font-inter text-[10px] font-bold uppercase tracking-widest text-black shadow-gold-glow hover:scale-105 transition-all shrink-0"
                        title={`Call ${adv.name} directly on mobile`}
                      >
                        <HiPhone size={14} />
                        <span>Call Now</span>
                      </a>}
                    </div>

                  </div>
                );
              })}
            </div>
          )}

          {totalPages > 1 && (
            <nav aria-label="District advocate pages"
              className="mt-8 pt-6 border-t border-ct-gold/20 flex flex-wrap items-center justify-center gap-3 sm:gap-6 font-inter text-xs">
              <button type="button" disabled={page === 1}
                onClick={() => loadPage(page - 1, results.localRows)}
                className="rounded-xl border border-ct-gold/40 text-ct-gold font-bold px-4 py-3 hover:bg-ct-gold/10 disabled:opacity-40 disabled:cursor-not-allowed">
                Previous
              </button>
              <label className="flex items-center gap-2 text-ct-ivory order-first w-full justify-center sm:order-none sm:w-auto">
                Page
                <select value={page} aria-label="Go to page"
                  onChange={event => loadPage(Number(event.target.value), results.localRows)}
                  className="rounded-lg bg-ct-deep border border-ct-gold/30 p-2 text-ct-gold">
                  {Array.from({ length: totalPages }, (_, index) => (
                    <option key={index + 1} value={index + 1}>{index + 1}</option>
                  ))}
                </select>
                of {totalPages}
              </label>
              <button type="button" disabled={page === totalPages}
                onClick={() => loadPage(page + 1, results.localRows)}
                className="rounded-xl bg-ct-gold text-ct-void font-bold px-5 py-3 hover:bg-ct-gold-light disabled:opacity-40 disabled:cursor-not-allowed">
                Next
              </button>
            </nav>
          )}

        </div>

      </div>
    </div>
  );
};

export default LawyersPage;
