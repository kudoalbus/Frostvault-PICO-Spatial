// Procedural assets for PICO Spatial. Run with Node 18+; no external packages.
import {writeFileSync,readFileSync} from 'node:fs'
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

// Night sky. High-frequency vertical rays are preintegrated, the wider folds
// move on a curved, subdivided surface. The poles are softened to avoid a hard edge.
const sky=material('Airglow',png(1536,512,(i,j)=>{
 const a=TAU*i/1535,k=1-j/511,tw=.6+.35*cos(a+.53)
 const band=pow(1-k,5),clouds=fb(2*cos(a)+k*4,2*sin(a)+k*17)
 const rim=pow(1-k,2.8)
 const milky=Math.exp(-pow((k-.34-.22*sin(2*a))/.18,2))*max(0,clouds-.3)
 const q=2*rand()+14*milky+12*rim*clouds
 return rgba(4+q+97*band*tw,11+q+152*rim*tw,33+q+178*rim*tw,255)
}))
obj('Twilight',sky)
regular(100,23,(u,v)=>{
 const k=-.244+v*1.814
 return [wind(u*TAU,82*cos(k),82*sin(k)),[u,1-v]]
})
obj('Stars',0)
for(let j=0;j<2550;j++){
 let a=rand()*TAU,b=Math.asin(rand()*.995)
 const p=wind(a,69*cos(b),69*sin(b)),d=wind(a+PI/2,1,0)
 const r=.008+rand()**7*.044
 if(j%26===0)glint(p,r*2.1,ice)
 else tri(along(p,d,r),along(p,d,-r),along(p,up,r*1.5),pick(['90bedc','a5c3ed','ddefff','85a6de']))
}
const luna=material('Glacial moon',png(256,256,(x,y)=>{
 const r=Math.hypot(x-127.5,y-127.5)/127.5
 const n=fb(x*.046,y*.046)
 return r<.235?rgba(220+n*38,233+21*n,255,255):rgba(159,211,254,224*(max(0,1-r))**3.2)
}),{alpha:.995})
obj('Moon',luna);haze(wind(-.463,58,16.4),9,.423)
for(let layer=0;layer<3;layer++){
 const mat=material('Borealis veil '+layer,png(1536,192,(i,j)=>{
   const u=i/1535,v=1-j/191
   const d=u+.006*sin(u*46)+.01*fb(27*u,layer+v*.46)
   const ray=.21+.43*noise(196*d,v*.6)+.19*noise(733*d,v*.8)+.14*noise(1278*d,v*.8)+.04*rand()
   const fold=.13+.94*pow(noise(22*u,layer*3.9+v*.1),1.5)+.24*noise(11*d,layer)
   const root=.095+.141*noise(12*d,layer)
   const t=v-root
   const alpha=curve(u,0,.16)*curve(1-u,0,.16)*curve(v,0,root)*curve(1-v,0,.45)*
     (.20*Math.exp(-abs(t)*3)+.91*curve(t,-.06,.044)*Math.exp(-max(0,t)*4.41))*fold*ray
   const purple=curve(t,.028,.62),light=Math.exp(-abs(t-.032)*13)
   return layer===1?rgba(44+155*purple+112*light,197-93*purple,255,244*alpha):
       rgba(26+152*purple+56*light,245-139*purple,190+61*purple,295*alpha)
 }),{alpha:.965})
 obj('Ribbon'+layer,mat)
 regular(188,4,(u,v)=>{
   const a=(u-.5)*[4.4,4.9,6.27][layer]+[-.10,.32,3.03][layer]
   const fold=fb(13*u,1.72*layer+.1*v,4)-.5
   const h=7.5+5.1*layer+sin(u*11+layer*2.11)*5.9+fold*6.8+v*(29+7*cos(9*u))
   const r=45-layer*7+fold*15+v*1.7
   return [wind(a+.051*sin(21*u+2.2*layer)+.043*fold+.07*v,r,h),[u,1-v]]
 })
}
// One unlit image on an open cylindrical strip. The second half is mirrored,
// so the seam joins pixel-for-pixel and the side views keep their depth cues.
const mountains=material('Bavarian skyline',readFileSync(new URL('alpine-ridge.png',import.meta.url)),{mask:true})
obj('Horizon',mountains)
regular(80,1,(u,v)=>{
 const a=(u-.25)*TAU
 const U=u<.5?2*u:2-2*u
 return [wind(a,61,-25+v*52),[U,1-v]]
})

// All positions use the same cubic vertical profile as Piste.kt. The ski track
// is banded into 2 m squares. A live tile replaces only its matching square.
const level=d=>{
 const x=max(0,min(22,d-1)),s=2.6
 const distance=x<s?x*x/(2*s):x>22-s?(22-s)-(22-x)**2/(2*s):x-s/2
 return -14.3*distance/(22-s)
}
const snowShade=(x,d)=>.713-.173*sat(abs(x)/3)**2+.043*sin(.82*d+2.1*x+.84*sin(1.38*x+d))+.03*cos(x*.74-1.4*d)+.027*sin(5*x+1.34*d)+.023*cos(3*x-2.07*d)+.015*sin(x*12.5+d*6.67)+.012*sin(d*16+x*11)
const white=material('Soft powder',png(256,8,(x,y)=>rgba(28+202*x/255,48+195*x/255,85+170*x/255,255)))
for(let col=0;col<3;col++)for(let row=-2;row<=13;row++){
 obj('Bed_'+col+'_'+row,white)
 regular(14,14,(u,v)=>{
  const x=col*2-3+u*2,d=row*2+v*2
  return [[x,level(d),-d],[snowShade(x,d)+(hash2(Math.round(x*7),Math.round(d*7))-.5)*.021+range(0,0),.5]]
 })
}
const hill=(x,d)=>{
 const bank=max(0,abs(x)-3),s=curve(max(bank,-4-d,d-28),0,2.65)
 const mound=fb(x*.245,d*.235,4)
 const rise=(mound+.18)*(.24+1.73*curve(bank,.2,5))+.16*cos(x*3.1+d*1.03)
 const hollow=.115*sin(1.12*x-d*.72)+.052*cos(d*3.1)
 return level(d)+(rise+hollow)*s*(1-.94*curve(d,20,27)*curve(12-abs(x),0,4))
}
const ground=material('Drift',png(768,768,(i,j)=>{
 const s=i/768,w=j/768
 const r=fb(s*5,w*6,6),f=fb(s*33+13*r,w*54,4)
 const m=fb(11*s+2*r,w*9,4)
 const k=17*r+73*m+26*f+9*rand()
 return rgba(63+k,95+k,131+k,255)
}),{repeat:true})
obj('Drifts',ground)
function bank(x0,x1,d0,d1,n,k){
 regular(n,k,(u,v)=>{
  const x=x0+(x1-x0)*u,d=d0+(d1-d0)*v
  return [[x,hill(x,d)-.009,-d],[.083*x,.087*d]]
 })
}
bank(-39,-3,-30,48,36,106);bank(3,39,-30,48,36,106)
bank(-3,3,-30,-4,15,33);bank(-3,3,28,53,15,27)
for(const sign of [-1,1])bank(sign*2.95,sign*4,-4,28,4,144)
// A continuous snow shelf under joints, invisible except at the board seams.
regular(3,56,(u,v)=>{const d=-4.04+v*32.08;return [[6.1*u-3.05,level(d)-.152,-d],[u,v]]})
// Subtle candle spill on snow and warm, wrought metal lamps.
// Snow receives a warm footprint under the glass lantern. The outer edge
// follows the piste and continues over the uneven bank without a flat decal.
const spill=material('Warm diffusion on packed snow',png(192,192,(x,y)=>{
 const u=(x-95.5)/96,v=(y-95.5)/96
 const r=Math.hypot(u,v)+.064*(fb(7*u,9*v,4)-.5)
 const f=Math.exp(-3.7*r*r)*(1-curve(r,.65,1))
 const k=hash2(x,y)
 if(r<.122)return rgba(35,42,72,204*curve(.122-r,0,.075))
 return rgba(255,178+57*f,82+99*f,128*f*(.73+.27*k))
}),{alpha:.96})
const lamp=material('Lantern glow',png(128,128,(x,y)=>{
 let r=Math.hypot(x-63.5,y-63.5)/64
 return rgba(255,175+70*Math.exp(-r*7),85+141*Math.exp(-r*7),234*max(0,1-r)**3)
}),{alpha:.98})
for(const sideSign of [-1,1])for(let i=0;i<6;i++){
 const d=2.95+i*4.23,x=(3.04+.13*cos(i*3))*sideSign,y=hill(x,d)-.05
 const p=[x,y,-d],q=along(p,up,1.43)
 obj('Pools',spill)
 regular(12,12,(u,v)=>{
  const ax=x+(u-.5)*3.35,az=d+(v-.5)*3.64
  return [[ax,hill(ax,az)+.012,-az],[u,v]]
 })
 obj('Iron',0)
 tube([p,along(p,up,.23),along(p,up,.28),along(p,up,1.17)],[.095,.087,.041,.038],'273c56',8)
 for(const k of [.25,1.17])circle(along(p,up,k),side,near,.066,'dbb776',.011,10)
 drop(along(q,up,-.26),along(q,up,.115),.143,['ffbf76','ffe097','fff5d7'],.68,6)
 drop(along(q,up,.086),along(q,up,.354),.208,['26465e','437199','254067'],.013)
 for(let j=0;j<6;j++){
  const a=j*TAU/6
  const pt=t=>add(q,ring(a,.085+.043*t,-.189+.313*t))
  tube([pt(0),pt(1)],.012,'324253',4)
 }
 drop(along(q,up,.124),along(q,up,.334),.194,[ice,'a6c4de','d8edfc'],.012)
 gem(along(q,up,.344),.048,[gilt,moon])
 obj('Glow',lamp);haze(q,.84);haze(q,.73,PI/2)
}

// Each spruce atlas is rasterised from whorls of branchlets. Occlusion is resolved
// per texel before the snow and the fine twig silhouette are cut into the alpha mask.
function firAtlas(){
 const W=2048,H=1536
 const data=new Uint8Array(W*H*4),dep=new Float32Array(W*H).fill(-1e4)
 function puff(x,y,z,r,g,b,radius,vertical,lit){
  const edge=radius*radius
  for(let j=max(0,Math.floor(y-vertical));j<=min(H-1,y+vertical);j++){
   const t=(j-y)/vertical,w=radius*sqrt(max(0,1-t*t))
   for(let i=max(0,Math.floor(x-w));i<=min(W-1,x+w);i++){
    const h=(i-x)/radius,k=max(0,1-t*t-h*h)
    const root=sqrt(k),l=j*W+i,d=z+root*radius
    if(d<=dep[l])continue
    const grad=lit?.75+.13*h-.27*t+.13*root+.035*hash2(i,j):.91+.22*hash2(i,j)
    dep[l]=d
    data[4*l]=clamp(r*grad);data[4*l+1]=clamp(g*grad);data[4*l+2]=clamp(b*grad)
    data[4*l+3]=255
   }
  }
 }
 for(let tree=0;tree<4;tree++){
  const X=tree*512+256,w=range(198,227),tilt=range(-7,7)
  for(let j=81;j<1536;j++)puff(X+tilt*(1-j/H),j,0,40,47,57,2+8*j/H,1,false)
  for(let tier=0;tier<54;tier++){
   const t=(tier+1)/54,y=34+1375*t
   const n=6+Math.floor(rand()*5),rot=rand()*TAU
   for(let branch=0;branch<n;branch++){
    const a=rot+TAU*branch/n,l=w*(.046+.97*t**.77)*range(.61,1.01)
    const dy=range(-.22,.6)
    const br=range(.8,1.2)
    for(let k=0;k<29;k++){
     const u=k/28,seg=u*l,sz=br*(2+t*2.5+4*(1-u))
     const x=X+tilt*(1-t)+cos(a)*seg,z=sin(a)*seg
     const bend=dy*u+.22*sin(u*PI)-.13*u**9
     const h=y+l*bend
     const light=range(.72,1.04)*(.90+.15*cos(a)-.095*sin(a))*(1-.16*t)
     for(let j=0;j<5;j++){
      const side=range(-1,1),dx=sin(a)*side*sz*3.65,h0=h+abs(side)*sz
      const needleZ=z-cos(a)*side*sz*3.4
      for(let tip=0;tip<6;tip++){
       const f=tip/5
       puff(x+dx*f+f*sz*2.2*cos(a),h0+f*sz*range(-2.7,.14),needleZ,21,53,73,max(.69,sz*(.37-.24*f)),sz*.42,false)
      }
      if(rand()>.16)puff(x+dx*.76,h0-sz*range(.59,1.69),needleZ+sz*.57,169*light,201*light,234*light,sz*range(.66,1.76),sz*range(.67,1.53),true)
     }
    }
   }
  }
  for(let j=0;j<50;j++)puff(X+tilt,j+18,2,163,192,224,1.2+j/15,2,true)
 }
 return png(W,H,(x,y)=>data.subarray((y*W+x)*4,(y*W+x)*4+4))
}
const treeMap=material('Fresh-fallen snow on spruce',firAtlas(),{mask:true})
obj('TreeLine',treeMap)
const roots=[]
function spruce(x,d,h,close=false){
 if(close&&d>=-5&&d<28&&abs(x)<7)roots.push([x,d,h])
 const y=hill(x,d)-.24,p=[x,y,-d],look=Math.atan2(-x,d-11)
 const b=rand()*1.03
 const count=close?4:2
 for(let j=0;j<count;j++){
  const phase=look+b+j*PI/count,idx=Math.floor(rand()*4)
  const at=(s,t)=>add(p,ring(phase+PI/2,s*h*.188,h*t))
  if(close){
   // A folded sheet for each quadrant, with the tips cresting slightly in depth.
   regular(4,5,(u,v)=>{
    const a=(u-.5)*2
    return [add(at(a,v),ring(phase,abs(a)*.047*h+.015*h*sin(7*v+phase),0)),[(idx+.004+.992*u)/4,.996-v*.996]]
   })
  }else surface(at(-1,0),at(1,0),at(1,1),at(-1,1),(idx+.004)/4,.999,(idx+.996)/4,.001)
 }
}
for(const s of [-1,1]){
 for(let i=0;i<15;i++){
  const d=-5+i*2.15+rand()
  spruce(s*range(4.45,6.76),d,range(3.26,7.76),true)
 }
 for(let i=0;i<108;i++)spruce(s*range(6,20),range(-15,32),range(3.7,9.46))
 for(let i=0;i<76;i++)spruce(s*range(12,32),range(-28,40),range(5,12.3))
}
for(let i=0;i<52;i++)spruce(range(-13,13),range(-16,-6),range(3,7.8),i%5===0)
for(let i=0;i<38;i++)spruce(range(-12,12),range(36,43),range(4,8))
// Displaced banks build up around the trunks, darker in creases and on
// the lee side. One shared texture contains the moonlight and contact shade.
const windpack=material('Windpacked spindrift',png(512,512,(i,j)=>{
 const x=i/256-1,z=j/256-1,r=Math.hypot(x,z)
 const swale=fb(x*5.7+z*2,z*10,4)
 const speck=hash2(i,j)
 const t=128+(1-r)*41-48*x-19*z+41*(swale-.5)+12*speck
 const ao=72*Math.exp(-r*r*13)+24*curve(r,.77,1.0)
 const v=t-ao+(speck>.997?59:0)
 return rgba(v*.91,v+17,v+48,255)
}))
obj('TreeWells',windpack)
for(const [x,d,h] of roots){
 const angle=hash2(Math.round(x*13),Math.round(d*21))*TAU
 const size=min(1.98,h*.29)
 regular(16,6,(u,v)=>{
  const a=u*TAU, r=size*v*(1+.13*cos(3*a+angle)+.07*cos(7*a+angle))
  const dx=cos(a)*r,dz=sin(a)*r*.78
  const ax=x+dx,az=d+dz
  const amp=.35+.14*sin(4*a+angle)*v+.21*sin(2*a-3*v+angle)
  const height=amp*(1-v*v)*(.82+.18*v)+.06*v*sin(5*a)-.15*curve(v,.73,1)
  return [[ax,hill(ax,az)+height,-az],[.5+.499*v*cos(a),.5+.499*v*sin(a)]]
 })
}
const snow=material('Crystals in air',png(32,32,(x,y)=>{
 const r=Math.hypot(x-15.5,y-15.5)/16
 return rgba(191,239,255,252*pow(max(0,1-r*r),3))
}),{alpha:.92})
for(let j=0;j<3;j++){
 obj('Flurry'+j,snow)
 for(let i=0;i<562;i++){
  const p=[range(-11,11),range(-3,10),range(-16,9)],r=range(.006,.031)
  haze(p,r,rand()*PI,1.15*r)
 }
}
exportGLB('valley')
