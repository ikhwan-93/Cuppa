'use client';

import { useState, type ReactNode } from 'react';
import { useAccount, useSettings, useStores } from '@/components/providers/AppProviders';
import { StorageNotice } from '@/components/shell/StorageNotice';
import { Button } from '@/components/ui/Button';
import { Segmented } from '@/components/ui/Segmented';
import type { Settings } from '@/platform/storage';
import { AccountSection } from './AccountSection';
import { BackupSection } from './BackupSection';

type ThemeChoice = Settings['theme'];

export function SettingsScreen(): ReactNode {
  const { settings, audio } = useStores();
  const state = useSettings();
  const account = useAccount();
  const [message, setMessage] = useState<string | null>(null);

  const setTheme = (theme: ThemeChoice): void => {
    const result = settings.setTheme(theme);
    setMessage(result.ok ? null : 'This browser is blocking storage, so the theme change lasts for this visit only.');
  };

  const setSound = (sound: boolean): void => {
    const result = settings.setSound(sound);
    if (!result.ok) {
      setMessage('This browser is blocking storage, so the sound setting lasts for this visit only.');
      return;
    }
    setMessage(null);
    if (!sound) audio.cancel();
  };

  const testSound = (): void => {
    audio.unlock();
    // Resume is asynchronous; the cue is scheduled once the context is running.
    setTimeout(() => audio.cue('finish'), 180);
    setMessage('Played a test cue. If you heard nothing, check that this tab is visible and sound is on.');
  };

  return (
    <div className="reading-column lg:max-w-none">
      <StorageNotice />
      <h1 className="type-display">Settings</h1>

      <div className="mt-10 grid gap-6 lg:grid-cols-2 lg:gap-8">
        <section aria-labelledby="appearance-heading" className="glass-card p-4 sm:p-5 lg:p-6">
          <h2 id="appearance-heading" className="type-section">
            Appearance
          </h2>
          <div className="mt-4">
            <Segmented<ThemeChoice>
              name="theme"
              legend="Theme"
              value={state.settings.theme}
              options={[
                { value: 'system', label: 'System' },
                { value: 'light', label: 'Light' },
                { value: 'dark', label: 'Dark' },
              ]}
              onChange={setTheme}
              hint={`Currently showing the ${state.resolvedTheme} theme.`}
            />
          </div>
        </section>

        <section aria-labelledby="sound-heading" className="glass-card p-4 sm:p-5 lg:p-6">
          <h2 id="sound-heading" className="type-section">
            Sound
          </h2>
          <div className="mt-4">
            <Segmented<'on' | 'off'>
              name="sound"
              legend="Cue sound"
              value={state.settings.sound ? 'on' : 'off'}
              options={[
                { value: 'on', label: 'On' },
                { value: 'off', label: 'Off' },
              ]}
              onChange={(value) => setSound(value === 'on')}
              hint="Cues are best-effort: a hidden, throttled or locked tab may not play them."
            />
          </div>
          <div className="mt-4">
            <Button variant="neutral" icon="play" onClick={testSound}>
              Test sound
            </Button>
          </div>
        </section>

        {message !== null ? (
          <p role="status" className="text-secondaryInk lg:col-span-2">
            {message}
          </p>
        ) : null}

        <BackupSection />

        <AccountSection />

        <section aria-labelledby="limits-heading" className="glass-card p-4 sm:p-5 lg:col-span-2 lg:p-6">
          <h2 id="limits-heading" className="type-section">
            Where your data lives
          </h2>
          <ul className="mt-4 flex flex-col gap-3 text-secondaryInk">
            <li>Custom recipes, favorites and settings are stored in this browser.</li>
            <li>Clearing site data, or using a private window, removes them. Export a backup to keep a copy.</li>
            <li>
              {account.session === null
                ? 'Nothing is uploaded while you are signed out.'
                : 'While you are signed in, your custom recipes and favorites are copied to your account so another device can pick them up.'}
            </li>
            <li>
              Without Web Locks this browser can still read, scale, time and export, but saving and import are
              disabled and a running brew is not shared with other tabs.
            </li>
          </ul>
        </section>
      </div>
    </div>
  );
}
