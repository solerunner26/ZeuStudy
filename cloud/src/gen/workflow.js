// The background run of one generation job: a Cloudflare Workflow that runs the job's stages one by one.
// Each stage is a durable step, so a restart resumes where it stopped. When every AI service is out of free quota
// the workflow sleeps (10 minutes, then 1 hour, then 6 hours) and tries again; Gemini's daily quota resets at midnight Pacific time.
import { WorkflowEntrypoint } from 'cloudflare:workers';
import { runOnce } from './jobs.js';
import { drive } from './drive.js';

export class GenWorkflow extends WorkflowEntrypoint {
  async run(event, step) {
    return drive(step, () => runOnce(this.env, event.payload.id));
  }
}
