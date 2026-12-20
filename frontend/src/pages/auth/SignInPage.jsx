/**
 * NyayaSetu — Sign In Page
 * Clerk SignIn component wrapped in the NyayaSetu dark courtroom + gold theme.
 */
import { SignIn } from '@clerk/clerk-react';
import { ROUTES } from '@/constants/routes';

const SignInPage = () => {
  return (
    <div className="min-h-screen bg-ct-void flex items-center justify-center px-4 pt-28 pb-16">
      <div className="w-full max-w-md">
        <div className="text-center mb-8">
          <div className="flex items-center justify-center gap-3 mb-4">
            <div className="relative flex h-14 w-14 items-center justify-center rounded-full overflow-hidden bg-black border border-orange/30 shrink-0">
              <video
                src="/logo.mp4"
                poster="/logo-poster.png"
                autoPlay
                loop
                muted
                playsInline
                webkit-playsinline="true"
                disablePictureInPicture
                disableRemotePlayback
                controlsList="nodownload noplaybackrate nofullscreen noremoteplayback"
                className="h-full w-full object-contain p-0.5 pointer-events-none select-none"
                aria-hidden="true"
              />
            </div>
          </div>
          <h1 className="font-calluna text-3xl font-bold text-ct-ivory">
            Welcome Back
          </h1>
          <p className="font-inter text-[10px] uppercase tracking-widest text-ct-gold/80 mt-1">
            NyayaSetu · Justice. Simplified.
          </p>
        </div>

        <SignIn
          routing="hash"
          forceRedirectUrl={ROUTES.HOME}
          signUpForceRedirectUrl={ROUTES.HOME}
          signUpUrl="/sign-up"
        />
      </div>
    </div>
  );
};

export default SignInPage;
