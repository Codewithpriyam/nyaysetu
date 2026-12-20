import { useState } from 'react';
import BentoTilt from '@/components/common/BentoTilt';
import { HiExternalLink, HiSearch } from 'react-icons/hi';
import services from '@/data/rightsServices.json';

const categoriesList = ['All', ...new Set(services.map(service => service.category))];

const KnowYourRightsPage = () => {
  const [searchQuery, setSearchQuery] = useState('');
  const [selectedCategory, setSelectedCategory] = useState('All');
  const query = searchQuery.trim().toLowerCase();
  const filteredServices = services.filter(service => {
    const matchesCategory = selectedCategory === 'All' || service.category === selectedCategory;
    const text = [service.title, service.category, service.portal, service.description, service.keywords].join(' ');
    return matchesCategory && text.toLowerCase().includes(query);
  });

  return (
    <div className="min-h-screen bg-ct-void text-ct-ivory pt-28 pb-20">
      <div className="section-container max-w-6xl mx-auto">

        {/* Page Header */}
        <div className="mb-10 text-center max-w-3xl mx-auto">
          <div className="mb-3 flex items-center justify-center gap-3">
            <div className="gold-divider-sm" />
            <span className="label-text">CITIZEN SERVICES</span>
            <div className="gold-divider-sm" />
          </div>

          <h1 className="font-calluna text-4xl sm:text-5xl font-bold text-ct-ivory leading-tight">
            Know Your <span className="text-ct-gold">Rights</span>
          </h1>

          <p className="mt-2 font-inter text-xs sm:text-sm text-ct-muted leading-relaxed max-w-xl mx-auto">
            Find legal help, file a complaint or access a public service. Each link opens in a new tab.
          </p>
        </div>

        {/* Search & Filter Bar */}
        <div className="court-card-surface p-5 mb-10 border border-ct-gold/30 flex flex-wrap items-center justify-between gap-4">

          {/* Search Bar */}
          <div className="relative flex-1 min-w-0 basis-64">
            <HiSearch className="absolute left-4 top-1/2 -translate-y-1/2 text-ct-gold" size={18} />
            <input
              type="search"
              aria-label="Search services"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Search for a lawyer, lost phone, challan or complaint"
              className="w-full rounded-xl border border-ct-gold/20 bg-ct-void py-2.5 pl-11 pr-4 font-inter text-xs text-ct-ivory placeholder:text-ct-muted/70 focus:border-ct-gold focus:outline-none"
            />
          </div>

          {/* Category Filter Pills */}
          <div className="flex flex-wrap items-center gap-2">
            {categoriesList.map((cat) => (
              <button
                key={cat}
                onClick={() => setSelectedCategory(cat)}
                className={`rounded-lg px-3 py-1.5 font-inter text-[10px] uppercase tracking-widest transition-all ${selectedCategory === cat ? 'bg-gradient-to-r from-[#FE7F2D] to-[#E86B1A] text-black font-bold shadow-gold-glow' : 'bg-ct-void text-ct-ivory border border-ct-gold/20'}`}
              >
                {cat}
              </button>
            ))}
          </div>

        </div>

        {/* Service cards */}
        <div className="grid gap-8 grid-cols-1 md:grid-cols-2 lg:grid-cols-3">
          {filteredServices.map((service) => (
            <BentoTilt key={service.url} className="h-full" tiltAmount={5}>
              <a
                href={service.url}
                target="_blank"
                rel="noopener noreferrer"
                className="focus-visible:outline focus-visible:outline-2 focus-visible:outline-ct-gold court-card-surface p-6 relative group flex flex-col justify-between h-full border border-ct-gold/30 hover:border-ct-gold transition-all shadow-court-card">

                <div>
                  {/* Category Pill */}
                  <div className="flex items-center justify-between mb-3">
                    <span className="rounded-full border border-ct-gold/30 bg-ct-gold/10 px-3 py-1 font-inter text-[9px] uppercase tracking-widest text-ct-gold font-bold">
                      {service.category}
                    </span>
                    <span className="text-2xl" role="img" aria-hidden>{service.icon}</span>
                  </div>

                  {/* Service title */}
                  <h3 className="font-calluna text-2xl font-bold text-ct-ivory leading-tight group-hover:text-ct-gold transition-colors mb-2">
                    {service.title}
                  </h3>

                  {/* Destination */}
                  <div className="rounded-xl border border-ct-gold/20 bg-ct-deep p-3 mb-4">
                    <p className="font-inter text-[8px] uppercase tracking-widest text-ct-gold font-bold">Service portal</p>
                    <p className="font-calluna text-lg font-bold text-ct-ivory mt-0.5">{service.portal}</p>
                  </div>

                  {/* Service description */}
                  <p className="font-inter text-xs text-ct-muted leading-relaxed mb-4">
                    {service.description}
                  </p>
                </div>

                {/* Footer Details */}
                <div className="border-t border-ct-gold/15 pt-4 flex flex-col gap-2 font-inter text-xs">
                  <div className="flex items-center justify-between">
                    <span className="font-inter text-[9px] uppercase text-ct-muted">Website</span>
                    <span className="font-bold text-ct-gold">{new URL(service.url).hostname}</span>
                  </div>
                  <div className="flex items-center justify-between">
                    <span className="font-inter text-[9px] uppercase text-ct-muted">Open service</span>
                    <span className="flex items-center gap-1 font-bold text-emerald-400">
                      {service.action} <HiExternalLink aria-hidden size={16} />
                    </span>
                  </div>
                </div>
              </a>
            </BentoTilt>
          ))}
        </div>
        {!filteredServices.length && (
          <p role="status" className="text-center text-ct-muted">
            No matching services. Try another search or choose All.
          </p>
        )}
      </div>
    </div>
  );
};

export default KnowYourRightsPage;
