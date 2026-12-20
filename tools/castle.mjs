// Procedural assets for PICO Spatial. Run with Node 18+; no external packages.
import {writeFileSync} from 'node:fs'
import {deflateSync} from 'node:zlib'
import {fileURLToPath} from 'node:url'
const out=fileURLToPath(new URL('../app/src/main/assets/',import.meta.url))
const {cos,sin,PI,sqrt,abs,pow,min,max}=Math, TAU=PI*2
let seed=870136
function rand(){seed=(Math.imul(1664525,seed)+1013904223)>>>0;return seed/4294967296}
const pick=a=>a[Math.floor(rand()*a.length)], range=(a,b)=>a+(b-a)*rand()
const V=(x,y,z)=>[x,y,z], add=(a,b)=>[a[0]+b[0],a[1]+b[1],a[2]+b[2]], mul=(a,s)=>[a[0]*s,a[1]*s,a[2]*s], sub=(a,b)=>add(a,mul(b,-1)), along=(p,a,s)=>add(p,mul(a,s)),mix=(p,q,t)=>along(p,sub(q,p),t)
const cross=([x,y,z],[u,v,w])=>[y*w-z*v,z*u-x*w,x*v-y*u],unit=a=>mul(a,1/(Math.hypot(...a)||1))
const up=[0,1,0], side=[1,0,0], near=[0,0,1], O=[0,0,0],rad=a=>[sin(a),0,cos(a)], ring=(a,r,h)=>[sin(a)*r,h,cos(a)*r]
const hex=s=>[0,2,4].map(i=>parseInt(s.slice(i,i+2),16))
const tone=(c,k)=>hex(c).map(n=>Math.min(255,Math.round(n*k))).map(x=>x.toString(16).padStart(2,'0')).join('')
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
const colors=[],lookup=new Map()
function uv(c){
 if(!lookup.has(c)){let i=colors.length;colors.push([...hex(c),255]);lookup.set(c,[(i%32+.5)/32,(Math.floor(i/32)+.5)/32])}
 return lookup.get(c)
}
const objects=new Map()
let m
function obj(name,mode=0){
 if(!objects.has(name))objects.set(name,{name,mode,p:[],n:[],t:[],i:[]})
 m=objects.get(name)
}
function vert(p,n,c){m.p.push(...p);m.n.push(...n);m.t.push(...(typeof c==='string'?uv(c):c));return m.p.length/3-1}
// Use one swatch per face. Interpolating UVs between independent swatches causes colour bleeding.
function tri(a,b,c,k,l=k,h=k){
 let n=unit(cross(sub(b,a),sub(c,a)))
 let paint=[k,l,h][(m.i.length/3)%3]
 let i=vert(a,n,paint);vert(b,n,paint);vert(c,n,paint);m.i.push(i,i+1,i+2)
}
function quad(a,b,c,d,k,l=k,h=k,j=k){
 if(typeof k==='string' && (k!==l||k!==h||k!==j)){tri(a,b,c,k,l,h);tri(a,c,d,k,h,j);return}
 let n=unit(cross(sub(b,a),sub(d,a))),i=vert(a,n,k);vert(b,n,l);vert(c,n,h);vert(d,n,j);m.i.push(i,i+1,i+2,i,i+2,i+3)
}
function sphere(p,r,col,w=10,h=7){
 if(typeof r==='number')r=[r,r,r]
 let start=m.p.length/3
 for(let j=0;j<=h;j++){
  const b=(j/h-.5)*PI
  for(let k=0;k<w;k++){
   const n=ring(k/w*TAU,cos(b),sin(b)),i=vert(add(p,n.map((v,k)=>v*r[k])),n,col)
   if(j>0){const a=i-w,b=start+(j-1)*w+(k+1)%w;if(j>1)m.i.push(a,b,i);if(j<h)m.i.push(i,b,b+w)}
  }
 }
}
function tube(points,rs,c,w=6){
 const mr=typeof rs==='number'?rs:Math.max(...rs)
 if(mr<.014 && typeof c==='string'){
  let normal=near
  if(points.every(pt=>abs(pt[1]-points[0][1])<.0001))normal=up
  let prev
  for(let i=0;i<points.length;i++){
   const p=points[i],d=unit(sub(points[min(i+1,points.length-1)],points[max(i-1,0)]))
   let off=unit(cross(d,normal))
   if(Math.hypot(...off)<.001)off=side
   const r=typeof rs==='number'?rs:rs[i]
   const edge=[along(p,off,r),along(p,off,-r)]
   if(prev)quad(prev[0],edge[0],edge[1],prev[1],c)
   prev=edge
  }
  return
 }
 w=min(w,5)
 let last, prev
 for(let j=0;j<points.length;j++){
  let p=points[j],axis=unit(sub(points[min(j+1,points.length-1)],points[max(0,j-1)]))
  let x=unit(cross(prev||(abs(axis[1])>.95?near:up),axis)),y=unit(cross(axis,x));prev=y
  const idx=m.p.length/3,r=typeof rs==='number'?rs:rs[j]
  for(let k=0;k<w;k++){
   const a=k*TAU/w,n=add(mul(x,cos(a)),mul(y,sin(a)))
   vert(along(p,n,r),n,typeof c==='string'?c:c[j])
   if(j){let t=(k+1)%w; m.i.push(last+k,last+t,idx+k,idx+k,last+t,idx+t)}
  }
  last=idx
 }
}

function exportGLB(file){
 if(colors.length>1024)throw Error('palette overflow')
 let json={asset:{version:'2.0',generator:'Frostvault / winter atelier'},scene:0,scenes:[{nodes:[]}],nodes:[],meshes:[],accessors:[],bufferViews:[],buffers:[],materials:[],images:[],textures:[],samplers:[{magFilter:9728,minFilter:9728,wrapS:33071,wrapT:33071},{magFilter:9729,minFilter:9729,wrapS:33071,wrapT:33071}]}
 let chunks=[],bytes=0
 function put(data){
  const b=Buffer.from(data.buffer,data.byteOffset,data.byteLength),i=json.bufferViews.push({buffer:0,byteOffset:bytes,byteLength:b.length})-1
  let padding=(4-b.length%4)%4;chunks.push(b,Buffer.alloc(padding));bytes+=b.length+padding;return i
 }
 function acc(data,n,type,bounds=false){
  const a={bufferView:put(data),componentType:type,count:data.length/n,type:n===1?'SCALAR':'VEC'+n}
  if(bounds){a.min=[1e5,1e5,1e5];a.max=[-1e5,-1e5,-1e5];for(let i=0;i<data.length;i++){const k=i%3;if(!Number.isFinite(data[i]))throw Error('NaN');a.min[k]=min(data[i],a.min[k]);a.max[k]=max(data[i],a.max[k])}}
  return json.accessors.push(a)-1
 }
 function tex(b){const id=json.images.push({bufferView:put(b),mimeType:'image/png'})-1;json.textures.push({source:id,sampler:id})}

 const dynamic=[{id:0,name:'Inlay',im:png(256,256,(x,y)=>colors[(y>>3)*32+(x>>3)]||[255,255,255,255]),lit:false},...materials]
 json.extensionsUsed=['KHR_materials_unlit']
 for(const [idx,material] of dynamic.entries()){
  const {name,im,lit=false,alpha=1,mask=false,strength=.75,rough=.3,metal=.07,repeat=false}=material
  if(idx>=json.samplers.length)json.samplers.push({magFilter:9729,minFilter:9729,wrapS:33071,wrapT:33071})
  if(repeat){json.samplers[idx].wrapS=10497;json.samplers[idx].wrapT=10497}
  tex(im)
  const mix=lit?.6:1
  const mat={name,doubleSided:true,alphaMode:mask?'MASK':alpha<1?'BLEND':'OPAQUE',pbrMetallicRoughness:{baseColorTexture:{index:idx},baseColorFactor:[mix,mix,mix,alpha],metallicFactor:metal,roughnessFactor:rough}}
  if(mask)mat.alphaCutoff=.4
  if(lit){mat.emissiveTexture={index:idx};mat.emissiveFactor=[strength,strength,strength]}
  else mat.extensions={KHR_materials_unlit:{}}
  json.materials.push(mat)
 }
 let count=0
 const groups=new Map()
 for(let {name,mode,p,n,t,i} of objects.values()){
  if(!i.length)continue
  let short=p.length/3<65535,primitive={attributes:{POSITION:acc(Float32Array.from(p),3,5126,true),NORMAL:acc(Float32Array.from(n),3,5126),TEXCOORD_0:acc(Float32Array.from(t),2,5126)},indices:acc(short?Uint16Array.from(i):Uint32Array.from(i),1,short?5123:5125),material:mode}
  count+=i.length/3
  const label=name.split('#')[0]
  if(!groups.has(label)){
    const primitives=[]
    groups.set(label,primitives)
    json.scenes[0].nodes.push(json.nodes.push({name:label,mesh:json.meshes.push({name:label,primitives})-1})-1)
  }
  groups.get(label).push(primitive)
 }
 json.buffers.push({byteLength:bytes})
 let b=Buffer.from(JSON.stringify(json));b=Buffer.concat([b,Buffer.alloc((4-b.length%4)%4,32)])
 let header=Buffer.alloc(20),tail=Buffer.alloc(8);header.write('glTF');header.writeUInt32LE(2,4);header.writeUInt32LE(28+b.length+bytes,8);header.writeUInt32LE(b.length,12);header.write('JSON',16);tail.writeUInt32LE(bytes);tail.write('BIN',4)
 writeFileSync(out+file+'.glb',Buffer.concat([header,b,tail,...chunks]))
 console.log(file,objects.size,'objects',count,'triangles',bytes,'bytes')
 objects.clear()
}


// Frostvault. Dimensions in metres. Each course of the vault is cut on a horizontal plane.
const ice='c7faff', moon='f2ffff', mint='65f4ef', lilac='cab5ff', gilt='ffeda9'
const prism=['225eb5','83bfff','a3f6fe','327fc7','60dce4','376ac2','4754a5','997cde','5b9bff','bceeff']
const pearl=['4ec9e5','baf7ff','ffffff','6babee','8bd1ff','8c92ff']
const dark=['2056a0','2e3c90','3277ad','2e8ba8','448ce6','304f9e']
const seq=(n,fn)=>Array.from({length:n+1},(_,i)=>fn(i/n,i))
const xy=(a,r,z=0)=>[r*sin(a),r*cos(a),z]
const lerpColor=(a,b,t)=>hex(a).map((x,i)=>Math.floor(x+(hex(b)[i]-x)*t).toString(16).padStart(2,'0')).join('')
function glint(p,r,c=moon){
 for(let j=0;j<2;j++){
  const a=j*PI/2
  let u=xy(a,r*(j?.72:1)),v=xy(a+PI/2,r*.115)
  quad(add(p,u),add(p,v),sub(p,u),sub(p,v),c)
 }
}
function haze(p,r,b=0,h=r){
 const v=rad(b+PI/2)
 const at=(x,y)=>along(along(p,v,x*r),up,h*y)
 quad(at(-1,-1),at(1,-1),at(1,1),at(-1,1),[0,0],[1,0],[1,1],[0,1])
}
function drop(p,q,r,pal=prism,bias=.48,spokes=6){
 if(r<.021){
  const a=unit(sub(q,p)),b=unit(cross(a,abs(a[1])<.18?up:near))
  const m=mix(p,q,bias),v=along(m,b,r),u=along(m,b,-r)
  rand();const col=pick(pal)
  tri(p,v,q,col);tri(p,q,u,ice)
  return
 }
 const w=unit(sub(q,p)), u=unit(cross(w,Math.abs(w[2])>.94?up:near)),v=unit(cross(w,u))
 const offset=rand()*.63,mid=mix(p,q,bias)
 const edge=i=>along(along(mid,u,r*cos(offset+i*TAU/spokes)),v,r*sin(offset+i*TAU/spokes))
 const base=Math.floor(rand()*pal.length)
 for(let i=0;i<spokes;i++){
  const l=edge(i),b=edge(i+1)
  tri(p,b,l,pal[(base+i)%pal.length])
  tri(q,l,b,i===0?ice:pal[(base+i+2)%pal.length])
 }
}
function shard(p,q,r,pal=prism){
 const w=unit(sub(q,p)), u=unit(cross(w,Math.abs(w[2])>.94?up:near)),v=unit(cross(w,u))
 if(r<.055){
   const k=pick(pal)
   for(let i=0;i<4;i++){
    const at=(j,t)=>along(along(mix(p,q,t),u,r*sin(j*PI/2)),v,r*cos(j*PI/2))
    quad(at(i,0),at(i+1,0),at(i+1,.66),at(i,.66),i%2?k:pal[(i+2)%pal.length])
    tri(at(i,.66),at(i+1,.66),q,pearl[i])
   }
   return
 }
 const length=Math.hypot(...sub(q,p)),offset=range(-.3,.3),A=range(.67,.88)
 const face=(i,a,t)=>along(along(mix(p,q,t),u,r*a*cos(offset+i*PI/3)),v,r*a*sin(offset+i*PI/3))
 const base=Math.floor(rand()*pal.length)
 const top=Array.from({length:6},(_,i)=>face(i,.8+rand()*.18,A+range(-.07,.04)))
 for(let i=0;i<6;i++){
  let b=(i+1)%6,l=face(i,.77,0),k=face(b,.77,0),x=top[i],y=top[b]
  let c=pal[(base+i)%pal.length]
  const m1=mix(l,x,.41),m2=mix(k,y,.68)
  quad(l,k,m2,m1,tone(c,.67))
  tri(m1,m2,y,c);tri(m1,y,x,pal[(base+i+2)%pal.length])
  tri(x,y,q,pick(pearl));tri(p,k,l,pal[0])
  if(i%2===0 && r>.021)tube([l,x,q],[r*.018,r*.03,.0003],pick([mint,moon,ice]),3)
  if(r>.032 && i%2===0){
   let f=mix(l,x,.63)
   tri(f,mix(f,m2,.4),mix(f,x,.64),ice)
   sphere(mix(x,y,.18),min(.004,r*.052),moon,4,2)
  }
 }
}
function cord(path,r,c,steps=24,w=4){tube(seq(steps,path),r,c,w)}
function gem(p,r,pal=pearl){drop(along(p,up,-r),along(p,up,r),r*.60,pal)}
function circle(p,u,v,r,c,s=.004,n=48){
 cord(t=>along(along(p,u,r*cos(TAU*t)),v,r*sin(TAU*t)),s,c,n,4)
}
function fan(p,d,s,r,k=6,palette=pearl){
 const at=(x,y)=>along(along(p,d,x*r),s,y*r)
 tube([p,at(.57,0),at(1,0)],[.012*r,.009*r,.0009],ice,4)
 for(let j=0;j<k;j++){
  const a=.08+.76*j/k,w=.07+.21*pow(1-a,.6)
  for(const sign of [-1,1]){
   const end=at(a+w*.82,w*sign)
   drop(at(a,0),end,r*.024,palette,.52,4)
   if(j%2===0)drop(at(a+.075,.093*sign),at(a+.115,.184*sign),r*.013,palette,.43,4)
  }
 }
}
function lace(p,r,count=8){
 for(let j=0;j<count;j++){
  let a=TAU*j/count
  const u=xy(a,1),v=xy(a+PI/2,1)
  const point=(x,y,z=0)=>along(along(along(p,u,x*r),v,y*r),near,r*z)
  drop(point(.17,0),point(.92,0),.062*r,pearl,.61)
  for(let s of [-1,1]){
   cord(t=>point(.09+.91*t,s*(.07+.174*sin(PI*t))*sin(PI*t),.04*sin(TAU*t)),.009*r,ice,16,4)
   for(let k=1;k<=3;k++)drop(point(.42+.10*k,0),point(.58+.115*k,s*(.23-.035*k)),r*.019,pearl,.6,4)
   cord(t=>point(.28+.285*cos(t*PI),s*.25*sin(t*PI),-.04),.009*r,mint,10,3)
  }
  gem(point(.38,0,.05),.09*r)
  glint(point(.97,0,.02),.055*r)
 }
 circle(p,side,up,.22*r,moon,.010*r)
 drop(along(p,up,-.22*r),along(p,up,.22*r),.15*r,prism)
}



const materials=[]
function material(name,im,props={}){return materials.push({name,im,...props})}
const sat=x=>max(0,min(1,x)),clamp=x=>max(0,min(255,Math.round(x))),rgba=(...args)=>args.map(clamp)
const smooth=x=>sat(x)**2*(3-2*sat(x)),curve=(v,a,b)=>smooth((v-a)/(b-a))
function hash2(x,y){
 let n=Math.imul(x,12921589)^Math.imul(y,504584113)
 n=Math.imul(n^(n>>>16),0x45d9f3b);n=Math.imul(n^(n>>>16),0x45d9f3b)
 return ((n^(n>>>16))>>>0)/4294967295
}
function noise(x,y){
 const a=Math.floor(x),b=Math.floor(y)
 const dx=smooth(x-a),dy=smooth(y-b)
 return (hash2(a,b)*(1-dx)+hash2(a+1,b)*dx)*(1-dy)+(hash2(a,b+1)*(1-dx)+hash2(a+1,b+1)*dx)*dy
}
function fb(x,y,n=5){
 let h=0,w=.5
 for(let j=0;j<n;j++){h+=w*noise(x,y);let s=x*1.86+y*.83;x=s+31;y=2.29*y-.415*s+73;w*=.51}
 return h
}
const wind=(a,r,h)=>[sin(a)*r,h,-cos(a)*r]
function surface(a,b,c,d,u=0,v=1,U=1,V=0){quad(a,b,c,d,[u,v],[U,v],[U,V],[u,V])}
function facet(a,b,c,A=[0,1],B=[1,1],C=[.5,0]){
 const n=unit(cross(sub(b,a),sub(c,a)))
 m.i.push(vert(a,n,A),vert(b,n,B),vert(c,n,C))
}
function regular(nx,ny,at){
 let s=m.p.length/3
 for(let j=0;j<=ny;j++)for(let i=0;i<=nx;i++){
  const [p,uv]=at(i/nx,j/ny,i,j)
  const k=vert(p,up,uv)
  if(j&&i)m.i.push(k-nx-2,k-nx-1,k-1,k-1,k-nx-1,k)
 }
}

// Rough limestone walls with varied block joints, shallow bedding lines,
// rain-darkened seams and fine mineral inclusions. Frost is confined to trim.
const wall=material("Alpine limestone",png(1024,1024,(x,y)=>{
 const u=x/1024,v=y/1024
 const f=fb(3*u,3*v,5),chip=fb(35*u,41*v,4),grain=hash2(x,y)
 const a=u+.0014*(chip-.5),b=v+.0024*(chip-.5)
 const row=Math.floor(b*15),spacing=7+(row%3)
 const t=a*spacing+hash2(4,row)
 const block=Math.floor(t),C=hash2(block,row)
 const s=t-block,h=b*15-row
 const inset=min(s,1-s,h*.59,(1-h)*.59)
 const relief=curve(inset,0,.026)
 const top=12*curve(h,.0,.038)*(1-curve(h,.038,.094))
 const pocket=31*max(0,.32-grain)+18*max(0,.36-chip)
 const runoff=fb(26*a,6*b,3)
 const val=102+29*f+33*chip+24*C+26*runoff-20*grain+top-pocket+6*sin(10*a+5*f)
 const seam=(1-relief)*(27+21*grain)
 const warm=9*(C-.3)+4*(1-runoff)
 return rgba(val-seam+warm,val+4-seam+warm*.4,val+12-seam,255)
}),{lit:true,repeat:true,strength:.70,rough:.91,metal:0})
const glaze=material('Hewn granite trim',png(256,512,(x,y)=>{
 const u=x/256,v=y/512,k=fb(14*u,23*v)
 const chisel=2.72*sin(208*u+8*k)+cos(133*v+11*k)*1.3
 const edge=22*curve(v,.81,1)+14*curve(.14-v,0,.11)
 const coat=curve(.21-v+.23*k,.193,.33)
 const q=87+48*k+22*rand()+chisel-edge+coat*56
 return rgba(q+3,q+10,q+19,255)
}),{lit:true,rough:.82,metal:0,strength:.69})
const roof=material('Frozen slate',png(512,512,(x,y)=>{
 const u=x/512,v=y/512,f=fb(7*u,9*v)
 const metal=pow(cos(10*PI*u),26)
 const vein=pow(cos(89*u+f*4),14)
 const q=17*f+28*metal+19*vein+(y%21<2?19:0)
 const powder=curve((1-v)*.29+.66*f+.6*metal+.12*rand(),.63,.97)
 return rgba(21+q*.72+160*powder,34+q*.81+164*powder,53+q+162*powder,255)
}),{lit:true,repeat:true,rough:.61})
const frost=material('Powdered caps',png(256,256,(x,y)=>{
 const k=fb(x/35,y/35)*25+rand()*9
 return rgba(174+k,202+k,218+k,255)
}),{lit:true,rough:.64,repeat:true})
const panes=[false,true].map(lit=>material(lit?'Amber quartz':'Twilight glass',png(128,256,(x,y)=>{
 const u=x/127,v=y/255
 const k=.4+.6*sin(u*PI)**.5
 const l=min((x%42)/42,(41-x%42)/42,(y%53)/53,(52-y%53)/53)
 const h=2*curve(l,0,.05)
 const f=pow((v*.56+.44)*k,1.3)*h*.5*(.83+.31*noise(7*u,3*v))
 return lit?rgba(57+331*f,56+197*f,63+84*f,255):rgba(10+20*f,21+63*f,45+101*f,255)
}),{lit:true,strength:lit?1:.68,rough:.17}))
const glass=material("Clear prism",png(128,256,(x,y)=>{
 const s=76*pow(cos(13*x/128+4*fb(x/63,y/93)),6)
 return rgba(118+s,182+s,233+s,138+rand()*39)
}),{lit:true,alpha:.41,metal:.14,rough:.08})
const oak=material('Smoked oak',png(512,512,(i,j)=>{
 const u=i/512,v=j/512
 const bend=.012*sin(v*7+u*62)+.045*fb(u*13,v*3)
 const grain=fb((u+bend)*73,v*6)
 const k=fb(u*12,v*2)+.45*grain
 const seam=i%32<2
 const rim=curve(Math.abs(2*u-1),.75,.998)
 const a=(seam?.43:1)*(35+49*k+19*hash2(Math.floor(i/32),33)+9*rand())*(1-.39*rim)
 return rgba(a,a*.70+3,a*.56+5,255)
}),{lit:true,rough:.84,strength:.62})
// Graduated occlusion below projecting stone and at recessed windows.
const ledgeShadow=material('Cornice occlusion',png(256,64,(i,j)=>{
 const t=j/63,rough=fb(i*.065,j*.094,4)
 return rgba(11,25,56,175*(1-t)**2*(.74+rough*.42))
}),{alpha:.92})
const reveal=material('Deep reveal',png(128,224,(i,j)=>{
 const x=abs(i/63.5-1),y=j/223
 const head=Math.hypot(x,max(0,.29-y)*3.6)
 const rim=max(head,(y-.73)*3.8)
 return rgba(11,19,36,212*(1-curve(rim,.57,1)))
}),{alpha:.92})
const amber=material('Lantern scattering',png(192,192,(i,j)=>{
 const r=Math.hypot(i-95.5,j-95.5)/96
 const halo=pow(max(0,1-r),3.55)
 return rgba(255,161+81*halo,55+147*halo,217*halo)
}),{alpha:.98})
const enamel='505665',silver='ccd5da',winter='899cb1',gold='d3af74',navy='293343'
function mode(n=0){obj('Bastion#'+n,n)}
function line(a,b,r=.018,c=silver){mode();tube([a,b],r,c,4)}
function block(x,b,z,w,h,d,mat=wall){
 const p=(i,j,k)=>[x+w*i,b+h*j,z+d*k]
 mode(mat)
 const U=mat===wall?w/1.32:1,V=mat===wall?h/2.6:1
 for(let s of [-1,1]){
  surface(p(-1,0,s),p(1,0,s),p(1,1,s),p(-1,1,s),0,V,U,0)
  surface(p(s,0,-1),p(s,0,1),p(s,1,1),p(s,1,-1),0,V,mat===wall?d/1.32:1,0)
 }
 mode(frost);surface(p(-1,1,-1),p(1,1,-1),p(1,1,1),p(-1,1,1))
}
function overhang(x,y,z,w,d,h){
 mode(ledgeShadow)
 for(const f of [-1,1]){
  const point=(a,b)=>[x+a*w,y-h*b,z+f*(d+.009)]
  const side=(a,b)=>[x+f*(w+.009),y-h*b,z+a*d]
  for(const pt of [point,side])surface(pt(-1,1),pt(1,1),pt(1,0),pt(-1,0))
 }
}
function band(x,y,z,w,d,dy=.088){
 overhang(x,y+.006,z,w,d,.38)
 block(x,y,z,w+.082,dy,d+.083,glaze)
 block(x,y+dy,z,w+.11,.045,d+.11,frost)
}
function loggia(p,d,w,h,warm,rich=false){
 const s=[d[2],0,-d[0]],at=(a,b,c=0)=>along(along(along(p,s,w*a),up,h*b),d,c)
 mode(reveal)
 surface(at(-2.17,-.26,-.006),at(2.17,-.26,-.006),at(2.17,1.21,-.006),at(-2.17,1.21,-.006))
 mode()
 for(let k=0;k<2;k++){
   const w=1.34+.11*k
   quad(at(-w,-.069-.041*k,.007),at(w,-.069-.041*k,.007),at(w,-.028-.041*k,.007),at(-w,-.028-.041*k,.007),k?'7a8085':'5d626a')
 }
 mode(panes[warm?1:0])
 surface(at(-1,0),at(1,0),at(1,.76),at(-1,.76),.01,.996,.99,.235)
 const profile=seq(rich?12:6,u=>[-cos(u*PI),.76+sin(u*PI)*.24])
 for(let i=1;i<profile.length;i++){
  const [a,b]=profile[i-1],[u,v]=profile[i]
  facet(at(0,.76),at(a,b),at(u,v),[.5,.24],[a*.5+.5,1-b],[u*.5+.5,1-v])
 }
 mode()
 const path=[[-1,0],...profile,[1,0]]
 for(let i=1;i<path.length;i++){
  const [a,b]=path[i-1],[u,v]=path[i]
  const q=(a,b)=>at(a*1.3,b+(b>.7?.053:0),.042)
  quad(at(a,b),at(u,v),q(u,v),q(a,b),i===1?'585b64':i===path.length-1?'6a737e':'b5b9bf')
 }
 line(at(-1.33,0,.06),at(1.33,0,.06),min(.044,w*.148),silver)
 if(rich){
  line(at(0,0,.031),at(0,.967,.031),.02,navy)
  line(at(-1,.674,.03),at(1,.674,.03),.018,navy)
  for(const j of [-1,1])line(at(j*1.16,.05,.036),at(j*1.16,.77,.036),.023,silver)
 }
}
function cone(x,z,y,r,h,n=20){
 for(let i=0;i<n;i++){
  const p=(i,t)=>add([x,y+t*h,z],ring(i*TAU/n,r*(1-t)**1.14*(1+.10*Math.exp(-t*17)),0))
  for(let [a,b] of [[0,.12],[.12,.56],[.56,1]]){
   mode(roof);surface(p(i,a),p(i+1,a),p(i+1,b),p(i,b),i/n,1-a,(i+1)/n,1-b)
   if(i%3===0)line(p(i,a),p(i,b),.016,silver)
  }
  mode(frost)
  const e=mix(p(i,0),p(i,.12),range(.1,.48))
  facet(p(i,0),p(i+1,0),e)
 }
 line([x,y+h-.10,z],[x,y+h+.34,z],.023,gold)
 mode();gem([x,y+h+.20,z],.072,[gold,moon])
}
function tower(x,z,y,r,top,taper,style=0){
 const n=r<.65?12:20
 function bandAt(a,b,R,S,mat){
  mode(mat)
  for(let i=0;i<n;i++){
   const pt=(k,h,w)=>add([x,h,z],ring((k-.5)*TAU/n,w*r,0))
   surface(pt(i,a,R),pt(i+1,a,R),pt(i+1,b,S),pt(i,b,S),i*.27,mat===wall?(b-a)/2.6:1,(i+1)*.27,0)
  }
 }
 const h=top-y,bar=top-min(1.56,h*.27)
 bandAt(y,bar,1.06,1,wall)
 bandAt(bar,bar+.26,1,1.19,glaze)
 bandAt(bar-.82,bar-.14,1.041,1.018,ledgeShadow)
 bandAt(top-.65,top-.135,1.205,1.205,ledgeShadow)
 bandAt(bar+.26,top,1.19,1.19,wall)
 for(const [k,R] of [[bar-.16,1.07],[bar+.24,1.23],[top-.14,1.25]]){
  bandAt(k,k+.08,R,R,glaze);bandAt(k+.08,k+.137,R,R+.014,frost)
 }
 for(let i=0;i<n;i++){
  const a=(i-.5)*TAU/n,d=rad(a)
  const b=(y,w)=>along([x,y,z],d,w*r)
  if(i%2===0){
    mode()
    drop(b(bar-.39,1),b(bar+.235,1.16),.068,[silver,winter],.83,4)
    if(style===1)block(b(top,1.14)[0],top,b(top,1.14)[2],.115,.276,.13,wall)
  }
  if(d[2]<-.3)continue
  if(i%2===0)loggia(b(bar+.43,1.19),d,r*.132,min(.73,h*.27-.52),i%6!==0)
  if(i%4===1)for(let j=bar-1.27;j>y+.45;j-=1.71)loggia(b(j,1.045),d,r*.133,.69,rand()<.37)
 }
 if(taper>0)cone(x,z,top,r*1.28,taper,n)
 else bandAt(top,top+.035,1.22,.005,frost)
 if(style===2)for(let j=0;j<4;j++){
  const p=add([x,top,z],ring(PI*j/2+.69,r*1.08,0))
  cone(p[0],p[2],top-.09,.20,1.16,10)
 }
}

function house(x,z,y,w,d,h,peak,cols,rows){
 const e=y+h
 block(x,y,z,w,h,d)
 band(x,e-.09,z,w,d)
 for(let j=0;j<rows;j++){
  const base=y+.35+j*h/rows
  if(j>0)band(x,base-.31,z,w,d,.045)
  for(let i=0;i<cols;i++){
   const X=x+w*((i+.5)/cols*1.82-.91)
   loggia([X,base+.18,z+d+.018],near,min(w/cols*.49,.225),min(1.14,h/rows*.59),rand()>.47,j===rows-1)
  }
 }
 for(let k of [-1,1]){
  const g=(s,t)=>[x+k*(w+.16)*(1-t),e+t*peak,z+s*(d+.136)]
  mode(wall);facet([x,e,z+d+.005],[x+w*k,e,z+d+.005],[x,e+peak,z+d+.005])
  mode(roof);surface(g(-1,0),g(1,0),g(1,1),g(-1,1),0,1.41,2,0)
  line(g(1,0),g(1,1),.077,'d8e4ed');line(g(-1,0),g(1,0),.067,silver)
  for(let n=1;n<9;n++){
    const a=n/10,b=a+range(.03,.11)
    mode(frost)
    surface(g(-1,a),g(1,a),along(g(1,b),up,.044),along(g(-1,b),up,.044))
  }
  if(peak>1.6)loggia([x+k*.42,e+.24,z+d+.038],near,.178,.83,rand()<.66)
 }
 for(const sign of [-1,1])for(let j=0;j<rows;j++){
  for(let i=0;i<4;i++){
   const y0=y+.53+h*j/rows
   loggia([x+w*sign+sign*.022,y0,z+(.67-.447*i)*d],[sign,0,0],min(.179,d*.14),min(1.14,h/rows*.58),rand()>.55)
  }
 }
 line([x,e+peak,z-d],[x,e+peak,z+d],.079,'d2dee9')
 if(peak>1.5)circle([x,e+peak*.52,z+d+.042],side,up,.239,winter,.038,18)
}
// A staggered hill town. The forward courtyard is lower than the keep, not a symmetric ring.
block(-1.8,0,-9.4,6.7,3.65,5.6,glaze)
band(-1.8,3.61,-9.4,6.74,5.58)
house(-2.57,-10.7,3.7,3.56,3.5,8.84,3.56,7,4)
house(-5.55,-9.36,3.54,1.90,3.38,6.68,2.67,4,3)
house(-3.76,-6.18,3.48,1.85,1.83,4.39,1.48,4,2)
house(-.94,-6.14,3.47,1.48,1.95,5.46,1.87,3,2)
tower(-1.99,-11.65,5.04,1.23,19.78,4.93,2)
tower(-5.43,-6.83,3.55,.886,13.27,3.39,2)
tower(-6.88,-11.04,3.41,.67,12.82,2.88)
tower(.58,-7.34,3.54,.74,11.59,2.22)
tower(-3.22,-4.28,3.47,.56,8.35,1.84)
house(2.56,-8.63,2.65,1.77,3.24,4.16,2.10,4,2)
tower(4.97,-7.22,.18,1.34,12.42,1.69)
tower(4.97,-7.22,7.24,1.56,9.10,0,1)
block(4.05,.15,-3.78,2.3,4.69,1.8)
band(4.05,4.81,-3.78,2.32,1.8)
house(-6.12,-5.02,.02,1.815,2.04,5.49,1.89,4,3)
for(const k of [-1,1]){
 block(k*4.08,0,-1.74,2.13,3.53,.68,wall)
 band(k*4.08,3.46,-1.74,2.18,.68)
 for(let i=0;i<5;i++)loggia([k*(2.56+i*.75),1.71,-1.037],near,.165,1.04,i%2===0)
 for(let i=0;i<10;i++)block(k*(2.13+i*.452),3.57,-1.105,.132,.329,.146,glaze)
 tower(k*5.91,-1.38,0,.72,4.94,1.59,1)
 tower(k*2.06,-.52,0,.59,5.21,1.72,1)
}
// The arrival gate retains volume even at arm's length.
block(0,-.095,-.86,2.02,4.24,.85,wall);band(0,4.08,-.86,2.09,.93)
for(let k of [-1,1]){
 block(k*1.365,0,.038,.24,3.13,.28,glaze)
 block(k*1.365,2.92,.025,.35,.23,.365,frost)
 for(let j=0;j<5;j++)block(k*1.365,.33+j*.53,.048,.28,.092,.30,wall)
 loggia([k*.68,3.42,.037],near,.116,.51,true)
}
for(let i=-4;i<=4;i++)block(i*.414,4.19,.012,.128,.388,.136,wall)
mode(oak);surface([-1.1,.001,.026],[1.1,.001,.026],[1.1,2.02,.026],[-1.1,2.02,.026])
for(let i=0;i<24;i++){
 const at=(i,r,z)=>[r*cos(i*PI/24),2.02+r*sin(i*PI/24),z]
 mode(oak);facet([0,2.02,.025],at(i,1.1,.026),at(i+1,1.1,.026),[.5,.99],[.5+.5*cos(i*PI/24),.99-.96*sin(i*PI/24)],[.5+.5*cos((i+1)*PI/24),.99-.96*sin((i+1)*PI/24)])
 mode(i%2===0?wall:glaze)
 surface(at(i,1.105,.134),at(i+1,1.105,.134),at(i+1,1.34,.204),at(i,1.34,.204))
 line(at(i,1.101,.149),at(i+1,1.101,.149),.027,gold)
 line(at(i,1.344,.215),at(i+1,1.344,.215),.047,silver)
}
for(let k of [-1,1]){
 const edge='3a3942'

 line([k*1.09,0,.14],[k*1.09,2.05,.14],.033,'b8a78a')
 line([k*.017,.006,.06],[k*.017,3.14,.06],.019,edge)
 for(let j=0;j<3;j++){
  const y=.235+.75*j
  line([k*.09,y,.081],[k*1.05,y,.081],.041,edge)
  for(let i=0;i<6;i++)gem([k*(.136+i*.169),y,.125],.022,['cbab71','a78860'])
  for(let d of [-1,1]){
   cord(t=>[k*(1-.56*t+.126*sin(t*TAU)),y+d*.193*(1-cos(t*PI))*.5,.098],.018,edge,15,4)
   circle([k*.44,y+d*.134,.098],side,up,.061,edge,.013,12)
  }
 }
 drop([k*.14,.792,.112],[k*.14,1.39,.112],.089,['24364a','957451','725139'],.63)
 circle([k*.14,1.097,.215],side,up,.09,'c6a26d',.017,24)
 for(let j=0;j<4;j++)gem([k*.14,1.04+.05*j,.133],.027,['b49066','eac282'])
}
mode(glass)
for(let i=0;i<58;i++){
 const x=range(-1.9,1.9),y=4.16
 const r=range(.014,.041),h=range(.08,.44)
 facet([x-r,y,.183],[x+r,y,.183],[x,y-h,.184])
}
obj("Snowheart",0);lace([0,2.47,.178],.475,8)
obj("Lights",0)
for(let i=0;i<82;i++){
 const x=range(-6,6),z=range(.17,.28)
 if(abs(x)<1.28)continue
 glint([x,range(.5,4.26),z],range(.006,.036),moon)
}
for(let k of [-1,1]){
 const p=[k*1.37,2.02,.444]
 tube([p,along(p,near,-.24)],.034,'22304a',6)
 const lo=along(p,up,-.156),hi=along(p,up,.158)
 tube([lo,hi],[.085,.122],'ffd685',8)
 for(let n=0;n<6;n++){
  let a=n*TAU/6
  tube([add(lo,ring(a,.09,0)),add(hi,ring(a,.13,0))],.012,'2c3548',4)
 }
 drop(along(lo,up,-.074),along(lo,up,.013),.141,['303d53','4f4a48'],.9)
 drop(hi,along(hi,up,.208),.165,['74583e','464350','364362'],.077)
 gem(along(hi,up,.201),.035,['f8e5c8','f9e4ba'])
 mode(amber)
 haze(along(p,near,.147),.485,0,.525)
 haze([p[0],p[1],.368],1.04,0,1.47)
 for(let j=0;j<5;j++){
   const x=p[0]+(j-2)*.126
   mode(glass)
   const h=.056+.228*hash2(j,k)
   facet([x-.039,2.915,.405],[x+.039,2.915,.405],[x+.007,2.917-h,.405])
 }
 mode()
}
// Turn the keep towards the pass, keeping the gate centre on the descent axis.
for(const part of objects.values())for(const values of [part.p,part.n]){
 const theta=-.253
 for(let j=0;j<values.length;j+=3){
   const x=values[j],z=values[j+2]
   values[j]=x*cos(theta)+z*sin(theta)
   values[j+2]=-x*sin(theta)+z*cos(theta)
 }
}
exportGLB('chateau')
