'use strict';

const canvas = document.getElementById('game');
const ctx = canvas.getContext('2d');
const elLevel = document.getElementById('level');
const elGems = document.getElementById('gems');
const elHp = document.getElementById('hp');
const overlay = document.getElementById('overlay');
const ovTitle = document.getElementById('ov-title');
const ovMsg = document.getElementById('ov-msg');
const btn = document.getElementById('btn');

let W = 0, H = 0;
function resize(){
  W = canvas.width = Math.max(320, window.innerWidth);
  H = canvas.height = Math.max(480, window.innerHeight);
}
window.addEventListener('resize', resize);
resize();

const STATE = { MENU:0, PLAY:1, WIN:2, LOSE:3 };
let state = STATE.MENU;
let level = 1, totalGems = 0;
let player, shadow, guards, pickups, walls, target, trail;
const SHADOW_DELAY = 35; // frames the shadow trails behind

function rnd(a,b){ return a + Math.random()*(b-a); }
function dist(ax,ay,bx,by){ return Math.hypot(ax-bx, ay-by); }
function clamp(v,a,b){ return v<a?a:(v>b?b:v); }

function segSeg(x1,y1,x2,y2,x3,y3,x4,y4){
  const d = (x2-x1)*(y4-y3) - (y2-y1)*(x4-x3);
  if(d===0) return false;
  const t = ((x3-x1)*(y4-y3) - (y3-y1)*(x4-x3))/d;
  const u = ((x3-x1)*(y2-y1) - (y3-y1)*(x2-x1))/d;
  return t>=0 && t<=1 && u>=0 && u<=1;
}
function segRect(x1,y1,x2,y2,r){
  const e = [
    [r.x, r.y, r.x+r.w, r.y],
    [r.x+r.w, r.y, r.x+r.w, r.y+r.h],
    [r.x+r.w, r.y+r.h, r.x, r.y+r.h],
    [r.x, r.y+r.h, r.x, r.y]
  ];
  for(const s of e){ if(segSeg(x1,y1,x2,y2,s[0],s[1],s[2],s[3])) return true; }
  const inR = (x,y)=> x>=r.x && x<=r.x+r.w && y>=r.y && y<=r.y+r.h;
  return inR(x1,y1) || inR(x2,y2);
}

function makeLevel(n){
  walls = [];
  const wc = Math.min(2 + Math.floor(n/2), 7);
  let tries = 0;
  while(walls.length < wc && tries < 200){
    tries++;
    const w = rnd(50, Math.min(220, W*0.3)), h = rnd(50, Math.min(220, H*0.3));
    const x = rnd(70, W-w-70), y = rnd(90, H-h-50);
    if(x < W*0.25 && y > H*0.3 && y < H*0.7) continue; // keep spawn clear
    walls.push({x,y,w,h});
  }
  player = { x:50, y:H/2, r:12, speed:3.4, hp:3, maxHp:3 };
  target = { x:player.x, y:player.y };
  trail = [];
  shadow = { x:player.x, y:player.y };
  guards = [];
  const gc = Math.min(1 + Math.floor(n*0.8), 9);
  for(let i=0;i<gc;i++){
    const gx = rnd(W*0.45, W-60), gy = rnd(70, H-70);
    const px = clamp(gx + rnd(-W*0.25, W*0.25), 60, W-60);
    const py = clamp(gy + rnd(-H*0.25, H*0.25), 60, H-60);
    guards.push({
      x:gx, y:gy, r:12,
      a:{x:gx,y:gy}, b:{x:px,y:py},
      toB: Math.random()<0.5,
      face: Math.random()*Math.PI*2,
      vAng: (Math.random()<0.5?1:-1)*0.012,
      vision: 140 + n*3, cone: Math.PI/3.5,
      alive:true, alert:0
    });
  }
  pickups = [];
}

function moveToward(ent, tx, ty, sp){
  const dx = tx-ent.x, dy = ty-ent.y, d = Math.hypot(dx,dy);
  if(d < sp){ ent.x = tx; ent.y = ty; return; }
  ent.x += dx/d*sp; ent.y += dy/d*sp;
}
function avoidWalls(ent){
  for(const r of walls){
    const nx = clamp(ent.x, r.x, r.x+r.w);
    const ny = clamp(ent.y, r.y, r.y+r.h);
    const dx = ent.x-nx, dy = ent.y-ny, d = Math.hypot(dx,dy);
    if(d < ent.r){
      if(d===0) ent.x = r.x - ent.r;
      else { ent.x += dx/d*(ent.r-d); ent.y += dy/d*(ent.r-d); }
    }
  }
  ent.x = clamp(ent.x, ent.r, W-ent.r);
  ent.y = clamp(ent.y, ent.r, H-ent.r);
}
function guardSees(g, px, py){
  const d = dist(g.x,g.y,px,py);
  if(d > g.vision) return false;
  const ang = Math.atan2(py-g.y, px-g.x);
  let da = ang - g.face;
  while(da>Math.PI) da-=2*Math.PI;
  while(da<-Math.PI) da+=2*Math.PI;
  if(Math.abs(da) > g.cone/2) return false;
  for(const r of walls){ if(segRect(g.x,g.y,px,py,r)) return false; }
  return true;
}
function updateGuard(g){
  if(!g.alive) return;
  const tgt = g.toB ? g.b : g.a;
  moveToward(g, tgt.x, tgt.y, 1.3);
  if(dist(g.x,g.y,tgt.x,tgt.y) < 4) g.toB = !g.toB;
  const desired = Math.atan2(tgt.y-g.y, tgt.x-g.x);
  let diff = desired - g.face;
  while(diff>Math.PI) diff-=2*Math.PI;
  while(diff<-Math.PI) diff+=2*Math.PI;
  g.face += diff*0.05 + g.vAng;
  if(guardSees(g, player.x, player.y) || guardSees(g, shadow.x, shadow.y)){
    g.alert = Math.min(1, g.alert + 0.05);
    if(g.alert > 0.5) player.hp -= 0.02;
  } else {
    g.alert = Math.max(0, g.alert - 0.02);
  }
}
function tryKill(){
  for(const g of guards){
    if(!g.alive) continue;
    if(dist(player.x,player.y,g.x,g.y) < player.r + g.r + 6){
      const ang = Math.atan2(player.y-g.y, player.x-g.x);
      let da = ang - g.face;
      while(da>Math.PI) da-=2*Math.PI;
      while(da<-Math.PI) da+=2*Math.PI;
      if(Math.abs(da) > g.cone/2 + 0.3){ // approached from behind
        g.alive = false;
        for(let i=0;i<3;i++)
          pickups.push({x:g.x+rnd(-20,20), y:g.y+rnd(-20,20), r:6, v:1});
      }
    }
  }
}
function collectGems(){
  for(let i=pickups.length-1;i>=0;i--){
    const p = pickups[i];
    if(dist(player.x,player.y,p.x,p.y) < player.r + p.r){
      pickups.splice(i,1); totalGems += p.v;
    }
  }
}
function update(){
  if(state !== STATE.PLAY) return;
  moveToward(player, target.x, target.y, player.speed);
  avoidWalls(player);
  trail.push({x:player.x, y:player.y});
  if(trail.length > SHADOW_DELAY) trail.shift();
  const sp = trail[0];
  if(sp){ shadow.x = sp.x; shadow.y = sp.y; }
  for(const g of guards) updateGuard(g);
  tryKill();
  collectGems();
  if(player.hp <= 0){ player.hp = 0; lose(); return; }
  if(guards.every(g=>!g.alive)){ win(); return; }
}
function draw(){
  ctx.fillStyle = '#0b0e14';
  ctx.fillRect(0,0,W,H);
  ctx.fillStyle = '#1c2230';
  for(const r of walls) ctx.fillRect(r.x,r.y,r.w,r.h);
  for(const p of pickups){
    ctx.fillStyle = '#46e0c0';
    ctx.beginPath(); ctx.arc(p.x,p.y,p.r,0,7); ctx.fill();
  }
  for(const g of guards){
    if(g.alive){
      ctx.fillStyle = g.alert>0.5 ? 'rgba(255,80,80,0.18)' : 'rgba(255,230,120,0.12)';
      ctx.beginPath();
      ctx.moveTo(g.x,g.y);
      ctx.arc(g.x,g.y,g.vision, g.face-g.cone/2, g.face+g.cone/2);
      ctx.closePath(); ctx.fill();
      ctx.fillStyle = '#c0455a';
      ctx.beginPath(); ctx.arc(g.x,g.y,g.r,0,7); ctx.fill();
    } else {
      ctx.fillStyle = 'rgba(120,120,140,0.25)';
      ctx.beginPath(); ctx.arc(g.x,g.y,g.r,0,7); ctx.fill();
    }
  }
  ctx.fillStyle = 'rgba(120,170,255,0.5)';
  ctx.beginPath(); ctx.arc(shadow.x, shadow.y, player.r, 0, 7); ctx.fill();
  ctx.fillStyle = '#7cf';
  ctx.beginPath(); ctx.arc(player.x, player.y, player.r, 0, 7); ctx.fill();

  elLevel.textContent = 'Level ' + level;
  elGems.textContent = 'Gems ' + totalGems;
  let h = '';
  for(let i=0;i<player.maxHp;i++) h += (i < Math.ceil(player.hp) ? '♥' : '♡');
  elHp.textContent = 'HP ' + h;
}
function loop(){ update(); draw(); requestAnimationFrame(loop); }

function showOverlay(title, msg, btnText){
  ovTitle.textContent = title;
  ovMsg.textContent = msg;
  btn.textContent = btnText;
  overlay.style.display = 'flex';
}
function hideOverlay(){ overlay.style.display = 'none'; }
function startGame(){ level=1; totalGems=0; makeLevel(level); state=STATE.PLAY; hideOverlay(); }
function win(){ state=STATE.WIN; level++; showOverlay('Level Cleared!', 'Gems collected: ' + totalGems, 'Next Level'); }
function lose(){ state=STATE.LOSE; showOverlay('You Were Spotted', 'Reached Level ' + level + ' with ' + totalGems + ' gems.', 'Retry'); }

btn.addEventListener('click', ()=>{
  if(state===STATE.MENU) startGame();
  else if(state===STATE.WIN){ makeLevel(level); state=STATE.PLAY; hideOverlay(); }
  else if(state===STATE.LOSE){ makeLevel(level); state=STATE.PLAY; hideOverlay(); }
});

function setTarget(e){
  const rect = canvas.getBoundingClientRect();
  const cx = (e.touches ? e.touches[0].clientX : e.clientX) - rect.left;
  const cy = (e.touches ? e.touches[0].clientY : e.clientY) - rect.top;
  target.x = cx; target.y = cy;
}
canvas.addEventListener('mousedown', setTarget);
canvas.addEventListener('touchstart', e=>{ e.preventDefault(); setTarget(e); }, {passive:false});
canvas.addEventListener('mousemove', e=>{ if(e.buttons) setTarget(e); });

showOverlay('Hunter Assassin — Clone',
  'Tap to move. Stay in shadows, sneak behind guards and grab the gems. Avoid the flashlight cones!',
  'Start');
loop();
