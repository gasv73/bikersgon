/* Pure helpers for north-up playback; recorded gaps never contribute to counters. */
const BGPlayback=(()=>{
 const mix=(a,b,f)=>a+(b-a)*f;const mercCache=new WeakMap();
 function build(p){const km=new Float64Array(p.length),seconds=new Float64Array(p.length),motion=new Float64Array(p.length);let timed=false;
  for(let i=1;i<p.length;i++){let a=p[i-1],b=p[i],linked=!b.gap&&a.seg===b.seg,dist=linked&&Number.isFinite(b.d)?Math.max(0,b.d):0,dt=linked&&Number.isFinite(b.dt)&&b.dt>0?b.dt:0;km[i]=km[i-1]+dist/1000;seconds[i]=seconds[i-1]+dt;motion[i]=motion[i-1]+(a.pause&&b.pause?0:dist);if(dt>0)timed=true;}
  if(!motion[motion.length-1])for(let i=1;i<p.length;i++)motion[i]=i;
  return {km,seconds,motion,timed,total:motion[motion.length-1]};
 }
 function locate(timeline,d){let a=timeline.motion,n=a.length-1;if(d<=0)return 0;if(d>=a[n])return n;let l=0,r=n;while(l+1<r){let m=(l+r)>>1;if(a[m]<=d)l=m;else r=m;}return l+(d-a[l])/(a[r]-a[l]);}
 function sample(p,pos){let i=Math.max(0,Math.min(p.length-1,Math.floor(pos))),a=p[i],b=p[i+1];if(!b||b.gap||a.seg!==b.seg)return a;let f=pos-i;return {lat:mix(a.lat,b.lat,f),lon:mix(a.lon,b.lon,f)};}
 function counter(t,pos){let i=Math.min(t.km.length-1,Math.max(0,Math.floor(pos))),j=Math.min(i+1,t.km.length-1),f=pos-i;let km=mix(t.km[i],t.km[j],f),mins=Math.floor(mix(t.seconds[i],t.seconds[j],f)/60+1e-8);return {km:Math.floor(km+1e-8),time:t.timed?Math.floor(mins/60)+'h '+String(mins%60).padStart(2,'0')+'m':'—'};}
 function merc(p){let cached=mercCache.get(p);if(cached)return cached;let a=Math.max(-85.05,Math.min(85.05,p.lat))*Math.PI/180;let v=[(p.lon+180)/360,(1-Math.log(Math.tan(a)+1/Math.cos(a))/Math.PI)/2];mercCache.set(p,v);return v;}
 function fit(p,w,h){let lo=[Infinity,Infinity],hi=[-Infinity,-Infinity];for(let q of p){let a=merc(q);for(let i=0;i<2;i++){lo[i]=Math.min(lo[i],a[i]);hi[i]=Math.max(hi[i],a[i]);}}return {center:lo.map((x,i)=>(x+hi[i])/2),zoom:Math.max(2,Math.min(18,Math.log2(Math.min((w-110)/Math.max(1e-10,hi[0]-lo[0]),(h-180)/Math.max(1e-10,hi[1]-lo[1]))/256)))};}
 function project(q,center,zoom,w,h){let a=merc(q),s=256*2**zoom;return [w/2+(a[0]-center[0])*s,h/2+(a[1]-center[1])*s];}
 function angle(p,pos,fallback){let i=Math.max(0,Math.min(p.length-1,Math.floor(pos))),a=p[i],b=null;for(let j=i+1;j<Math.min(p.length,i+40);j++){if(p[j].gap)break;if(Math.hypot(p[j].lat-a.lat,p[j].lon-a.lon)>0.00001){b=p[j];break;}}if(!b){for(let j=i-1;j>=Math.max(0,i-40);j--){if(p[j+1].gap)break;if(Math.hypot(p[j].lat-a.lat,p[j].lon-a.lon)>0.00001){b=a;a=p[j];break;}}}return b?Math.atan2((b.lon-a.lon)*Math.cos((a.lat+b.lat)*Math.PI/360),b.lat-a.lat):fallback;}
 function eventsUntil(events,index,pos,clock,labels){let next=index;while(next<events.length&&events[next].idx<=pos){let e=events[next++];labels.push({e,until:clock+(e.type==='pause'?2000:3000)});}return next;}
 return {mix,build,locate,sample,counter,merc,fit,project,angle,eventsUntil};
})();
if(typeof module!=='undefined')module.exports=BGPlayback;
