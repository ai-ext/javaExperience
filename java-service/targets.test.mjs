import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {createRequire} from 'node:module';
import {setImmediate} from 'node:timers/promises';
import {loadServiceCourse} from './service-course.mjs';
import {course as beginnerCourse} from '../java-beginner/course.mjs';
import {combineCourses} from './combined-course.mjs';
import {preparePageData} from './page-data.mjs';
import * as view from './view.mjs';
import * as request from './request.mjs';
import * as progress from './progress.mjs';

const require=createRequire(new URL('../tools/site/package.json',import.meta.url));
const {JSDOM}=require('jsdom');
const plan=JSON.parse(readFileSync(new URL('./merge-plan.json',import.meta.url),'utf8'));
const course=preparePageData(combineCourses(beginnerCourse,loadServiceCourse(),plan));
const app=readFileSync(new URL('./app.js',import.meta.url),'utf8');
const v1='javaexperience.service.api-targets.v1',v2='javaexperience.service.api-targets.v2';
const runner='http://127.0.0.1:19001',custom='http://127.0.0.1:18088';
const legacy={board:custom,community:'http://127.0.0.1:8080','project-v1':'http://127.0.0.1:8080',practice:'http://127.0.0.1:8080'};

async function page(t,saved={},configuredTarget=runner){
  const dom=new JSDOM('<div id="content"></div><a id="nav-overview"></a><a id="course-switch"></a><div id="progress-count"></div><div id="progress-fill"></div><div id="header-status"></div><input id="course-search"><div id="search-results"></div><div id="toast"></div><script id="course-data" type="application/json"></script>',{url:'http://127.0.0.1:8787/#feature=activity-ranking&t=api',runScripts:'outside-only'});
  const {window}=dom;
  const observers=[];
  window.MutationObserver=class extends window.MutationObserver{constructor(callback){super(callback);observers.push(this);}};
  Object.assign(window,view,request,progress,{AbortSignal,scrollTo(){}});
  window.document.getElementById('course-data').textContent=JSON.stringify(course);
  for(const [key,value] of Object.entries(saved))window.localStorage.setItem(key,value);
  const sent=[];
  window.fetch=async(url)=>{
    if(url==='/__config')return {ok:true,json:async()=>({target:configuredTarget})};
    sent.push(url);
    return new Response(JSON.stringify({}),{status:200,headers:{'content-type':'application/json','x-java-beginner-upstream':'true'}});
  };
  window.eval(app);
  await setImmediate();
  t.after(()=>{for(const observer of observers)observer.disconnect();window.close();});
  const $=id=>window.document.getElementById(id);
  const change=(id,value,event='change')=>{$(id).value=value;$(id).dispatchEvent(new window.Event(event,{bubbles:true}));};
  const edit=value=>change('project-target-url',value,'input');
  const save=()=>Object.fromEntries(Object.keys(window.localStorage).map(key=>[key,window.localStorage.getItem(key)]));
  return {window,$,change,edit,save,sent};
}

function apply(p){assert.ok(p.$('project-target-apply'),'주소 적용 버튼');p.$('project-target-apply').click();}
function reset(p){assert.ok(p.$('project-target-reset'),'실행기 기본 주소 복원 버튼');p.$('project-target-reset').click();}

test('새 사용자는 프로젝트 모두 실행기 주소를 쓰며 주소를 자동 저장하지 않는다',async t=>{
  const p=await page(t);
  for(const key of ['board','community','project-v1','practice']){p.change('project-target',key);assert.equal(p.$('project-target-url').value,runner);}
  assert.equal(p.window.localStorage.getItem(v1),null);
  assert.equal(p.window.localStorage.getItem(v2),null);
});

test('구버전 네 키를 보존하고 8080의 모호성과 프로젝트별 복원 방법을 표시한다',async t=>{
  const original=JSON.stringify(legacy),p=await page(t,{[v1]:original});
  assert.equal(p.$('project-target-url').value,custom);
  p.change('project-target','community');
  assert.equal(p.$('project-target-url').value,legacy.community);
  assert.match(p.$('project-target-status')?.textContent||'',/이전 버전.*직접 지정.*자동 저장.*구분/);
  assert.match(p.$('project-target-status').textContent,/19001/);
  reset(p);
  assert.equal(p.$('project-target-url').value,runner);
  assert.equal(p.window.localStorage.getItem(v1),original,'기존 기록은 변경하지 않음');
  assert.deepEqual(JSON.parse(p.window.localStorage.getItem(v2)),{community:null});
  p.change('project-target','board');assert.equal(p.$('project-target-url').value,custom);
  const reentered=await page(t,p.save());
  reentered.change('project-target','community');assert.equal(reentered.$('project-target-url').value,runner);
  reentered.change('project-target','board');assert.equal(reentered.$('project-target-url').value,custom);
});

test('주소 편집 중에는 저장하거나 요청하지 않고 적용한 프로젝트만 새 기록에 남긴다',async t=>{
  const p=await page(t);
  p.edit(custom);
  assert.equal(p.$('send-request').disabled,true);
  assert.equal(p.window.localStorage.getItem(v2),null);
  await p.window.eval('sendRequest()');
  assert.equal(p.sent.length,0,'직접 호출해도 편집 중 요청은 차단');
  apply(p);
  assert.equal(p.$('send-request').disabled,false);
  assert.deepEqual(JSON.parse(p.window.localStorage.getItem(v2)),{board:custom});
  await p.window.eval('sendRequest()');
  assert.equal(new URL(p.sent[0],'http://runner').searchParams.get('__course_target'),custom);
  p.change('project-target','community');assert.equal(p.$('project-target-url').value,runner);
  const reentered=await page(t,p.save());assert.equal(reentered.$('project-target-url').value,custom);
});

test('빈 입력은 적용 전 차단하고 적용하면 그 프로젝트만 실행기 기본 주소로 복원한다',async t=>{
  const p=await page(t,{[v1]:JSON.stringify(legacy)});
  p.change('project-target','community');p.edit('http://127.0.0.1:18089');apply(p);
  p.change('project-target','board');p.edit('   ');
  assert.equal(p.$('send-request').disabled,true);
  await p.window.eval('sendRequest()');assert.equal(p.sent.length,0);
  apply(p);
  assert.equal(p.$('project-target-url').value,runner);
  assert.deepEqual(JSON.parse(p.window.localStorage.getItem(v2)),{community:'http://127.0.0.1:18089',board:null});
  const reentered=await page(t,p.save());assert.equal(reentered.$('project-target-url').value,runner);
  reentered.change('project-target','community');assert.equal(reentered.$('project-target-url').value,'http://127.0.0.1:18089');
});

test('잘못된 주소는 적용과 전송을 차단하고 프로젝트 전환으로 미적용 초안을 버린다',async t=>{
  const p=await page(t);
  for(const address of ['http://','http://example.com','http://127.0.0.1:18088/api','http://user@localhost:8080']){
    p.edit(address);apply(p);assert.equal(p.$('send-request').disabled,true);assert.equal(p.window.localStorage.getItem(v2),null);
    await p.window.eval('sendRequest()');assert.equal(p.sent.length,0);
  }
  p.change('project-target','community');assert.equal(p.$('project-target-url').value,runner);assert.equal(p.$('send-request').disabled,false);
  p.change('project-target','board');assert.equal(p.$('project-target-url').value,runner);
});

test('구버전 빈 주소와 손상된 저장소는 실행기 기본 주소로 열고 저장 실패를 알린다',async t=>{
  const p=await page(t,{[v1]:JSON.stringify({board:''}),[v2]:'bad json'});
  assert.equal(p.$('project-target-url').value,runner);
  p.window.Storage.prototype.setItem=()=>{throw new Error('저장 차단');};
  p.edit(custom);apply(p);
  assert.equal(p.$('project-target-url').value,custom);
  assert.match(p.$('project-target-status').textContent,/저장.*못|현재 창/);
});

test('복원한 프로젝트는 바뀐 실행기 주소를 따르고 명시한 8080 주소는 유지한다',async t=>{
  const p=await page(t,{[v1]:JSON.stringify(legacy)});
  p.change('project-target','community');p.edit('http://127.0.0.1:8080');apply(p);
  p.change('project-target','board');reset(p);
  const reentered=await page(t,p.save(),'http://127.0.0.1:19002');
  assert.equal(reentered.$('project-target-url').value,'http://127.0.0.1:19002');
  reentered.change('project-target','community');assert.equal(reentered.$('project-target-url').value,'http://127.0.0.1:8080');
  assert.doesNotMatch(reentered.$('project-target-status').textContent,/구분할 수 없/,'명시적으로 적용한 주소에는 구형 저장 경고를 표시하지 않음');
});
