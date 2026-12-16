/* Verified catalogue consumer. Replace key marker only with the approved public SPKI. */
(function(){
'use strict';
const KEY='__FW_CATALOGUE_PUBLIC_KEY__';
const FEED='https://raw.githubusercontent.com/sargteapot/Fw-hubapp/catalogue-live/catalogue-signed.json';
const decode=s=>Uint8Array.from(atob(s),c=>c.charCodeAt(0));
function derToRaw(bytes){
 let p=0;function read(){if(p>=bytes.length)throw Error('Truncated DER');return bytes[p++];}
 if(read()!==0x30)throw Error('Invalid signature sequence');const length=read();if(length!==bytes.length-2||length>72)throw Error('Invalid signature length');
 const raw=new Uint8Array(64);for(let i=0;i<2;i++){if(read()!==2)throw Error('Invalid integer');let n=read();if(n<1||n>33||p+n>bytes.length)throw Error('Invalid integer size');let a=bytes.slice(p,p+n);p+=n;if(a[0]&128)throw Error('Negative integer');if(a.length>1&&a[0]===0){if(!(a[1]&128))throw Error('Noncanonical integer');a=a.slice(1);}if(a.length>32)throw Error('Oversized integer');raw.set(a,i*32+32-a.length);}if(p!==bytes.length)throw Error('Trailing signature bytes');return raw;
}
function iconAllowed(url){try{const u=new URL(url);if(u.protocol!=='https:'||u.username||u.password||u.port||u.hash)return false;return u.hostname==='apps.fordwalls.co.nz'||u.hostname==='raw.githubusercontent.com'&&/^\/sargteapot\/[A-Za-z0-9._-]+\/[a-f0-9]{40}\/[A-Za-z0-9_-]+(?:\/[A-Za-z0-9_-]+)*\.(png|webp|svg)$/.test(u.pathname);}catch{return false;}}
function apkAllowed(url){try{const u=new URL(url);return u.protocol==='https:'&&!u.username&&!u.password&&!u.port&&!u.hash&&!u.search&&u.hostname==='github.com'&&/^\/sargteapot\/[A-Za-z0-9._-]+\/releases\/download\/[A-Za-z0-9._-]+\/[A-Za-z0-9._-]+\.apk$/.test(u.pathname)&&!/debug|unsigned|unaligned/i.test(u.pathname.split('/').pop());}catch{return false;}}
function validate(data){
 const now=Math.floor(Date.now()/1000);
 if(data.schema!==1||!Number.isSafeInteger(data.sequence)||!Number.isSafeInteger(data.expiresAt)||data.sequence<1||data.sequence>now+600||data.expiresAt<=now||data.expiresAt<=data.sequence||data.expiresAt-data.sequence>604800||!Array.isArray(data.apps)||data.apps.length>250)throw Error('Invalid or expired catalogue');
 const ids=new Set(),packages=new Set();for(const a of data.apps){if(!/^[a-z0-9-]{1,50}$/.test(a.id)||ids.has(a.id)||packages.has(a.packageName)||!['public','experimental','restricted','discontinued'].includes(a.status)||typeof a.name!=='string'||a.name.length>100||typeof a.description!=='string'||a.description.length>3000||!Array.isArray(a.releases)||a.releases.length>50)throw Error('Invalid app');ids.add(a.id);packages.add(a.packageName);if(a.iconUrl&&!iconAllowed(a.iconUrl))throw Error('Invalid artwork');if(['restricted','discontinued'].includes(a.status)&&a.releases.length)throw Error('Restricted download');let last=Infinity;for(const r of a.releases){if(!Number.isSafeInteger(r.versionCode)||r.versionCode<=0||r.versionCode>=last||typeof r.versionName!=='string'||!apkAllowed(r.apkUrl)||!Number.isSafeInteger(r.sizeBytes)||r.sizeBytes<=0||r.sizeBytes>262144000||!(/^[a-f0-9]{64}$/).test(r.sha256)||!(/^[a-f0-9]{64}$/).test(r.certificateSha256))throw Error('Invalid release');last=r.versionCode;}}
 return data;
}
async function verify(envelope,keyText=KEY){
 const raw=decode(envelope.payload);if(raw.length>700000)throw Error('Oversized catalogue');
 const key=await crypto.subtle.importKey('spki',decode(keyText),{name:'ECDSA',namedCurve:'P-256'},false,['verify']);
 if(!await crypto.subtle.verify({name:'ECDSA',hash:'SHA-256'},key,derToRaw(decode(envelope.signature)),raw))throw Error('Catalogue signature rejected');
 return validate(JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(raw)));
}
function el(tag,cls,value){const n=document.createElement(tag);if(cls)n.className=cls;if(value)n.textContent=value;return n;}
function link(label,url,secondary=false){const n=el('a','button'+(secondary?' secondary':''),label);n.href=url;return n;}
function icon(a){if(a.iconUrl&&iconAllowed(a.iconUrl)){const n=el('img','app-icon');n.src=a.iconUrl;n.alt='';n.width=64;n.height=64;n.decoding='async';n.addEventListener('error',()=>n.replaceWith(el('span','app-icon fallback-icon','FW')),{once:true});return n;}return el('span','app-icon fallback-icon','FW');}
const categoryOrder=['trackers','work','fun','vehicles','finance','utilities','other'];
function tags(a){const t=Array.isArray(a.categories)&&a.categories.length<=12?[...new Set(a.categories.filter(x=>typeof x==='string'&&/^[a-z][a-z0-9-]{0,29}$/.test(x)&&x!=='all'))]:[];return t.length?t:['other'];}
function sections(apps){const rest=new Set(apps.flatMap(tags));return ['all',...categoryOrder.filter(t=>rest.delete(t)),...[...rest].sort()];}
function categoryLabel(t){return t[0].toUpperCase()+t.slice(1).replace(/-/g,' ');}
function matches(a,section,query){const t=tags(a);if(section!=='all'&&!t.includes(section))return false;const hay=[a.name,a.description,t.join(' '),t.join(' ').replace(/-/g,' ')].join(' ').toLowerCase();return query.trim().toLowerCase().split(/\s+/).every(w=>hay.includes(w));}
function filters(target,ordered,cards){
 const panel=el('div','catalogue-filters'),input=el('input','catalogue-search'),clear=el('button','category-chip','Clear'),searchRow=el('div','catalogue-search-row'),strip=el('div','category-strip'),summary=el('p','filter-summary'),empty=el('p','release-note','No matching applications. Try another category or search.');
 input.type='search';input.placeholder='Search apps…';input.setAttribute('aria-label','Search applications');clear.type='button';strip.setAttribute('role','group');strip.setAttribute('aria-label','Filter applications by category');summary.setAttribute('aria-live','polite');empty.hidden=true;
 let selected='all';const buttons=new Map();
 function apply(){let shown=0;ordered.forEach((a,i)=>{const visible=matches(a,selected,input.value);cards[i].hidden=!visible;if(visible)shown++;});summary.textContent=shown+' of '+ordered.length+' apps';empty.hidden=shown!==0;for(const [t,b] of buttons)b.setAttribute('aria-pressed',String(t===selected));}
 for(const t of sections(ordered)){const b=el('button','category-chip',categoryLabel(t));b.type='button';b.addEventListener('click',()=>{selected=t;apply();});strip.append(b);buttons.set(t,b);}
 input.addEventListener('input',apply);clear.addEventListener('click',()=>{input.value='';apply();input.focus();});searchRow.append(input,clear);panel.append(searchRow,strip,summary);target.before(panel);target.after(empty);apply();
}
function stable(r){return r.prerelease===false&&/^\d+(?:\.\d+){1,3}$/.test(r.versionName);}
function choices(releases){
 const latest=releases[0],production=releases.find(stable);
 return {production,preview:latest&&!stable(latest)?latest:null};
}
function render(data,source){
 const target=document.getElementById('apps'),shelf=document.getElementById('shelf');
 target.replaceChildren();if(shelf)shelf.replaceChildren();
 const ordered=[...data.apps].sort((a,b)=>Number(b.id==='hub')-Number(a.id==='hub')),cards=[];
 const now=Math.floor(Date.now()/1000);
 const saved=source!=='Live',late=now-data.sequence>30*60,nearExpiry=data.expiresAt-now<48*3600;
 const when=stamp=>new Date(stamp*1000).toLocaleString('en-NZ',{dateStyle:'medium',timeStyle:'short',timeZone:'Pacific/Auckland'})+' NZ time';
 const notice=el('p','catalogue-status'+(saved||late||nearExpiry?' attention':''),
   source+' signed catalogue · Updated '+when(data.sequence)+'.'+
   (saved?' The live feed could not be confirmed.':late?' New releases may still be processing.':'')+
   (nearExpiry?' This copy expires '+when(data.expiresAt)+'.':''));
 notice.setAttribute('role','status');target.before(notice);
 for(const a of ordered){
  if(shelf)shelf.append(icon(a));
  const card=el('article','app'),head=el('div','app-heading'),info=el('div','app-info'),buttons=el('div','buttons');
  const {production,preview}=choices(a.releases),current=production||preview;
  const label=a.status==='restricted'?'Restricted access':a.status==='discontinued'?'Discontinued':
   production&&preview?'Stable and preview':production?'Stable release':preview?'Preview release':'In development';
  info.append(el('div','eyebrow',a.status==='restricted'?'Access by arrangement':'Android applications'),el('h3','',a.name),
   el('div','meta status '+(production?'stable':'preview'),label));
  head.append(icon(a),info);
  card.append(head,el('p','app-categories',tags(a).map(categoryLabel).join(' · ')),el('p','description',a.description));
  if(current){
   if(production)buttons.append(link('Download stable · '+production.versionName,production.apkUrl));
   if(preview)buttons.append(link('Download preview · '+preview.versionName,preview.apkUrl,!!production));
   card.append(el('p','release-note',preview?'Back up before trying a preview.':'Verified signed Android release.'));
  }else if(a.status==='restricted'){
   card.append(el('p','release-note','Ask your dispatcher for an FW Driver account and the approved installation link.'));
   buttons.append(link('Dispatch enquiries','#dispatch-enquiries',true));
  }else buttons.append(el('span','unavailable','No verified APK available'));
  card.append(buttons);
  if(a.releases.length>1){
   const history=el('details','history');
   history.append(el('summary','','Release history · '+a.name),el('p','release-note','Verified builds for this app. Back up first. Android may block an older build.'));
   for(const r of a.releases){
    history.append(link((stable(r)?'Stable':'Preview')+' '+r.versionName+' · build '+r.versionCode,r.apkUrl,true));
    history.lastElementChild.className='history-link';
   }
   card.append(history);
  }
  target.append(card);cards.push(card);
 }
 filters(target,ordered,cards);
}
async function readFeed(url,source,timeout){
 const response=await fetch(url,{cache:'no-store',signal:AbortSignal.timeout(timeout)});
 if(!response.ok)throw Error('Catalogue unavailable');
 const raw=await response.text();
 if(raw.length>1024*1024)throw Error('Catalogue too large');
 const envelope=JSON.parse(raw);
 return {envelope,data:await verify(envelope),source};
}
function newer(old,candidate){
 if(!old)return candidate;
 if(!candidate||candidate.data.sequence<old.data.sequence)return old;
 if(candidate.data.sequence===old.data.sequence&&candidate.envelope.payload!==old.envelope.payload)return old;
 if(candidate.data.sequence===old.data.sequence&&old.source==='Live')return old;
 return candidate;
}
async function start(){
 const target=document.getElementById('apps');if(!target)return;
 const key='fw-verified-catalogue';
 let prior=null;
 try{
  const envelope=JSON.parse(localStorage.getItem(key)||'null');
  if(envelope)prior={envelope,data:await verify(envelope),source:'Saved'};
 }catch{}
 const live=readFeed(FEED,'Live',12000).catch(()=>null);
 const local=readFeed('catalogue-snapshot.json','Backup',8000).catch(()=>null);
 const best=newer(newer(prior,await local),await live);
 if(!best||best.data.expiresAt<=Date.now()/1000){
  target.replaceChildren(el('p','release-note','The verified app catalogue is temporarily unavailable. Please check again later.'));return;
 }
 try{localStorage.setItem(key,JSON.stringify(best.envelope));}catch{}
 render(best.data,best.source);
}
if(typeof module!=='undefined'&&module.exports)module.exports={derToRaw,validate,verify,apkAllowed,iconAllowed,tags,sections,matches,choices,newer};else start();
})();
