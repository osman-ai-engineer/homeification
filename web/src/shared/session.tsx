import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { api, onSessionEnded, type Session } from './api';

const NOBODY: Session = {
  signedIn: false,
  kind: null,
  name: null,
  email: null,
  roles: [],
  portals: [],
  permissions: [],
};

type SessionState = {
  /** `null` while the website is still asking the backend who is signed in. */
  session: Session | null;
  signIn: (email: string, password: string) => Promise<Session>;
  signInAsDemo: (key: string) => Promise<Session>;
  signOut: () => Promise<void>;
  /** For a sign-in that happened another way: a customer who chose a password with their private link. */
  signedInAs: (session: Session) => void;
  /** For a sign-in that ended somewhere else: it ran out, or Security ended it. */
  sessionEnded: () => void;
};

const SessionContext = createContext<SessionState | null>(null);

export function SessionProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<Session | null>(null);

  useEffect(() => {
    let cancelled = false;
    // Someone who signed in while this was on its way stays signed in: that answer is the newer one.
    api
      .session()
      .then((s) => !cancelled && setSession((now) => now ?? s))
      .catch(() => !cancelled && setSession((now) => now ?? NOBODY));
    return () => {
      cancelled = true;
    };
  }, []);

  const signIn = useCallback(async (email: string, password: string) => {
    const s = await api.signIn(email, password);
    setSession(s);
    return s;
  }, []);

  const signInAsDemo = useCallback(async (key: string) => {
    const s = await api.signInAsDemo(key);
    setSession(s);
    return s;
  }, []);

  // The page says "signed out" only when the backend has ended the session. If it didn't answer, or
  // refused, the session is still running in the browser: pretending otherwise would leave the next
  // person at this computer signed in as this one.
  const signOut = useCallback(async () => {
    try {
      await api.signOut();
    } catch {
      try {
        await api.signOut();
      } catch (again) {
        const now = await api.session().catch(() => null);
        if (now === null || now.signedIn) throw again;
      }
    }
    setSession(NOBODY);
  }, []);

  const sessionEnded = useCallback(() => setSession(NOBODY), []);
  useEffect(() => onSessionEnded(sessionEnded), [sessionEnded]);

  const value = useMemo(
    () => ({ session, signIn, signInAsDemo, signOut, signedInAs: setSession, sessionEnded }),
    [session, signIn, signInAsDemo, signOut, sessionEnded],
  );
  return <SessionContext.Provider value={value}>{children}</SessionContext.Provider>;
}

export function useSession(): SessionState {
  const state = useContext(SessionContext);
  if (!state) throw new Error('useSession needs a SessionProvider above it.');
  return state;
}

/** Where someone lands after signing in: the first portal their roles open. */
export function homeOf(session: Session): string {
  return session.portals.length > 0 ? `/portal/${session.portals[0].key}` : '/';
}
