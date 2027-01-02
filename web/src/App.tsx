import { Navigate, Route, Routes } from 'react-router-dom';
import { CheckYourHomePage } from './public/CheckYourHomePage';
import { ChoosePasswordPage } from './public/ChoosePasswordPage';
import { ContactPage } from './public/ContactPage';
import { HelpArticlePage } from './public/HelpArticlePage';
import { HelpPage } from './public/HelpPage';
import { HomePage } from './public/HomePage';
import { HowItWorksPage } from './public/HowItWorksPage';
import { QuestionPage } from './public/QuestionPage';
import { PricingPage } from './public/PricingPage';
import { SignInPage } from './public/SignInPage';
import { NotFoundPage } from './public/NotFoundPage';
import { ErrorBoundary } from './shared/ErrorBoundary';
import { PortalPage } from './shared/PortalPage';
import { homeOf, useSession } from './shared/session';
import { StartAtTheTop } from './shared/StartAtTheTop';

/** Sends someone who opens /portal to the first portal their roles open. */
function MyPortal() {
  const { session } = useSession();
  if (session === null) return <p className="waiting" role="status">One moment…</p>;
  return <Navigate to={session.signedIn ? homeOf(session) : '/sign-in'} replace />;
}

export function App() {
  return (
    <ErrorBoundary>
      <StartAtTheTop />
      <Routes>
        <Route path="/" element={<HomePage />} />
        <Route path="/how-it-works" element={<HowItWorksPage />} />
        <Route path="/pricing" element={<PricingPage />} />
        <Route path="/help" element={<HelpPage />} />
        <Route path="/help/:slug" element={<HelpArticlePage />} />
        <Route path="/check-your-home" element={<CheckYourHomePage />} />
        <Route path="/contact" element={<ContactPage />} />
        <Route path="/contact/question" element={<QuestionPage />} />
        <Route path="/sign-in" element={<SignInPage />} />
        <Route path="/choose-password" element={<ChoosePasswordPage />} />
        <Route path="/portal" element={<MyPortal />} />
        <Route path="/portal/:key/*" element={<PortalPage />} />
        <Route path="*" element={<NotFoundPage />} />
      </Routes>
    </ErrorBoundary>
  );
}
