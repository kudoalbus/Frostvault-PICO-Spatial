// Nonmusical sound effects: shaped noise, brittle fractures and a soft air rush.
// All samples are generated locally; no sound libraries or upstream recordings.
import {writeFileSync,mkdirSync} from 'node:fs'
const base=new URL('../app/src/main/res/raw/',import.meta.url)
mkdirSync(base,{recursive:true})
const rate=32000
let s=34833
const rnd=()=>((s=(Math.imul(1664525,s)+1013904223)>>>0)/2**32)
function sound(name,duration,events,air,hard){
 const n=Math.floor(rate*duration),v=new Float32Array(n)
 let low=0,high=0,body=0
 for(let i=0;i<n;i++){
   let r=rnd()*2-1,t=i/n
   low+=.035*(r-low);high+=.41*(r-high);body+=.008*(low-body)
   v[i]=air*(1.5*(low-body)+.24*high)*Math.sin(Math.PI*t)**1.25
 }
 for(let j=0;j<events;j++){
   let start=Math.round((.016+.82*rnd()**1.55)*n)
   let length=.003+.052*rnd()**2,alpha=.25+.46*rnd(),l=0,p=0
   const vol=(.11+.74*rnd()**2)*hard*(1-start/n)
   for(let i=0;i<length*rate*4 && i+start<n;i++){
    const r=rnd()*2-1
    p+=alpha*(r-p);l+=.15*(p-l)
    v[i+start]+=vol*((r-p)*.37+(p-l))*Math.exp(-i/(length*rate))
   }
 }
 // Short reflections with no pitch or fixed rhythmic repetition.
 for(let j=0;j<10;j++){
   const delay=Math.round((.012+rnd()*.17)*rate)
   for(let i=n-1;i>=delay;i--)v[i]+=v[i-delay]*.103
 }
 const b=Buffer.alloc(44+n*2)
 b.write("RIFF",0);b.writeUInt32LE(36+n*2,4);b.write('WAVEfmt ',8);b.writeUInt32LE(16,16)
 b.writeUInt16LE(1,20);b.writeUInt16LE(1,22);b.writeUInt32LE(rate,24);b.writeUInt32LE(rate*2,28)
 b.writeUInt16LE(2,32);b.writeUInt16LE(16,34);b.write('data',36);b.writeUInt32LE(n*2,40)
 for(let i=0;i<n;i++)b.writeInt16LE(30000*Math.tanh(v[i]*2.4)*Math.min(1,i/160,(n-i)/960),44+i*2)
 writeFileSync(new URL(name+'.wav',base),b)
}
sound('rime',.53,19,.12,.47)
sound('whoosh',.73,5,.65,.12)
sound('glaze',1.49,138,.31,.96)
sound('column',.56,19,.22,.7)
sound('bloom',1.81,70,.55,.67)
