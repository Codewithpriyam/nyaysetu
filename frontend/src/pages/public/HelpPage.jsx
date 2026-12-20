/**
 * NyayaSetu — Help Center Page
 */

const HelpPage = () => {
  return (
    <div className="min-h-screen bg-ct-void text-ct-ivory pt-28 pb-20">
      <div className="section-container max-w-4xl mx-auto">
        <div className="court-card-surface p-8 sm:p-10 border border-ct-gold/40">
          <span className="font-inter text-[9px] uppercase tracking-widest text-ct-gold font-bold block mb-2">
            KNOWLEDGE BASE & GUIDES
          </span>
          <h1 className="font-calluna text-4xl font-bold text-ct-ivory mb-6">Help Center</h1>

          <div className="font-inter text-xs sm:text-sm text-ct-ivory/80 space-y-4 leading-relaxed">
            <h3 className="font-calluna text-xl font-bold text-ct-gold">How to Book a Video Consultation</h3>
            <p>
              1. Browse Advocates by category or court district.<br />
              2. Open a participating advocate's profile and select Book Consultation.<br />
              3. Enter your details, describe the issue and attach any supporting documents.<br />
              4. Review the fee and complete Razorpay test checkout.<br />
              5. Check My Consultation Bookings for confirmation and meeting details.
            </p>

            <h3 className="font-calluna text-xl font-bold text-ct-gold pt-2">How to Track a Legal Case</h3>
            <p>
              Navigate to "My Cases" from your dashboard to view the stage-by-stage progression timeline from filing to final verdict, hearing dates, and document vault.
            </p>
          </div>
        </div>
      </div>
    </div>
  );
};

export default HelpPage;
