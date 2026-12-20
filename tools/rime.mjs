// Procedural assets for PICO Spatial. Run with Node 18+; no external packages.
import {writeFileSync,mkdirSync} from 'node:fs'
import {deflateSync} from 'node:zlib'
import {fileURLToPath} from 'node:url'
const out=fileURLToPath(new URL('../app/src/main/assets/',import.meta.url))
const {cos,sin,PI,sqrt,abs,pow,min,max}=Math, TAU=PI*2
let seed=870136
function rand(){seed=(Math.imul(1664525,seed)+1013904223)>>>0;return seed/4294967296}
function chunk(id,data){
 const u=n=>{let b=Buffer.alloc(4);b.writeUInt32BE(n>>>0);return b}
 const b=Buffer.concat([Buffer.from(id),data]);let crc=-1
 for(const x of b){crc^=x;for(let n=0;n<8;n++)crc=(crc>>>1)^((crc&1)?0xedb88320:0)}
 return Buffer.concat([u(data.length),b,u(~crc)])
}
function png(w,h,sample){
 const data=Buffer.alloc((1+w*4)*h), header=Buffer.alloc(13)
 header.writeUInt32BE(w);header.writeUInt32BE(h,4);header[8]=8;header[9]=6
 for(let y=0,i=0;y<h;y++){i++;for(let x=0;x<w;x++){data.set(sample(x,y),i);i+=4}}
 return Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',header),chunk('IDAT',deflateSync(data)),chunk('IEND',Buffer.alloc(0))])
}

// Offline microstructure for the frost brush and arch. Distances in atlas pixels.
// Each sample accumulates optical depth, so fine ice is translucent even at overlaps.
const sat=x=>min(1,max(0,x)), smooth=t=>sat(t)**2*(3-2*sat(t))
const byte=x=>max(0,min(255,Math.round(x)))
function hash(x,y){
 let n=Math.imul(x,17351081)^Math.imul(y,22250077)
 n=Math.imul(n^(n>>>16),0x7feb352d);n=Math.imul(n^(n>>>15),0x846ca68b)
 return ((n^(n>>>16))>>>0)/4294967295
}
function noise(x,y){
 const a=Math.floor(x),b=Math.floor(y),u=smooth(x-a),v=smooth(y-b)
 return ((1-u)*hash(a,b)+u*hash(a+1,b))*(1-v)+((1-u)*hash(a,b+1)+u*hash(a+1,b+1))*v
}
function fb(x,y,n=6){
 let a=.51,r=0
 for(let i=0;i<n;i++){r+=a*noise(x,y);a*=.51;[x,y]=[1.67*x-1.17*y+11,1.17*x+1.67*y-28]}
 return r
}
let w,h,density,gleam
function field(W,H){
 w=W;h=H;density=new Float32Array(w*h);gleam=new Float32Array(w*h)
}
function dot(x,y,r,alpha,spark=0){
 const R=r+1,xx=max(0,Math.floor(x-R)),X=min(w-1,x+R),yy=max(0,Math.floor(y-R)),Y=min(h-1,y+R)
 const c=2.36/((r*r)+.39)
 for(let j=yy;j<=Y;j++)for(let i=xx;i<=X;i++){
  const k=j*w+i,fall=Math.exp(-c*((x-i)**2+(y-j)**2))
  density[k]+=alpha*fall;gleam[k]+=spark*fall
 }
}
// Each tile is an open sheaf of bent ice needles, all from a narrow root.
// Lane endpoints are also exported as 3-D sparkle anchors for the renderer.
const samples=[]
function tuft(cx,cy,size,angle,flip,variant,tips=null){
 const rot=(x,y)=>[cx+size*(x*cos(angle)+y*sin(angle)),cy+size*(x*sin(angle)-y*cos(angle))]
 const lanes=variant%2===0?39:33,stroke=max(.38,size/480)
 const group=rand()*3.66
 const anchors=[]
 for(let j=0;j<lanes;j++){
  const u=(j+.26*rand())/lanes, skew=sin(16*u+group)
  const rake=(u-.46)*(.56+.058*variant)
  const spread=rake+.009*(rand()-.5)
  const bend=.066+.115*cos(variant*1.57+group)+.041*skew
  const end=.89-.14*u+.062*skew+.053*rand()-.19*pow(u,4)
  const len=min(.956,end)
  const line=(t)=>{
    const x=(spread*(.18+.82*t)+bend*sin(3.9*t)+.028*sin(8.3*t+u*3.7))*t
    return rot(flip*x,t*(1-.12*spread*spread))
  }
  const speed=.46+.72*rand(),weight=(.63+.51*rand())*stroke
  const n=Math.ceil(size*len*1.32)
  for(let i=0;i<=n;i++){
   const f=i/n,t=f*len,[x,y]=line(t)
   const light=speed*(.28+.72*smooth(t*5))*(1-.72*pow(f,4))*(.54+.65*rand())
   dot(x,y,.32+weight*(1.04-.53*f),.66*light)
   if(i%4===0)dot(x,y,3.46*weight,.057*light)
   if(rand()<.033)dot(x+rand()*4-2,y+rand()*4-2,.48+rand(),.13,.58)
  }
  // A plume carries short asymmetric barbules which branch once more at their tips.
  const K=Math.round(8+22*stroke)
  for(let i=0;i<K;i++){
   const f=.09+.90*(i+.59*rand())/K,t=f*len
   const [x,y]=line(t),[p,q]=line(t+.013)
   const side=flip*(j%3===0||u<.39?-1:1)
   const theta=Math.atan2(q-y,p-x),sweep=side*(.46+.51*rand())
   const reach=size*(.027+.053*rand())*(.37+.72*f)
   const m=Math.ceil(reach*1.4)
   for(let k=0;k<=m;k++){
    const z=k/m,phi=theta+sweep*(1.0-.48*z),r=reach*z
    const a=x+cos(phi)*r,b=y+sin(phi)*r
    dot(a,b,.33+.54*stroke*(1-z),(.19+.45*rand())*(1-z*.67)*speed)
    if(k%6===1&&k<m-3){
     for(let s=0;s<reach*.265;s+=.79)dot(a+s*cos(phi+.48*side),b+s*sin(phi+.48*side),.49,.31)
    }
   }
  }
  const [x,y]=line(len)
  if(tips){
   anchors.push([(x-(cx-192))/384,1-y/512])
   for(let i=0;i<18;i++){
    const r=rand()**1.9*21,az=TAU*rand()
    dot(x+r*cos(az),y+r*sin(az),.37+rand()*.81,.16,.22+.81*rand())
   }
  }
 }
 if(tips)for(let i=0;i<16;i++)tips.push(...anchors[Math.floor((i+.5)*lanes/16)])
}
field(1536,512)
for(let i=0;i<4;i++)tuft(384*i+192,502,488,0,i===1?-1:1,i,samples)
const points=Buffer.alloc(samples.length*4)
samples.forEach((x,i)=>points.writeFloatBE(sat(x),i*4))
writeFileSync(out+'rime-points.bin',points)
writeFileSync(out+'plumage.png',png(w,h,(x,y)=>{
 const i=y*w+x,f=hash(x,y),g=gleam[i],v=1-y/h
 const a=1-Math.exp(-density[i]*(.54+.69*f)-g)
 const lum=24*noise(x*.046,y*.048)+39*f+67*a+32*g+24*v
 const alpha=220*pow(a,.76)*(.38+.62*smooth(v*3.6))*smooth(min(x%384,383-x%384,y,h-1-y)/12)
 return [byte(68+lum),byte(124+lum*.91),byte(211+lum*.65),byte(alpha)]
}))
// The same pointed profile is used by the doorway mesh in LookingGlass.kt.
field(1024,1408)
const R=t=>.923+.046*cos(t*PI*3)-.877*pow(sat((t-.39)/.61),2.12)
const side=(s,t,inset=0)=>[w*.5+s*(R(t)*w*.5-inset),h*(1-t)]
for(let i=0;i<46;i++){
 const s=i%2?-1:1,t=.015+rand()*.966
 const [x,y]=side(s,t,5+rand()*13)
 const a=Math.atan2(t>.73?.88:(rand()-.53)*3,-s)
 const L=(46+pow(rand(),2)*153)*(t>.88?.57:1)
 tuft(x,y,L,a+PI*.5,s,i%4)
}
for(let i=0;i<18;i++)tuft(w*rand(),h-4,38+149*rand(),(rand()-.5)*1.9,i%2?-1:1,i%4)
// Tiny hairline splinters, catching the edge light in irregular interrupted forks.
function splinter(x,y,a,l,n){
 let drift=0
 for(let i=0;i<l;i++){
  if(rand()<.14)drift=.5*(rand()-.5)
  const b=a+drift+.26*(rand()-.5)
  dot(x,y,.64,.59,.22)
  x+=cos(b);y+=sin(b)
  if(n>0&&rand()<.018)splinter(x,y,a+(rand()<.5?-1:1)*(.36+.64*rand()),l*.43,n-1)
 }
}
for(let i=0;i<27;i++){
 const s=i%2?-1:1,t=rand()
 const [x,y]=side(s,t,8)
 splinter(x,y,Math.atan2(.55*sin(i*2.76),-s),70+rand()*106,2)
}
for(let i=0;i<16400;i++){
 const s=rand()>.5?-1:1,t=rand(),d=pow(rand(),2.4)*165
 let [x,y]=side(s,t,d)
 if(i%4===0){x=rand()*w;y=h-d}
 const r=.33+rand()**4*2.57
 dot(x,y,r,.72,rand()*1.4)
 if(i%117===0){
   for(let k=-12;k<=12;k++){
     const q=.54*(1-abs(k)/12)**3
     dot(x+k,y,.87,q,q);dot(x,y+k,1,q,q)
   }
   dot(x,y,13,.44,.66)
 }
}
// Only the frozen perimeter is on this sheet. Its UVs stay fixed to the frame.
writeFileSync(out+'window-rime.png',png(w,h,(x,y)=>{
 const t=1-y/h,X=abs(x-w*.5)/(w*.5)
 const slope=(R(t+.0005)-R(t-.0005))*w*.5/(.001*h)
 const d=min((R(t)-X)*w*.5/sqrt(1+slope*slope),h-1-y)
 if(d< -11||d>250)return [0,0,0,0]
 const k=fb(x*.005+7,y*.005),p=fb(x*.017+2*k,y*.017+k,5)
 const d0=max(0,d-34*(p-.46))
 const b=Math.exp(-pow(d0/(24+135*k*k+35*p),1.52))
 const depth=density[y*w+x],spark=gleam[y*w+x]
 const a=1-Math.exp(-depth*1.38-spark)
 const snow=1-(1-a)*(1-b*sat(.59+1.9*(p-.29)))
 const al=snow*smooth((d+11)/14)
 const shine=83*snow+27*b*hash(x,y)+24*a+41*spark+26*p
 return [byte(92+shine*1.16),byte(144+shine*.95),byte(188+shine*.72),byte(250*al)]
}))
// Two independent drifting banks. Transparent leading edges dissolve the centre
// along a turbulent boundary, leaving dense diffuse fog elsewhere.
writeFileSync(out+'whiteout.png',png(1024,1024,(x,y)=>{
 const half=x>>9,u=(x%512)/511,v=y/1023
 const m=fb(4*u+half*15,6*v+.52,6)
 const wisp=fb(7*u+2*m+half*55,13*v+1.36*m,6)
 const detail=fb(22*u+3*wisp,43*v-2.25*m,4)
 const leading=smooth((u-.033+.16*(wisp-.51)+.077*(m-.52))/.275)
 const seam=smooth(abs(u-.367)/.166)
 const light=(74*m+79*wisp+28*detail+4*hash(x,y))*seam+(25+126*fb(4*u,6*v,5))*(1-seam)
 const opacity=leading*smooth((u-.014)/.056)*(.907+(.069*(m-.5)+.085*(wisp-.5))*seam)
 return [byte(25+light),byte(67+light*.91),byte(119+light*.75),byte(255*opacity)]
}))

// Winter air. Reuse one 4x2 RGBA atlas in both worlds. Complete a single
// 60-degree sector with its crystal barbs and repeat it at six azimuths.
seed=746412
const cell=384
field(cell*4,cell*2)
function line(x0,y0,x1,y1,r,k){
 const n=Math.max(2,Math.ceil(Math.hypot(x1-x0,y1-y0)*1.6))
 for(let i=0;i<=n;i++){
   const t=i/n,x=x0+(x1-x0)*t,y=y0+(y1-y0)*t
   dot(x,y,r*(1-.39*t),k)
   if(i%5===0)dot(x,y,r*3.2,k*.127)
 }
}
function dendrite(x,y,a,l,r,depth,style){
 const ex=x+l*cos(a),ey=y+l*sin(a)
 line(x,y,ex,ey,r,.99)
 if(depth>0){
   const count=depth===3?[5,6,4,7,5,6,5,5][style]:depth===2?4:2
   for(let j=1;j<=count;j++){
     const u=j/(count+1.57),v=abs(sin(style*3.778+j*2.189))
     const span=(.56+.41*v)*min(.86*(1-u),(.27+.22*sin(PI*u)))
     const d=span*l*(depth===3?[.58,.82,.93,.55,.69,.88,.74,.6][style]:.57)*(.39+.61*smooth((u-.04)*3))
     for(const sign of [-1,1]){
       const b=a+sign*(PI/3-.023*style)
       const xx=x+cos(a)*l*u, yy=y+sin(a)*l*u
       if(d>1.9)dendrite(xx,yy,b,d,r*.59,depth-1,style)
       if(depth===3 && j%2===style%2){
         tuft(xx,yy,d*1.21,b+PI/2,sign,style%4)
       }
     }
   }
 }
 if(depth>=2){
   for(let j=0;j<16;j++){
    const t=j/16
    dot(ex+(rand()-.5)*8,ey+(rand()-.5)*8,.6+rand(),.32,.5)
    dot(ex,ey,5,.022,.05)
   }
 }
}
for(let style=0;style<8;style++){
 const x=(.5+style%4)*cell,y=(.5+Math.floor(style/4))*cell
 for(let i=0;i<6;i++){
   seed=76281+style*3567
   const a=PI*i/3-PI/2
   const length=167+6*sin(style*1.37)
   dendrite(x,y,a,length,2.5+style%3*.46,3,style)
   const b=a+PI/6
   if(style%3!==1)dendrite(x,y,b,length*(.26+.21*(style%2)),1.6,2,style)
   for(const radius of (style%2===0?[19,35,39]:[24,30,54,57])){
     line(x+radius*cos(a),y+radius*sin(a),x+radius*cos(a+PI/3),y+radius*sin(a+PI/3),1.47,.8)
   }
   if(style%3===1||style===7)tuft(x+53*cos(a),y+53*sin(a),107,a+PI/2,1,style%4)
 }
 dot(x,y,12,1,.48)
}
function icePixel(x,y){
 const n=y*w+x,p=density[n],g=gleam[n]
 const f=1-Math.exp(-1.62*p-g)
 const edge=smooth(min(x%cell,cell-1-x%cell,y%cell,cell-1-y%cell)/9)
 const k=hash(x,y)*19+62*f+37*g
 return [byte(148+k),byte(202+.68*k),byte(243+.38*k),byte(251*pow(f,.64)*edge)]
}
writeFileSync(out+'sixfold.png',png(w,h,icePixel))
if(process.argv.includes('--flakes')){
 const folder=fileURLToPath(new URL('../build/flake-png/',import.meta.url))
 mkdirSync(folder,{recursive:true})
 for(let i=0;i<8;i++){
   const u=(i%4)*cell,v=Math.floor(i/4)*cell
   writeFileSync(folder+'crystal-0'+(i+1)+'.png',png(cell,cell,(x,y)=>icePixel(x+u,y+v)))
 }
}
// A clear oval stays in the line of sight. All expensive needles and small
// sugar crystals are rasterised here, never rebuilt while the viewer slides.
field(1536,1536)
seed=912031
for(let j=0;j<85;j++){
 const a=(j+rand()*.83)/85*TAU,x=cos(a),y=sin(a)
 const root=(.98+rand()*.083)/(abs(x)**3.25+abs(y)**3.25)**(1/3.25)
 const h=(191+167*rand()+120*sin(4*a+1.22)**2)*(.81+.19*abs(cos(a*2.0)))
 const dir=a-PI*.5+.43*sin(5*a+2)+.25*(rand()-.5)
 const px=w*.5*(1+x*root),py=768*(1+y*root)
 for(const k of [-1,0,1])tuft(px,py,h*(1-.25*abs(k)),dir+.38*k,k===1?1:-1,j%4)
}

for(let j=0;j<12200;j++){
 const a=rand()*TAU,r=(.56+sqrt(rand())*.44)/(abs(cos(a))**3.25+abs(sin(a))**3.25)**(1/3.25)
 const x=768*(1+r*cos(a)),y=768*(1+r*sin(a))
 dot(x,y,.39+rand()**3*2.34,.53,rand())
 if(j%122===0){
   for(let k=-12;k<=12;k++){
     const q=.48*(1-abs(k)/12)**3
     dot(x+k,y,.79,q,q);dot(x,y+k,1,q,q)
   }
   dot(x,y,10,.15,.55)
 }
}
writeFileSync(out+'wind-frost.png',png(w,h,(x,y)=>{
 const u=x/768-1,v=y/768-1,r=(abs(u)**3.25+abs(v)**3.25)**(1/3.25)
 if(r<.453)return [0,0,0,0]
 const i=y*w+x,m=fb(4.4*u+14,6.2*v,5),p=fb(24*u+6*m,21*v,4)
 const g=gleam[i],d=1-Math.exp(-density[i]*1.25-g)
 const a=smooth((r-.456)/.204)
 const air=smooth((r-.593+.19*(m-.5))/.375)
 const k=44*m+27*p+79*d+25*g
 return [byte(80+k),byte(139+.88*k),byte(203+.45*k),byte(255*a*(1-(1-.87*d)*(1-air*(.33+.38*p))))]
}))
