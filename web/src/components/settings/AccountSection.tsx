'use client';

import { useEffect, useState, type FormEvent, type ReactNode } from 'react';
import { useAccount, useStores } from '@/components/providers/AppProviders';
import { Button } from '@/components/ui/Button';
import { TextField } from '@/components/ui/Field';
import { authSentence } from '@/platform/sync/auth';

/**
 * The account section. Signing in, creating an account, syncing now and signing
 * out all act on the same status line; a refusal is one sentence, never a
 * dialog, so nothing here blocks the rest of Settings.
 */
export function AccountSection(): ReactNode {
  const { account } = useStores();
  const state = useAccount();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [formError, setFormError] = useState<string | null>(null);

  // Opening Settings pulls, as the spec requires. A signed-out or unconfigured
  // build makes no request.
  useEffect(() => {
    void account.refresh();
  }, [account]);

  if (!state.configured) {
    return (
      <section aria-labelledby="account-heading" className="glass-card p-4 sm:p-5 lg:p-6">
        <h2 id="account-heading" className="type-section">
          Account
        </h2>
        <p role="status" className="mt-2 text-secondaryInk">
          {state.statusText}
        </p>
      </section>
    );
  }

  const submit = async (create: boolean): Promise<void> => {
    if (state.busy) return;
    setFormError(null);
    const outcome = create ? await account.signUp(email, password) : await account.signIn(email, password);
    // The password leaves component state as soon as it has been used.
    setPassword('');
    if (outcome.kind !== 'signedIn') setFormError(authSentence(outcome));
  };

  const onSubmit = (event: FormEvent<HTMLFormElement>): void => {
    event.preventDefault();
    void submit(false);
  };

  const signedIn = state.session !== null;

  return (
    <section aria-labelledby="account-heading" className="glass-card p-4 sm:p-5 lg:p-6">
      <h2 id="account-heading" className="type-section">
        Account
      </h2>

      <p role="status" aria-live="polite" className="mt-2 text-secondaryInk">
        {state.busy ? 'Syncing...' : (formError ?? state.statusText)}
      </p>

      {signedIn ? (
        <>
          <p className="mt-2 text-secondaryInk">Signed in as {state.session?.email}.</p>
          <div className="mt-4 flex flex-wrap gap-4">
            <Button variant="neutral" onClick={() => void account.refresh()} disabled={state.busy}>
              Sync now
            </Button>
            <Button variant="quiet" onClick={() => void account.signOut()} disabled={state.busy}>
              Sign out
            </Button>
          </div>
        </>
      ) : (
        <form className="mt-4 flex flex-col gap-4" onSubmit={onSubmit}>
          <TextField
            id="account-email"
            label="Email"
            type="email"
            inputMode="email"
            autoComplete="username"
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            required
          />
          <TextField
            id="account-password"
            label="Password"
            type="password"
            autoComplete="current-password"
            hint="At least 8 characters."
            value={password}
            onChange={(event) => setPassword(event.target.value)}
            required
          />
          <div className="flex flex-wrap gap-4">
            <Button type="submit" variant="primary" disabled={state.busy}>
              Sign in
            </Button>
            <Button
              variant="neutral"
              disabled={state.busy}
              onClick={() => void submit(true)}
            >
              Create account
            </Button>
          </div>
        </form>
      )}
    </section>
  );
}
