/* Ledgerly · 前端（对接后端 API） */
const CATS={
 '餐饮':{k:['餐','饭','外卖','美团','饿了么','咖啡','奶茶','火锅','烧烤','早餐','午餐','晚餐','食','星巴克','瑞幸','麦当劳','肯德基','聚餐','请客']},
 '交通':{k:['打车','滴滴','出租','地铁','公交','高铁','火车','机票','航班','加油','停车','高速','过路','12306','携程','哈啰','交通','曹操','高德']},
 '住宿':{k:['酒店','住宿','宾馆','民宿','房费','入住','旅馆','汉庭','如家','亚朵']},
 '办公':{k:['办公','文具','打印','复印','纸','耗材','键盘','鼠标','显示器','快递','顺丰','京东','软件','会员','订阅']},
 '通讯':{k:['话费','流量','宽带','通讯','充值','电信','移动','联通']},
 '娱乐':{k:['电影','KTV','游戏','演出','门票','娱乐','团建']},
 '医疗':{k:['医院','药','挂号','诊','医疗','体检']},
 '购物':{k:['购物','淘宝','天猫','拼多多','超市','商场','礼品','礼物']},
 '其他':{k:[]}
};
const CN=Object.keys(CATS);
CN.forEach(c=>CATS[c].c='#888');
const $=id=>document.getElementById(id);
const pad=n=>String(n).padStart(2,'0');
const fmtD=d=>`${d.getFullYear()}-${pad(d.getMonth()+1)}-${pad(d.getDate())}`;
const esc=s=>String(s??'').replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;');

let me=null,users=[],records=[],scope='me',pending=[],pieC,barC;

/* ---------- API ---------- */
async function api(path,opts={}){
  const r=await fetch(path,{credentials:'same-origin',...opts,headers:{'X-CSRF':'1',...(opts.headers||{})}});
  if(r.status===401&&path!=='/api/login'&&path!=='/api/me'&&!path.startsWith('/api/auth/')){showLogin();throw new Error('登录已过期，请重新登录')}
  if(!r.ok){
    let m='请求失败（'+r.status+'）';
    try{const j=await r.json();m=Array.isArray(j.detail)?'输入内容不合法':(j.detail||m)}catch{}
    throw new Error(m);
  }
  return r.json();
}
const jsonOpts=(method,body)=>({method,headers:{'Content-Type':'application/json'},body:JSON.stringify(body)});

/* ---------- Toast ---------- */
let toastTimer=null;
function showToast(msg){
  const t=$('toast');if(!t)return;
  t.textContent=msg;t.hidden=false;
  requestAnimationFrame(()=>t.classList.add('show'));
  clearTimeout(toastTimer);
  toastTimer=setTimeout(()=>{t.classList.remove('show');setTimeout(()=>t.hidden=true,260)},2400);
}

/* ---------- 登录 / 启动 ---------- */
const splashT0=Date.now();
function hideSplash(){const s=$('splash');if(!s||s.classList.contains('hide'))return;const wait=Math.max(0,600-(Date.now()-splashT0));setTimeout(()=>{s.classList.add('hide');setTimeout(()=>s.remove(),500)},wait)}
function showLogin(){hideSplash();
  me=null;$('appView').hidden=true;$('loginView').hidden=false;$('lp').value='';showAuth('login');
}
$('loginForm').onsubmit=async e=>{
  e.preventDefault();
  const btn=$('loginBtn'),card=$('loginForm'),old=btn.innerHTML;
  if(btn.disabled)return;
  if(!$('agreeLogin').checked){$('loginErr').textContent='请先阅读并同意《用户协议》和《隐私政策》';return}
  $('loginErr').textContent='';card.classList.remove('shake','login-ok');
  btn.disabled=true;btn.innerHTML='<span class="btn-spin" aria-hidden="true"></span>登录中…';
  try{
    await api('/api/login',jsonOpts('POST',{username:$('lu').value.trim(),password:$('lp').value}));
    btn.innerHTML='登录成功 ✓';
    card.classList.add('login-ok');
    await new Promise(r=>setTimeout(r,320));
    await boot();
  }catch(err){
    $('loginErr').textContent=err.message;
    card.classList.remove('login-ok','shake');
    void card.offsetWidth; /* 重启动画 */
    card.classList.add('shake');
    $('lp').select();
  }finally{
    btn.disabled=false;btn.innerHTML=old;
    card.classList.remove('login-ok');
  }
};
/* ---------- 注册 / 找回密码 / 协议 ---------- */
function showAuth(which){
  $('loginForm').hidden=which!=='login';
  $('registerForm').hidden=which!=='register';
  $('forgotForm').hidden=which!=='forgot';
}
$('toRegister').onclick=e=>{e.preventDefault();showAuth('register');setTimeout(()=>$('rgEmail').focus(),50)};
$('toForgot').onclick=e=>{e.preventDefault();const v=$('lu').value.trim();if(v.includes('@'))$('fgEmail').value=v;showAuth('forgot');setTimeout(()=>$('fgEmail').focus(),50)};
document.querySelectorAll('.toLogin').forEach(a=>a.onclick=e=>{e.preventDefault();showAuth('login')});
document.querySelectorAll('[data-doc]').forEach(a=>a.onclick=e=>{e.preventDefault();e.stopPropagation();$(a.dataset.doc).showModal()});
document.querySelectorAll('.agree-text').forEach(t=>t.onclick=e=>{if(e.target.tagName!=='A'){const c=t.parentElement.querySelector('input[type=checkbox]');c.checked=!c.checked}});
document.querySelectorAll('[data-eye]').forEach(b=>b.onclick=()=>{const i=$(b.dataset.eye);i.type=i.type==='password'?'text':'password';i.focus()});
const EMAIL_RE=/^[^@\s]+@[^@\s]+\.[^@\s]+$/;
async function sendCode(emailId,btnId,errId){
  const email=$(emailId).value.trim(),btn=$(btnId);
  if(!EMAIL_RE.test(email)){$(errId).textContent='请输入正确的邮箱';$(emailId).focus();return}
  if(btn.disabled)return;
  btn.disabled=true;const old=btn.textContent;btn.textContent='发送中…';$(errId).textContent='';
  try{
    await api('/api/auth/send-code',jsonOpts('POST',{email}));
    showToast('验证码已发送，请查收邮箱');
    let n=60;btn.textContent=n+'s 后重发';
    const t=setInterval(()=>{n--;if(n<=0){clearInterval(t);btn.disabled=false;btn.textContent=old}else btn.textContent=n+'s 后重发'},1000);
  }catch(err){$(errId).textContent=err.message;btn.disabled=false;btn.textContent=old}
}
$('rgCodeBtn').onclick=()=>sendCode('rgEmail','rgCodeBtn','registerErr');
$('fgCodeBtn').onclick=()=>sendCode('fgEmail','fgCodeBtn','forgotErr');
$('registerForm').onsubmit=async e=>{
  e.preventDefault();const btn=$('registerBtn');if(btn.disabled)return;
  const err=m=>{$('registerErr').textContent=m};
  if($('rgPw').value.length<8)return err('密码至少 8 位');
  if($('rgPw').value!==$('rgPw2').value)return err('两次输入的密码不一致');
  if(!$('agreeRegister').checked)return err('请先阅读并同意《用户协议》和《隐私政策》');
  err('');btn.disabled=true;btn.textContent='注册中…';
  try{
    await api('/api/auth/register',jsonOpts('POST',{email:$('rgEmail').value.trim(),code:$('rgCode').value.trim(),password:$('rgPw').value,display_name:$('rgName').value.trim()}));
    showToast('注册成功，欢迎使用 Ledgerly');
    await boot();
  }catch(ex){err(ex.message)}finally{btn.disabled=false;btn.textContent='注册'}
};
$('forgotForm').onsubmit=async e=>{
  e.preventDefault();const btn=$('forgotBtn');if(btn.disabled)return;
  const err=m=>{$('forgotErr').textContent=m};
  if($('fgPw').value.length<8)return err('新密码至少 8 位');
  if($('fgPw').value!==$('fgPw2').value)return err('两次输入的密码不一致');
  err('');btn.disabled=true;btn.textContent='重置中…';
  try{
    await api('/api/auth/reset-password',jsonOpts('POST',{email:$('fgEmail').value.trim(),code:$('fgCode').value.trim(),new_password:$('fgPw').value}));
    showToast('密码已重置，请登录');
    $('lu').value=$('fgEmail').value.trim();$('lp').value='';showAuth('login');
  }catch(ex){err(ex.message)}finally{btn.disabled=false;btn.textContent='重置密码'}
};
async function logout(){
  $('userMenu').open=false;
  const v=$('appView');v.classList.add('leaving');
  try{await api('/api/logout',{method:'POST'})}catch{}
  await new Promise(r=>setTimeout(r,400));
  v.classList.remove('leaving');showLogin();
}
async function checkWebUpdate(){
  $('userMenu').open=false;
  try{
    const j=await (await fetch('/api/app-version',{credentials:'same-origin'})).json();
    showToast('网页版已是最新（Web v2.12），App 最新 v'+j.versionName);
  }catch{showToast('网页版已是最新（Web v2.12）')}
}
async function boot(){
  try{me=await api('/api/me')}catch{showLogin();return}
  $('loginView').hidden=true;$('appView').hidden=false;$('appView').classList.remove('leaving');hideSplash();
  $('who').textContent=me.display_name;renderAvatar();
  $('menuName').textContent=me.display_name;$('menuUser').textContent='@'+me.username;
  $('menuUsers').hidden=!me.is_admin;
  scope='me';
  if(me.is_admin)await loadUsers();
  buildViewSel();
  await loadRecords();
}
function renderAvatar(){
  const url=me&&me.has_avatar?`/api/avatar/${me.id}?v=${me.avatarVer||0}`:null;
  [$('avatar'),$('menuAvatar')].forEach(el=>{
    if(!el)return;
    el.innerHTML=url?`<img src="${url}" alt="">`:esc(me.display_name.slice(0,1));
    el.classList.toggle('has-img',!!url);
  });
}
function pickAvatar(){$('userMenu').open=false;$('avatarFile').click()}

/* ---------- 头像裁剪 / 缩放 ---------- */
let cropState=null;
$('avatarFile').onchange=e=>{
  const f=e.target.files[0];e.target.value='';if(!f)return;
  openCrop(f);
};
function openCrop(file){
  const url=URL.createObjectURL(file),img=new Image();
  img.onload=()=>{
    const dlg=$('cropDlg');
    if(!dlg.open)dlg.showModal();
    const stage=$('cropStage'),size=stage.clientWidth||320;
    const D=size-40; /* 圆形裁剪框直径（与 CSS .crop-ring inset:20px 对应） */
    const minScale=D/Math.min(img.naturalWidth,img.naturalHeight);
    cropState={img,url,size,D,minScale,scale:minScale,
      x:(size-img.naturalWidth*minScale)/2,y:(size-img.naturalHeight*minScale)/2,pointers:new Map(),pinchDist:0};
    const el=$('cropImg');
    el.src=url;el.style.width=img.naturalWidth+'px';el.style.height=img.naturalHeight+'px';
    $('cropZoom').value=1;
    clampCrop();applyCrop();
  };
  img.onerror=()=>{URL.revokeObjectURL(url);alert('图片无法读取，请换一张')};
  img.src=url;
}
function clampCrop(){
  const s=cropState;if(!s)return;
  const c=(s.size-s.D)/2;
  s.x=Math.min(c,Math.max(c+s.D-s.img.naturalWidth*s.scale,s.x));
  s.y=Math.min(c,Math.max(c+s.D-s.img.naturalHeight*s.scale,s.y));
}
function applyCrop(){
  const s=cropState;if(!s)return;
  $('cropImg').style.transform=`translate(${s.x}px,${s.y}px) scale(${s.scale})`;
  $('cropZoom').value=String(Math.min(4,Math.max(1,s.scale/s.minScale)));
}
function zoomCropAt(px,py,newScale){
  const s=cropState;if(!s)return;
  newScale=Math.min(s.minScale*4,Math.max(s.minScale,newScale));
  const k=newScale/s.scale;
  s.x=px-(px-s.x)*k;s.y=py-(py-s.y)*k;s.scale=newScale;
  clampCrop();applyCrop();
}
(function initCrop(){
  const stage=$('cropStage');if(!stage)return;
  stage.addEventListener('pointerdown',e=>{
    if(!cropState)return;
    stage.setPointerCapture(e.pointerId);
    cropState.pointers.set(e.pointerId,{x:e.clientX,y:e.clientY});
    if(cropState.pointers.size===2){
      const p=[...cropState.pointers.values()];
      cropState.pinchDist=Math.hypot(p[0].x-p[1].x,p[0].y-p[1].y);
    }
  });
  stage.addEventListener('pointermove',e=>{
    const s=cropState;if(!s||!s.pointers.has(e.pointerId))return;
    const prev=s.pointers.get(e.pointerId);
    s.pointers.set(e.pointerId,{x:e.clientX,y:e.clientY});
    if(s.pointers.size===2){
      const p=[...s.pointers.values()];
      const dist=Math.hypot(p[0].x-p[1].x,p[0].y-p[1].y);
      const rect=stage.getBoundingClientRect();
      const mx=(p[0].x+p[1].x)/2-rect.left,my=(p[0].y+p[1].y)/2-rect.top;
      if(s.pinchDist>0&&dist>0)zoomCropAt(mx,my,s.scale*dist/s.pinchDist);
      s.pinchDist=dist;
    }else{
      s.x+=e.clientX-prev.x;s.y+=e.clientY-prev.y;
      clampCrop();applyCrop();
    }
  });
  const endPointer=e=>{if(cropState){cropState.pointers.delete(e.pointerId);cropState.pinchDist=0}};
  stage.addEventListener('pointerup',endPointer);
  stage.addEventListener('pointercancel',endPointer);
  stage.addEventListener('wheel',e=>{
    if(!cropState)return;
    e.preventDefault();
    const rect=stage.getBoundingClientRect();
    zoomCropAt(e.clientX-rect.left,e.clientY-rect.top,cropState.scale*Math.exp(-e.deltaY*0.0015));
  },{passive:false});
  $('cropZoom').addEventListener('input',e=>{
    if(!cropState)return;
    zoomCropAt(cropState.size/2,cropState.size/2,cropState.minScale*parseFloat(e.target.value));
  });
  $('cropCancel').onclick=()=>$('cropDlg').close();
  $('cropDlg').addEventListener('close',()=>{
    if(cropState){URL.revokeObjectURL(cropState.url);cropState=null}
    $('cropImg').removeAttribute('src');
  });
  $('cropOk').onclick=async()=>{
    const s=cropState;if(!s)return;
    const btn=$('cropOk'),old=btn.textContent;
    btn.disabled=true;btn.textContent='上传中…';
    try{
      const c=(s.size-s.D)/2;
      const sx=(c-s.x)/s.scale,sy=(c-s.y)/s.scale,ss=s.D/s.scale;
      const canvas=document.createElement('canvas');canvas.width=canvas.height=256;
      const g=canvas.getContext('2d');
      g.fillStyle='#fff';g.fillRect(0,0,256,256);
      g.drawImage(s.img,sx,sy,ss,ss,0,0,256,256);
      const blob=await new Promise(r=>canvas.toBlob(r,'image/jpeg',.9));
      if(!blob)throw new Error('图片处理失败');
      const fd=new FormData();fd.append('avatar',blob,'avatar.jpg');
      me=await api('/api/avatar',{method:'POST',body:fd});
      me.avatarVer=Date.now();renderAvatar();
      $('cropDlg').close();
      $('status').textContent='头像已更新';
      showToast('头像已更新');
    }catch(err){alert('头像上传失败：'+err.message)}
    finally{btn.disabled=false;btn.textContent=old}
  };
})();
async function loadUsers(){users=await api('/api/users')}
function buildViewSel(){
  const s=$('viewSel');s.hidden=!me.is_admin;if(!me.is_admin)return;
  s.innerHTML='<option value="me">我的报销</option><option value="all">全部员工</option>'+
    users.filter(u=>u.id!==me.id&&u.active).map(u=>`<option value="${u.id}">${esc(u.display_name)}</option>`).join('');
  s.value=scope;
}
async function changeScope(v){scope=v;await loadRecords()}
async function loadRecords(){
  document.body.classList.toggle('viewing-other',scope!=='me');
  records=(await api('/api/records?scope='+scope)).map(r=>({...r,img:r.has_image?`/api/records/${r.id}/thumb`:''}));
  render();
}
function scopeLabel(){
  if(scope==='me')return me.display_name;
  if(scope==='all')return '全部员工';
  return (users.find(u=>String(u.id)===String(scope))||{}).display_name||'员工';
}

/* ---------- 上传 ---------- */
$('drop').onclick=()=>$('file').click();
$('file').onchange=e=>{addFiles(e.target.files);e.target.value=''};
document.addEventListener('paste',e=>{const fs=[...(e.clipboardData?.files||[])].filter(f=>f.type.startsWith('image/'));if(fs.length)addFiles(fs)});
function addFiles(fs){[...fs].filter(f=>f.type.startsWith('image/')).forEach(f=>pending.push(f));drawPrev()}
function drawPrev(){
  $('previews').innerHTML='';
  pending.forEach((f,idx)=>{
    const w=document.createElement('div');w.className='pv';
    const i=new Image();i.src=URL.createObjectURL(f);
    const x=document.createElement('button');x.type='button';x.textContent='×';x.title='移除';x.onclick=()=>{pending.splice(idx,1);drawPrev()};
    const badge=document.createElement('span');badge.className='pv-check';badge.textContent='✓';
    const spin=document.createElement('span');spin.className='pv-spin';
    w.append(i,x,badge,spin);$('previews').append(w);
  });
}
['dragover','dragenter'].forEach(ev=>document.addEventListener(ev,e=>{if(e.dataTransfer&&[...e.dataTransfer.types].includes('Files')){e.preventDefault();$('drop').classList.add('over')}}));
document.addEventListener('dragleave',e=>{if(!e.relatedTarget)$('drop').classList.remove('over')});
document.addEventListener('drop',e=>{if(e.dataTransfer&&e.dataTransfer.files.length){e.preventDefault();$('drop').classList.remove('over');if(scope==='me')addFiles(e.dataTransfer.files)}});
document.addEventListener('keydown',e=>{if((e.ctrlKey||e.metaKey)&&e.key==='Enter'&&!$('addBtn').disabled&&scope==='me'&&!$('appView').hidden)addEntry()});

// 压缩成 JPEG 数据（缩略图 / 高清原图）
function shrink(file,max=500,q=.6){return new Promise((res,rej)=>{const i=new Image();i.onload=()=>{const s=Math.min(1,max/Math.max(i.width,i.height));const c=document.createElement('canvas');c.width=Math.round(i.width*s);c.height=Math.round(i.height*s);const g=c.getContext('2d');g.fillStyle='#fff';g.fillRect(0,0,c.width,c.height);g.drawImage(i,0,0,c.width,c.height);c.toBlob(b=>res(b),'image/jpeg',q)};i.onerror=()=>rej(new Error('图片无法读取'));i.src=URL.createObjectURL(file)})}

/* ---------- 识别（浏览器本地 OCR，模型文件由本站提供） ---------- */
let worker;
async function ocr(file){
  if(!worker){
    const o=location.origin;
    worker=await Tesseract.createWorker(['chi_sim','eng'],1,{
      workerPath:o+'/vendor/tesseract/worker.min.js',corePath:o+'/vendor/tesseract',langPath:o+'/vendor/tessdata',
      logger:()=>{}
    });
  }
  const {data}=await worker.recognize(file);
  return data.text.replace(/(?<=[\u4e00-\u9fa5])\s+(?=[\u4e00-\u9fa5])/g,'');
}
function parseDate(t){
  const now=new Date();let m;
  if(m=t.match(/(20\d{2})\s*[-/.年]\s*(\d{1,2})\s*[-/.月]\s*(\d{1,2})/))return `${m[1]}-${pad(+m[2])}-${pad(+m[3])}`;
  if(m=t.match(/(\d{1,2})\s*月\s*(\d{1,2})\s*[日号]/))return `${now.getFullYear()}-${pad(+m[1])}-${pad(+m[2])}`;
  const rel={'大前天':3,'前天':2,'昨天':1,'昨日':1,'今天':0,'今日':0};
  for(const k in rel)if(t.includes(k)){const d=new Date();d.setDate(d.getDate()-rel[k]);return fmtD(d)}
  return null;
}
function parseAmount(t){
  // 支付截图负数金额（-96.00 / -¥96 / ¥-96 / -96元）取绝对值
  t=t.replace(/[-−–－]\s*[¥￥]\s*(\d)/g,"¥$1")
     .replace(/[¥￥]\s*[-−–－]\s*(\d)/g,"¥$1")
     .replace(/[-−–－]\s*(\d+\.\d{2})/g,"$1")
     .replace(/[-−–－]\s*(\d+(?:\.\d{1,2})?)\s*(元|块)/g,"$1$2");
  let m;
  // 发票：优先价税合计/小写金额
  if(m=t.match(/(?:价税合计|小写)[^\d¥￥]{0,12}[¥￥]?\s*(\d+(?:\.\d{1,2})?)/))return +m[1];
  if(m=t.match(/(\d+(?:\.\d{1,2})?)\s*(?:元|块|rmb|RMB)/))return +m[1];
  // 多个 ¥ 金额取最大（发票合计通常最大）
  const yens=[...t.matchAll(/[¥￥]\s*(\d+(?:\.\d{1,2})?)/g)].map(x=>+x[1]);
  if(yens.length)return Math.max(...yens);
  if(m=t.match(/(?:实付|实付款|合计|总计|支付金额|订单金额|金额|付款|应付|共计|消费)[^\d\-]{0,8}(\d+(?:\.\d{1,2})?)/))return +m[1];
  const nums=[...t.matchAll(/(?<![\d.\-:])(\d{1,6}\.\d{2})(?![\d])/g)].map(x=>+x[1]);
  return nums.length?Math.max(...nums):null;
}
function parseCat(t){
  let best='其他',sc=0;
  for(const c of CN){let s=0;CATS[c].k.forEach(k=>{if(t.toLowerCase().includes(k.toLowerCase()))s++});if(s>sc){sc=s;best=c}}
  return best;
}
function parseKm(t){
  if(!/公里/.test(t)||!/开始导航|高德|预计|元起|分钟|小时/.test(t))return null;
  const m=t.match(/(\d+(?:\.\d+)?)\s*公里/);
  return m?+m[1]:null;
}
function parseDescAmount(desc){
  const a=parseAmount(desc);if(a!=null)return a;
  const m=desc.match(/(\d+(?:\.\d{1,2})?)\s*$/);
  return m?+m[1]:null;
}
function parseAll(desc,text){
  return {date:parseDate(desc)||parseDate(text)||fmtD(new Date()),amount:parseDescAmount(desc)??parseKm(text)??parseAmount(text)??0,cat:parseCat(desc)!=='其他'?parseCat(desc):parseCat(text)};
}

const sleep=ms=>new Promise(r=>setTimeout(r,ms));
let progTimer=null;
function setProg(frac,text,btn){
  $('progWrap').hidden=false;
  $('progBar').style.width=Math.round(Math.min(1,frac)*100)+'%';
  if(text)$('progText').textContent=text;
  if(btn)$('addBtn').textContent=btn;
}
function markPv(idx,state){
  const el=$('previews').children[idx];if(!el)return;
  el.classList.remove('ocr-ing','ocr-done');if(state)el.classList.add(state);
}
function setBusy(b){
  $('addBtn').disabled=b;$('desc').disabled=b;$('drop').classList.toggle('busy',b);
  [...$('previews').querySelectorAll('.pv>button')].forEach(x=>x.disabled=b);
}
async function addEntry(){
  const desc=$('desc').value.trim();
  if(!pending.length&&!desc){alert('请上传截图或填写描述');return}
  setBusy(true);
  let ok=0,fail=[];
  const total=pending.length;
  const needBatchOcr=total>1&&parseDescAmount(desc)==null;
  const ocrCount=needBatchOcr?total:(total?1:0);
  const steps=ocrCount+1;let step=0;
  try{
    if(total)setProg(0.03,`准备识别 ${total} 张截图…`,'准备中…');
    else setProg(0.2,'正在保存…','保存中…');
    const roundTrip=/来回|往返/.test(desc);
    let items=pending.length?[pending]:[null];
    // 同一批次上传的截图合并同一行：金额逐张识别求和（描述写了金额则以描述为准）
    let navKm=null,batchAmt=null,batchTexts=null;
    if(needBatchOcr){
      batchTexts=[];
      for(let i=0;i<pending.length;i++){
        markPv(i,'ocr-ing');
        setProg(step/steps+0.02,`正在识别第 ${i+1}/${total} 张截图…`,`识别中 ${i+1}/${total}…`);
        try{batchTexts.push(await ocr(pending[i]))}catch{batchTexts.push('')}
        markPv(i,'ocr-done');step++;setProg(step/steps);
      }
      const kms=batchTexts.map(parseKm);
      if(kms.every(k=>k!=null)){navKm=kms}
      else{batchAmt=Math.round(batchTexts.reduce((a,t)=>a+(parseKm(t)??parseAmount(t)??0),0)*100)/100}
    }
    for(const f of items){
      try{
        let text='';const imgs=[];
        const files=Array.isArray(f)?f:(f?[f]:[]);
        for(let fi=0;fi<files.slice(0,4).length;fi++){
          const ff=files[fi];
          const thumb=await shrink(ff,500,.6),full=await shrink(ff,1800,.85);
          imgs.push({thumb,full});
          if(!text&&!batchTexts){
            markPv(0,'ocr-ing');
            setProg(step/steps+0.02,`正在识别第 1/${total} 张截图…`,`识别中 1/${total}…`);
            try{text=await ocr(ff)}catch(e){console.error(e)}
            markPv(0,'ocr-done');step++;setProg(step/steps);
          }
        }
        const r=parseAll(desc,text);
        if(navKm){r.amount=Math.round(navKm.reduce((a,b)=>a+b,0)*100)/100;r.cat='交通'}
        else if(batchAmt!=null){r.amount=batchAmt}
        if(batchTexts&&batchTexts[0]){r.date=parseDate(desc)||parseDate(batchTexts[0])||r.date;if(parseCat(desc)==='其他')r.cat=parseCat(batchTexts[0])}
        const fd=new FormData();
        fd.append('date',r.date);fd.append('cat',r.cat);fd.append('amount',r.amount);
        fd.append('note',desc||(navKm?`里程报销 ${navKm.join('+')}=${r.amount}公里`:text.split('\n').find(l=>l.trim().length>3)?.trim().slice(0,30))||'');
        imgs.forEach((im,i)=>{const suf=i?'':'';fd.append('image'+(i?i+1:''),im.full,'v.jpg');fd.append('thumb'+(i?i+1:''),im.thumb,'t.jpg')})
        setProg(Math.max(step/steps,0.55),total?'识别完成，正在上传…':'正在保存…','正在上传…');
        clearInterval(progTimer);
        progTimer=setInterval(()=>{const w=parseFloat($('progBar').style.width)||55;if(w<96)$('progBar').style.width=(w+(96-w)*0.12)+'%';},160);
        const rec=await api('/api/records',{method:'POST',body:fd});
        clearInterval(progTimer);
        records.push({...rec,img:rec.has_image?`/api/records/${rec.id}/thumb`:''});
        ok++;
        pending.length=0
      }catch(e){fail.push(e.message)}
    }
    if(!fail.length){
      setProg(1,'完成 ✓','完成 ✓');
      await sleep(550);
      $('desc').value='';document.body.classList.remove('composer-open');
    }
    drawPrev();
    $('progWrap').hidden=true;
    $('status').textContent=fail.length?`成功 ${ok} 条，失败 ${fail.length} 条：${fail[0]}`:'已添加，可在明细中修改';
    if(fail.length)alert($('status').textContent);
    render();
  }finally{clearInterval(progTimer);setBusy(false);$('addBtn').textContent='识别并添加';if(fail.length)$('progWrap').hidden=true}
}

/* ---------- 渲染 ---------- */
const cv=n=>getComputedStyle(document.body).getPropertyValue(n).trim();
function applyTheme(){
  CN.forEach((c,i)=>{CATS[c].c=cv('--k'+i)||CATS[c].c});
  Chart.defaults.color=cv('--muted');Chart.defaults.font.family=cv('--font-body');Chart.defaults.borderColor=cv('--border');
}
function render(){
  if(!me)return;
  applyTheme();
  const months=[...new Set(records.map(r=>r.date.slice(0,7)))].sort().reverse();
  const cur=$('monthSel').value||'all';
  $('monthSel').innerHTML='<option value="all">全部月份</option>'+months.map(m=>`<option ${m===cur?'selected':''} value="${m}">${m}</option>`).join('');
  const sel=$('monthSel').value;
  const list=records.filter(r=>sel==='all'||r.date.startsWith(sel)).sort((a,b)=>a.date.localeCompare(b.date));
  $('rTitle').textContent=`报销汇总 · ${scopeLabel()} · ${sel==='all'?'全部月份':sel}`;
  const total=list.reduce((s,r)=>s+(+r.amount||0),0);
  const byCat={};list.forEach(r=>byCat[r.cat]=(byCat[r.cat]||0)+(+r.amount||0));
  const top=Object.entries(byCat).sort((a,b)=>b[1]-a[1])[0];
  $('kpis').innerHTML=`<div class="kpi">总金额<b>¥${total.toFixed(2)}</b></div><div class="kpi">笔数<b>${list.length}</b></div><div class="kpi">单笔均值<b>¥${list.length?(total/list.length).toFixed(2):'0.00'}</b></div><div class="kpi">最大类别<b>${top?top[0]:'-'}</b></div>`;
  const cats=Object.keys(byCat);
  pieC&&pieC.destroy();barC&&barC.destroy();
  pieC=new Chart($('pie'),{type:'doughnut',data:{labels:cats,datasets:[{data:cats.map(c=>byCat[c]),backgroundColor:cats.map(c=>CATS[c].c),borderColor:cv('--surface'),borderWidth:3}]},options:{animation:false,maintainAspectRatio:false,cutout:'66%',plugins:{legend:{position:'bottom',labels:{usePointStyle:true,boxWidth:8}}}}});
  const byDay={};list.forEach(r=>{const k=sel==='all'?r.date.slice(0,7):r.date;byDay[k]=(byDay[k]||0)+(+r.amount||0)});
  const keys=Object.keys(byDay).sort();
  barC=new Chart($('bar'),{type:'bar',data:{labels:keys,datasets:[{label:'金额',data:keys.map(k=>byDay[k]),backgroundColor:cv('--accent'),borderRadius:6,maxBarThickness:36}]},options:{animation:false,maintainAspectRatio:false,plugins:{legend:{display:false}},scales:{x:{grid:{display:false}},y:{grid:{color:cv('--border')},border:{display:false}}}}});
  // 按员工汇总（仅管理员看“全部员工”时）
  if(scope==='all'){
    const bu={};list.forEach(r=>{const o=bu[r.user_id]||(bu[r.user_id]={n:r.user_name,c:0,s:0});o.c++;o.s+=+r.amount||0});
    const rows=Object.values(bu).sort((a,b)=>b.s-a.s);
    $('byUser').innerHTML=`<h3 class="tbl-title">按员工汇总</h3><table class="mini"><thead><tr><th>员工</th><th class="r">笔数</th><th class="r">金额</th></tr></thead><tbody>${rows.map(o=>`<tr><td>${esc(o.n)}</td><td class="r">${o.c}</td><td class="r">¥${o.s.toFixed(2)}</td></tr>`).join('')||'<tr><td colspan=3>暂无</td></tr>'}</tbody></table>`;
  }else $('byUser').innerHTML='';
  // 明细
  const ro=scope!=='me';
  const vn={};list.filter(r=>r.img).forEach((r,i)=>vn[r.id]=i+1);
  const rowHtml=r=>{
    const date=ro?`${scope==='all'?`<span class="who">${esc(r.user_name)}</span>`:''}${r.date}`:`<input type="date" aria-label="日期" value="${r.date}" onchange="upd('${r.id}','date',this.value)">`;
    const cat=ro?`<i class="dot" style="background:${CATS[r.cat].c}"></i><span class="ro">${r.cat}</span>`:`<i class="dot" style="background:${CATS[r.cat].c}"></i><select aria-label="类别" onchange="upd('${r.id}','cat',this.value)">${CN.map(c=>`<option ${c===r.cat?'selected':''}>${c}</option>`).join('')}</select>`;
    const amt=ro?`<span class="ro">${(+r.amount).toString()}</span>`:`<input type="number" inputmode="decimal" step="0.01" min="0" aria-label="金额" value="${r.amount}" onchange="upd('${r.id}','amount',this.value)">`;
    const note=ro?`<span class="ro">${esc(r.note)}</span>`:`<input aria-label="说明" placeholder="添加说明" maxlength="200" value="${esc(r.note)}" onchange="upd('${r.id}','note',this.value)">`;
    const pic=r.img?Array.from({length:r.img_count||1},(_,i)=>`<button type="button" class="thumb-btn" data-vid="${r.id}" onclick="showImg('${r.id}',${i+1})" title="点击预览凭证原图"><img class="thumb" src="/api/records/${r.id}/thumb?n=${i+1}" alt="凭证${vn[r.id]}"><span class="vn">凭证${vn[r.id]}${(r.img_count||1)>1?'-'+(i+1):''}</span></button>`).join(''):'';
    const del=ro?'':`<button class="danger" aria-label="删除" onclick="del('${r.id}')">×</button>`;
    return `<tr><td class="d">${date}</td><td class="c">${cat}</td><td class="amt">${amt}</td><td class="n">${note}</td><td class="p">${pic}</td><td class="x" data-noexp>${del}</td></tr>`;
  };
  $('tb').innerHTML=list.length
    ?list.map(rowHtml).join('')+`<tr class="total"><td colspan="2">合计 · ${list.length} 笔</td><td class="amt"><b>¥${total.toFixed(2)}</b></td><td colspan="3"></td></tr>`
    :`<tr class="empty"><td colspan=6>${ro?'该范围内暂无报销记录':'还没有报销记录'}<br><small>${ro?'':'在下方输入框上传截图或写一句描述，就会出现在这里'}</small></td></tr>`;
}
async function upd(id,k,v){
  const r=records.find(r=>r.id===id);const old=r[k];
  r[k]=k==='amount'?(+v||0):v;
  try{
    await api('/api/records/'+id,jsonOpts('PUT',{date:r.date,cat:r.cat,amount:+r.amount||0,note:r.note||''}));
  }catch(e){r[k]=old;alert(e.message)}
  render();
}
function askConfirm(title,sub){
  return new Promise(res=>{
    const o=document.createElement('div');o.className='confirm-mask';
    o.innerHTML=`<div class="confirm-card" role="alertdialog" aria-modal="true"><div class="confirm-title">${title}</div><div class="confirm-sub">${sub||''}</div><div class="confirm-btns"><button type="button" class="confirm-cancel">取消</button><button type="button" class="confirm-ok">删除</button></div></div>`;
    document.body.append(o);requestAnimationFrame(()=>o.classList.add('show'));
    const done=v=>{o.classList.remove('show');setTimeout(()=>o.remove(),180);res(v)};
    o.querySelector('.confirm-cancel').onclick=()=>done(false);
    o.querySelector('.confirm-ok').onclick=()=>done(true);
    o.onclick=e=>{if(e.target===o)done(false)};
  });
}
async function del(id){
  if(!await askConfirm('删除这条记录？','凭证图片也会一并删除，删了就找不回来了。'))return;
  try{await api('/api/records/'+id,{method:'DELETE'});records=records.filter(r=>r.id!==id);render()}catch(e){alert(e.message)}
}
let lbState=null;
function showImg(id,n=1){
  const sel=$('monthSel').value;
  const list=records.filter(r=>sel==='all'||r.date.startsWith(sel)).sort((a,b)=>a.date.localeCompare(b.date)).filter(r=>r.has_image).flatMap(r=>Array.from({length:r.img_count||1},(_,i)=>({...r,n:i+1})));
  const idx=list.findIndex(r=>r.id===id&&r.n===n);
  if(idx<0)return;
  closeLightbox();
  const o=document.createElement('div');
  o.className='lightbox';
  o.setAttribute('role','dialog');
  o.setAttribute('aria-modal','true');
  o.setAttribute('aria-label','凭证预览');
  o.innerHTML=`<div class="lb-card">
    <div class="lb-head">
      <div class="lb-meta"></div>
      <div class="lb-acts">
        <button type="button" class="lb-btn" id="lbZoom">放大</button>
        <a class="lb-btn" id="lbDl" download>下载</a>
        <button type="button" class="lb-close" id="lbClose" aria-label="关闭">×</button>
      </div>
    </div>
    <div class="lb-stage">
      <button type="button" class="lb-nav prev" id="lbPrev" aria-label="上一张">‹</button>
      <img id="lbImg" alt="凭证原图">
      <button type="button" class="lb-nav next" id="lbNext" aria-label="下一张">›</button>
    </div>
    <div class="lb-note"></div>
  </div>`;
  document.body.append(o);
  const onKey=e=>{
    if(e.key==='Escape')closeLightbox();
    else if(e.key==='ArrowLeft')step(-1);
    else if(e.key==='ArrowRight')step(1);
  };
  lbState={el:o,list,idx,zoom:false,onKey};
  document.addEventListener('keydown',onKey);
  document.body.style.overflow='hidden';
  o.onclick=e=>{if(e.target===o)closeLightbox()};
  o.querySelector('#lbClose').onclick=closeLightbox;
  o.querySelector('#lbPrev').onclick=()=>step(-1);
  o.querySelector('#lbNext').onclick=()=>step(1);
  const toggleZoom=()=>{
    lbState.zoom=!lbState.zoom;
    o.classList.toggle('zoomed',lbState.zoom);
    o.querySelector('#lbZoom').textContent=lbState.zoom?'适应':'放大';
  };
  o.querySelector('#lbZoom').onclick=toggleZoom;
  o.querySelector('#lbImg').onclick=toggleZoom;
  const paint=()=>{
    const r=lbState.list[lbState.idx];
    const url=`/api/records/${r.id}/image?n=${r.n||1}`;
    lbState.zoom=false;
    o.classList.remove('zoomed');
    o.querySelector('#lbZoom').textContent='放大';
    o.querySelector('#lbImg').src=url;
    const dl=o.querySelector('#lbDl');dl.href=url;dl.download=`凭证_${r.date}_${r.cat}_${(+r.amount||0).toFixed(2)}.jpg`;
    const who=scope!=='me'&&r.user_name?`<span class="lb-who">${esc(r.user_name)}</span>`:'';
    o.querySelector('.lb-meta').innerHTML=`<span class="lb-idx">凭证 ${lbState.idx+1} / ${lbState.list.length}</span>${who}<i class="dot" style="background:${CATS[r.cat].c}"></i><span>${r.date}</span><span>${r.cat}</span><b>¥${(+r.amount||0).toFixed(2)}</b>`;
    const noteEl=o.querySelector('.lb-note');
    noteEl.textContent=r.note||'';noteEl.hidden=!r.note;
    const multi=lbState.list.length>1;
    o.querySelector('#lbPrev').hidden=!multi;
    o.querySelector('#lbNext').hidden=!multi;
  };
  const step=d=>{
    if(lbState.list.length<2)return;
    lbState.idx=(lbState.idx+d+lbState.list.length)%lbState.list.length;
    paint();
  };
  paint();
}
function closeLightbox(){
  if(!lbState)return;
  document.removeEventListener('keydown',lbState.onKey);
  lbState.el.remove();
  document.body.style.overflow='';
  lbState=null;
}

/* ---------- 用户名设置 ---------- */
const nameDlg=$('nameDlg');
function openName(){$('userMenu').open=false;$('nameInput').value=me.display_name;$('nameErr').textContent='';nameDlg.showModal();setTimeout(()=>$('nameInput').focus(),50)}
$('nameForm').onsubmit=async e=>{
  e.preventDefault();$('nameErr').textContent='';
  const name=$('nameInput').value.trim();
  if(!name||name.length>30){$('nameErr').textContent='用户名需为 1-30 个字符';return}
  const btn=$('nameSave'),oldLabel=btn.textContent;
  btn.disabled=true;btn.textContent='保存中…';
  try{
    me=await api('/api/profile',jsonOpts('POST',{display_name:name}));
    $('who').textContent=me.display_name;$('menuName').textContent=me.display_name;renderAvatar();render();
    nameDlg.close();showToast('用户名已更新');
  }catch(err){$('nameErr').textContent=err.message}
  finally{btn.disabled=false;btn.textContent=oldLabel}
};

/* ---------- 修改密码 ---------- */
const pwDlg=$('pwDlg'),usersDlg=$('usersDlg');
function openPw(){$('userMenu').open=false;$('pwOld').value=$('pwNew').value=$('pwNew2').value='';$('pwErr').textContent='';pwDlg.showModal();setTimeout(()=>$('pwOld').focus(),50)}
$('pwForm').onsubmit=async e=>{
  e.preventDefault();$('pwErr').textContent='';
  const oldPw=$('pwOld').value,newPw=$('pwNew').value,newPw2=$('pwNew2').value;
  if(newPw.length<8){$('pwErr').textContent='新密码至少 8 位';$('pwNew').focus();return}
  if(newPw!==newPw2){$('pwErr').textContent='两次输入的新密码不一致';$('pwNew2').focus();return}
  const btn=$('pwSave'),oldLabel=btn.textContent;
  btn.disabled=true;btn.textContent='保存中…';
  try{
    await api('/api/password',jsonOpts('POST',{old:oldPw,new:newPw}));
    pwDlg.close();showToast('密码已修改');
  }catch(err){$('pwErr').textContent=err.message}
  finally{btn.disabled=false;btn.textContent=oldLabel}
};

/* ---------- 员工管理（管理员） ---------- */
async function openUsers(){$('userMenu').open=false;$('userErr').textContent='';await refreshUsers();usersDlg.showModal()}
async function refreshUsers(){
  await loadUsers();buildViewSel();
  $('userList').innerHTML=`<table class="mini ulist"><thead><tr><th>姓名</th><th>账号</th><th>角色</th><th class="r">记录数</th><th></th></tr></thead><tbody>${users.map(u=>`<tr class="${u.active?'':'off'}"><td>${esc(u.display_name)}${u.active?'':' <small>(已停用)</small>'}</td><td>${esc(u.username)}</td><td>${u.is_admin?'管理员':'员工'}</td><td class="r">${u.count}</td><td class="acts">
    <button onclick="resetPw(${u.id})">重置密码</button>
    ${u.id===me.id?'':`<button onclick="toggleUser(${u.id},${!u.active})">${u.active?'停用':'启用'}</button><button onclick="toggleAdmin(${u.id},${!u.is_admin})">${u.is_admin?'取消管理员':'设为管理员'}</button>`}
  </td></tr>`).join('')}</tbody></table>`;
}
async function patchUser(id,body){try{await api('/api/users/'+id,jsonOpts('PATCH',body));await refreshUsers()}catch(e){alert(e.message)}}
function resetPw(id){const p=prompt('输入新密码（至少 8 位）：');if(p)patchUser(id,{password:p}).then(()=>alert('密码已重置，该员工需重新登录'))}
function toggleUser(id,active){if(!active&&!confirm('停用后该员工将无法登录，已有记录保留。确定？'))return;patchUser(id,{active})}
function toggleAdmin(id,is_admin){patchUser(id,{is_admin})}
$('userForm').onsubmit=async e=>{
  e.preventDefault();$('userErr').textContent='';
  try{
    await api('/api/users',jsonOpts('POST',{username:$('nuName').value.trim(),display_name:$('nuDisp').value.trim(),password:$('nuPw').value,is_admin:$('nuAdmin').checked}));
    $('userForm').reset();await refreshUsers();
  }catch(err){$('userErr').textContent=err.message}
};

/* ---------- 导出（PDF / Word / Excel / CSV / PNG） ---------- */
function openExportMenu(e){
  if(e)e.stopPropagation();
  const m=$('exportMenu'),btn=$('exportBtn');
  const show=m.hidden;
  m.hidden=!show;btn.setAttribute('aria-expanded',String(show));
}
function closeExportMenu(){$('exportMenu').hidden=true;$('exportBtn').setAttribute('aria-expanded','false')}
document.addEventListener('click',e=>{if(!$('exportMenu').hidden&&!e.target.closest('.export-wrap'))closeExportMenu()});
document.addEventListener('keydown',e=>{if(e.key==='Escape')closeExportMenu()});
async function exportAs(fmt){
  closeExportMenu();
  try{
    if(fmt==='pdf')await exportPDF();
    else if(fmt==='png')await exportPNG();
    else{
      const data=currentExportData();
      if(fmt==='csv')downloadBlob(new Blob(['\ufeff'+buildCsv(data)],{type:'text/csv;charset=utf-8'}),data.base+'.csv');
      else if(fmt==='xlsx')downloadBlob(buildXlsx(data),data.base+'.xlsx');
      else if(fmt==='docx')downloadBlob(buildDocx(data),data.base+'.docx');
      showToast('已导出 '+fmt.toUpperCase());
    }
  }catch(e){console.error(e);alert('导出失败：'+e.message)}
}
function downloadBlob(blob,name){
  const a=document.createElement('a');
  a.href=URL.createObjectURL(blob);a.download=name;
  document.body.append(a);a.click();a.remove();
  setTimeout(()=>URL.revokeObjectURL(a.href),4000);
}
/* 当前月份筛选 + 查看范围下的记录集（与 PDF 导出一致） */
function currentExportData(){
  const sel=$('monthSel').value;
  const list=records.filter(r=>sel==='all'||r.date.startsWith(sel)).sort((a,b)=>a.date.localeCompare(b.date));
  const total=list.reduce((s,r)=>s+(+r.amount||0),0);
  const byCat={};list.forEach(r=>byCat[r.cat]=(byCat[r.cat]||0)+(+r.amount||0));
  const top=Object.entries(byCat).sort((a,b)=>b[1]-a[1])[0];
  return {sel,list,total,byCat,top:top?top[0]:'-',
    title:`报销汇总 · ${scopeLabel()} · ${sel==='all'?'全部月份':sel}`,
    base:sel==='all'?'Ledgerly-all':'Ledgerly-'+sel};
}
async function exportPDF(){
  const btn=$('exportBtn'),old=btn.innerHTML;btn.disabled=true;btn.textContent='导出中…';
  try{await doExport()}catch(e){console.error(e);alert('导出失败：'+e.message)}finally{btn.disabled=false;btn.innerHTML=old}
}
async function exportPNG(){
  const btn=$('exportBtn'),old=btn.innerHTML;btn.disabled=true;btn.textContent='导出中…';
  try{
    const {shot}=await renderReportCanvas();
    const blob=await new Promise(r=>shot.toBlob(r,'image/png'));
    if(!blob)throw new Error('图片生成失败');
    downloadBlob(blob,currentExportData().base+'.png');
    showToast('已导出 PNG');
  }finally{btn.disabled=false;btn.innerHTML=old}
}
/* 把报表克隆成浅色纸面版式并截图（PDF / PNG 共用） */
async function renderReportCanvas(){
  const el=$('report');
  const clone=el.cloneNode(true);
  clone.style.cssText='position:fixed;left:-9999px;top:0;width:1000px';clone.classList.add('print');
  clone.querySelectorAll('[data-noexp]').forEach(n=>n.remove());
  clone.querySelectorAll('input,select').forEach(n=>{const s=document.createElement('span');s.textContent=n.value;n.replaceWith(s)});
  const srcC=el.querySelectorAll('canvas'),dst=clone.querySelectorAll('canvas');
  dst.forEach((c,i)=>{const img=new Image();img.src=srcC[i].toDataURL();img.style.cssText=i===0?'width:330px;height:330px;object-fit:contain;display:block;margin:0 auto':'width:100%;height:330px;object-fit:contain;display:block';c.replaceWith(img)});
  clone.querySelectorAll('.cwrap').forEach(n=>n.style.height='auto');
  document.body.append(clone);
  await Promise.all([...clone.querySelectorAll('img')].map(i=>i.complete?1:new Promise(r=>{i.onload=i.onerror=r})));
  await new Promise(r=>setTimeout(r,150));
  // 记录每个缩略图在汇总版面中的位置，用于生成可点击的 PDF 内部跳转链接
  const cRect=clone.getBoundingClientRect();
  const thumbBoxes=[...clone.querySelectorAll('[data-vid]')].map(n=>{
    const b=n.getBoundingClientRect();
    return {id:n.dataset.vid,x:b.left-cRect.left,y:b.top-cRect.top,w:b.width,h:b.height};
  });
  const cloneW=clone.offsetWidth||1000;
  const shot=await html2canvas(clone,{scale:2,backgroundColor:'#fff'});
  clone.remove();
  return {shot,thumbBoxes,cloneW};
}
async function doExport(){
  const {shot,thumbBoxes,cloneW}=await renderReportCanvas();
  const {jsPDF}=window.jspdf;
  const pdf=new jsPDF('p','mm','a4');
  const W=210,H=297,m=8,iw=W-2*m;
  const ih=shot.height*iw/shot.width,pageH=H-2*m,pxPer=shot.width/iw;
  let sumPages=0;
  for(let y=0,p=0;y<ih;y+=pageH,p++){
    const sl=document.createElement('canvas');sl.width=shot.width;sl.height=Math.min(pageH,ih-y)*pxPer;
    sl.getContext('2d').drawImage(shot,0,y*pxPer,shot.width,sl.height,0,0,shot.width,sl.height);
    if(p)pdf.addPage();
    pdf.addImage(sl.toDataURL('image/jpeg',.92),'JPEG',m,m,iw,sl.height/pxPer);
    sumPages=p+1;
  }
  // 凭证附件：每张原图一页
  const sel=$('monthSel').value;
  const list=records.filter(r=>sel==='all'||r.date.startsWith(sel)).sort((a,b)=>a.date.localeCompare(b.date)).filter(r=>r.has_image).flatMap(r=>Array.from({length:r.img_count||1},(_,i)=>({...r,n:i+1})));
  const loadImg=src=>new Promise(res=>{const i=new Image();i.onload=()=>res(i);i.onerror=()=>res(null);i.src=src});
  const PW=1240,PH=1754,F='Inter,"PingFang SC","Microsoft YaHei","Noto Sans CJK SC",sans-serif';
  const pageMap={};
  for(let n=0;n<list.length;n++){
    const r=list[n];
    const im=await loadImg(`/api/records/${r.id}/image?n=${r.n||1}`);
    if(!im)continue;
    const c=document.createElement('canvas');c.width=PW;c.height=PH;const g=c.getContext('2d');
    g.fillStyle='#fff';g.fillRect(0,0,PW,PH);
    g.fillStyle='#1f1f1e';g.font=`600 46px ${F}`;g.fillText(`凭证 ${n+1} / ${list.length}`,80,110);
    g.textAlign='right';g.fillStyle='#6f6e69';g.font=`500 28px ${F}`;g.fillText('← 返回汇总',PW-80,104);
    if(scope!=='me'){g.fillStyle='#1f1f1e';g.font=`500 32px ${F}`;g.fillText(r.user_name||'',PW-80,184)}
    g.textAlign='left';
    g.fillStyle=CATS[r.cat].c;g.beginPath();g.arc(86,172,9,0,7);g.fill();
    g.fillStyle='#1f1f1e';g.font=`500 32px ${F}`;g.fillText(`${r.date}   ${r.cat}   ¥${(+r.amount||0).toFixed(2)}`,106,184);
    g.fillStyle='#6f6e69';g.font=`28px ${F}`;
    let note=r.note||'';while(note&&g.measureText(note).width>PW-160)note=note.slice(0,-1);
    g.fillText(note,80,236);
    g.strokeStyle='#ebe9e2';g.lineWidth=2;g.beginPath();g.moveTo(80,274);g.lineTo(PW-80,274);g.stroke();
    const bx=80,by=310,bw=PW-160,bh=PH-by-110;
    const s=Math.min(bw/im.width,bh/im.height,1.6),w=im.width*s,h=im.height*s,x=bx+(bw-w)/2;
    g.drawImage(im,x,by,w,h);g.strokeStyle='#d9d6cc';g.strokeRect(x,by,w,h);
    g.fillStyle='#9b988e';g.font=`24px ${F}`;g.fillText(`Ledgerly  ·  ${$('rTitle').textContent}  ·  凭证附件`,80,PH-60);
    pdf.addPage();pdf.addImage(c.toDataURL('image/jpeg',.92),'JPEG',0,0,210,297);
    const pg=pdf.getNumberOfPages();
    pageMap[r.id]=pg;
    pdf.link(162,10,36,12,{pageNumber:1});
  }
  // 给汇总页的缩略图/凭证标签添加跳转链接，点击直达对应凭证页
  const mmPerCss=iw/cloneW;
  for(const box of thumbBoxes){
    const target=pageMap[box.id];if(!target)continue;
    const topMm=box.y*mmPerCss;
    const pIdx=Math.floor(topMm/pageH);
    if(pIdx>=0&&pIdx<sumPages){
      pdf.setPage(pIdx+1);
      pdf.link(m+box.x*mmPerCss,m+(topMm-pIdx*pageH),box.w*mmPerCss,box.h*mmPerCss,{pageNumber:target});
    }
  }
  pdf.save(`报销汇总_${scopeLabel()}_${sel}.pdf`);
}

/* EXPORT_PURE_START —— CSV / XLSX / DOCX 生成（无 DOM 依赖，可独立测试） */
const voucherCount=r=>r.img_count||(r.has_image?1:0);
const money2=n=>(+n||0).toFixed(2);
function buildCsv(data){
  const q=v=>{const s=String(v??'');return /[",\n\r]/.test(s)?'"'+s.replace(/"/g,'""')+'"':s};
  const lines=[['日期','类别','金额','说明','凭证数'].join(',')];
  data.list.forEach(r=>lines.push([r.date,r.cat,money2(r.amount),q(r.note||''),voucherCount(r)].join(',')));
  lines.push(['合计','',money2(data.total),data.list.length+' 笔',data.list.reduce((s,r)=>s+voucherCount(r),0)].join(','));
  return lines.join('\r\n')+'\r\n';
}
const escXml=s=>String(s??'').replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;').replace(/'/g,'&apos;');
/* 最小 ZIP 写入器（stored 不压缩，含 CRC32） */
const CRC_TABLE=(()=>{const t=[];for(let n=0;n<256;n++){let c=n;for(let k=0;k<8;k++)c=c&1?0xEDB88320^(c>>>1):c>>>1;t[n]=c>>>0}return t})();
function crc32(bytes){let c=0xFFFFFFFF;for(let i=0;i<bytes.length;i++)c=CRC_TABLE[(c^bytes[i])&0xFF]^(c>>>8);return (c^0xFFFFFFFF)>>>0}
function zipStore(entries){
  const enc=new TextEncoder(),parts=[],central=[];
  let offset=0;
  const u16=v=>[v&255,(v>>8)&255],u32=v=>[v&255,(v>>8)&255,(v>>16)&255,(v>>>24)&255];
  for(const [name,text] of entries){
    const nameB=enc.encode(name),data=typeof text==='string'?enc.encode(text):text,crc=crc32(data);
    const local=new Uint8Array([].concat(u32(0x04034b50),u16(20),u16(0x800),u16(0),u16(0),u16(0x21),u32(crc),u32(data.length),u32(data.length),u16(nameB.length),u16(0)));
    parts.push(local,nameB,data);
    central.push(new Uint8Array([].concat(u32(0x02014b50),u16(20),u16(20),u16(0x800),u16(0),u16(0),u16(0x21),u32(crc),u32(data.length),u32(data.length),u16(nameB.length),u16(0),u16(0),u16(0),u16(0),u32(0),u32(offset))),nameB);
    offset+=local.length+nameB.length+data.length;
  }
  const cdSize=central.reduce((s,p)=>s+p.length,0);
  const end=new Uint8Array([].concat(u32(0x06054b50),u16(0),u16(0),u16(entries.length),u16(entries.length),u32(cdSize),u32(offset),u16(0)));
  return new Blob([...parts,...central,end],{type:'application/zip'});
}
function buildXlsx(data){
  const colL=['A','B','C','D','E'];
  const cellStr=(r,c,v,s)=>`<c r="${colL[c]}${r}"${s?` s="${s}"`:''} t="inlineStr"><is><t xml:space="preserve">${escXml(v)}</t></is></c>`;
  const cellNum=(r,c,v,s)=>`<c r="${colL[c]}${r}"${s?` s="${s}"`:''}><v>${v}</v></c>`;
  const rows=[];
  rows.push(`<row r="1" ht="26" customHeight="1">${cellStr(1,0,data.title,3)}</row>`);
  rows.push(`<row r="2">${['日期','类别','金额','说明','凭证数'].map((h,c)=>cellStr(2,c,h,1)).join('')}</row>`);
  data.list.forEach((rec,i)=>{
    const r=i+3;
    rows.push(`<row r="${r}">${cellStr(r,0,rec.date)}${cellStr(r,1,rec.cat)}${cellNum(r,2,money2(rec.amount),2)}${cellStr(r,3,rec.note||'')}${cellNum(r,4,voucherCount(rec))}</row>`);
  });
  const tr=data.list.length+3;
  rows.push(`<row r="${tr}">${cellStr(tr,0,'合计',1)}${cellStr(tr,1,'',1)}${cellNum(tr,2,money2(data.total),4)}${cellStr(tr,3,data.list.length+' 笔',1)}${cellNum(tr,4,data.list.reduce((s,r)=>s+voucherCount(r),0),1)}</row>`);
  const sheet=`<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetViews><sheetView workbookViewId="0" showGridLines="0"/></sheetViews><cols><col min="1" max="1" width="14"/><col min="2" max="2" width="12"/><col min="3" max="3" width="14"/><col min="4" max="4" width="46"/><col min="5" max="5" width="10"/></cols><sheetData>${rows.join('')}</sheetData><mergeCells count="1"><mergeCell ref="A1:E1"/></mergeCells></worksheet>`;
  const styles=`<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><numFmts count="1"><numFmt numFmtId="164" formatCode="¥#,##0.00"/></numFmts><fonts count="3"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="15"/><color rgb="FF262624"/><name val="Calibri"/></font></fonts><fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FFF7F3E8"/></patternFill></fill></fills><borders count="1"><border/></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="5"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/><xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/><xf numFmtId="164" fontId="1" fillId="2" borderId="0" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1"/></cellXfs></styleSheet>`;
  const blob=zipStore([
    ['[Content_Types].xml',`<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/></Types>`],
    ['_rels/.rels',`<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>`],
    ['xl/workbook.xml',`<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="报销汇总" sheetId="1" r:id="rId1"/></sheets></workbook>`],
    ['xl/_rels/workbook.xml.rels',`<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>`],
    ['xl/styles.xml',styles],
    ['xl/worksheets/sheet1.xml',sheet]
  ]);
  return new Blob([blob],{type:'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'});
}
function buildDocx(data){
  const run=(t,b,sz,color)=>`<w:r><w:rPr>${b?'<w:b/>':''}<w:sz w:val="${sz||22}"/>${color?`<w:color w:val="${color}"/>`:''}<w:rFonts w:ascii="Calibri" w:eastAsia="Microsoft YaHei" w:hAnsi="Calibri"/></w:rPr><w:t xml:space="preserve">${escXml(t)}</w:t></w:r>`;
  const para=(t,b,sz,color,after)=>`<w:p><w:pPr><w:spacing w:after="${after??120}"/></w:pPr>${run(t,b,sz,color)}</w:p>`;
  const cell=(t,w,opts={})=>`<w:tc><w:tcPr><w:tcW w:w="${w}" w:type="dxa"/>${opts.shade?`<w:shd w:fill="${opts.shade}"/>`:''}</w:tcPr><w:p><w:pPr>${opts.right?'<w:jc w:val="right"/>':''}<w:spacing w:after="40"/></w:pPr>${run(t,opts.b,21)}</w:p></w:tc>`;
  const widths=[1500,1200,1400,3900,1000];
  const head=`<w:tr>${['日期','类别','金额','说明','凭证数'].map((h,i)=>cell(h,widths[i],{b:true,shade:'F7F3E8',right:i===2})).join('')}</w:tr>`;
  const body=data.list.map(r=>`<w:tr>${cell(r.date,widths[0])}${cell(r.cat,widths[1])}${cell('¥'+money2(r.amount),widths[2],{right:true})}${cell(r.note||'',widths[3])}${cell(String(voucherCount(r)),widths[4])}</w:tr>`).join('');
  const totalRow=`<w:tr>${cell('合计',widths[0],{b:true,shade:'F7F3E8'})}${cell('',widths[1],{shade:'F7F3E8'})}${cell('¥'+money2(data.total),widths[2],{b:true,shade:'F7F3E8',right:true})}${cell(data.list.length+' 笔',widths[3],{b:true,shade:'F7F3E8'})}${cell(String(data.list.reduce((s,r)=>s+voucherCount(r),0)),widths[4],{b:true,shade:'F7F3E8'})}</w:tr>`;
  const avg=data.list.length?data.total/data.list.length:0;
  const doc=`<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>`
    +para(data.title,true,36,'262624',200)
    +para(`总金额：¥${money2(data.total)}    笔数：${data.list.length}    单笔均值：¥${money2(avg)}    最大类别：${data.top}`,false,22,'7B7A73',240)
    +`<w:tbl><w:tblPr><w:tblW w:w="9000" w:type="dxa"/><w:tblBorders><w:top w:val="single" w:sz="6" w:color="D6D3C7"/><w:left w:val="single" w:sz="6" w:color="D6D3C7"/><w:bottom w:val="single" w:sz="6" w:color="D6D3C7"/><w:right w:val="single" w:sz="6" w:color="D6D3C7"/><w:insideH w:val="single" w:sz="4" w:color="E8E6DD"/><w:insideV w:val="single" w:sz="4" w:color="E8E6DD"/></w:tblBorders></w:tblPr><w:tblGrid>${widths.map(w=>`<w:gridCol w:w="${w}"/>`).join('')}</w:tblGrid>${head}${body}${totalRow}</w:tbl>`
    +para('Ledgerly · 报销可视化',false,18,'9B988E',0)
    +`<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1134"/></w:sectPr></w:body></w:document>`;
  const blob=zipStore([
    ['[Content_Types].xml',`<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>`],
    ['_rels/.rels',`<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>`],
    ['word/document.xml',doc]
  ]);
  return new Blob([blob],{type:'application/vnd.openxmlformats-officedocument.wordprocessingml.document'});
}
/* EXPORT_PURE_END */

boot();
