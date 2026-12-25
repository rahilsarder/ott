/** What was searched for on this device. Never sent anywhere. */
const STORAGE_KEY = 'ott:recent-searches';
const MAX = 6;

export function withRecent(list: string[], query: string): string[] {
  const term = query.trim();
  if (term.length < 2) return list;
  return [term, ...list.filter((item) => item.toLowerCase() !== term.toLowerCase())].slice(0, MAX);
}

export function readRecent(): string[] {
  try {
    const stored: unknown = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? '[]');
    return Array.isArray(stored) ? stored.filter((item) => typeof item === 'string') : [];
  } catch {
    // Disabled storage or a corrupt value: behave as if there is no history.
    return [];
  }
}

export function writeRecent(list: string[]): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(list));
  } catch {
    /* Full or unavailable: the history just does not persist. */
  }
}
