// @vitest-environment jsdom
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { afterEach, expect, it, vi } from 'vitest';
import TryPage from './TryPage';

(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true;

const session = { accessToken: 'a', refreshToken: 'r', user: { id: 7, email: 't@example.com', name: '테스터', role: 'USER' as const } };

async function open(hash: string, response: Response) {
  window.history.replaceState(null, '', '/try' + hash);
  const fetchMock = vi.fn().mockResolvedValue(response);
  vi.stubGlobal('fetch', fetchMock);
  const onLogin = vi.fn();
  const host = document.body.appendChild(document.createElement('div'));
  const root = createRoot(host);
  await act(async () => root.render(<TryPage onLogin={onLogin} />));
  return { fetchMock, onLogin, host, done: () => { act(() => root.unmount()); host.remove(); } };
}

afterEach(() => vi.unstubAllGlobals());

it('reads the key from the fragment, wipes it, posts it in the body and lands on the dashboard', async () => {
  const page = await open('#secret-key', new Response(JSON.stringify(session), { status: 200 }));
  expect(page.fetchMock).toHaveBeenCalledWith('/api/auth/tester-link', expect.objectContaining({
    method: 'POST', body: JSON.stringify({ key: 'secret-key' }),
  }));
  expect(page.fetchMock.mock.calls[0][0]).not.toContain('secret-key');
  expect(page.onLogin).toHaveBeenCalledWith(session);
  expect(window.location.hash).toBe('');
  expect(window.location.pathname).toBe('/dashboard');
  page.done();
});

it('a rejected key shows the expired/wrong notice with a link to the login screen', async () => {
  const page = await open('#wrong', new Response(null, { status: 404 }));
  expect(page.onLogin).not.toHaveBeenCalled();
  expect(window.location.href).not.toContain('wrong');
  expect(page.host.querySelector('[role=alert]')?.textContent).toBe('링크가 만료됐거나 잘못됐습니다.');
  expect(page.host.querySelector('a')?.getAttribute('href')).toBe('/login');
  page.done();
});

it('no key at all fails without calling the server', async () => {
  const page = await open('', new Response(null, { status: 404 }));
  expect(page.fetchMock).not.toHaveBeenCalled();
  expect(page.host.querySelector('[role=alert]')).not.toBeNull();
  page.done();
});
