const fs=require('node:fs'), vm=require('node:vm'), assert=require('node:assert/strict');
const html=fs.readFileSync(process.argv[2]||__dirname+'/app/src/main/assets/index.html','utf8');
const source=html.split('<script>')[1].split('</script>')[0];
const elements=new Map(), local=new Map(), spoken=[];
const get=id=>{if(!elements.has(id)) elements.set(id,{innerHTML:'',value:'',textContent:''});return elements.get(id);};
const ctx=vm.createContext({console,document:{getElementById:get,body:{classList:{toggle(){}}},documentElement:{style:{setProperty(){}}}},localStorage:{getItem:k=>local.get(k),setItem:(k,v)=>local.set(k,v)},window:{scrollTo(){}},alert(){}});
const evaluate=s=>vm.runInContext(s,ctx);
evaluate(source);
assert.equal(evaluate('Object.keys(builtInCurricula).sort().join(",")'),'de,en,es,fr,it,pt');
assert.equal(evaluate('Object.values(builtInCurricula).reduce((n,c)=>n+c.lessons.length,0)'),192);
for(const lang of ['fr','es','it','pt']){
  const extended=lang==='fr'||lang==='es';
  assert.equal(evaluate('builtInCurricula.'+lang+'.lessons.length'),extended?24:18);
  for(const level of ['A1','A2','B1','B2','C1','C2']){
    evaluate('courseLang='+JSON.stringify(lang)+';currLevel='+JSON.stringify(level)+';lessonN=0;go("course")');
    const count=extended?({A1:5,A2:5,B1:4,B2:4,C1:3,C2:3})[level]:3;
    assert.equal(evaluate('courseRows().length'),count);
    assert.equal(evaluate('new Set(courseRows().map(row=>row[1])).size'),count);
    assert(evaluate('courseRows().every(row=>(row.length===8||(row.length===9&&row[8]==="listening"))&&row.slice(1).every(v=>typeof v==="string"&&v.trim().length>0)&&new Set(row.slice(5,8)).size===3)'));
    assert(get('app').innerHTML.includes('192'));
    assert(get('app').innerHTML.includes(evaluate('courseRows()[0][1]')));
    evaluate('answerCourse(1)'); assert.equal(evaluate('courseCompleted()'),0);
    evaluate('answerCourse(0)'); assert.equal(evaluate('courseCompleted()'),1);
    assert.equal(JSON.parse(local.get('linguax.course.progress.v1'))[lang+':'+level+':0'],true);
  }
}
assert.equal(evaluate('builtInCurricula.fr.locale'),'fr-FR');
assert.equal(evaluate('builtInCurricula.es.locale'),'es-ES');
assert.equal(evaluate('builtInCurricula.it.locale'),'it-IT');
assert.equal(evaluate('builtInCurricula.pt.locale'),'pt-BR');
assert(evaluate('worldCodes.length>=100'));
assert(get('app').innerHTML.includes('البرازيلية'));
assert(get('app').innerHTML.includes('المدمجة الفعلية فقط'));
assert(get('app').innerHTML.includes('ليست مناهج كاملة'));
console.log('PASS: French, Spanish, Italian, and Brazilian Portuguese originals open offline in the academy at every CEFR level; content schema, correct answers, and isolated progress pass. This mock DOM test does not validate Android or CEFR accreditation.');

assert.equal(evaluate('builtInCurricula.en.lessons.length'),72);
for (const level of ['A1','A2','B1','B2','C1','C2']){
  evaluate('courseLang="en";currLevel='+JSON.stringify(level)+';lessonN=0;go("course")');
  assert.equal(evaluate('courseRows().length'),12);
  assert(evaluate('courseRows().slice(0,6).every((lesson,i)=>lesson===englishCourse.filter(l=>l[0]===currLevel)[i])'));
  assert(evaluate('new Set(courseRows().map(r=>r[1])).size===courseRows().length'));
  assert(evaluate('courseRows().every(r=>r.slice(1,8).every(x=>typeof x==="string"&&x.trim().length>0)&&new Set(r.slice(5,8)).size===3)'));
}
evaluate('currLevel="A1";lessonN=6;render()');
assert(get('app').innerHTML.includes('<summary>اقرأ النص'));
assert(get('app').innerHTML.includes('Two coffees and one orange juice'));
evaluate('answerCourse(0)');
assert.equal(JSON.parse(local.get('linguax.course.progress.v1'))['en:A1:6'],true);
assert.equal(evaluate('courseCompleted()'),1);
console.log('PASS: English A1/A2 each have 12 units and retain all existing index-based progress keys; new audio-first task includes a hidden transcript fallback.');

for(const lang of ['fr','es']) {
  evaluate('courseLang='+JSON.stringify(lang)+';currLevel="A1";lessonN=4;go("course")');
  assert(get('app').innerHTML.includes('<summary>اقرأ النص'));
  assert.equal(evaluate('courseCompleted()'),1);
  evaluate('answerCourse(0)');
  assert.equal(JSON.parse(local.get('linguax.course.progress.v1'))[lang+':A1:4'],true);
  assert.equal(evaluate('courseCompleted()'),2);
}
console.log('PASS: French and Spanish add six lessons each without changing existing level indices.');

evaluate('go("home");guideSet("language","en");guideSet("goal","المطبخ")');
assert(get('app').innerHTML.includes('تدرّب على وردية مطعم'));
evaluate('startEnglishHospitality()');
assert.equal(evaluate('courseIdentity()'),'en:B1:6');
assert(get('app').innerHTML.includes('استلام وردية المطبخ البارد'));
assert(get('app').innerHTML.includes('<summary>اقرأ النص'));
evaluate('answerCourse(1)');
assert.equal(evaluate('courseCompleted()'),0);
evaluate('answerCourse(0);startEnglishHospitality()');
assert.equal(evaluate('courseIdentity()'),'en:B1:7');
assert.equal(JSON.parse(local.get('linguax.course.progress.v1'))['en:B1:6'],true);
console.log('PASS: six B1 restaurant units append without shifting prior progress; the home work shortcut resumes the next scenario.');

evaluate('courseLang="en";currLevel="B2";lessonN=6;go("course")');
assert(get('app').innerHTML.includes('جرّب تكتب بنفسك'));
assert(get('app').innerHTML.includes('قارن ردّك بنموذج إجابة'));
assert(evaluate('courseRows().slice(6).every(row=>row[9].length===3&&row[9].every(s=>s.length>15))'));
evaluate('courseDrafts[courseIdentity()]="<draft>";answerCourse(0)');
assert(get('app').innerHTML.includes('&lt;draft&gt;'));
assert.equal(JSON.parse(local.get('linguax.course.progress.v1'))['en:B2:6'],true);
evaluate('lessonN=7;render()');
assert(!get('app').innerHTML.includes('&lt;draft&gt;'));
assert(![...local.values()].some(x=>x.includes('<draft>')));
console.log('PASS: six B2 work exercises, optional writing self-check and no persistent drafts; existing lesson indices retained.');

evaluate('courseLang="en";currLevel="C1";lessonN=6;go("course")');
assert(get('app').innerHTML.includes('ادعاء سببي بحذر'));
assert(get('app').innerHTML.includes('قارن ردّك بنموذج إجابة'));
assert(evaluate('courseRows().slice(6).every(row=>row[9].length===3&&row[9].every(s=>s.length>15))'));
for(let i=6;i<12;i++){
 evaluate('lessonN='+i+';answerCourse(1)');
 assert.equal(evaluate('courseCompleted()'),i-6);
 evaluate('answerCourse(0)');
 assert.equal(JSON.parse(local.get('linguax.course.progress.v1'))['en:C1:'+i],true);
}
console.log('PASS: six C1 reading and writing tasks with unchanged prior indices.');

evaluate('courseLang="en";currLevel="C2";lessonN=6;go("course")');
assert(get('app').innerHTML.includes('الإنصاف في عرض الحجة المقابلة'));
assert(get('app').innerHTML.includes('قارن ردّك بنموذج إجابة'));
assert(evaluate('courseRows().slice(6).every(row=>row[9].length===3&&row[9].every(s=>s.length>15)&&row[8]==="reading")'));
for(let i=6;i<12;i++){
 evaluate('lessonN='+i+';answerCourse(1)');
 assert.equal(evaluate('courseCompleted()'),i-6);
 evaluate('answerCourse(0)');
 assert.equal(JSON.parse(local.get('linguax.course.progress.v1'))['en:C2:'+i],true);
}
console.log('PASS: six C2 source comparison and written synthesis tasks, with prior lesson indices preserved.');
