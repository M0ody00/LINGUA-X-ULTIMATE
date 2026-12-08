'use strict';
const fs = require('node:fs');
const levels = ['A1', 'A2', 'B1', 'B2', 'C1', 'C2'];
const sha = /^[a-f0-9]{40}$/;
const sha256 = /^[a-f0-9]{64}$/;
const refs = x => Array.isArray(x) && x.some(s => typeof s === 'string' && /^https:\/\/\S+$/.test(s));
function failedChecks(report, commit) {
  const r = report || {};
  const fail = [];
  if (!sha.test(commit || '') || r.commit !== commit) fail.push('Exact release commit is not verified.');
  const reviewed = new Set();
  if (Array.isArray(r.curricula)) for (const c of r.curricula) {
    if (c && typeof c.language === 'string' && /^[a-z]{2,3}(?:-[A-Za-z0-9]+)*$/.test(c.language) &&
        refs(c.reviewEvidence) && c.levels && levels.every(l => {
          const units = c.levels[l];
          return Array.isArray(units) && units.length >= 12 &&
            units.every(u => typeof u === 'string' && u.trim().length > 0) &&
            new Set(units).size === units.length;
        }) && new Set(levels.flatMap(l => c.levels[l])).size === levels.flatMap(l => c.levels[l]).length)
      reviewed.add(c.language.toLowerCase());
  }
  if (reviewed.size < 100) fail.push(`Only ${reviewed.size}/100 languages meet reviewed curriculum requirements.`);
  for (const [feature, name] of [
    ['localTutor', 'Local generative tutor'],
    ['phonemeScoring', 'Acoustic phoneme evaluation'],
    ['cameraAndMic', 'Native camera/mic behavior'],
    ['upgradeData', 'Progress preservation and update signing'],
    ['backupRestore', 'Backup export and restore to a clean install'],
    ['privacyAndLint', 'Privacy review and lint triage'],
    ['experienceBenchmarks', 'Experience benchmarks']
  ]) if (!r[feature] || r[feature].passed !== true || !refs(r[feature].evidence))
    fail.push(`${name} has no passing referenced evidence.`);
  const devices = Array.isArray(r.devices) ? r.devices.filter(d => d && d.passed === true &&
    d.physical === true && Number.isInteger(d.api) && refs(d.evidence)) : [];
  if (!devices.some(d => d.api >= 29 && d.api <= 30) || !devices.some(d => d.api >= 36))
    fail.push('Physical device validation is missing for Android 10/11 or a current Android version.');
  if (!r.apk || !sha256.test(r.apk.sha256 || '') || r.apk.releaseSignatureVerified !== true ||
      !refs(r.apk.evidence)) fail.push('Release-signed APK and digest are not verified.');
  return fail;
}
if (require.main === module) {
  try {
    const failures = failedChecks(JSON.parse(fs.readFileSync(process.argv[2], 'utf8')), process.argv[3]);
    if (failures.length) { console.error(failures.join('\n')); process.exitCode = 1; }
    else console.log('Required evidence references are present. Audit the artifacts before publishing.');
  } catch (e) { console.error('Cannot read verified release evidence:', e.message); process.exitCode = 1; }
}
module.exports = {failedChecks};
