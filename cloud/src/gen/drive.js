// The workflow's loop, kept apart from 'cloudflare:workers' so it can be tested in Node.
export const STEP = { retries: { limit: 2, delay: '1 minute', backoff: 'exponential' }, timeout: '30 minutes' };
export const MAX_ROUNDS = 60;   // 9 stages plus waits; about two days at most when the services stay out of quota
const STOP = ['ready', 'cancelled', 'failed', 'gone'];

export function pause(waits) {
  return waits <= 2 ? '10 minutes' : waits <= 6 ? '1 hour' : '6 hours';
}

/** step: the Workflow step API ({do, sleep}). round(): one runOnce. Step names are fixed by the round number. */
export async function drive(step, round) {
  let waits = 0;
  for (let i = 1; i <= MAX_ROUNDS; i++) {
    const r = await step.do(`round ${i}`, STEP, round);
    if (STOP.includes(r.status)) return r;
    if (r.waiting) await step.sleep(`wait ${i}`, pause(++waits));
  }
  return { status: 'gave-up' };
}
