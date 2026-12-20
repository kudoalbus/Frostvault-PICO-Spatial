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
 // Each swatch spans 8x8 texels to tolerate quantization and bilinear filtering.
 tex(png(256,256,(x,y)=>colors[(y>>3)*32+(x>>3)]||[255,255,255,255]))
 tex(png(64,64,(x,y)=>{let r=Math.hypot(x-31.5,y-31.5)/32;return [143,224,255,Math.round(238*pow(max(0,1-r),3.2))]}))
 json.samplers.push({magFilter:9729,minFilter:9729,wrapS:33071,wrapT:33071})
 tex(png(512,128,(i,j)=>{
  const u=i/511,v=1-j/127
  const a=pow(sin(PI*u),.5)*pow(max(0,1-v),1.5)
  const ray=.58+.22*sin(76*u+sin(156*u))+.13*sin(441*u)+.07*cos(1091*u)
  const peak=.53*Math.exp(-v*19)+.47*ray
  return [Math.round(54+121*v),Math.round(235-148*v),255,Math.round(232*a*peak*min(1,v*44))]
 }))
 for(let [name,albedo,emit,metal,rough] of [['Crystal',.66,.68,.26,.18],['Silver',.57,.91,.20,.16],['Light',.35,1,0,.35],['Bloom',.35,.95,0,.95],['Rime',.55,.5,0,.44],['Aurora',.4,.94,0,.75]]){
  let glow=name==='Bloom'||name==='Aurora',index=name==='Aurora'?2:glow?1:0
  json.materials.push({name,doubleSided:true,alphaMode:glow?'BLEND':'OPAQUE',pbrMetallicRoughness:{baseColorTexture:{index},baseColorFactor:[albedo,albedo,albedo,1],metallicFactor:metal,roughnessFactor:rough},emissiveTexture:{index},emissiveFactor:[emit,emit,emit]})
 }
 if(file==='palais'){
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

  const rgba8=(r,g,b)=>[clamp(r),clamp(g),clamp(b),255]
  function mineral(name,bitmap,emit,rough,opacity=1){
    const index=json.textures.length
    json.samplers.push({magFilter:9729,minFilter:9729,wrapS:10497,wrapT:10497})
    tex(bitmap)
    json.materials.push({name,doubleSided:true,alphaMode:opacity<1?'BLEND':'OPAQUE',pbrMetallicRoughness:{baseColorTexture:{index},baseColorFactor:[.77,.83,.91,opacity],metallicFactor:.14,roughnessFactor:rough},emissiveTexture:{index},emissiveFactor:[emit*.96,emit,emit]})
  }
  // A softly fractured surface, using the second-nearest crystal nucleus.
  mineral("Pond ice",png(1024,1024,(i,j)=>{
   const u=(i-512)/512,v=(j-512)/512,rad=Math.hypot(u,v)
   const grit=hash2(i,j),h=fb(7*u,7*v),k=fb(38*u,38*v,4)
   const x=(u+h*.124+k*.025)*5.4,y=(v+k*.061+h*.12)*5.4
   const X=Math.floor(x),Y=Math.floor(y)
   let a=4,b=4
   for(let l=-1;l<=1;l++)for(let m=-1;m<=1;m++){
    const t=(X+l+.15+.70*hash2(X+l,Y+m)-x)**2+(Y+m+.15+.7*hash2(Y+m,63+X+l)-y)**2
    if(t<a){b=a;a=t}else if(t<b)b=t
   }
   const crack=(b-a)
   const veins=pow(sat(1-crack*17),3)+.32*pow(sat(1-crack*4),4)
   const bubble=grit>.991?46*grit:0
   const icicles=pow(sat(1-abs(k-.55)*19),3)*16
   const scatter=curve(rad+.19*h,.755,1.14)*(.86+.23*grit)
   const glow=17+54*h+30*k+grit*6+icicles+bubble+100*veins+scatter*83
   const wave=sin(5*x+4*sin(y*.6))*9
   return rgba8(glow-38+wave,glow+13,glow+44)
  }),.71,.16)
  mineral("Columnar ice",png(512,1024,(i,j)=>{
    const u=i/512,v=j/1024
    const m=fb(6*u+3*v,9*v,4),bubble=hash2(i,j)
    const s=fb(88*u+2*m,9*v,4)
    const rays=.22+.65*pow(abs(sin(u*42+3.2*m+v*1.42)),8)
    const thin=pow(sat(1-abs(m-.5)*34),3)*52+pow(sat(1-abs(s-.5)*20),3)*37
    const q=60*m+88*s+84*rays+thin+8*bubble+(bubble>.995?77:0)+19*pow(s,3)
    return rgba8(q-35,q+16,q+57)
  }),.83,.118,.85)
 }
 const groups=new Map()
 let count=0
 for(let {name,mode,p,n,t,i} of objects.values()){
  if(!i.length)continue
  let short=p.length/3<65535,primitive={attributes:{POSITION:acc(Float32Array.from(p),3,5126,true),NORMAL:acc(Float32Array.from(n),3,5126),TEXCOORD_0:acc(Float32Array.from(t),2,5126)},indices:acc(short?Uint16Array.from(i):Uint32Array.from(i),1,short?5123:5125),material:mode}
  count+=i.length/3
  const label=name.split('#')[0]
  if(!groups.has(label)){
   const primitives=[];groups.set(label,primitives)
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
const prism=['355877','9ac8e3','c4ebef','76abc7','91c5d2','6593b1','567e9f','8bafbf','a6c9e2','d9f4f6']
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
function arch(t,dx=0,dy=0,z=0){
 // Cylindrical lower colonnade folds into a lancet arch.
 const h=t*2.77
 const s=max(0,(t-.39)/.61)
 return [.94+.055*cos(t*PI*3)-.885*pow(s,2.12)+dx*(1-pow(t,5)),h+dy*t,-.18+.18*sin(t*PI)+z]
}
function vessel(x,top,z,r){
 shard([x,.04,z],[x,top,z],r,prism)
 for(let j=0;j<6;j++){
  const a=TAU*j/6
  const at=(t,dist,phi=0)=>add([x,t,z],ring(a+phi,dist,0))
  cord(t=>at(t*top,r*(.92-.5*t),t*.95),.004,ice,12)
  let cap=top*(.5+.19*rand())
  shard(at(.21,r*.86),at(cap,r*1.35),r*.25,pearl)
 }
 for(let f of [.1,.13,.57,.59])circle([x,top*f,z],side,near,r*(f<.2?1.21:1),mint,.006,16)
}
function wing(){
 // Tower shafts and free-standing, open crystal buttresses.
 vessel(.96,2.45,-.016,.126)
 vessel(1.31,2.04,-.35,.088)
 vessel(1.62,1.54,-.69,.065)
 for(let i=0;i<3;i++){
  let x=.96+i*.33,z=-.03-i*.328
  for(let j=0;j<11;j++){
   let a=TAU*j/11,r=range(.1,.245),p=add([x,.009,z],ring(a,r,0))
   const end=add([x,0,z],ring(a,r*range(1.18,1.75),range(.16,.97)*(1-i*.15)))
   shard(p,end,range(.025,.078),j%3===0?pearl:prism)
  }
  for(let k=0;k<4;k++){
   const y=(1.62-.34*i)+k*.115, target=2.97-.43*i-.15*k
   let p=[x-.044,y-.36,z], q=[x+(k-1.5)*.123,target,z-.074]
   if(q[1]>p[1]+.18)shard(p,q,.052-.006*k,k%2?pearl:prism)
  }
 }
 for(let i=0;i<2;i++){
  const x=.96+i*.335,z=-.02-i*.327
  for(const a of [-1,1]){
   const path=t=>[x+.165*(1+a*cos(t*PI/2)),.105+(1.64-i*.39)*t,z-.17*(1+a*cos(t*PI/2))]
   cord(path,.025,'4593ce',22,6)
   cord(t=>along(path(t),near,.024),.006,moon,22)
  }
 }
 // Interleaved glass ribs and white-metal edges.
 for(let j=-2;j<=2;j++){
  const dx=j*.083,dy=j*.116,z=-.085*abs(j)
  const f=t=>arch(t,dx,dy,z)
  cord(f,j===0?.052:.025,j===0?'198dbb':j%2?'8c98f2':'6ae2ec',47,7)
  cord(t=>along(f(t),near,j===0?.054:.029),j===0?.010:.006,moon,47)
  for(let i=0;i<21;i++){
   let a=f(i/21),b=f((i+1)/21)
   drop(a,b,j===0?.063:.031,j%2?pearl:prism,.41,5)
   if(j===-2 && i>8){
    const q=along(a,up,-range(.06,.24))
    drop(a,q,.018,pearl,.18,5)
   }
  }
 }
 for(let j=0;j<3;j++){
  const path=t=>[1.32+.235*j-(1.32+.235*j)*pow(t,1.38),.55+(.24*j)+t*(2.55-.24*j)+.26*sin(PI*t),-.44-.29*j]
  cord(path,.019,prism[j+2],35,5)
  cord(t=>along(path(t),near,.018),.0045,ice,35)
  for(let i=0;i<13;i++){
   let a=path(i/13),b=path((i+1)/13)
   drop(a,b,.026,j===1?pearl:prism)
   if(j===0 && i>4){
    let q=arch((i+1)/13,.15,.225,-.155)
    drop(b,q,.019,pearl,.58,4)
   }
  }
 }
 // Open snow-fern tracery, opal pendants and nested harp-shaped spires.
 for(let j=0;j<23;j++){
  let t=.13+.86*j/23
  let p=arch(t,.18,.24,.045),q=arch(t,-.145,-.21,.039)
  const d=unit(sub(arch(t+.006),arch(t)))
  let s=unit(cross(d,near))
  let h=.17+.12*sin(t*PI*4)**2
  drop(p,along(along(p,d,h*.84),s,h*.50),.024,pearl)
  gem(q,.024,j%4===0?prism:pearl)
  if(j%3===1){
   fan(p,unit(add(d,mul(s,.67))),s,h*1.37,5)
   glint(q,.048)
  }
  if(j>10&&j%2){
   let l=along(q,up,-(.12+.16*rand()))
   tube([q,l],.0027,ice,3);gem(l,.038);glint(l,.052)
  }
 }
 for(let j=0;j<5;j++){
  const a=1.12+j*.155
  cord(t=>[.885-.18*sin(t*PI),a+.76*t,.015+.084*sin(t*TAU)],.006,j%2?lilac:ice,21,4)
 }
 // Vaulted ceiling and hanging crystal chandeliers in the second bay.
 for(let i=0;i<5;i++){
  const path=t=>[.94-.15*i+.20*sin(t*PI),2.05+.166*i+.33*sin(t*PI),-.1-1.05*t]
  cord(path,.012,ice,18)
  for(let j=1;j<7;j++){
   let p=path(j/7)
   drop(p,along(p,up,-range(.09,.29)),.021,pearl,.28,5)
  }
 }
 for(let i=0;i<5;i++){
  let p=[.17+.157*i,2.7-.064*i,-.37]
  shard(p,along(along(p,up,.80-.105*i),side,.05*i),.058,prism)
 }
 lace([.96,1.32,.165],.164,8)
 lace([1.31,1.05,-.215],.122,8)
 for(let i=0;i<55;i++){
  const p=arch(rand(),range(-.17,.16),range(-.19,.17),.094)
  glint(p,range(.009,.028))
 }
}
obj('Template');wing()
const template=m;objects.clear()
// Clip the original triangles into contiguous layers; no complete arch is scaled into view.
const levels=22, step=3.52/levels
function cutHeight(poly,y,sign){
 const out=[]
 for(let j=0;j<poly.length;j++){
  const a=poly[j],b=poly[(j+1)%poly.length],da=(a.p[1]-y)*sign,db=(b.p[1]-y)*sign
  if(da>=0)out.push(a)
  if((da<0)!=(db<0))out.push({p:mix(a.p,b.p,da/(da-db)),c:a.c})
 }
 return out
}
for(const sign of [-1,1]){
 for(let i=0;i<template.i.length;i+=3){
  const points=template.i.slice(i,i+3).map(j=>({p:[template.p[j*3]*sign,template.p[j*3+1],template.p[j*3+2]],c:template.t.slice(2*j,2*j+2)}))
  let h=points.map(v=>v.p[1]),bottom=max(0,Math.floor(min(...h)/step)),top=min(levels-1,Math.floor(max(...h)/step))
  if(sign<0)points.reverse()
  for(let j=bottom;j<=top;j++){
   let a=cutHeight(cutHeight(points,j*step,1),(j+1)*step,-1)
   const [u,v]=points[0].c
   const swatch=colors[Math.floor(u*32)+32*Math.floor(v*32)]
   const area=Math.hypot(...cross(sub(points[1].p,points[0].p),sub(points[2].p,points[0].p)))
   const prism=swatch&&((swatch[0]<171&&swatch[1]<232)||area>.0037)
   obj((sign<0?'West':'East')+j+(prism?'#glass':''),prism?7:0)
   for(let k=2;k<a.length;k++){
    let v=[a[0],a[k-1],a[k]],p=v.map(v=>along(v.p,up,-j*step))
    const n=unit(cross(sub(p[1],p[0]),sub(p[2],p[0])))
    if(Math.hypot(...n)<.01)continue
    for(let b=0;b<3;b++)m.i.push(vert(p[b],n,prism?[v[b].p[0]*1.88+v[b].p[2]*1.39+.43*u,v[b].p[1]*.92+.14*v[b].p[0]+.13*points[0].c[1]]:v[b].c))
   }
  }
 }
}
obj('Rose',1);lace(O,.403)
for(let j=0;j<16;j++){
 let a=TAU*j/16
 drop(xy(a,.33),xy(a,j%2?.48:.56),j%2?.016:.022,pearl)
}
obj('Diadem',1)
for(let i=0;i<3;i++)circle(O,side,up,.307+i*.017,i===1?lilac:ice,.0029,64)
for(let i=0;i<16;i++){
 const a=i*TAU/16
 gem(xy(a,.324),.023);glint(xy(a,.324),.037)
}
obj('CrownHaze',3);haze(O,.48);haze(O,.18)
for(let i=0;i<8;i++)haze(xy(TAU*i/8,.349),.100)


// Thin ice plates split by radial cracks. Glacial bloom spreads through nine circular zones.
const zones=9
for(let z=0;z<zones;z++){
 obj('Lake'+z+'#plate',6)
 const r0=.18*z,r1=.18*(z+1)
 const count=72
 for(let a=0;a<count;a++){
  const pos=(j,R)=>ring(j*TAU/count,R*(z===8&&R===r1?(.978+.02*cos(j*7)):1),.008)
  const points=[pos(a,r0),pos(a+1,r0),pos(a+1,r1),pos(a,r1)]
  quad(...points,...points.map(p=>[.5+p[0]/3.25,.5+p[2]/3.25]))
 }
 obj('Lake'+z,0)
 for(let j=0;j<count;j++){
  const a=TAU*j/count,b=TAU*(j+1)/count
  let f=(t,v,h=.006)=>ring(a+(b-a)*t,r0+(r1-r0)*v,h)
  if(j%7===0)tube([f(.1,0,.012),f(.3,.45,.013),f(.18,1,.011)],.0009,'8fbce3',3)
 }
 for(let i=0;i<8;i++){
  let a=TAU*i/8
  const point=(t,x,y=.018)=>along(ring(a,r0+t*.18,y),rad(a+PI/2),x)
  const broad=.04+.021*cos(PI*z/4)
  drop(point(.015,0),point(1,0),broad*.39,pearl,.6,4)
  for(let s of [-1,1]){
   const path=t=>point(t,s*(.013+.172*sin((z+t)/9*PI)**2+.053*sin((z+t)*PI/3)**2),.023)
   cord(path,.0026,ice,6)
   const path2=t=>point(t,s*(.34*sin((z+t)*PI/9)**1.4+.01),.019)
   cord(path2,.0016,mint,6)
   let at=point(.25,0,.021)
   let dir=rad(a+s*.77)
   let tip=along(at,dir,(.074+.034*z)*(.87+.25*sin(PI*z/2)))
   drop(at,tip,.013,pearl,.53,4)
   for(let b=1;b<=4;b++){
    let start=mix(at,tip,b/5)
    drop(start,along(start,rad(a+s*1.57),.012+.008*z),.005,pearl,.44,4)
   }
   if(z>3)drop(point(0,s*.064,.027),point(.94,s*(.09+.012*z),.029),.008,prism)
  }
  if(z%2===0)gem(point(.55,0,.037),.036)
  if(z===7||z===8){
   const at=point(.07,.01,.014)
   for(let j=-2;j<=2;j++){
    const end=along(along(at,rad(a+j*.39),range(.06,.126)),up,range(.043,.145)*(1-.18*abs(j)))
    shard(at,end,.019,pearl)
   }
   glint(point(.85,0,.061),.052)
  }
 }
 const r=r1-.011
 if(z===7){
  circle([0,.024,0],side,near,r,ice,.005,88)
  circle([0,.025,0],side,near,r-.026,mint,.002,88)
 }
 for(let j=0;j<16;j++){
  const a=j*TAU/16+PI/16
  if(z>=5){
   let p=ring(a,r1-.082,.032)
   let v=rad(a+PI/2)
   drop(along(p,v,-.069),along(p,v,.069),.019,pearl)
   sphere(p,.014,moon,5,3)
  }
  for(let k=0;k<2;k++)sphere(ring(a+rand()*.40,range(r0,r1),.023),range(.003,.008),pick([moon,ice,lilac]),4,2)
 }
}
obj('Breaker',2)
for(let i=0;i<3;i++)circle([0,.044+i*.005,0],side,near,1-i*.028,i%2?mint:moon,.006-i*.0015,86)
for(let j=0;j<52;j++){
 let a=j*TAU/52
 drop(ring(a,.93,.039),ring(a,range(1.01,1.12),range(.054,.138)),.011,pearl,.42,4)
}
obj('Mist',3)
for(let j=0;j<48;j++){
 let a=TAU*j/48,p=ring(a,range(.72,1.02),range(.042,.115))
 haze(p,.36,a,.13)
}
obj('Seal',2)
for(let j=0;j<16;j++){
 const a=TAU*j/16
 drop(ring(a,.135,.041),ring(a,.21,.042),.011,pearl)
}
circle([0,.035,0],side,near,.149,ice,.004)
for(let i=0;i<2;i++){
 obj('Chimes'+i,2)
 for(let j=0;j<84;j++){
  let s=j%2?1:-1,t=rand(),p=arch(t,range(-.237,.235),range(-.194,.206),range(.085,.227))
  p[0]*=s
  glint(p,range(.009,.037))
 }
 obj('Bloom'+i,3)
 for(let j=0;j<32;j++){
  let p=arch(rand(),range(-.153,.153),range(-.194,.206),.09)
  p[0]*=j%2?1:-1
  haze(p,range(.052,.14))
 }
}
// Branching dendrites chase the moving boundary. Vary their lengths to break the circular silhouette.
for(let k=0;k<3;k++){
 obj('Tide'+k,1)
 for(let i=0;i<12;i++){
  let a=TAU*(i+k/3)/12
  let d=rad(a),v=rad(a+PI/2),l=range(.26,.59)
  let p=ring(a,.736,.043)
  fan(p,d,v,l,7,pearl)
  let end=along(p,d,l)
  for(let s of [-1,1]){
   let dir=rad(a+s*.47)
   fan(along(p,d,l*.34),dir,v,l*.51,4)
   drop(along(end,dir,-.09),along(end,up,range(.051,.14)),.019,pearl)
  }
  glint(end,.041)
 }
}
for(let j=0;j<2;j++){
 const sign=j===0?-1:1
 obj('Tips'+j)
 for(let k=0;k<34;k++){
  let t=k/33,x=.745+t*.59,h=.13+rand()*.38+.10*sin(3*t)
  let p=[sign*x,-.156+rand()*.074,.092+rand()*.074-(t>.64?.21:0)]
  const q=[x*sign+range(-.12,.12),h-.06,p[2]+range(-.08,.04)]
  shard(p,q,range(.019,.046),k%3?prism:pearl)
  if(k%3===0)glint(q,range(.017,.044))
 }
 obj('TipsMist'+j,3)
 for(let k=0;k<7;k++)haze([sign*(.76+.078*k),.072,.18],.195)
 obj('Veil'+j,5)
 const curtain=(u,v)=>{
  const t=(u-.5)*2
  return [t*2.03+.11*sin(5*u+j)*v, .67+.22*j+.43*sin(u*6.4+j*1.92)+.42*t*t+v*(1.6-.37*t*t),-1.14-.37*j+.26*cos(9*u+v*.27+j)]
 }
 for(let i=0;i<100;i++){
  const a=i/100,b=(i+1)/100
  quad(curtain(a,0),curtain(b,0),curtain(b,1),curtain(a,1),[a,1],[b,1],[b,0],[a,0])
 }
 obj('Spindrift'+j,1)
 for(let i=0;i<180;i++){
  const u=rand(),p=curtain(u,rand()*.6),r=range(.004,.019)
  if(i%3===0)glint(p,r)
  else drop(p,along(p,up,r*1.4),r*.19,pearl,.5,4)
 }
}
exportGLB('palais')
// Detail pieces and moving particles in the player's space.
obj('Seal',2)
for(let j=0;j<16;j++){
 const a=TAU*j/16
 drop(ring(a,.135,.041),ring(a,.21,.042),.011,pearl)
}
circle([0,.035,0],side,near,.149,ice,.004)

obj('Jewel',2);sphere(O,.0068,moon,18,14)
for(let j=0;j<2;j++){
 obj('Drift'+j,3)
 for(let i=0;i<436;i++){
  let p=[range(-2.65,2.65),range(0,3.8),range(-3.8,-.42)]
  haze(p,range(.004,.018),rand()*.86)
 }
 obj('Beacon'+j,3);haze(O,.30);haze(O,.22,PI/2);haze(O,.14)
 obj('Wake'+j,3)
 for(let i=0;i<94;i++){
  const a=TAU*rand(),p=ring(a,range(.03,.19),range(-.17,.16))
  haze(p,range(.006,.024),a)
 }
}
exportGLB('aether')
