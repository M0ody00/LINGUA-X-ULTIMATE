const fs=require('node:fs'), vm=require('node:vm'), assert=require('node:assert/strict');
const html=fs.readFileSync(__dirname+'/app/src/main/assets/index.html','utf8');
const src=html.split('<script>')[1].split('</script>')[0];
const nodes=new Map(), data=new Map(), calls=[];
const get=id=>{if(!nodes.has(id))nodes.set(id,{innerHTML:'',value:'',textContent:''});return nodes.get(id)};
const Android={
  localTutorStatus:()=>calls.push(['status']),
  importTutorModel:()=>calls.push(['import']),
  askTutorOffline:(...args)=>calls.push(['offline',...args]),
  askAI:()=>calls.push(['cloud'])
};
const ctx=vm.createContext({Android,URL,console,window:{Android,scrollTo(){}}, alert(){}, confirm(){throw Error('offline mode must not contact cloud')},
  document:{getElementById:get,body:{classList:{toggle(){}}},documentElement:{style:{setProperty(){}}}},
  localStorage:{getItem:k=>data.get(k),setItem:(k,v)=>data.set(k,v)}});
const run=code=>vm.runInContext(code,ctx);
run(src);
run("go('ai'); refreshLocalTutor(); localTutorStatusFeedback('unsupported','low memory'); importLocalTutor(); askLocalTutor();");
assert.deepEqual(calls,[['status']]);
assert.match(get('app').innerHTML,/low memory/);
run("localTutorStatusFeedback('missing',''); importLocalTutor(); importLocalTutor();");
assert.equal(calls.filter(c=>c[0]==='import').length,1);
run("localTutorStatusFeedback('ready',''); aiTarget='de'");
get('aiPrompt').value='شرح التحيات';
run('askLocalTutor(); askLocalTutor();');
assert.equal(calls.filter(c=>c[0]==='offline').length,1);
assert.equal(calls.at(-1)[2],'شرح التحيات');
run("offlineTutorFeedback('<b>test</b>','');");
assert.match(get('app').innerHTML,/&lt;b&gt;test&lt;\/b&gt;/);
get('aiPrompt').value='x'.repeat(2501);
run("askLocalTutor();");
assert.equal(calls.filter(c=>c[0]==='offline').length,1);
assert.equal(calls.filter(c=>c[0]==='cloud').length,0);
console.log('PASS: local-only tutor status, import and send guards, result escaping, no remote fallback');
