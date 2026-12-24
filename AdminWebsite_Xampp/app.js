import { firebaseConfig } from './firebase-config.js';
import { initializeApp } from 'https://www.gstatic.com/firebasejs/13.4.0/firebase-app.js';
import {
  getAuth, signInWithEmailAndPassword, onAuthStateChanged, signOut
} from 'https://www.gstatic.com/firebasejs/13.4.0/firebase-auth.js';
import {
  getFirestore, doc, collection, getDoc, getDocs, onSnapshot, Bytes, writeBatch,
  query, where, orderBy, limit, serverTimestamp, addDoc, setDoc, deleteDoc, updateDoc
} from 'https://www.gstatic.com/firebasejs/13.4.0/firebase-firestore.js';

// IMPORTANT: This is an administrator UI, NOT a privileged backend.
// Firestore Security Rules in the existing project must enforce isAdmin().
// Never put private keys or Firebase Admin SDK credentials in this directory.
const $ = (selector, root=document) => root.querySelector(selector);
const $$ = (selector, root=document) => [...root.querySelectorAll(selector)];
const H = (value) => String(value ?? '').replace(/[&<>"']/g, ch => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[ch]));
const str = (val, fallback='—') => val == null || val === '' ? fallback : String(val);
const el = id => document.getElementById(id);
const state = { db:null, auth:null, currentUser:null, activeSection:'dashboard', adminsVerified:false,
  pageToken:0, cachedUsers:[], visibleUsers:[], searchMode:false, notificationTimer:null,
  liveUnsubs:[], lastSyncedAt:null, heartbeat:null, imageObjectUrls:[], cachedEmergency:[], bugDocs:[], bugFilter:"all", bugImageUrl:null };

const titles = {
  dashboard:'Overview', users:'Manage Users', emergency:'Emergency Contacts', announcements:'Announcements',
  facilities:'Facilities', routes:'Campus Routes', beacons:'BLE Beacons', maps:'Campus Maps', bugs:'Bug Reports'
};
const records = {
  announcements: { singular:'Announcement', icon:'◉', fields:['title','message','published'], required:['title','message'] },
  facilities: { singular:'Facility', icon:'▤', fields:['name','campus','floor','description','hours','status','published'], required:['name','campus'] }
};

function view(name) {
  for (const nameOfView of ['setupView','loginView','appView']) el(nameOfView).classList.toggle('hidden',nameOfView!==name);
}
function isConfigured() {
  return ['apiKey','authDomain','projectId','appId'].every(k => !!firebaseConfig[k] && !firebaseConfig[k].includes('REPLACE_ME'));
}
function toast(message) {
  const t = el('toast'); t.textContent=String(message); t.classList.remove('hidden');
  clearTimeout(state.notificationTimer); state.notificationTimer = setTimeout(()=>t.classList.add('hidden'),4300);
}
function friendlyError(err) {
  const code = err?.code || '';
  if (code.includes('permission-denied')) return 'Permission denied: check admin role and published Firestore Security Rules.';
  if (code.includes('network-request-failed') || code.includes('unavailable')) return 'Network unavailable. Check your connection and retry.';
  if (code.includes('invalid-credential') || code.includes('wrong-password') || code.includes('user-not-found')) return 'Email or password is incorrect.';
  if (code.includes('too-many-requests')) return 'Too many login attempts. Try again later.';
  if (code.includes('unauthorized-domain')) return 'This website domain is not authorized in Firebase Authentication settings.';
  return err?.message || 'Operation failed.';
}
function loading(label='Loading data…') { return `<div class="loading">${H(label)}</div>`; }
function empty(label,info='') {return `<div class="empty"><div style="font-size:29px">◌</div><strong>${H(label)}</strong><span>${H(info)}</span></div>`;}
function pageHead(kicker,title,description='',actions='') {
  return `<div class="heading-row"><div><div class="page-kicker">${H(kicker)}</div><h1 class="page-title">${H(title)}</h1><p class="page-desc">${H(description)}</p></div><div class="heading-actions">${actions}</div></div>`;
}
function pill(text, type='') {return `<span class="pill ${H(type)}">${H(text)}</span>`;}
function fmtDate(value) {
  if (!value) return 'Not recorded';
  try {const date=typeof value?.toDate==='function'?value.toDate(): value instanceof Date?value:new Date(value); return date.toLocaleString('en-MY',{year:'numeric',month:'short',day:'numeric',hour:'2-digit',minute:'2-digit',second:'2-digit'});} catch {return 'Invalid time';}
}
function freshness(value) {
  if (!value || typeof value.toDate!=='function') return 'Unknown freshness';
  const delta=Date.now()-value.toDate().getTime();
  if (delta<0) return 'Phone time may be inaccurate';
  if (delta<60_000) return 'Less than a minute ago (not live)';
  if (delta<3600_000) return `${Math.floor(delta/60_000)} min ago (not live)`;
  if (delta<86_400_000) return `${Math.floor(delta/3600_000)} hr ago (not live)`;
  return `${Math.floor(delta/86_400_000)} days ago (not live)`;
}
function attr(value) {return H(value);}
function safeInputId(id) {return String(id??'').replace(/[^\w-]/g,'');}
function releaseMapImages() {
  for(const url of state.imageObjectUrls) URL.revokeObjectURL(url);
  state.imageObjectUrls=[];
}
function stopLive() {
  for(const unsub of state.liveUnsubs) {try {unsub();}catch (_) {}}
  state.liveUnsubs=[];
  releaseMapImages();
}
function setSyncStatus() {
  const node=el('syncStatus'); if(!node)return;
  if(!state.adminsVerified){node.textContent='Disconnected';return;}
  const seconds=state.lastSyncedAt?Math.max(0,Math.floor((Date.now()-state.lastSyncedAt)/1000)):null;
  node.textContent=seconds==null?'Connecting live sync…':
    seconds<10?'Live sync · updated just now':`Live sync · last update ${seconds}s ago`;
}
function watchLive(reference, token, callback, areaId) {
  const unsubscribe=onSnapshot(reference, snap=>{
    if(!samePage(token))return;
    state.lastSyncedAt=Date.now();setSyncStatus();callback(snap);
  }, error=>{
    if(!samePage(token))return;
    const area=el(areaId);if(area)area.innerHTML=errorPanel(friendlyError(error));
    toast('Live sync: '+friendlyError(error));
  });
  state.liveUnsubs.push(unsubscribe);
}
function setPage(section) {
  stopLive();
  state.activeSection=section;state.pageToken++;
  el('crumb').textContent=titles[section]||'Overview';
  $$('.nav-link').forEach(button=>button.classList.toggle('active',button.dataset.section===section));
  el('sidebar').classList.remove('open');el('menuScrim').classList.add('hidden');
  el('pageContent').innerHTML=loading();
  closeDrawer();
  switch (section) {
    case 'dashboard': return renderDashboard(state.pageToken);
    case 'users': return renderUsers(state.pageToken);
    case 'emergency': return renderEmergency(state.pageToken);
    case 'announcements': case 'facilities': return renderRecords(section,state.pageToken);
    case 'routes': return renderRoutes(state.pageToken);
    case 'beacons': return renderBeacons(state.pageToken);
    case 'maps': return renderMaps(state.pageToken);
    case 'bugs': return renderBugReports(state.pageToken);
  }
}
function samePage(token) {return state.pageToken===token && state.adminsVerified;}
function errorPanel(message) {return `<div class="panel" style="color:#b43f62">${H(message)}</div>`;}
function openDrawer(eyebrow,html) {
  el('drawerEyebrow').textContent=eyebrow;
  el('drawerBody').innerHTML=html;
  el('drawerScrim').classList.remove('hidden');el('detailDrawer').classList.remove('hidden');
  el('drawerClose').focus();
}
function closeDrawer() {releaseBugImage();el('drawerScrim').classList.add('hidden');el('detailDrawer').classList.add('hidden');}
function metric(label,value,icon,hint) {return `<div class="metric"><div class="metric-top"><span>${H(label)}</span><span class="metric-icon">${icon}</span></div><div class="metric-value">${H(value)}</div><div class="metric-hint">${H(hint)}</div></div>`;}

async function renderDashboard(token) {
  const userName=state.currentUser?.email?.split('@')[0] || 'Administrator';
  el('pageContent').innerHTML = `
  ${pageHead('CAMPUS ADMINISTRATION','Overview','Welcome to your Smart Campus control center.',`<button class="btn outline small" data-action="refresh">↻ Refresh</button>`)}
  <section class="welcome-hero"><div><div class="eyebrow">CONNECTED WORKSPACE</div><h2>Welcome back, ${H(userName)}.</h2><p>Manage campus information and review the last confirmed BLE checkpoints from consented users.</p></div><div class="hero-art">⌁</div></section>
  <div id="metrics" class="metric-grid">${metric('Registered Users','…','♙','Live Firestore count')}${metric('Navigation Routes','…','⌁','Live Firestore count')}${metric('BLE Beacons','…','◈','Configured records')}${metric('Announcements','…','◉','Saved records')}</div>
  <div class="two-col"><section class="panel"><h3 class="panel-title">Quick actions</h3><div class="shortcuts">
    <button class="shortcut" data-section="users"><b>Find a student</b><span>↗</span></button>
    <button class="shortcut" data-section="announcements"><b>Manage announcements</b><span>↗</span></button>
    <button class="shortcut" data-section="routes"><b>Review floor routes</b><span>↗</span></button>
    <button class="shortcut" data-section="emergency"><b>Emergency contacts</b><span>↗</span></button>
    <button class="shortcut" data-section="bugs"><b>Review bug reports</b><span>↗</span></button>
  </div></section><section class="panel"><h3 class="panel-title">Safety monitoring</h3><div class="safety-note"><span style="font-size:20px">ⓘ</span><div><b>Last detected ≠ live location.</b><br>Only users who enabled tracking can have checkpoint records. A phone may detect a beacon without proving the user is currently at that location.</div></div><button class="btn subtle" data-section="users" style="margin-top:17px">Open user history →</button></section></div>`;
  const counts={};
  const fields=['users','routes','beacons','announcements'];
  const draw=()=>{
    const target=el('metrics'); if(!target || !samePage(token))return;
    const v=key=>counts[key] == null?'…':String(counts[key]);
    target.innerHTML=metric('Registered Users',v('users'),'♙','Live Firestore count')+
      metric('Navigation Routes',v('routes'),'⌁','Live Firestore count')+
      metric('BLE Beacons',v('beacons'),'◈','Configured registry')+
      metric('Announcements',v('announcements'),'◉','Saved records');
  };
  // Listen only while Overview is open. Changes arrive without reloading the entire page.
  for(const name of fields)watchLive(collection(state.db,name),token,snap=>{counts[name]=snap.size;draw();},'metrics');
}
function profileName(user){return user.fullName||user.username||user.displayName||user.name||'Unnamed account';}
function userTable(list) {
  if (!list.length) return empty('No matching account','Try an exact Gmail or Student ID search across Firestore.');
  const body=list.map(item=>{const d=item.data();return `<tr><td><div class="cell-primary">${H(profileName(d))}</div><div class="cell-secondary">UID: ${H(item.id)}</div></td><td>${H(d.email || '—')}</td><td>${H(d.studentId ?? '—')}</td><td>${pill('Registered','green')}</td><td><button class="text-action" data-action="history" data-uid="${attr(item.id)}">BLE history ↗</button><br><button class="text-action" data-action="contact" data-uid="${attr(item.id)}">Emergency contact ↗</button></td></tr>`;}).join('');
  return `<div class="table-wrap"><table class="data-table"><thead><tr><th>ACCOUNT</th><th>EMAIL</th><th>STUDENT ID</th><th>STATUS</th><th>ACTION</th></tr></thead><tbody>${body}</tbody></table></div>`;
}
async function renderUsers(token) {
  el('pageContent').innerHTML=pageHead('ACCOUNTS','Manage Users','Search students, review BLE history, or open the emergency contact saved in their profile.',`<button class="btn outline small" data-action="refresh">↻ Refresh</button>`)+
  `<div class="search-card"><div class="search-item"><label class="form-label" for="searchUser">Gmail or Student ID</label><div class="search-box"><span class="mag">⌕</span><input id="searchUser" placeholder="e.g. student@school.edu / student ID" autocomplete="off" maxlength="120"></div></div><button id="searchAllBtn" class="btn primary" data-action="search-user">Search all users</button><button class="btn subtle" data-action="reset-user-search">Reset</button></div>
  <div class="status-strip safety-note">ⓘ &nbsp; BLE history is based on confirmed detections previously uploaded by a user who enabled tracking. It is not a live location service.</div><p class="subcopy" id="userCount">Loading first 100 user profiles…</p><div id="usersArea">${loading()}</div>`;
  state.searchMode=false;
  watchLive(query(collection(state.db,'users'),limit(100)),token,snap=>{
    state.cachedUsers=snap.docs;
    if(!state.searchMode)renderUserFilter();
  },'usersArea');
}
function renderUserFilter() {
  if(!el('usersArea'))return;
  const term=(el('searchUser')?.value||'').trim().toLowerCase();
  const filtered=state.cachedUsers.filter(u=>[profileName(u.data()),u.data().email,u.data().studentId].some(v=>String(v??'').toLowerCase().includes(term)));
  state.visibleUsers=filtered;
  el('userCount').textContent=`${filtered.length} profile(s) shown · filtering the first ${state.cachedUsers.length} loaded profiles. Use Search all users for an exact Firestore search.`;
  el('usersArea').innerHTML=userTable(filtered);
}
async function searchAllUsers() {
  const term=(el('searchUser')?.value||'').trim();
  if(!term)return toast('Enter the complete Gmail or Student ID.');
  const token=state.pageToken, button=el('searchAllBtn');
  state.searchMode=true;
  button.disabled=true;el('userCount').textContent='Searching Firestore…';
  const field=term.includes('@')?'email':'studentId';
  try {
    let snap=await getDocs(query(collection(state.db,'users'),where(field,'==',term),limit(30)));
    if(snap.empty&&field==='studentId'&&/^\d{1,15}$/.test(term)&&Number.isSafeInteger(Number(term))){
      snap=await getDocs(query(collection(state.db,'users'),where(field,'==',Number(term)),limit(30)));
    }
    if(!samePage(token))return;
    el('usersArea').innerHTML=userTable(snap.docs);
    el('userCount').textContent=`${snap.size} exact match(es) from Firestore`;
  } catch(err) {if(samePage(token))toast(friendlyError(err));}
  finally {if(samePage(token))button.disabled=false;}
}
async function showUserHistory(uid){
  if(!uid)return;
  const user = state.cachedUsers.find(d=>d.id===uid);
  openDrawer('USER SAFETY HISTORY',`<h2>${H(user?profileName(user.data()):'User Location History')}</h2><p class="muted">Read-only movement history for this Firebase UID. This is not an exact or live location.</p>${loading('Reading user and tracking history from Firestore…')}`);
  const token=state.pageToken;
  try {
    const profile=await getDoc(doc(state.db,'users',uid));
    if(!state.adminsVerified||state.pageToken!==token||el('detailDrawer').classList.contains('hidden'))return;
    if(!profile.exists())throw new Error('User profile was not found.');
    const data=profile.data();
    let latest=null, events=[];
    const partialErrors=[];
    try {const latestSnap=await getDoc(doc(state.db,'beaconTracking',uid));latest=latestSnap.exists()?latestSnap.data():null;}
    catch(err){partialErrors.push('Last known checkpoint: '+friendlyError(err));}
    try {const eventsSnap=await getDocs(query(collection(state.db,'beaconTracking',uid,'events'),orderBy('detectedAtClient','desc'),limit(100)));events=eventsSnap.docs.map(d=>({...d.data(),id:d.id}));}
    catch(err){partialErrors.push('Movement history: '+friendlyError(err));}
    if(!state.adminsVerified||state.pageToken!==token||el('detailDrawer').classList.contains('hidden'))return;
    const lv=latest?.lastFloor==null?'—':`Level ${latest.lastFloor}`;
    const latestHTML=!latest?empty('No location history uploaded','The user may not have enabled tracking, or may have deleted their history.'):
      `<div class="drawer-card"><div class="eyebrow">LAST KNOWN CHECKPOINT</div><h2 style="font-size:23px">${H(latest.lastBeaconId||'No checkpoint recorded')}</h2><b>${H(latest.lastPlace||'—')}</b><p class="muted">${H(latest.lastCampus||'—')} · ${H(lv)}</p><div class="kv"><span>Phone detected</span><span>${H(fmtDate(latest.lastClientDetectedAt))}</span></div><div class="kv"><span>Server uploaded</span><span>${H(fmtDate(latest.lastUploadedAt))}</span></div><div class="kv"><span>Freshness</span><span>${H(freshness(latest.lastClientDetectedAt))}</span></div><div class="kv"><span>Last preference</span><span>${latest.trackingEnabled===true?pill('ON (not verified live)','green'):pill('OFF / unknown','gray')}</span></div></div>`;
    const listHTML=events.length?`<div class="drawer-card"><ul class="timeline">${events.map(e=>`<li><strong>${H(e.beaconId||'Beacon')} · ${H(e.place||'Unknown checkpoint')}</strong><small>${H(e.campus||'—')} · Level ${H(e.floor??'?')} · RSSI ${H(e.rssiDbm??'—')} dBm</small><small>Detected: ${H(fmtDate(e.detectedAtClient))}<br>Uploaded: ${H(fmtDate(e.uploadedAt))}</small></li>`).join('')}</ul></div>`:empty('No movement events','No saved checkpoint events were found for this user.');
    el('drawerBody').innerHTML=`<h2>${H(profileName(data))}</h2><p class="muted">${H(data.email||'No email')} · Student ID: ${H(data.studentId??'—')}</p><p class="subcopy">UID: ${H(uid)}</p><div class="safety-note">ⓘ &nbsp; Checkpoint detections are historical observations, not current person locations.</div>${partialErrors.map(errorPanel).join('')}<div class="section-head"><h3>Location summary</h3></div>${latestHTML}<div class="section-head"><h3>Movement History</h3><span>Latest 100 events</span></div>${listHTML}`;
  } catch(err) {el('drawerBody').innerHTML=errorPanel(friendlyError(err));}
}
function dateMillis(t) {if(!t)return 0;try{return typeof t.toMillis==='function'?t.toMillis():new Date(t).getTime()||0;}catch{return 0;}}
function cardRecord(name,item) {
  const d=item.data(),title=name==='announcements'?d.title:d.name;
  const sub=name==='announcements'?d.message:[d.campus,d.floor==null?null:`Level ${d.floor}`,d.description].filter(Boolean).join(' · ');
  return `<article class="record-card"><div style="display:flex;justify-content:space-between;align-items:center"><span class="icon-orb">${records[name].icon}</span>${pill(d.published?'Published':'Draft',d.published?'green':'gray')}</div><h3>${H(title||'Untitled')}</h3><p>${H(str(sub,'No description'))}</p><div class="record-meta"><small class="muted">${H(item.id)}</small><button class="text-action" data-action="edit-record" data-type="${name}" data-id="${attr(item.id)}">Edit ↗</button></div></article>`;
}
async function renderRecords(name,token){
  const meta=records[name];
  el('pageContent').innerHTML=pageHead('CAMPUS DATA',name==='announcements'?'Announcements':'Manage Facilities',
    name==='announcements'?'Publish campus information for students and visitors.':'Maintain the facilities directory shared with the Android app.',
    `<button class="btn outline small" data-action="refresh">↻ Refresh</button>${name==='facilities'?'<button class="btn subtle small" data-action="import-facilities">Import Android rooms</button>':''}<button class="btn primary small" data-action="add-record" data-type="${name}">+ Add ${meta.singular}</button>`)+`<div id="recordGrid" class="card-grid">${loading()}</div>`;
  watchLive(query(collection(state.db,name),limit(200)),token,snap=>{
    state[`${name}Docs`]=snap.docs;
    el('recordGrid').innerHTML=snap.empty?empty('No records yet',`Create your first ${meta.singular.toLowerCase()}.`):snap.docs.map(d=>cardRecord(name,d)).join('');
  },'recordGrid');
}
function inputField(key,value){
  const label={title:'Title',message:'Message',name:'Name',campus:'Campus',floor:'Floor',description:'Description',hours:'Opening hours',status:'Status',published:'Published'}[key]||key;
  if(key==='published')return `<label class="checkline"><input name="${key}" type="checkbox" ${value===true?'checked':''}> ${label} (visible to students)</label>`;
  if(key==='campus')return `<div class="field-group"><label class="form-label">${label}</label><select name="${key}"><option value="Stampin" ${value==='Stampin'?'selected':''}>Stampin</option><option value="Tropic City" ${value==='Tropic City'?'selected':''}>Tropic City</option></select></div>`;
  const tag=(key==='description'||key==='message')?'textarea':'input';
  const required=(key==='title'||key==='message'||key==='name');
  return `<div class="field-group"><label class="form-label" for="field_${key}">${label}</label>${tag==='textarea'?`<textarea id="field_${key}" name="${key}" ${required?'required':''}>${H(value??'')}</textarea>`:`<input class="field-input" id="field_${key}" name="${key}" type="${key==='floor'?'number':'text'}" ${key==='floor'?'min="1" max="100"':''} value="${attr(value??'')}" ${required?'required':''}>`}</div>`;
}
// Secure local push bridge. Never send admin credentials or service-account keys
// in the browser; only the Firebase user's short-lived ID token is sent to PHP.
async function sendAnnouncementPush(announcementId) {
  const user = state.auth?.currentUser;
  if (!user || !state.adminsVerified) throw new Error('Administrator session expired. Please sign in again.');
  const token = await user.getIdToken();
  let response;
  try {
    response = await fetch('./api/push-announcement.php', {
      method:'POST',
      headers:{'Content-Type':'application/json', 'Authorization':`Bearer ${token}`},
      body:JSON.stringify({announcementId}),
      cache:'no-store',
      credentials:'same-origin',
    });
  } catch (_) {
    throw new Error('PHP push server unavailable. Make sure XAMPP Apache is running.');
  }
  let result;
  try { result=await response.json(); }
  catch (_) {
    throw new Error(`PHP endpoint returned HTTP ${response.status} with non-JSON content. Open http://localhost/smartcampus-admin/api/push-announcement.php to check the PHP endpoint (expected JSON error 405 on GET).`);
  }
  if (!response.ok || !result.ok) throw new Error(result.error || `Push failed (HTTP ${response.status}).`);
  return result;
}

function editRecord(type,id){
  const item=state[`${type}Docs`]?.find(d=>d.id===id), data=item?.data()||{};
  const title=`${item?'Edit':'Add'} ${records[type].singular}`;
  const pushHint = type==='announcements'
    ? '<div class="safety-note" style="margin:14px 0">A published announcement is saved to Firestore, then sent to subscribed Android phones via your secure local PHP/FCM backend. XAMPP must be running. Drafts do not send notifications.</div>'
    : '';
  openDrawer('CAMPUS DATA EDITOR',`<h2>${H(title)}</h2><p class="muted">Changes are saved in your existing Firestore project and may affect the Android app.</p>${pushHint}<form id="recordForm">${records[type].fields.map(k=>inputField(k,data[k])).join('')}<div id="recordFormError" class="error-line" role="alert" aria-live="polite"></div><div class="drawer-actions"><button type="submit" class="btn primary">Save to Firebase</button>${item?`<button type="button" class="btn danger" id="deleteRecord">Delete ${H(records[type].singular)}</button>`:''}</div></form>`);
  let lastSavedAnnouncementId=id;
  function showPushFailure(err) {
    const errorLine=el('recordFormError');
    if(!errorLine)return;
    errorLine.textContent=`Saved to Firestore, but FCM push failed: ${err.message}. You can retry without re-saving.`;
    let retry=el('retryAnnouncementPush');
    if(!retry){
      retry=document.createElement('button');
      retry.type='button';retry.id='retryAnnouncementPush';retry.className='btn outline';
      retry.textContent='Retry notification';
      $('.drawer-actions',el('recordForm')).prepend(retry);
      retry.addEventListener('click',async()=>{
        retry.disabled=true;errorLine.textContent='Retrying notification…';
        try {
          const result=await sendAnnouncementPush(lastSavedAnnouncementId);
          toast(result.alreadySent?'Notification already sent.':'Notification accepted by FCM.');
          closeDrawer();setPage(type);
        }catch(error){showPushFailure(error);retry.disabled=false;}
      });
    }
  }
  el('recordForm').addEventListener('submit',async(e)=>{
    e.preventDefault();const form=e.currentTarget,button=$('button[type="submit"]',form);const fd=new FormData(form),payload={};
    for(const field of records[type].fields){let v=fd.get(field); if(field==='published'){payload[field]=$(`[name="published"]`,form).checked;continue;}
      if(field==='floor'){v=Number(v);if(!Number.isInteger(v)||v<1||v>100){el('recordFormError').textContent='Floor must be from 1 to 100.';return;} }
      else v=String(v??'').trim();
      if(records[type].required.includes(field)&&!v){el('recordFormError').textContent=`${field} is required.`;return;}
      payload[field]=v;
    }
    if(type==='facilities')payload.floorNumber=payload.floor;
    payload.updatedAt=serverTimestamp();button.disabled=true;
    el('recordFormError').textContent='';
    try {
      if(lastSavedAnnouncementId && type==='announcements'){
        await setDoc(doc(state.db,type,lastSavedAnnouncementId),payload,{merge:true});
      } else if(id){
        await setDoc(doc(state.db,type,id),payload,{merge:true});
      } else {
        const saved=await addDoc(collection(state.db,type),payload);
        if(type==='announcements')lastSavedAnnouncementId=saved.id;
      }
      if(type==='announcements' && payload.published){
        // Firestore saved successfully; push is a separate operation and can fail.
        try {
          const result=await sendAnnouncementPush(lastSavedAnnouncementId);
          toast(result.alreadySent?'Announcement saved. Identical notification was already sent.':'Announcement saved. FCM accepted notification.');
        }catch(pushError){showPushFailure(pushError);button.disabled=false;return;}
      } else toast(`${records[type].singular} saved.`);
      closeDrawer();setPage(type);
    }catch(err){el('recordFormError').textContent=friendlyError(err);button.disabled=false;}
  });
  if(item)el('deleteRecord').addEventListener('click',async()=>{
    if(!confirm(`Delete this ${records[type].singular.toLowerCase()} from Firebase? This cannot be undone.`))return;
    try {await deleteDoc(doc(state.db,type,id));toast('Record deleted.');closeDrawer();setPage(type);}catch(err){toast(friendlyError(err));}
  });
}
async function renderRoutes(token){
  el('pageContent').innerHTML=pageHead('NAVIGATION DATA','Campus Routes','Review Firestore routes and their saved waypoints. Editing is disabled in this first web version.',`<button class="btn outline small" data-action="refresh">↻ Refresh</button>`)+`<div class="safety-note status-strip">ⓘ &nbsp; Your calibrated Level 3/4 routes are preserved. No web route changes are sent to Firebase.</div><div id="routeArea">${loading()}</div>`;
  watchLive(query(collection(state.db,'routes'),limit(200)),token,snap=>{
    el('routeArea').innerHTML=snap.empty?empty('No route documents found','Check that your Android route uploader has saved routes to Firestore.'):
     `<div class="table-wrap"><table class="data-table"><thead><tr><th>ROUTE DOCUMENT</th><th>CAMPUS</th><th>FLOOR</th><th>ACTION</th></tr></thead><tbody>${snap.docs.map(d=>{const x=d.data();return `<tr><td><span class="cell-primary">${H(d.id)}</span></td><td>${H(x.campus||'—')}</td><td>${H(x.floor??x.level??'—')}</td><td><button class="text-action" data-action="view-route" data-id="${attr(d.id)}">View points ↗</button></td></tr>`}).join('')}</tbody></table></div>`;
  },'routeArea');
}
async function showRoute(id){
  openDrawer('READ-ONLY ROUTE',`<h2>${H(id)}</h2><p class="muted">Saved coordinates from your existing Firestore routePoints collection.</p>${loading()}`);
  try {
    const snap=await getDocs(query(collection(state.db,'routes',id,'routePoints'),limit(200)));
    if(el('detailDrawer').classList.contains('hidden'))return;
    const pts=snap.docs.sort((a,b)=>Number(a.data().order??1e6)-Number(b.data().order??1e6));
    el('drawerBody').innerHTML=`<h2>${H(id)}</h2><p class="muted">${pts.length} waypoint documents · Read-only</p><div class="safety-note">Calibrated waypoints should only be changed after making a backup and confirming the door position on site.</div>`+
      (pts.length?`<div class="drawer-card">${pts.map(d=>{const x=d.data();return `<div class="kv"><span>${H(x.order??'—')} · ${H(x.name||d.id)}</span><span>x: ${H(x.x??'—')} &nbsp; y: ${H(x.y??'—')}</span></div>`}).join('')}</div>`:empty('No routePoints found'));
  }catch(err){el('drawerBody').innerHTML=errorPanel(friendlyError(err));}
}
async function renderBeacons(token){
  el('pageContent').innerHTML=pageHead('NAVIGATION DATA','BLE Beacons',
    'Review and maintain the Firestore registry. Android scanner assignments stay in Java / device settings.',
    `<button class="btn outline small" data-action="refresh">↻ Refresh</button><button class="btn subtle small" data-action="import-beacons">Import 8 Android MACs</button><button class="btn primary small" data-action="add-beacon">+ Add Beacon</button>`)+
    `<div class="safety-note status-strip">ⓘ &nbsp; Importing a beacon creates a registry record only; it does not activate a physical device, change an Android MAC or prove a beacon is online. Level 3 placements and Level 4 B3 settings should be verified against actual hardware.</div><div id="beaconArea">${loading()}</div>`;
  watchLive(query(collection(state.db,'beacons'),limit(100)),token,snap=>{
    state.beaconDocs=snap.docs;
    el('beaconArea').innerHTML=snap.empty?empty('No Firestore beacon records','Click "Import 8 Android MACs" to register the devices already defined in your Java source.'):
      `<div class="table-wrap"><table class="data-table"><thead><tr><th>BEACON</th><th>MAC ADDRESS</th><th>LOCATION</th><th>REGISTRY</th><th>ACTION</th></tr></thead><tbody>${snap.docs.map(d=>{
        const v=d.data();return `<tr><td><div class="cell-primary">${H(v.name||d.id)}</div></td><td>${H(v.mac||'—')}</td><td>${H([v.campus,v.floor==null?'':`Level ${v.floor}`,v.location].filter(Boolean).join(' · '))}</td><td>${pill(v.enabled?'Confirmed record':'Needs verification',v.enabled?'green':'gray')}</td><td><button class="text-action" data-action="edit-beacon" data-id="${attr(d.id)}">Edit ↗</button></td></tr>`;
      }).join('')}</tbody></table></div>`;
  },'beaconArea');
}
async function renderMaps(token){
  state.mapDocs=[];
  el('pageContent').innerHTML=pageHead('NAVIGATION DATA','Campus Maps',
    'Five floor plans are included in this admin website. Preview them here; publish each one to Firebase when ready.',
    `<button class="btn outline small" data-action="refresh">↻ Refresh</button><button class="btn primary small" data-action="upload-map" data-id="stampin_l3">+ Upload Custom Map</button>`)+
    `<div class="safety-note status-strip">ⓘ &nbsp; The maps shown below are bundled with this admin website. They are <b>not automatically uploaded to Firebase</b>. Use “Publish to Firebase” to update the <code>campusMaps</code> record read by Android. Existing Android drawable maps are not modified.</div><div id="mapArea">${drawMapCards([])}</div>`;
  // Always show bundled maps, including when there are no Firestore documents yet.
  const unsubscribe=onSnapshot(query(collection(state.db,'campusMaps'),limit(50)),snap=>{
    if(!samePage(token))return;
    state.lastSyncedAt=Date.now();setSyncStatus();
    state.mapDocs=snap.docs;
    el('mapArea').innerHTML=drawMapCards(snap.docs);
  },error=>{
    if(!samePage(token))return;
    el('mapArea').innerHTML=`<div class="safety-note map-firestore-warning">Firebase status unavailable: ${H(friendlyError(error))}. You can still preview the five bundled maps.</div>`+drawMapCards([]);
  });
  state.liveUnsubs.push(unsubscribe);
}
// --------------- Emergency contacts (admin-only Firestore profile view) ---------------
function emergencyStatus(data) {
  return data.emergencyContactName && data.emergencyContactRelationship && data.emergencyContactPhone;
}
function emergencyTable(list) {
  if(!list.length)return empty('No matching profiles','Try a complete email or student ID.');
  return `<div class="table-wrap"><table class="data-table"><thead><tr><th>USER</th><th>EMAIL</th><th>EMERGENCY CONTACT</th><th>ACTION</th></tr></thead><tbody>${list.map(user=>{
    const d=user.data();
    return `<tr><td><div class="cell-primary">${H(d.fullName||profileName(d))}</div><div class="cell-secondary">${H(d.studentId||'No student ID')}</div></td><td>${H(d.email||'—')}</td><td>${emergencyStatus(d)?pill('Provided','green'):pill('Incomplete','gray')}</td><td><button class="text-action" data-action="contact" data-uid="${attr(user.id)}">View contact ↗</button></td></tr>`;
  }).join('')}</tbody></table></div>`;
}
function renderEmergencyFilter(){
  const area=el('emergencyArea');if(!area)return;
  const term=(el('searchEmergency')?.value||'').toLowerCase().trim();
  const filtered=state.cachedEmergency.filter(user=>{
    const d=user.data();return [d.fullName,profileName(d),d.email,d.studentId].some(v=>String(v??'').toLowerCase().includes(term));
  });
  el('emergencyCount').textContent=`${filtered.length} account(s) displayed from the first ${state.cachedEmergency.length} profiles · Contact numbers are revealed only after selecting a user.`;
  area.innerHTML=emergencyTable(filtered);
}
function renderEmergency(token) {
  el('pageContent').innerHTML=pageHead('CAMPUS SAFETY','Emergency Contacts',
    'Authorized administrators can look up the emergency contact that a user entered in Edit Profile.',
    `<button class="btn outline small" data-action="refresh">↻ Refresh</button>`)+
    `<div class="safety-note status-strip">ⓘ &nbsp; Emergency details are sensitive. Access them only for legitimate campus safety purposes. This page does not track a person’s current location.</div>`+
    `<div class="search-card"><div class="search-item"><label for="searchEmergency" class="form-label">Name, Gmail or Student ID</label><div class="search-box"><span class="mag">⌕</span><input id="searchEmergency" placeholder="Search registered users" maxlength="120" autocomplete="off"></div></div><button class="btn primary" data-action="search-emergency">Search all users</button><button class="btn subtle" data-action="reset-emergency">Reset</button></div>`+
    `<p class="subcopy" id="emergencyCount">Loading profiles…</p><div id="emergencyArea">${loading()}</div>`;
  state.emergencySearchMode=false;
  watchLive(query(collection(state.db,'users'),limit(100)),token,snap=>{
    state.cachedEmergency=snap.docs;
    if(!state.emergencySearchMode)renderEmergencyFilter();
  },'emergencyArea');
}
async function searchEmergencyAll() {
  const term=(el('searchEmergency')?.value||'').trim();
  if(!term){state.emergencySearchMode=false;renderEmergencyFilter();return;}
  state.emergencySearchMode=true;
  const token=state.pageToken, field=term.includes('@')?'email':'studentId';
  try {
    let snap=await getDocs(query(collection(state.db,'users'),where(field,'==',term),limit(30)));
    if(snap.empty&&field==='studentId'&&/^\d{1,15}$/.test(term)&&Number.isSafeInteger(Number(term)))
      snap=await getDocs(query(collection(state.db,'users'),where(field,'==',Number(term)),limit(30)));
    if(!samePage(token))return;
    el('emergencyArea').innerHTML=emergencyTable(snap.docs);
    el('emergencyCount').textContent=`${snap.size} exact Firestore match(es).`;
  }catch(err){if(samePage(token))el('emergencyArea').innerHTML=errorPanel(friendlyError(err));}
}
async function showEmergencyContact(uid) {
  if(!uid||!state.adminsVerified)return;
  const token=state.pageToken;
  openDrawer('PRIVATE · EMERGENCY CONTACT',`<h2>Contact details</h2>${loading('Reading the latest profile…')}`);
  try {
    const snap=await getDoc(doc(state.db,'users',uid));
    if(!samePage(token)||el('detailDrawer').classList.contains('hidden'))return;
    if(!snap.exists())throw new Error('This user profile no longer exists.');
    const d=snap.data(), name=d.fullName||profileName(d);
    const fields=[['Contact name',d.emergencyContactName],['Relationship',d.emergencyContactRelationship],['Phone number',d.emergencyContactPhone]];
    const cleaned=String(d.emergencyContactPhone||'').replace(/[^\d+]/g,'');
    const phoneLink=/^\+?\d{7,15}$/.test(cleaned)?`<a class="btn primary" href="tel:${attr(cleaned)}">Call emergency contact</a>`:'';
    el('drawerBody').innerHTML=`<h2>${H(name)}</h2><p class="muted">${H(d.email||'No email')} · ID: ${H(d.studentId??'—')}</p>`+
      `<div class="safety-note">Only use these personal details when authorized and necessary. Check that the number is still correct before acting.</div>`+
      `<div class="drawer-card">${fields.map(([label,value])=>`<div class="kv"><span>${H(label)}</span><span>${H(value||'Not provided')}</span></div>`).join('')}</div>`+
      (emergencyStatus(d)?`<div class="drawer-actions">${phoneLink}</div>`:`<div class="safety-note">Emergency details are incomplete. Ask the user to complete Profile → Edit Profile in the Android app.</div>`);
  }catch(err){if(samePage(token))el('drawerBody').innerHTML=errorPanel(friendlyError(err));}
}

// --------------- One-time safe imports: Android built-in reference data ---------------
function slug(str){return String(str).toLowerCase().trim().replace(/[^a-z0-9]+/g,'_').replace(/^_+|_+$/g,'');}
const ANDROID_ROOM_CATALOG={
  'Stampin':{
    1:['LT 1','LT 2','Restaurant Lab'],
    2:['A201','A202','A203','A204','A205','A206','A207','A208','Open Computer Lab'],
    3:['A301','A302','A303','A304/305 Science Laboratory','A306 Lecture Room','Tan Sri Aziz Hall (TSA)','Academic Office (School of Engineering)','Registrar Office','Toilet (near A301)'],
    4:['Android Lab','I.T Lecture Room','Software Engineering Lab 2','Information Technology Lab 2','Software Engineering Lab 1','Information Technology Lab 1','I.T Lecture Room (A301)','I.T Office','Office',"CEO's Office",'Toilet']
  },
  'Tropic City':{6:['Computer Lab 1','Computer Lab 2','Computer Lab 3','Computer Lab 4','Computer Lab 5','Computer Lab 6','Classroom 12','Classroom 13','Classroom 14','Classroom 15','Classroom 16','Classroom 18']}
};
const ANDROID_BEACONS=[
  ['L3B1','02:00:00:00:03:01','Level 3 Lift',3,'Level 3 assignment: confirm physical placement'],
  ['L3B2','02:00:00:00:03:02','Level 3 First Turn',3,'Level 3 assignment: confirm physical placement'],
  ['L3B3','02:00:00:00:03:03','Level 3 Second Turn',3,'Level 3 assignment: confirm physical placement'],
  ['L3B4','02:00:00:00:03:04','A304/A305 Science Lab wall',3,'Level 3 assignment: confirm physical placement'],
  ['B1','02:00:00:00:04:01','Level 4 Lift',4,'Android scanner local MAC'],
  ['B2','02:00:00:00:04:02','Level 4 First Turn',4,'Android scanner local MAC'],
  ['B3','02:00:00:00:04:03','Level 4 Second Turn',4,'Android scanner B3 MAC can be customized on the phone'],
  ['B4','02:00:00:00:04:04','Android Lab Entrance',4,'Android scanner local MAC']
];
async function importMissing(collectionName,items) {
  if(!state.adminsVerified)throw Error('Admin session expired.');
  const missing=[];
  for(const [id,payload] of items){
    const existing=await getDoc(doc(state.db,collectionName,id));
    if(!existing.exists())missing.push([id,payload]);
  }
  if(!missing.length)return {added:0,skipped:items.length};
  const batch=writeBatch(state.db);
  for(const [id,payload] of missing)batch.set(doc(state.db,collectionName,id),{...payload,createdAt:serverTimestamp()});
  await batch.commit();
  return {added:missing.length,skipped:items.length-missing.length};
}
async function importCatalog() {
  if(!confirm('Import the Android built-in classroom directory into Firestore facilities? Existing document IDs will be SKIPPED, not overwritten. These rooms will become published in Facilities.'))return;
  const entries=[];
  for(const [campus,byFloor] of Object.entries(ANDROID_ROOM_CATALOG))
    for(const [f,rooms] of Object.entries(byFloor))for(const name of rooms){
      const floor=Number(f),id=`${slug(campus)}_l${floor}_${slug(name)}`;
      entries.push([id,{name,campus,floor,floorNumber:floor,published:true,type:'room',description:'',status:'',source:'Android built-in catalog'}]);
    }
  try{const result=await importMissing('facilities',entries);toast(`Facilities: ${result.added} added, ${result.skipped} existing left unchanged.`);}
  catch(err){toast('Import failed: '+friendlyError(err));}
}
async function importBeacons() {
  if(!confirm('Add the eight MAC references from the Android source to Firestore beacons? This only fills the Admin registry. It will NOT reconfigure or activate physical beacons. Existing entries will be skipped.'))return;
  const entries=ANDROID_BEACONS.map(([id,mac,location,floor,note])=>[id,{name:id,mac,location,campus:'Stampin',floor,note,enabled:false,source:'Android Java reference'}]);
  try{const result=await importMissing('beacons',entries);toast(`BLE registry: ${result.added} added, ${result.skipped} existing unchanged.`);}
  catch(err){toast('Import failed: '+friendlyError(err));}
}
function editBeacon(id){
  const original=state.beaconDocs?.find(d=>d.id===id)?.data()||{};
  openDrawer('BEACON CONFIGURATION',`<h2>${id?'Edit beacon':'Add beacon'}</h2><p class="muted">This is an Admin registry only. Android BLE MAC addresses are configured in Java / phone settings, not read from this collection.</p>
    <form id="beaconForm">
      <div class="field-group"><label class="form-label">Beacon ID (B1, L3B1…)</label><input class="field-input" name="beaconId" required ${id?'readonly':''} value="${attr(id||'')}"></div>
      <div class="field-group"><label class="form-label">MAC address</label><input class="field-input" name="mac" required value="${attr(original.mac||'')}" placeholder="02:00:00:00:0A:0A"></div>
      <div class="field-group"><label class="form-label">Campus</label><select name="campus"><option value="Stampin" ${original.campus!=='Tropic City'?'selected':''}>Stampin</option><option value="Tropic City" ${original.campus==='Tropic City'?'selected':''}>Tropic City</option></select></div>
      <div class="field-group"><label class="form-label">Floor</label><input class="field-input" type="number" name="floor" min="1" max="100" value="${attr(original.floor||4)}"></div>
      <div class="field-group"><label class="form-label">Checkpoint name / location</label><input class="field-input" name="location" required value="${attr(original.location||'')}"></div>
      <div class="field-group"><label class="form-label">Notes</label><textarea name="note">${H(original.note||'')}</textarea></div>
      <label class="checkline"><input type="checkbox" name="enabled" ${original.enabled?'checked':''}> Confirmed in Admin registry (not physical online status)</label>
      <p id="beaconError" class="error-line" role="alert"></p><div class="drawer-actions"><button class="btn primary" type="submit">Save configuration</button></div></form>`);
  el('beaconForm').addEventListener('submit',async ev=>{
    ev.preventDefault();const fd=new FormData(ev.currentTarget);
    const beaconId=String(fd.get('beaconId')||'').trim(),mac=String(fd.get('mac')||'').trim().toUpperCase();
    const floor=Number(fd.get('floor'));
    if(!/^[a-zA-Z0-9_-]{1,50}$/.test(beaconId)||!/^(?:[\dA-F]{2}:){5}[\dA-F]{2}$/.test(mac)||!Number.isInteger(floor)||floor<1||floor>100){el('beaconError').textContent='Enter a valid ID, MAC address and floor.';return;}
    const btn=ev.currentTarget.querySelector('[type="submit"]');btn.disabled=true;
    try{await setDoc(doc(state.db,'beacons',beaconId),{name:beaconId,mac,floor,campus:String(fd.get('campus')),location:String(fd.get('location')||'').trim(),note:String(fd.get('note')||'').trim(),enabled:fd.get('enabled')==='on',updatedAt:serverTimestamp()},{merge:true});toast('Beacon registry updated (Android BLE settings unchanged).');closeDrawer();}
    catch(err){el('beaconError').textContent=friendlyError(err);}
    finally{btn.disabled=false;}
  });
}

// ------------------------- User bug report inbox -------------------------
// Existing Android and User Website clients both write to bugReports.
// A photo is optional and stored as a small Firestore Bytes/Blob field `image`.
function bugStatusLabel(code){return ({new:'New',in_progress:'In Progress',resolved:'Resolved'})[code]||'New';}
function bugStatusPill(code){return pill(bugStatusLabel(code),code==='resolved'?'green':code==='in_progress'?'gray':'');}
function bugHasImage(data){return !!data.image && typeof data.image.toUint8Array==='function';}
function renderBugReports(token){
  el('pageContent').innerHTML=pageHead('USER SUPPORT','Bug Reports',
    'Review reports from the Android App and User Website. Optional screenshots are visible only to authorized admins.',
    `<button class="btn outline small" data-action="refresh">↻ Refresh</button>`)+
    `<div class="bug-controls"><label class="form-label" for="bugFilter">Report status</label>
    <select id="bugFilter" class="field-input"><option value="all">All reports</option>
    <option value="new">New</option><option value="in_progress">In Progress</option>
    <option value="resolved">Resolved</option></select></div><div id="bugArea">${loading()}</div>`;
  state.bugFilter='all';
  // Ordering needs no additional composite index. New reports have serverTimestamp.
  const q=query(collection(state.db,'bugReports'),orderBy('createdAt','desc'),limit(120));
  watchLive(q,token,snap=>{state.bugDocs=snap.docs;drawBugReports();},'bugArea');
}
function drawBugReports(){
  const area=el('bugArea');if(!area)return;
  const filtered=state.bugDocs.filter(d=>state.bugFilter==='all'||(d.data().status||'new')===state.bugFilter);
  const totals=state.bugDocs.reduce((acc,d)=>{const status=d.data().status||'new';acc[status]=(acc[status]||0)+1;return acc;},{});
  const headline=`<div class="bug-overview"><strong>${state.bugDocs.length} recent reports</strong>
    <span>New: ${totals.new||0} · In Progress: ${totals.in_progress||0} · Resolved: ${totals.resolved||0}</span>
    <small>Showing up to the 120 newest reports (including reports without screenshots).</small></div>`;
  if(!filtered.length){area.innerHTML=headline+empty('No reports to show','Reports appear here after users submit them with a signed-in account.');return;}
  area.innerHTML=headline+`<div class="table-wrap"><table class="data-table"><thead><tr>
    <th>SUBMITTED</th><th>USER / SOURCE</th><th>CATEGORY</th><th>DESCRIPTION</th><th>PHOTO</th><th>STATUS</th><th>ACTION</th>
    </tr></thead><tbody>${filtered.map(item=>{
      const d=item.data();return `<tr><td>${H(fmtDate(d.createdAt))}</td>
       <td><div class="cell-primary">${H(d.email||d.uid||'Unknown')}</div><div class="cell-secondary">${H(d.source||'Legacy report')}</div></td>
       <td>${H(d.category||'Other')}</td><td class="bug-summary">${H(String(d.details||'').slice(0,110))}</td>
       <td>${bugHasImage(d)?'📷 Yes':'—'}</td><td>${bugStatusPill(d.status||'new')}</td>
       <td><button class="text-action" data-action="view-bug" data-id="${attr(item.id)}">View report ↗</button></td></tr>`;
    }).join('')}</tbody></table></div>`;
}
function releaseBugImage(){if(state.bugImageUrl){URL.revokeObjectURL(state.bugImageUrl);state.bugImageUrl=null;}}
function showBugReport(id){
  releaseBugImage();
  const snap=state.bugDocs.find(d=>d.id===id);if(!snap){toast('Report not found. Refresh the page.');return;}
  const d=snap.data();
  let screenshot='<p class="muted">No screenshot was attached.</p>';
  if(bugHasImage(d)){
    try{
      const bytes=d.image.toUint8Array();
      if(bytes.length>0&&bytes.length<=400000){
        const url=URL.createObjectURL(new Blob([bytes],{type:'image/jpeg'}));state.bugImageUrl=url;
        screenshot=`<a href="${attr(url)}" target="_blank" rel="noopener" title="Open screenshot"><img class="bug-full-image" src="${attr(url)}" alt="Screenshot attached to bug report"></a>
        <p class="muted">Screenshot · ${Math.round(bytes.length/1024)} KB. Click to view full-size.</p>`;
      }else screenshot='<p class="muted">Screenshot unavailable: unexpected file size.</p>';
    }catch(error){screenshot='<p class="muted">Screenshot could not be decoded.</p>';}
  }
  const code=['new','in_progress','resolved'].includes(d.status)?d.status:'new';
  openDrawer('USER SUPPORT',`<h2>Bug report</h2><div class="bug-detail-meta">
     <div><strong>Reported</strong><span>${H(fmtDate(d.createdAt))}</span></div>
     <div><strong>User</strong><span>${H(d.email||d.uid||'Unknown')}</span></div>
     <div><strong>Source</strong><span>${H(d.source||'Not recorded')}</span></div>
     <div><strong>Category</strong><span>${H(d.category||'Other')}</span></div>
     <div><strong>Report ID</strong><span>${H(snap.id)}</span></div></div>
     <h3>Description</h3><div class="bug-detail-text">${H(d.details||'No description')}</div>
     <h3>Attached screenshot</h3>${screenshot}
     <div class="bug-status-editor"><label class="form-label" for="bugStatusSelect">Update report status</label>
     <select id="bugStatusSelect" class="field-input">${[['new','New'],['in_progress','In Progress'],['resolved','Resolved']].map(([value,title])=>`<option value="${value}" ${code===value?'selected':''}>${title}</option>`).join('')}</select>
     <button class="btn primary" data-action="save-bug-status" data-id="${attr(snap.id)}" style="margin-top:12px">Save status</button>
     <p class="error-line" id="bugStatusError" role="alert"></p></div>
     <p class="muted">Treat attached screenshots as private user data. Do not share outside the project team.</p>`);
}
async function saveBugStatus(id,button){
  const choice=el('bugStatusSelect')?.value;
  if(!['new','in_progress','resolved'].includes(choice))return;
  button.disabled=true;
  try{
    await updateDoc(doc(state.db,'bugReports',id),{status:choice,updatedAt:serverTimestamp(),updatedBy:state.currentUser.uid});
    toast('Report status saved.');closeDrawer();
  }catch(error){
    const place=el('bugStatusError');if(place)place.textContent=friendlyError(error);
  }finally{button.disabled=false;}
}

// --------------- Campus map library and Firebase Blob publisher ---------------
// The five assets are displayed locally, whether or not Firebase has map documents.
// The document IDs must match CampusMapBrowserActivity.java in the Android app.
const CAMPUS_MAPS=[
 ['stampin_l1','Stampin',1,'./assets/campus-maps/stampin-level-1.webp'],
 ['stampin_l2','Stampin',2,'./assets/campus-maps/stampin-level-2.webp'],
 ['stampin_l3','Stampin',3,'./assets/campus-maps/stampin-level-3.webp'],
 ['stampin_l4','Stampin',4,'./assets/campus-maps/stampin-level-4.webp'],
 ['tropic_l6','Tropic City',6,'./assets/campus-maps/tropic-city-level-6.webp']
];
function findBundledMap(id) {return CAMPUS_MAPS.find(item=>item[0]===id);}
function hasMapImage(data) {
  // Android CampusMapBrowserActivity reads the Firestore Bytes field, not an external imageUrl.
  return !!data?.image?.toUint8Array;
}
function mapImageSrc(data) {
  if(data?.image?.toUint8Array) {
    const bytes=data.image.toUint8Array();
    const url=URL.createObjectURL(new Blob([bytes],{type:data.mimeType||'image/jpeg'}));
    state.imageObjectUrls.push(url);return url;
  }
  return /^https:\/\//.test(data?.imageUrl||'')?data.imageUrl:'';
}
function drawMapCards(docs) {
  releaseMapImages();
  const docsById=new Map(docs.map(d=>[d.id,d]));
  const cards=CAMPUS_MAPS.map(([id,campus,floor,asset])=>{
    const entry=docsById.get(id),data=entry?.data(),stored=hasMapImage(data);
    const src=asset; // Always show the five exact maps supplied by the user.
    const mapStatus=stored?'Firebase image exists (may differ from this included map)':entry?'Firebase record has no embedded image':'Included in website · not yet in Firebase';
    return `<article class="record-card campus-map-card">
      <div class="map-preview campus-map-preview"><img src="${attr(src)}" alt="${attr(campus)} Level ${floor} floor plan" loading="lazy"></div>
      <div class="map-card-heading"><h3>${H(campus)} · Level ${floor}</h3>${pill(stored?'Firebase':'Local image',stored?'green':'gray')}</div>
      <p class="map-card-code">Firestore ID: <code>${H(id)}</code></p>
      <p class="map-card-status">${H(mapStatus)}</p>
      <div class="campus-map-actions"><button class="btn subtle small" data-action="preview-map" data-id="${attr(id)}">View full map</button><button class="btn primary small" data-action="publish-map" data-id="${attr(id)}">${stored?'Replace in Firebase':'Publish to Firebase'}</button></div>
      <div class="map-card-secondary">${stored?`<button class="text-action" data-action="preview-firebase-map" data-id="${attr(id)}">View currently published version ↗</button>`:''}<button class="text-action" data-action="upload-map" data-id="${attr(id)}">Upload different image ↗</button></div>
    </article>`;
  }).join('');
  const extra=docs.filter(d=>!findBundledMap(d.id));
  const extrasHtml=extra.length?`<section class="other-map-section"><h3>Other Firestore maps</h3><div class="card-grid">${extra.map(d=>{
    const x=d.data(),src=mapImageSrc(x);
    return `<article class="record-card"><div class="map-preview">${src?`<img src="${attr(src)}" alt="${attr(d.id)} floor plan" loading="lazy">`:'<span>No embedded image</span>'}</div><h3>${H(x.name||d.id)}</h3><p>${H(x.campus||'—')} · Level ${H(x.floor??'—')}</p><small>${H(d.id)}</small></article>`;
  }).join('')}</div></section>`:'';
  return `<div class="campus-map-overview"><span>${CAMPUS_MAPS.length} included campus maps</span><span>Stampin · Levels 1–4 &nbsp; | &nbsp; Tropic City · Level 6</span></div><div class="card-grid campus-map-grid">${cards}</div>${extrasHtml}`;
}
function openMapPreview(id,source='included') {
  const meta=findBundledMap(id);if(!meta)return;
  const docItem=(state.mapDocs||[]).find(d=>d.id===id),data=docItem?.data();
  const fromFirebase=source==='firebase'&&hasMapImage(data);
  const src=fromFirebase?mapImageSrc(data):meta[3];
  openDrawer('CAMPUS FLOOR PLAN',`<h2>${H(meta[1])} · Level ${meta[2]}</h2>
    <p class="muted">${fromFirebase?'Currently published Firebase image (may be different from the included map).':'The exact floorplan included with this admin website. Use Publish to Firebase on its map card to save this version to the database.'}</p>
    <img class="map-large-preview" src="${attr(src)}" alt="${attr(meta[1])} Level ${meta[2]} floor plan">
    <p class="subcopy">Document ID: <code>${H(id)}</code></p>
    <div class="drawer-actions"><a class="btn subtle" target="_blank" rel="noopener noreferrer" href="${attr(src)}">Open full size ↗</a></div>`);
}
async function publishBundledMap(id,button) {
  const meta=findBundledMap(id);if(!meta)return;
  if(!confirm(`Publish the included ${meta[1]} Level ${meta[2]} map to Firebase? This may replace the currently saved image at campusMaps/${id}.`))return;
  button.disabled=true;button.textContent='Publishing…';
  try {
    // An intentionally explicit action: opening Campus Maps never mutates Firestore.
    const response=await fetch(meta[3]);
    if(!response.ok)throw Error(`Could not load included map image (${response.status}).`);
    const imageBlob=await response.blob();
    const bytes=await compressMapImage(imageBlob);
    const docRef=doc(state.db,'campusMaps',id);
    await setDoc(docRef,{name:`${meta[1]} Level ${meta[2]}`,campus:meta[1],floor:meta[2],image:Bytes.fromUint8Array(bytes),mimeType:'image/jpeg',updatedAt:serverTimestamp()},{merge:true});
    toast(`Published ${meta[1]} Level ${meta[2]} to Firebase (${Math.round(bytes.length/1024)} KB).`);
  }catch(error){toast(`Map publish failed: ${friendlyError(error)}`);}
  finally{if(button.isConnected){button.disabled=false;button.textContent='Publish to Firebase';}}
}
async function compressMapImage(file) {
  if(!file||!file.type.startsWith('image/'))throw Error('Select a PNG, JPEG or WebP image.');
  if(file.size>20*1024*1024)throw Error('Original image is too large. Select an image below 20 MB.');
  const objectUrl=URL.createObjectURL(file);
  let img;
  try{
    img=await new Promise((resolve,reject)=>{
      const pic=new Image();pic.onload=()=>resolve(pic);pic.onerror=()=>reject(Error('Cannot open image.'));pic.src=objectUrl;
    });
    let scale=Math.min(1,2000/Math.max(img.naturalWidth,img.naturalHeight));
    for(let round=0;round<4;round++){
      const width=Math.max(1,Math.round(img.naturalWidth*scale));
      const height=Math.max(1,Math.round(img.naturalHeight*scale));
      const canvas=document.createElement('canvas');canvas.width=width;canvas.height=height;
      canvas.getContext('2d').drawImage(img,0,0,width,height);
      for(const quality of [0.85,0.7,0.55,0.4]){
        const blob=await new Promise(resolve=>canvas.toBlob(resolve,'image/jpeg',quality));
        if(blob&&blob.size<=650000)return new Uint8Array(await blob.arrayBuffer());
      }
      scale*=0.78;
    }
    throw Error('Could not compress this image below 650 KB. Please resize it first.');
  }finally{URL.revokeObjectURL(objectUrl);}
}
function openMapUploader(initialId) {
  const options=CAMPUS_MAPS.map(([id,campus,floor])=>`<option value="${id}" ${id===initialId?'selected':''}>${H(campus)} · Level ${floor}</option>`).join('');
  openDrawer('CAMPUS MAP UPLOAD',`<h2>Upload floorplan</h2><p class="muted">Choose an alternative PNG/JPEG/WebP floorplan (or use the one-click Publish button on a bundled map card). The image is compressed to JPEG and saved to Firestore as a Blob/Bytes field named <code>image</code>, which Android CampusMapBrowserActivity can read.</p>
    <div class="safety-note">Uploading an existing floor ID REPLACES its image in Firestore; it does not edit the Android drawable APK. Confirm it matches the correct floor before saving.</div>
    <form id="mapUploadForm"><div class="field-group"><label class="form-label">Campus and floor</label><select name="mapId">${options}</select></div>
      <div class="field-group"><label class="form-label">Map image file</label><input class="field-input" name="mapImage" type="file" accept="image/png,image/jpeg,image/webp" required></div>
      <p id="mapUploadStatus" class="subcopy">Maximum compressed image: 650 KB; 2000 px on the longest side.</p>
      <div class="drawer-actions"><button class="btn primary" type="submit">Upload image to Firebase</button></div></form>`);
  el('mapUploadForm').addEventListener('submit',async ev=>{
    ev.preventDefault();const fd=new FormData(ev.currentTarget),mapId=String(fd.get('mapId'));
    const target=CAMPUS_MAPS.find(m=>m[0]===mapId),file=fd.get('mapImage');
    if(!target||!(file instanceof File)){el('mapUploadStatus').textContent='Select a valid map and image.';return;}
    const btn=ev.currentTarget.querySelector('[type="submit"]');btn.disabled=true;
    try{
      const docRef=doc(state.db,'campusMaps',mapId),existing=await getDoc(docRef);
      if(existing.exists()&&!confirm(`Replace saved map image for ${target[1]} Level ${target[2]}?`)){btn.disabled=false;return;}
      el('mapUploadStatus').textContent='Compressing and uploading floorplan…';
      const bytes=await compressMapImage(file);
      await setDoc(docRef,{name:`${target[1]} Level ${target[2]}`,campus:target[1],floor:target[2],image:Bytes.fromUint8Array(bytes),mimeType:'image/jpeg',updatedAt:serverTimestamp()},{merge:true});
      toast(`Map saved: ${target[1]} Level ${target[2]} (${Math.round(bytes.length/1024)} KB).`);closeDrawer();
    }catch(err){el('mapUploadStatus').textContent='Upload failed: '+friendlyError(err);}
    finally{btn.disabled=false;}
  });
}

async function verifyAdmin(user){
  // Firestore admins/{uid} documents must be created by a trusted project owner.
  // No role is inferred from email or stored in browser localStorage.
  const docSnap=await getDoc(doc(state.db,'admins',user.uid));
  if(!docSnap.exists()||docSnap.data().role!=='admin')throw new Error('Access denied. This Firebase account does not have the admins/{uid} role == "admin".');
}
async function boot(){
  if(!isConfigured()){view('setupView');return;}
  try {
    state.db=getFirestore(initializeApp(firebaseConfig));state.auth=getAuth();
  }catch(err){view('setupView');$('.setup-card').insertAdjacentHTML('beforeend',`<p class="setup-warning">${H(friendlyError(err))}</p>`);return;}
  onAuthStateChanged(state.auth,async user=>{
    stopLive();state.adminsVerified=false;state.currentUser=null;state.pageToken++;setSyncStatus();
    if(!user){view('loginView');return;}
    const uid=user.uid;
    try {
      await verifyAdmin(user);
      if(state.auth.currentUser?.uid!==uid)return;
      state.adminsVerified=true;state.currentUser=user;
      el('adminName').textContent='Administrator';el('adminEmail').textContent=user.email||uid;
      el('avatar').textContent=(user.email||'A')[0].toUpperCase();
      view('appView');setPage('dashboard');
      if(!state.heartbeat)state.heartbeat=setInterval(setSyncStatus,3000);
    }catch(err){
      const m=friendlyError(err);
      await signOut(state.auth).catch(()=>{});
      view('loginView');el('loginError').textContent=m;
    }
  }, err=>{view('loginView');el('loginError').textContent=friendlyError(err);});
}

el('loginForm').addEventListener('submit',async e=>{
  e.preventDefault();if(!state.auth)return;
  const email=el('loginEmail').value.trim(), password=el('loginPassword').value;
  el('loginError').textContent='';el('loginBtn').disabled=true;el('loginBtn').textContent='Signing in…';
  try {await signInWithEmailAndPassword(state.auth,email,password);}
  catch(err){el('loginError').textContent=friendlyError(err);}
  finally {el('loginBtn').disabled=false;el('loginBtn').innerHTML='Sign in to Dashboard <span>→</span>';el('loginPassword').value='';}
});
el('togglePassword').addEventListener('click',()=>{const p=el('loginPassword');p.type=p.type==='password'?'text':'password';el('togglePassword').textContent=p.type==='password'?'Show':'Hide';});
el('logoutBtn').addEventListener('click',async()=>{stopLive();closeDrawer();await signOut(state.auth);toast('Signed out.');});
el('mainNav').addEventListener('click',e=>{const target=e.target.closest('[data-section]');if(target)setPage(target.dataset.section);});
el('pageContent').addEventListener('click',e=>{
  const section=e.target.closest('[data-section]');if(section){setPage(section.dataset.section);return;}
  const button=e.target.closest('[data-action]');if(!button)return;
  const {action}=button.dataset;
  if(action==='refresh')setPage(state.activeSection);
  else if(action==='search-user')searchAllUsers();
  else if(action==='reset-user-search'){state.searchMode=false;el('searchUser').value='';renderUserFilter();}
  else if(action==='history')showUserHistory(button.dataset.uid);
  else if(action==='contact')showEmergencyContact(button.dataset.uid);
  else if(action==='search-emergency')searchEmergencyAll();
  else if(action==='reset-emergency'){const input=el('searchEmergency');if(input)input.value='';state.emergencySearchMode=false;renderEmergencyFilter();}
  else if(action==='import-facilities')importCatalog();
  else if(action==='import-beacons')importBeacons();
  else if(action==='edit-beacon')editBeacon(button.dataset.id);
  else if(action==='add-beacon')editBeacon(null);
  else if(action==='upload-map')openMapUploader(button.dataset.id||'stampin_l3');
  else if(action==='preview-map')openMapPreview(button.dataset.id);
  else if(action==='preview-firebase-map')openMapPreview(button.dataset.id,'firebase');
  else if(action==='publish-map')publishBundledMap(button.dataset.id,button);
  else if(action==='view-route')showRoute(button.dataset.id);
  else if(action==='view-bug')showBugReport(button.dataset.id);
  else if(action==='add-record')editRecord(button.dataset.type,null);
  else if(action==='edit-record')editRecord(button.dataset.type,button.dataset.id);
});
el('pageContent').addEventListener('change',e=>{if(e.target.id==='bugFilter'){state.bugFilter=e.target.value;drawBugReports();}});
el('drawerBody').addEventListener('click',e=>{const btn=e.target.closest('[data-action=save-bug-status]');if(btn)saveBugStatus(btn.dataset.id,btn);});
el('pageContent').addEventListener('input',e=>{if(e.target.id==='searchUser'&&!state.searchMode)renderUserFilter();if(e.target.id==='searchEmergency'&&!state.emergencySearchMode)renderEmergencyFilter();});
el('pageContent').addEventListener('keydown',e=>{if(e.target.id==='searchUser'&&e.key==='Enter'){e.preventDefault();searchAllUsers();}if(e.target.id==='searchEmergency'&&e.key==='Enter'){e.preventDefault();searchEmergencyAll();}});
el('drawerClose').addEventListener('click',closeDrawer);el('drawerScrim').addEventListener('click',closeDrawer);
document.addEventListener('keydown',e=>{if(e.key==='Escape')closeDrawer();});
el('menuToggle').addEventListener('click',()=>{el('sidebar').classList.toggle('open');el('menuScrim').classList.toggle('hidden',!el('sidebar').classList.contains('open'));});
el('menuScrim').addEventListener('click',()=>{el('sidebar').classList.remove('open');el('menuScrim').classList.add('hidden');});
boot();
