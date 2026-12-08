const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict');
const html=fs.readFileSync(__dirname+'/../app/src/main/assets/index.html','utf8');
const source=html.split('<script>')[1].split('</script>')[0];
const local=new Map();
function visit(){
  const elements=new Map();
  const get=id=>{if(!elements.has(id))elements.set(id,{innerHTML:'',value:'',textContent:''});return elements.get(id)};
  const context=vm.createContext({console,document:{getElementById:get,body:{classList:{toggle(){}}},documentElement:{style:{setProperty(){}}}},
    localStorage:{getItem:k=>local.get(k),setItem:(k,v)=>local.set(k,v)},window:{scrollTo(){}},alert(){}});
  const run=s=>vm.runInContext(s,context);
  run(source);
  return {run,screen:()=>get('app').innerHTML};
}
let ui=visit();
assert(ui.screen().indexOf('افتح درس الأوفلاين')<ui.screen().indexOf('أكاديمية العالم'));
ui.run('startGuided()');
assert.equal(ui.run('courseLang+":"+currLevel+":"+lessonN'),'en:A1:0');
assert(ui.screen().includes('التعارف وفعل be'));
ui.run('answerCourse(1)');
assert.equal(ui.run('courseCompleted()'),0);
ui.run('answerCourse(0)');
assert.equal(ui.run('courseCompleted()'),1);
ui=visit();
ui.run('startGuided()');
assert.equal(ui.run('courseLang+":"+currLevel+":"+lessonN'),'en:A1:1');
ui.run('go("home");guideSet("language","fr");guideSet("level","B1");guideSet("goal","المطبخ")');
assert(ui.screen().includes('مواقف المطبخ'));
ui=visit();
ui.run('startGuided()');
assert.equal(ui.run('courseLang+":"+currLevel+":"+lessonN'),'fr:B1:0');
assert.equal(ui.run('st.goal'),'المطبخ');
ui.run('st.records["fr:0"]={n:1,correct:0,box:0,due:0};go("home");startGuideReview()');
assert.equal(ui.run('page'),'quiz');
assert.equal(ui.run('quiz.ids[0]'),0);
assert.equal(ui.run('courseHistory["en:A1:0"]'),true);
assert.equal(ui.run('guideSet("language","__proto__");guideLanguage()'),'fr');
console.log('PASS: lesson opens without a provider, progress advances on the next visit, and language, goal and review remain usable.');
