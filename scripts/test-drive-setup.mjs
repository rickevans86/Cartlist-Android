import fs from 'node:fs';
import vm from 'node:vm';
import assert from 'node:assert/strict';
const js=fs.readFileSync(new URL('../app/src/main/assets/index.html',import.meta.url),'utf8').split('<script>')[1].split('</script>')[0];
const remote={lists:[{id:'shared',name:'Family shopping',items:[]}],activeId:'shared'};
function launch(initial={}){
    let state={exists:false,mode:'local',remembered:false,firstSelected:false,...initial},data=state.exists?remote:null, selected=0, tries=[],deferred=[],nodes=new Map();
    const mock=()=>({value:'',textContent:'',innerHTML:'',open:false,checked:false,children:[],classList:{toggle(){},add(){},remove(){}},showModal(){this.open=true},close(){this.open=false;this.events?.close?.()},addEventListener(event,fn){(this.events??={})[event]=fn},append(...xs){this.children.push(...xs)},focus(){},setCustomValidity(){},reportValidity(){}});
    const node=id=>{if(!nodes.has(id))nodes.set(id,mock());return nodes.get(id)};
    const native={status:()=>JSON.stringify(state),hasSharedLink:()=>false,takeSharedLink:()=>'',chooseFirstDatabase(){selected++},clearFirstDatabase(){state.firstSelected=false},
        unlock(p,first,remember){tries.push({p,remember});if(state.firstSelected&&p!=='existing password')return JSON.stringify({ok:false,message:'Wrong password'});data=state.firstSelected?remote:data||JSON.parse(first);state.mode=state.firstSelected?'document':state.mode;state.exists=true;state.firstSelected=false;state.remembered=remember;return JSON.stringify({ok:true,data})},
        unlockRemembered(){return JSON.stringify(state.badKey?{ok:false,message:'Saved unlock key unavailable'}:{ok:true,data})},
        save(s){data=JSON.parse(s);return '{"ok":true}'},forgetKey(){state.remembered=false;return '{"ok":true,"message":"Forgot key"}'},lock(){state.remembered=false;return '{"ok":true}'}};
    const ctx=vm.createContext({window:{CartlistAndroid:native},document:{getElementById:node,querySelectorAll:()=>[],addEventListener(){},createElement:mock},crypto:globalThis.crypto,URL,Intl,console,confirm:()=>true,setTimeout:fn=>{deferred.push(fn);return deferred.length},clearTimeout(){},setInterval(){}});
    const run=s=>vm.runInContext(s,ctx);run(js);
    return {state,node,tries,run,ctx,deferred,selected:()=>selected,data:()=>data,submit(p,remember=true,confirm=p){node('password').value=p;node('confirmPassword').value=confirm;node('rememberKey').checked=remember;node('unlockForm').onsubmit({preventDefault(){}});deferred.shift()?.()}};
}
let t=launch();
t.node('firstDrive').onclick();assert.equal(t.selected(),1);
t.ctx.window.nativeEvent(JSON.stringify({ok:false,firstSetup:true,message:'No file selected.'}));
assert.equal(t.state.exists,false);assert.match(t.node('lockError').textContent,/No file/);
t.state.firstSelected=true;t.ctx.window.nativeEvent(JSON.stringify({ok:true,firstSetup:true,message:'Database selected'}));
assert.equal(t.node('unlockButton').textContent,'Connect database');
t.submit('wrong',true,'');assert.equal(t.state.exists,false);assert.match(t.node('lockError').textContent,/Wrong/);
t.submit('existing password',true,'');assert.equal(t.state.mode,'document');assert.equal(t.state.remembered,true);assert.equal(t.run('unlocked'),true);assert.equal(t.data().lists[0].name,'Family shopping');
t.node('forgetKey').onclick();assert.equal(t.state.remembered,false);
t=launch({exists:true,remembered:true,mode:'document'});t.deferred.shift()();assert.equal(t.run('unlocked'),true);assert.equal(t.tries.length,0);
t=launch({exists:true,remembered:true,badKey:true});t.deferred.shift()();assert.equal(t.run('unlocked'),false);assert.match(t.node('lockError').textContent,/unavailable/);
t=launch();t.state.firstSelected=true;t.node('firstLocal').onclick();assert.equal(t.state.firstSelected,false);t.submit('new password 123',false);assert.equal(t.state.mode,'local');assert.equal(t.state.exists,true);assert.equal(t.tries[0].remember,false);
console.log('Drive first-run picker, cancel, wrong password, join, saved key, auto unlock, failed key fallback and local setup passed.');
