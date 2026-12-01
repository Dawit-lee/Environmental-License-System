import { useEffect, useRef, useState } from 'react';
import { testerLinkLogin, type Session } from '../api/auth';

// ---------------------------------------------------------------------------
// TryPage — /try#<key>: the tester's secret link. The key lives in the fragment, so it never reaches server logs;
// it is read once, wiped from the address bar, then posted. Success goes straight to the dashboard.
// ---------------------------------------------------------------------------

export default function TryPage({ onLogin }: { onLogin: (session: Session) => void }) {
  const [failed, setFailed] = useState(false);
  const started = useRef(false);

  useEffect(() => {
    if (started.current) return;
    started.current = true;
    const key = window.location.hash.slice(1);
    window.history.replaceState(null, '', '/try');
    if (!key) { setFailed(true); return; }
    testerLinkLogin(key).then(
      (s) => { window.history.replaceState(null, '', '/dashboard'); onLogin(s); },
      () => setFailed(true),
    );
  }, [onLogin]);

  return (
    <div className="flex min-h-screen items-center justify-center bg-paper px-4">
      <div className="w-full max-w-sm rounded border border-line bg-white p-6 text-center">
        {failed ? (
          <>
            <p role="alert" className="text-[15px] text-danger">링크가 만료됐거나 잘못됐습니다.</p>
            {/* full reload: the app picks its routes from the address on load */}
            <a href="/login" className="mt-4 inline-block font-bold text-brand-text underline-offset-2 hover:underline">로그인 화면으로</a>
          </>
        ) : (
          <p className="text-[15px] text-body">로그인 중…</p>
        )}
      </div>
    </div>
  );
}
