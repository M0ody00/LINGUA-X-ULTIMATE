const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict');
const source=fs.readFileSync(__dirname+'/../app/src/main/assets/index.html','utf8').split('<script>')[1].split('</script>')[0];
function install(initial=[]){
  const local=new Map(initial),elements=new Map(), exported=[],errors=[];
  let blockedKey;
  const get=id=>{if(!elements.has(id))elements.set(id,{innerHTML:'',textContent:''});return elements.get(id)};
  const Android={exportData:text=>exported.push(text)};
  const ctx=vm.createContext({console,TextEncoder,Android,window:{Android,scrollTo(){}},alert:text=>errors.push(text),
    document:{getElementById:get,body:{classList:{toggle(){}}},documentElement:{style:{setProperty(){}}}},
    localStorage:{getItem:key=>local.get(key)??null,setItem:(key,value)=>{if(blockedKey===key)throw Error('quota');local.set(key,value)},removeItem:key=>local.delete(key)}});
  const exec=s=>vm.runInContext(s,ctx);
  exec(source);
  return {local,exported,errors,exec,blockWrites:key=>blockedKey=key,
    import:text=>{ctx.file={size:Buffer.byteLength(text),text:async()=>text};return exec('importData(file)')}};
}
(async()=>{
  const original=install();
  original.exec(`
    installPack('el',Array.from({length:48},(_,i)=>'Oefening '+(i+1)));
    st.lang='el'; st.theme='light'; st.minutes=15; st.font=20; st.goal='العمل';
    mark(0,true); skillRecord('listen',false); skillRecord('listen',true);
    courseLang='en'; currLevel='A1'; lessonN=0; go('course'); answerCourse(0);
    saveCourseText('el:A1:0','Een oorspronkelijke les. '.repeat(8));
    modelConfig.token='NEVER_EXPORT_THIS_TOKEN'; exportData();
  `);
  assert.equal(original.exported.length,1);
  const text=original.exported[0],v=JSON.parse(text);
  assert.equal(v.version,2);assert(!text.includes('NEVER_EXPORT_THIS_TOKEN'));
  const clean=install();
  assert.equal(await clean.import(text),true);
  const restarted=install(clean.local);
  for(const [expression,expected] of [
    ['st.lang','el'],['st.theme','light'],['st.minutes',15],['st.font',20],['st.goal','العمل'],
    ['rec(0).box',1],['skills["el:listen"].c',1],['skills["el:listen"].n',2],
    ['courseLang="en";currLevel="A1";courseCompleted()',1],
    ['DATA.el.phrases[47]','Oefening 48'],['savedCourses["el:A1:0"]','Een oorspronkelijke les. '.repeat(8).trim()]
  ])assert.equal(restarted.exec(expression),expected,expression);
  // Synthetic fixture captured from exportData in the public v1.3-preview APK.
  const legacy=fs.readFileSync(__dirname+'/fixtures/public-v1.3-preview-backup.json','utf8');
  const migrated=install();
  assert.equal(await migrated.import(legacy),true);
  const migratedRestarted=install(migrated.local);
  for(const [expression,expected] of [
    ['st.lang','en'],['st.base','ar'],['st.theme','light'],['st.minutes',15],['st.font',20],['st.goal','العمل'],
    ['st.xp',10],['st.days[0]','2026-12-10'],['rec(1).correct',1],['rec(1).due',1796990400000],
    ['Object.keys(courseHistory).length',0],['Object.keys(skills).length',0],
    ['Object.keys(savedCourses).length',0],['Object.keys(custom).length',0]
  ]) assert.equal(migratedRestarted.exec(expression),expected,expression);
  assert.equal(migrated.errors.length,1);
  assert(migrated.errors[0].includes('ما بيحتويش على تقدّم الأكاديمية'));
  assert.equal(clean.errors.length,0); // Modern backups do not show the legacy notice.
  assert.equal(await restarted.import(legacy),true);
  assert.equal(restarted.exec('st.lang'),'en');
  assert.equal(restarted.exec('courseCompleted()'),1);
  assert.equal(restarted.exec('typeof savedCourses["el:A1:0"]'),'string');
  const snapshot=()=>JSON.stringify([...restarted.local]);
  const before=snapshot();
  for(const invalid of [{...v,version:99},{...v,courseProgress:{'en:A1:99':true}},{...v,packs:{en:['bad']}},
    {...v,lessons:{'en:__proto__:0':'invalid'}},{...v,skills:{'el:listen':{n:1,c:2}}}]){
    assert.equal(await restarted.import(JSON.stringify(invalid)),false);
    assert.equal(snapshot(),before);
  }
  restarted.blockWrites('linguax.course.generated.v1');
  assert.equal(await restarted.import(text),false);
  assert.equal(snapshot(),before);
  assert.equal(restarted.exec('st.lang'),'en');
  assert.equal(await install().import(' '.repeat(4*1024*1024+1)),false);
  console.log('PASS: full backup export to clean storage and relaunch, legacy import, validation, secret exclusion, and rollback on a storage error.');
})().catch(e=>{console.error(e);process.exitCode=1});
