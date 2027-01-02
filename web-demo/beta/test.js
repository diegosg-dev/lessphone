const tasks = [
  ['Home','home','Find Gmail, open it and get back home. Then try opening Travel.','What did you notice first? Was anything hard to find?', ['clear']],
  ['Opening Instagram','ask-limit','Try opening Instagram for five minutes. Watch what happens before it opens.','How did the pause feel? Was the choice clear?', ['unslow '+IG,'slow '+IG,'clear','launch '+IG]],
  ['Time’s up','time-up','Your session just ended. Try to close the app, then consider how you would ask for more time.','Which action stood out? What would you change?', ['runout']],
  ['Blocked apps','blocked','Try opening Spotify while it’s blocked. Figure out when you can use it again.','Could you tell why the app was blocked?', ['block com.spotify.music','clear','launch com.spotify.music']],
  ['Websites','website','Try visiting x.com. Decide whether to stay or leave.','Does the website pause make sense here?', ['slow web:x.com','clear','launch com.android.chrome|x.com']],
  ['Notifications','quiet','Find the WhatsApp message waiting for you. Check when messages will arrive.','Would you trust this with important messages? Why?', ['quiet on','notify com.whatsapp|Ana|Are you coming on Friday?','clear','page Quiet']],
  ['Weekly report','week','Find what changed since last week. Decide what you would do differently.','What did the report tell you? What would make it more useful?', ['clear','page Today,Week']],
  ['Short videos',null,'YouTube opens freely here, but Shorts is limited. Tap Shorts at the bottom of YouTube and see what happens.','Did limiting only Shorts while keeping YouTube open feel clear?', ['unslow '+YT,'slow '+YT+'#short','clear','launch '+YT]],
  ['First-time setup',null,'Walk through the first-start setup guide: choose home apps, distracting apps, strictness, and simulated permissions.','Was anything confusing or too long during onboarding?', ['begin fresh']],
  ['Keep your own home screen',null,'LessPhone is running beside another launcher. Open Instagram from this home screen, or tap LessPhone to view your limits.','Would you use LessPhone alongside your current launcher? What felt missing?', ['begin beside']]
]
const currentTasks = () => still ? tasks.filter(t => t[1]) : tasks
const appVersion = typeof globalThis.lessphoneVersion === 'string' ? globalThis.lessphoneVersion : ''
const buildSha = typeof globalThis.lessphoneBuildSha === 'string' ? globalThis.lessphoneBuildSha : ''
const versionTag = appVersion ? (buildSha ? appVersion + ' (' + buildSha + ')' : appVersion) : buildSha
if (appVersion && $('buildLabel')) $('buildLabel').textContent = 'Design test · v' + appVersion
const sheet = $('sheet'), views = ['intro','review','notes','panel']
let index=0, active=0, topic='', still=false, custom='', entries={}, persistent=true
const key='lessphone-design-v1', idKey='lessphone-design-id-v1', tokenKey='lessphone-design-token-v1', nameKey='lessphone-design-name-v1'
let sessionId='', editToken='', testerName='', saveTimer=0, saveStatus='', syncing=false, pendingSubmit=null
try {
  entries=JSON.parse(localStorage.getItem(key)||'{}')
  sessionId=localStorage.getItem(idKey)||''
  editToken=localStorage.getItem(tokenKey)||''
  if(!sessionId || !editToken){
    sessionId=''
    editToken=''
    localStorage.removeItem(idKey)
    localStorage.removeItem(tokenKey)
  }
  testerName=localStorage.getItem(nameKey)||''
} catch {
  persistent=false
  sessionId=''
  editToken=''
}
const display = id => {
  for (const view of views) $(view).hidden=view!==id
  if(!sheet.open) sheet.showModal()
  sheet.scrollTop=0
}
function ready(){
  if(still)return
  $('start').disabled=false
  $('start').textContent='Start testing'
}
const photo=document.createElement('img')
photo.hidden=true
$('body').append(photo)
function fallback(){
  if(now || still) return
  $('start').textContent='Live preview unavailable'
  const shotCount=tasks.filter(t=>t[1]).length
  $('intro').querySelector('p').textContent='This browser couldn’t start the simulation. You can still review '+shotCount+' screens and save your notes.'
}
setTimeout(fallback,25000)
function review(n){
  const items=currentTasks()
  index=Math.max(0,Math.min(n,items.length-1))
  const [name,,task,question,orders]=items[index]
  const isRunout=orders[0]==='runout'
  $('progress').textContent=(still?'Screen ':'Task ')+(index+1)+' of '+items.length
  $('subject').textContent=name
  $('mission').textContent=still?question:isRunout && !now.running && now.prompt!=='TimeUp'?'Choose a duration for Instagram, then tap the guide below the phone to end the session. Try closing Instagram.':task
  $('previousTask').disabled=!index
  $('nextTask').textContent=index===items.length-1?'Finish':'Next task'
  $('openTask').textContent=still?'View screenshot':'Try this task'
  $('features').hidden=still
  display('review')
}
function launchTask(){
  const items=currentTasks()
  active=index
  custom=''
  const [name,image,,,orders]=items[index]
  const isRunout=orders[0]==='runout'
  $('tasks').textContent=(index+1)+' / '+items.length+'  ·  '+name
  if(still){
    photo.src='screens/'+image+'.webp'
    photo.alt=name+' screenshot'
    photo.hidden=false
  }else if(isRunout && !now.running && now.prompt!=='TimeUp'){
    // A real session is needed for runout. Let the tester choose a duration first.
    const igTask=tasks.find(t=>t[0]==='Opening Instagram')
    run(igTask[4])
    $('tasks').textContent='Pick a time, then tap here'
    custom='End session'
  }else if(!isRunout || now.running) run(orders)
  sheet.close()
}
$('pictures').onclick=()=>{
  still=true
  active=0
  $('broken').hidden=true
  $('keys').hidden=true
  $('screen').style.visibility='hidden'
  review(0)
}
$('start').onclick=()=>review(0)
$('previousTask').onclick=()=>review(index-1)
$('nextTask').onclick=()=>index===currentTasks().length-1?notes('Overall'):review(index+1)
$('openTask').onclick=launchTask
$('tasks').onclick=()=>{
  if(custom==='End session' && now.running){index=active;launchTask();return}
  if(custom && custom!=='End session') display('panel')
  else if(now||still) review(active)
  else display('intro')
}
$('features').onclick=()=>display('panel')
$('close').onclick=()=>sheet.close()
sheet.addEventListener('click',e=>{if(e.target===sheet && e.clientY<sheet.getBoundingClientRect().top)sheet.close()})
function extra(name){
  custom=name
  $('tasks').textContent='Explore · '+name
  sheet.close()
}
$('all').addEventListener('click',e=>{
  if(e.target.dataset.f){
    const [i,j]=e.target.dataset.f.split(',')
    extra(all[i][1][j][0])
  }
})
$('sim').addEventListener('click',e=>{if(e.target.closest('[data-do]'))extra('Simulate')})
for(const id of ['next','prev','show']) $(id).addEventListener('click',()=>extra(steps[at].t))
for(const [id,title,action] of [['guide','Design tasks',()=>review(index)],['resume','Try on phone',()=>extra(steps[at].t)]]){
  const button=document.createElement('button')
  button.textContent=title
  button.onclick=action
  if(id==='guide') $('panel').prepend(button)
  else $('tour').append(button)
}
const report=()=>{
  const base=versionTag?'LessPhone '+versionTag+' · Design test':'LessPhone · Design test'
  const head=testerName?base+' ('+testerName+')':base
  return [head,...Object.entries(entries).map(([name,value])=>name+'\n'+value)].join('\n\n')
}
function storeSession(id, token){
  sessionId=id||''
  editToken=token||''
  try{
    if(sessionId && editToken){
      localStorage.setItem(idKey,sessionId)
      localStorage.setItem(tokenKey,editToken)
    }else{
      localStorage.removeItem(idKey)
      localStorage.removeItem(tokenKey)
    }
  }catch{}
}
async function postFeedback(submitted, allowRetry){
  const payload={
    tester:testerName,
    entries,
    submitted,
    engine:still?'screenshots':(globalThis.lessphoneEngine||'unknown'),
    screen:window.innerWidth+'x'+window.innerHeight,
    appVersion,
    buildSha
  }
  if(sessionId && editToken){
    payload.id=sessionId
    payload.editToken=editToken
  }
  const res=await fetch('/api/feedback',{
    method:'POST',
    headers:{'Content-Type':'application/json'},
    body:JSON.stringify(payload)
  })
  if(res.status===403 && payload.id && allowRetry){
    storeSession('','')
    return postFeedback(submitted,false)
  }
  if(!res.ok) throw new Error('HTTP '+res.status)
  const data=await res.json().catch(()=>({}))
  if(data.id && data.editToken) storeSession(data.id,data.editToken)
}
async function syncFeedback(submitted=false){
  if(!Object.keys(entries).length && !submitted) return
  if(syncing){
    pendingSubmit=Boolean(pendingSubmit || submitted)
    return
  }
  syncing=true
  saveStatus='Saving…'
  refresh()
  try{
    await postFeedback(submitted,true)
    saveStatus=submitted?'Feedback saved! Thanks for testing.':'Saved automatically.'
  }catch{
    saveStatus=persistent?'Saved on this device (offline).':'Could not save right now. Try Copy all.'
  }finally{
    syncing=false
    refresh()
    if(pendingSubmit!==null){
      const next=pendingSubmit
      pendingSubmit=null
      syncFeedback(next)
    }
  }
}
function scheduleSave(){
  clearTimeout(saveTimer)
  saveTimer=setTimeout(()=>syncFeedback(false),650)
}
function refresh(){
  const count=Object.keys(entries).length
  $('saved').textContent=saveStatus||(count?'Notes save automatically as you type.':'Write a note and it will be saved automatically.')
  $('report').textContent=report()
  $('submit').disabled=$('share').disabled=$('copy').disabled=!count
  $('note').textContent='Notes'+(count?' ('+count+')':'')
}
function notes(name){
  topic=name
  $('topic').textContent=name
  $('tester').value=testerName
  $('question').textContent=tasks.find(t=>t[0]===name)?.[3] || 'What worked well? What would you change first?'
  $('comment').value=entries[topic]||''
  refresh()
  display('notes')
}
$('feedback').onclick=()=>notes(currentTasks()[index][0])
$('note').onclick=()=>notes(custom && custom!=='End session'?custom:currentTasks()[active][0])
$('tester').oninput=e=>{
  testerName=e.target.value.trim()
  try{localStorage.setItem(nameKey,testerName)}catch{}
  if(Object.keys(entries).length) scheduleSave()
  refresh()
}
$('comment').oninput=e=>{
  const value=e.target.value.trim()
  if(value) entries[topic]=value
  else delete entries[topic]
  try{localStorage.setItem(key,JSON.stringify(entries))}catch{persistent=false}
  saveStatus='Saving…'
  refresh()
  scheduleSave()
}
$('submit').onclick=()=>syncFeedback(true)
$('copy').onclick=async()=>{
  try{await navigator.clipboard.writeText(report());$('saved').textContent='Copied. Paste your notes into a message.'}
  catch{$('report').parentElement.open=true;$('saved').textContent='Select and copy the notes below.'}
}
$('share').onclick=async()=>{
  if(!navigator.share)return $('copy').click()
  try{await navigator.share({text:report()})}
  catch(e){if(e.name!=='AbortError')$('saved').textContent='Sharing unavailable. Try Copy all.'}
}
refresh()
display('intro')
