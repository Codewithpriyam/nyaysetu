/**
 * NyayaSetu — App Router
 * React Router v6 with lazy-loaded pages and Clerk + Spring Boot Role-protected route groups.
 */
import { lazy, Suspense, useEffect, useState } from 'react';
import { Routes, Route, Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '@clerk/clerk-react';
import { ROUTES } from '@/constants/routes';
import PageWrapper from '@/components/layout/PageWrapper';
import ScrollToTop from '@/components/common/ScrollToTop';
import apiClient, { setTokenProvider } from '@/services/api';


// Loading fallback
const PageLoader = () => (
  <div className="flex-center min-h-screen bg-ct-void">
    <div className="text-center">
      <div className="three-body mx-auto mb-4">
        <div className="three-body__dot" />
        <div className="three-body__dot" />
        <div className="three-body__dot" />
      </div>
      <p className="label-text text-ct-gold">Loading…</p>
    </div>
  </div>
);

// ── Token Provider Initializer & Auth Guard ─────────────────────────────────
const RequireAuth = ({ children, requiredRole }) => {
  const { isSignedIn, isLoaded, sessionId } = useAuth();
  if (!isLoaded) return <PageLoader />;
  if (!isSignedIn) return <Navigate to={ROUTES.SIGN_IN} replace />;

  // Discard the previous account's data immediately on a Clerk session change.
  return <VerifiedSession key={sessionId} requiredRole={requiredRole}>{children}</VerifiedSession>;
};

const VerifiedSession = ({ children, requiredRole }) => {
  const { getToken, signOut } = useAuth();
  const location = useLocation();
  const [role, setRole] = useState(null);
  const [failed, setFailed] = useState(false);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setTokenProvider(getToken);
    apiClient.get('/me', { signal: controller.signal })
      .then(user => {
        if (controller.signal.aborted) return;
        if (['USER', 'LAWYER', 'ADMIN'].includes(user?.role)) setRole(user.role);
        else setFailed(true);
      })
      .catch(() => { if (!controller.signal.aborted) setFailed(true); });
    return () => controller.abort();
  }, [getToken, attempt]);

  if (failed) return (
    <main className="min-h-screen bg-ct-void text-ct-ivory text-center px-6 pt-32">
      <p role="alert">We couldn't verify your account. Check your connection and try again.</p>
      <div className="flex justify-center gap-6 mt-5 text-ct-gold underline">
        <button onClick={() => { setFailed(false); setAttempt(n => n + 1); }}>Retry</button>
        <a href={ROUTES.HOME}>Home</a>
        <button onClick={() => signOut({ redirectUrl: ROUTES.HOME })}>Sign out</button>
      </div>
    </main>
  );
  if (!role) return <PageLoader />;

  const dashboard = role === 'LAWYER' ? ROUTES.LAWYER_DASHBOARD
    : role === 'ADMIN' ? ROUTES.ADMIN_DASHBOARD : ROUTES.DASHBOARD;
  if ((location.pathname === ROUTES.DASHBOARD && dashboard !== ROUTES.DASHBOARD)
      || (requiredRole && role !== requiredRole)) {
    return <Navigate to={dashboard} replace />;
  }
  return children;
};

// Lazy-loaded pages — Public
const HomePage            = lazy(() => import('@/pages/public/HomePage'));
const KnowYourRightsPage  = lazy(() => import('@/pages/public/KnowYourRightsPage'));
const CategoriesPage      = lazy(() => import('@/pages/public/CategoriesPage'));
const CategoryDetailPage  = lazy(() => import('@/pages/public/CategoryDetailPage'));
const LawyersPage         = lazy(() => import('@/pages/public/LawyersPage'));
const LawyerProfilePage   = lazy(() => import('@/pages/public/LawyerProfilePage'));
const ResourcesPage       = lazy(() => import('@/pages/public/ResourcesPage'));
const AboutPage           = lazy(() => import('@/pages/public/AboutPage'));

const PrivacyPage         = lazy(() => import('@/pages/public/PrivacyPage'));
const TermsPage           = lazy(() => import('@/pages/public/TermsPage'));
const ContactPage         = lazy(() => import('@/pages/public/ContactPage'));
const HelpPage            = lazy(() => import('@/pages/public/HelpPage'));
const FaqPage             = lazy(() => import('@/pages/public/FaqPage'));

// Auth pages
const SignInPage           = lazy(() => import('@/pages/auth/SignInPage'));
const SignUpPage           = lazy(() => import('@/pages/auth/SignUpPage'));

// User (protected)
const DashboardPage        = lazy(() => import('@/pages/user/DashboardPage'));
const CasesPage            = lazy(() => import('@/pages/user/CasesPage'));
const CaseDetailPage       = lazy(() => import('@/pages/user/CaseDetailPage'));
const Transactions = lazy(() => import('@/pages/user/Transactions'));
const ConsultationsPage    = lazy(() => import('@/pages/user/ConsultationsPage'));

// Lawyer (protected — LAWYER role required)
const LawyerDashboardPage     = lazy(() => import('@/pages/lawyer/LawyerDashboardPage'));
const LawyerRequestsPage      = lazy(() => import('@/pages/lawyer/LawyerRequestsPage'));
const LawyerConsultationsPage = lazy(() => import('@/pages/lawyer/LawyerConsultationsPage'));
const LawyerAvailabilityPage  = lazy(() => import('@/pages/lawyer/LawyerAvailabilityPage'));
const LawyerProfileEditPage   = lazy(() => import('@/pages/lawyer/LawyerProfileEditPage'));
const LawyerEarningsPage      = lazy(() => import('@/pages/lawyer/LawyerEarningsPage'));

// Admin (protected — ADMIN role required)
const AdminDashboardPage     = lazy(() => import('@/pages/admin/AdminDashboardPage'));
const AdminConsultationsPage = lazy(() => import('@/pages/admin/AdminConsultationsPage'));
const AdminPaymentsPage      = lazy(() => import('@/pages/admin/AdminPaymentsPage'));
const AdminUsersPage         = lazy(() => import('@/pages/admin/AdminUsersPage'));
const AdminLawyersPage       = lazy(() => import('@/pages/admin/AdminLawyersPage'));

const AppRouter = () => {
  const { isLoaded, isSignedIn } = useAuth();

  useEffect(() => {
    if (isLoaded && !isSignedIn) setTokenProvider(null);
  }, [isLoaded, isSignedIn]);

  const authPage = page => {
    if (!isLoaded) return <PageLoader />;
    if (isSignedIn) return <Navigate to={ROUTES.HOME} replace />;
    return <PageWrapper hideFooter>{page}</PageWrapper>;
  };

  return (
    <Suspense fallback={<PageLoader />}>
      <ScrollToTop />
      <Routes>

        {/* ── PUBLIC (no auth required) ─────────────────────────────────────── */}
        <Route path={ROUTES.HOME}            element={<PageWrapper><HomePage /></PageWrapper>} />
        <Route path={ROUTES.ABOUT}           element={<PageWrapper><AboutPage /></PageWrapper>} />

        <Route path={ROUTES.PRIVACY}         element={<PageWrapper><PrivacyPage /></PageWrapper>} />
        <Route path={ROUTES.TERMS}           element={<PageWrapper><TermsPage /></PageWrapper>} />
        <Route path={ROUTES.HELP}            element={<PageWrapper><HelpPage /></PageWrapper>} />
        <Route path={ROUTES.FAQ}             element={<PageWrapper><FaqPage /></PageWrapper>} />

        {/* Services require a verified account. */}
        <Route path={ROUTES.KNOW_YOUR_RIGHTS} element={<RequireAuth><PageWrapper><KnowYourRightsPage /></PageWrapper></RequireAuth>} />
        <Route path={ROUTES.CATEGORIES}      element={<RequireAuth><PageWrapper><CategoriesPage /></PageWrapper></RequireAuth>} />
        <Route path={ROUTES.CATEGORY}        element={<RequireAuth><PageWrapper><CategoryDetailPage /></PageWrapper></RequireAuth>} />
        <Route path={ROUTES.LAWYERS}         element={<RequireAuth><PageWrapper><LawyersPage /></PageWrapper></RequireAuth>} />
        <Route path={ROUTES.LAWYER_PROFILE}  element={<RequireAuth><PageWrapper><LawyerProfilePage /></PageWrapper></RequireAuth>} />
        <Route path={ROUTES.RESOURCES}       element={<RequireAuth><PageWrapper><ResourcesPage /></PageWrapper></RequireAuth>} />
        <Route path={ROUTES.CONTACT}         element={<RequireAuth><PageWrapper><ContactPage /></PageWrapper></RequireAuth>} />

        {/* ── AUTH PAGES ────────────────────────────────────────────────────── */}
        <Route path={ROUTES.SIGN_IN}         element={authPage(<SignInPage />)} />
        <Route path={ROUTES.SIGN_UP}         element={authPage(<SignUpPage />)} />

        {/* ── USER (authenticated) ──────────────────────────────────────────── */}
        <Route path={ROUTES.DASHBOARD} element={<RequireAuth><PageWrapper><DashboardPage /></PageWrapper></RequireAuth>} />
        <Route path={ROUTES.CASES}     element={<RequireAuth><PageWrapper><CasesPage /></PageWrapper></RequireAuth>} />
        <Route path={ROUTES.CASE_DETAIL} element={<RequireAuth><PageWrapper><CaseDetailPage /></PageWrapper></RequireAuth>} />
        <Route path="/transactions" element={<RequireAuth><PageWrapper><Transactions /></PageWrapper></RequireAuth>} />
        <Route path={ROUTES.CONSULTATIONS} element={<RequireAuth><PageWrapper><ConsultationsPage /></PageWrapper></RequireAuth>} />

        {/* ── LAWYER (role protected — LAWYER required) ────────────────────── */}
        <Route path={ROUTES.LAWYER_DASHBOARD}    element={<RequireAuth requiredRole="LAWYER"><PageWrapper hideFooter><LawyerDashboardPage /></PageWrapper></RequireAuth>} />
        <Route path={ROUTES.LAWYER_REQUESTS}     element={<RequireAuth requiredRole="LAWYER"><PageWrapper hideFooter><LawyerRequestsPage /></PageWrapper></RequireAuth>} />
        <Route path={ROUTES.LAWYER_CONSULTATIONS} element={<RequireAuth requiredRole="LAWYER"><PageWrapper hideFooter><LawyerConsultationsPage /></PageWrapper></RequireAuth>} />
        <Route path={ROUTES.LAWYER_AVAILABILITY} element={<RequireAuth requiredRole="LAWYER"><PageWrapper hideFooter><LawyerAvailabilityPage /></PageWrapper></RequireAuth>} />
        <Route path={ROUTES.LAWYER_PROFILE_EDIT} element={<RequireAuth requiredRole="LAWYER"><PageWrapper hideFooter><LawyerProfileEditPage /></PageWrapper></RequireAuth>} />
        <Route path={ROUTES.LAWYER_EARNINGS}     element={<RequireAuth requiredRole="LAWYER"><PageWrapper hideFooter><LawyerEarningsPage /></PageWrapper></RequireAuth>} />

        {/* ── ADMIN (role protected — ADMIN required) ───────────────────────── */}
        <Route path={ROUTES.ADMIN}               element={<RequireAuth requiredRole="ADMIN"><PageWrapper hideFooter><AdminDashboardPage /></PageWrapper></RequireAuth>} />
        <Route path={ROUTES.ADMIN_DASHBOARD}     element={<RequireAuth requiredRole="ADMIN"><PageWrapper hideFooter><AdminDashboardPage /></PageWrapper></RequireAuth>} />
        <Route path={ROUTES.ADMIN_PAYMENTS}      element={<RequireAuth requiredRole="ADMIN"><PageWrapper hideFooter><AdminPaymentsPage /></PageWrapper></RequireAuth>} />
        <Route path={ROUTES.ADMIN_CONSULTATIONS} element={<RequireAuth requiredRole="ADMIN"><PageWrapper hideFooter><AdminConsultationsPage /></PageWrapper></RequireAuth>} />
        <Route path={ROUTES.ADMIN_USERS}         element={<RequireAuth requiredRole="ADMIN"><PageWrapper hideFooter><AdminUsersPage /></PageWrapper></RequireAuth>} />
        <Route path={ROUTES.ADMIN_LAWYERS}       element={<RequireAuth requiredRole="ADMIN"><PageWrapper hideFooter><AdminLawyersPage /></PageWrapper></RequireAuth>} />

        {/* ── FALLBACK ──────────────────────────────────────────────────────── */}
        <Route path="*" element={<Navigate to={ROUTES.HOME} replace />} />

      </Routes>
    </Suspense>
  );
};

export default AppRouter;
