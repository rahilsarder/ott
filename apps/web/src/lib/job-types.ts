/** The crew jobs the importer keeps (apps/api, tmdb-import.service.ts). Anything else is a part played. */
const CREW_JOBS = ['Creator', 'Director', 'Writer', 'Screenplay', 'Producer', 'Executive Producer'];

const isVoice = (role: string) => /\(voice\b/i.test(role);

/** What someone does, from a list that mixes job titles with character names. */
export function jobTypes(roles: string[]): string[] {
  const jobs = CREW_JOBS.filter((job) => roles.includes(job));
  const parts = roles.filter((role) => !CREW_JOBS.includes(role));
  if (parts.some(isVoice)) jobs.push('Voice actor');
  if (parts.some((role) => !isVoice(role))) jobs.push('Actor');
  return jobs;
}
