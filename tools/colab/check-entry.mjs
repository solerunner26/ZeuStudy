// Bundled into check.mjs for the Colab notebook: the portal's own day checks, run with Node.
//   node check.mjs job.json day.json [earlier.json]   -> prints {"problems":[...],"look":[...],"minutes":n}
import { readFileSync } from 'node:fs';
import { checkDay } from '../../cloud/src/gen/pipeline.js';
import board from '../../cloud/public/admin/india.json' with { type: 'json' };

const [jobFile, dayFile, earlierFile] = process.argv.slice(2);
const read = (f) => JSON.parse(readFileSync(f, 'utf8'));
const job = read(jobFile), day = read(dayFile), earlier = earlierFile ? read(earlierFile) : [];
process.stdout.write(JSON.stringify(checkDay(job, day, earlier, board)));
