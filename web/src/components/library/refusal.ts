import type { WriteRefusal } from '@/platform/library-store';

/** Fixed, actionable copy for every write refusal. Nothing is silently lost. */
export const REFUSAL_COPY: Record<WriteRefusal, string> = {
  unavailable: 'Saving is unavailable in this browser session.',
  locks_unsupported: 'Saving is disabled because this browser has no Web Locks.',
  corrupt: 'Could not save: your saved data could not be read.',
  conflict: 'This recipe changed in another tab. Reload before saving.',
  quota_exceeded: 'This browser ran out of storage space. Nothing was changed.',
  storage_failed: 'Could not save. Nothing was changed.',
  limit_exceeded: 'The library is full. Delete a recipe before adding another.',
};

export function refusalCopy(reason: WriteRefusal): string {
  return REFUSAL_COPY[reason];
}
