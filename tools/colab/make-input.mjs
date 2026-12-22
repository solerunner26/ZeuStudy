// Makes the Colab input for one pack: the PDF read the same way as the Create page (pdf.js), plus the
// exact prompt the server would send. Usage:
//   node tools/colab/make-input.mjs <pdf> <subject> <chapter> "<Subject name>" "<Topic name>" "<Title EN>" "<Title HI>" [pages] > job.json
import { readFileSync } from 'node:fs';
import { SYSTEM, opening } from '../../cloud/src/gen/pipeline.js';
import * as lib from '../../cloud/public/admin/pdfjs/pdf.min.mjs';

const [pdf, subject, chapter, subjectName, topicName, titleEn, titleHi, pageSpec = ''] = process.argv.slice(2);
lib.GlobalWorkerOptions.workerSrc = new URL('../../cloud/public/admin/pdfjs/pdf.worker.min.mjs', import.meta.url).href;
const doc = await lib.getDocument({ data: new Uint8Array(readFileSync(pdf)), isEvalSupported: false }).promise;
const pages = [];
for (let i = 1; i <= doc.numPages; i++) {
  const c = await (await doc.getPage(i)).getTextContent();
  pages.push(c.items.map((x) => (x.str ?? '') + (x.hasEOL ? '\n' : '')).join(''));
}
const job = { id: 'colab-test', subject, chapter, subject_name: subjectName, topic_name: topicName, title_en: titleEn, title_hi: titleHi,
  rights: 'licensed', source: pdf.split(/[\\/]/).pop().replace(/\.pdf$/i, ''), concepts: [], page_spec: pageSpec, pages,
  created: Math.floor(Date.now() / 1000) };
process.stdout.write(JSON.stringify({ ...job, system: SYSTEM, opening: opening(job) }));
