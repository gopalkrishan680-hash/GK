// Cinematic 3D kit: sculpted models, planets, whole environments and film-style post processing.
import * as THREE from 'three';
import { EffectComposer } from 'three/addons/postprocessing/EffectComposer.js';
import { RenderPass } from 'three/addons/postprocessing/RenderPass.js';
import { UnrealBloomPass } from 'three/addons/postprocessing/UnrealBloomPass.js';
import { ShaderPass } from 'three/addons/postprocessing/ShaderPass.js';
import { OutputPass } from 'three/addons/postprocessing/OutputPass.js';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
import { MeshoptDecoder } from 'three/addons/libs/meshopt_decoder.module.js';

import { SCULPTS, BUILT, WORLDS } from './stage-names.js';
export { WORLDS };

const NOISE = `
float h31(vec3 p){p=fract(p*.1031);p+=dot(p,p.zyx+31.32);return fract((p.x+p.y)*p.z);}
float vn(vec3 p){vec3 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);
 return mix(mix(mix(h31(i),h31(i+vec3(1,0,0)),f.x),mix(h31(i+vec3(0,1,0)),h31(i+vec3(1,1,0)),f.x),f.y),
            mix(mix(h31(i+vec3(0,0,1)),h31(i+vec3(1,0,1)),f.x),mix(h31(i+vec3(0,1,1)),h31(i+vec3(1,1,1)),f.x),f.y),f.z);}
float fbm(vec3 p){float a=.5,s=0.;for(int i=0;i<5;i++){s+=a*vn(p);p=p*2.03+17.1;a*=.5;}return s;}
vec3 bump(vec3 n,vec3 vp,float h,float k){vec3 sx=dFdx(vp),sy=dFdy(vp),r1=cross(sy,n),r2=cross(n,sx);float d=dot(sx,r1);
 vec3 g=sign(d)*(clamp(dFdx(h),-.22,.22)*r1+clamp(dFdy(h),-.22,.22)*r2);return normalize(abs(d)*n-k*g);}`;
const smooth = (a, b, x) => { x = Math.min(1, Math.max(0, (x - a) / (b - a))); return x * x * (3 - 2 * x); };
const rnd = n => { const x = Math.sin(n * 127.1 + 311.7) * 43758.5453; return x - Math.floor(x); };
// value noise for terrain
const hash2 = (x, y) => rnd(x * 1.37 + y * 57.31);
function noise2(x, y) { const i = Math.floor(x), j = Math.floor(y); let f = x - i, g = y - j; f = f * f * (3 - 2 * f); g = g * g * (3 - 2 * g); return (hash2(i, j) * (1 - f) + hash2(i + 1, j) * f) * (1 - g) + (hash2(i, j + 1) * (1 - f) + hash2(i + 1, j + 1) * f) * g; }
const ridge = (x, y) => { let a = 1, s = 0; for (let i = 0; i < 6; i++) { s += a * (1 - Math.abs(2 * noise2(x, y) - 1)); x = x * 2.1 + 3.7; y = y * 2.1 + 9.2; a *= .48; } return s / 1.9; };

const MOVE = { still: 0, breathe: 1, swim: 2, sway: 3 };
const clock = { value: 0 };

export function sculptMaterial(move, size, live) {
  const m = new THREE.MeshStandardMaterial({ vertexColors: true });
  m.onBeforeCompile = s => {
    s.uniforms.uT = clock; s.uniforms.uMove = { value: MOVE[move] ?? 1 }; if (live) Object.assign(s.uniforms, live);
    s.vertexShader = s.vertexShader.replace('#include <common>', `#include <common>
attribute vec4 surf; varying vec4 vSurf; varying vec3 vObj, vN; uniform float uT, uMove;`)
      .replace('#include <begin_vertex>', `#include <begin_vertex>
vSurf=surf; vObj=position; vN=normal;
if(uMove>2.5){ float k=smoothstep(.25,1.,position.y); transformed.x+=k*.035*sin(uT*1.1+position.y*4.); transformed.z+=k*.03*sin(uT*.8+position.y*3.); }
else if(uMove>1.5){ float k=smoothstep(.35,-.6,position.x); transformed.z+=k*.13*sin(uT*2.4+position.x*6.); }
else if(uMove>.5){ float k=smoothstep(.3,1.,position.y); transformed.x+=k*.005*sin(uT*.9); transformed.z+=k*.006*sin(uT*1.3); }`);
    s.fragmentShader = s.fragmentShader.replace('#include <common>', `#include <common>
varying vec4 vSurf; varying vec3 vObj, vN;${NOISE}`)
      .replace('#include <color_fragment>', `#include <color_fragment>
float dt=vSurf.z, hh=0., bk=.0; vec3 ap=abs(vN);
if(dt>1.5&&dt<2.5){ vec2 q=(ap.y>max(ap.x,ap.z)?vObj.xz:ap.x>ap.z?vObj.zy:vObj.xy)*vec2(34.,40.); q.x+=.5*mod(floor(q.y),2.); vec2 c=fract(q)-vec2(.5,.1); float r=length(c*vec2(1.,.8)); hh=1.-smoothstep(.2,.62,r); diffuseColor.rgb*=.62+.6*hh; bk=.012; }
else if(dt>2.5&&dt<3.5){ hh=vn(vObj*vec3(210.,70.,210.)); bk=.0022; diffuseColor.rgb*=.82+.3*fbm(vObj*14.); }
else if(dt>3.5&&dt<4.5){ hh=fbm(vObj*vec3(70.,16.,70.)); bk=.014; diffuseColor.rgb*=.6+.75*hh; }
else if(dt>4.5){ hh=vn(vObj*vec3(95.,95.,4.)); bk=.004; }
else if(dt>.5){ hh=fbm(vObj*42.); bk=.0035; diffuseColor.rgb*=.78+.42*hh; }
diffuseColor.rgb*=mix(.32,1.,vSurf.w);`)
      .replace('#include <roughnessmap_fragment>', 'float roughnessFactor=clamp(vSurf.y+(hh-.5)*.18,.06,1.);\n#ifdef LIVE\nroughnessFactor=mix(roughnessFactor,.12,wet);\n#endif')
      .replace('#include <metalnessmap_fragment>', 'float metalnessFactor=vSurf.x;')
      .replace('#include <normal_fragment_maps>', `#include <normal_fragment_maps>
normal=bump(normal,-vViewPosition,hh,bk*${size.toFixed(3)});`);
  };
  if (live) {
    // a living face: the mouth opens and smiles, brows move, eyes blink. Positions are in metres on the figure at rest.
    m.defines = { ...m.defines, LIVE: 1 }; const plain = m.onBeforeCompile;
    m.onBeforeCompile = s => { plain(s);
      s.vertexShader = s.vertexShader.replace('#include <common>', `#include <common>
uniform float uSize, uFloor, uMouth, uSmile; varying vec3 vM;`).replace('vN=normal;', `vN=normal;
vec3 M=vec3(position.x/uSize,position.y/uSize-uFloor,position.z/uSize); vM=M; { vec3 q=vec3(M.x,(M.y-1.55)/1.12+1.58,M.z)/vec3(1.12,1.,1.12); float ax=abs(q.x), D=1.12*uSize;
 float mz=smoothstep(.045,.07,q.z)*step(q.y,1.70)*step(1.5,q.y), low=smoothstep(1.6525,1.6495,q.y)*smoothstep(1.55,1.62,q.y)*smoothstep(.066,.015,ax);
 transformed.y-=D*mz*uMouth*.016*low; transformed.y+=D*mz*uSmile*smoothstep(.026,.004,abs(q.y-1.651))*(ax*ax*7.-.0012); }`);
      s.fragmentShader = s.fragmentShader.replace('#include <common>', `#include <common>
uniform float uBlink, uGlow, uFlash, uBrow, uMouth, uLook, uSoft; uniform vec3 uSkin, uGlowColor, uHair, uLip; varying vec3 vM; float wet=0.;
float ink(float d){float w=fwidth(d)+1e-6;return clamp(.5-d/w,0.,1.);}`).replace('#include <color_fragment>', `#include <color_fragment>
{ vec3 q=vec3(vM.x,(vM.y-1.55)/1.12+1.58,vM.z)/vec3(1.12,1.,1.12); float ax=abs(q.x);
 if(q.z>.045&&vSurf.x<.5&&ax<.07&&q.y>1.62&&q.y<1.79){ vec3 c=diffuseColor.rgb; float sh=vSurf.w;
  // eyes
  float d=(ax-.0350)/(.0205+uSoft*.001), y=q.y-1.7185-d*.0012, a=max(0.,1.-d*d), top=.0112*pow(a,.62)*(1.+uSoft*.1), bot=-.0072*a, lid=mix(top,bot,uBlink);
  c=mix(c,c*.62,ink(abs(length(vec2((ax-.035)*.75,y-.003))-.0145)-.003)*.35);
  float in1=ink(-(.0205-abs(ax-.035)))*0.+ink(y-lid)*ink(bot-y)*step(abs(d),1.);
  vec2 e=vec2(q.x-sign(q.x)*.0345-uLook*.0045,y-.0012); float r=length(e); vec3 eye=vec3(.8,.76,.7)*mix(.55,1.,smoothstep(lid+.0005,lid-.0055,y));
  eye=mix(eye,mix(vec3(.2,.085,.03),vec3(.05,.02,.01),smoothstep(.0045,.0085,r)),ink(r-.0088)); eye=mix(eye,vec3(.004),ink(r-.0042)); eye=mix(eye,vec3(1.6),ink(length(e-vec2(-.003,.0036))-.0017));
  c=mix(c,eye,in1); wet=in1;
  float lash=ink(abs(y-lid-.0004)-(.0012+uSoft*.0006+.0008*smoothstep(-.6,1.,d)))*step(abs(d),1.04); c=mix(c,vec3(.012,.008,.006),lash);
  c=mix(c,c*.5,ink(abs(y-bot)-.0006)*step(abs(d),.9)*.7);
  // brows
  float u=(ax-.013)/.047, by=1.7475+.0085*sin(clamp(u,0.,1.)*2.3)-uBrow*(u-.45)*.012, th=(.0036-uSoft*.0011)*(1.-.65*smoothstep(.3,1.,u))*smoothstep(-.02,.1,u);
  if(u>-.02&&u<1.) c=mix(c,uHair,ink(abs(q.y-by)-th)*.94);
  // lips, and the dark between them that opens when the person speaks
  float m=ax/.0255, s=max(0.,1.-m*m), up=(.0070+uSoft*.001)*s*(1.-.22*exp(-ax*ax*90000.)), dn=.0088*pow(s,.8), z=q.y-1.651;
  if(q.y<1.675) { c=mix(c,uLip*mix(.75,1.05,smoothstep(.0,-.006,z)),ink(z-up)*ink(-dn-z)*step(m,1.)*.85); float gap=.0007+uMouth*.0021; c=mix(c,vec3(.02,.006,.005),ink(abs(z)-gap*(1.-m*m*.6))*step(m,1.)); c=mix(c,vec3(.75,.7,.62),ink(abs(z-.0009)-.0007)*step(m,.6)*smoothstep(.25,.6,uMouth)); }
  diffuseColor.rgb=c; } }`)
        .replace('#include <roughnessmap_fragment>', '#include <roughnessmap_fragment>')
        .replace('#include <emissivemap_fragment>', `#include <emissivemap_fragment>
totalEmissiveRadiance+=diffuseColor.rgb*uGlowColor*uGlow*(.35+.65*pow(1.-abs(normalize(vNormal).z),1.5))+uGlowColor*uFlash;`);
    };
  }
  m.customProgramCacheKey = () => 'sculpt' + size.toFixed(3) + (live ? 'live' : '');
  return m;
}

export function readSculpt(buf, tint) {
  const n = new DataView(buf).getUint32(0, true), h = JSON.parse(new TextDecoder().decode(new Uint8Array(buf, 4, n)));
  let o = 4 + n; const take = (T, c) => { const a = new T(buf, o, c); o += Math.ceil(a.byteLength / 4) * 4; return a; };
  const q = take(Int16Array, h.nv * 3), ix = take(h.wide ? Uint32Array : Uint16Array, h.ni), nor = take(Int8Array, h.nv * 3), mat = take(Uint8Array, h.nv), ao = take(Uint8Array, h.nv);
  const col = new Float32Array(h.nv * 3), surf = new Float32Array(h.nv * 4), pos = new Float32Array(h.nv * 3), cs = h.mats.map((m, i) => new THREE.Color(tint?.[i] || m[0]));
  for (let i = 0; i < pos.length; i++) pos[i] = q[i] / 32767 * h.big;
  for (let i = 0; i < h.nv; i++) { const m = h.mats[mat[i]] || h.mats[0]; cs[mat[i]]?.toArray(col, i * 3); surf.set([m[1], m[2], m[3], ao[i] / 255], i * 4); }
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.BufferAttribute(pos, 3)); g.setAttribute('normal', new THREE.BufferAttribute(nor, 3, true));
  g.setAttribute('color', new THREE.BufferAttribute(col, 3)); g.setAttribute('surf', new THREE.BufferAttribute(surf, 4)); g.setIndex(new THREE.BufferAttribute(ix, 1));
  if (h.rig) { const bone = take(Uint8Array, h.nv * 4), hold = take(Uint8Array, h.nv * 4); g.setAttribute('skinIndex', new THREE.BufferAttribute(bone, 4)); g.setAttribute('skinWeight', new THREE.BufferAttribute(hold, 4, true)); }
  return { g, h };
}

// ---- planets ----
const PLANETS = {
  earth: `float l=smoothstep(.5,.53,fbm(p*2.1+3.)+.12*fbm(p*9.)); float lat=abs(p.y); vec3 land=mix(vec3(.05,.13,.03),vec3(.32,.24,.11),smoothstep(.35,.65,fbm(p*5.+8.)));
 land=mix(land,vec3(.8),smoothstep(.72,.86,lat+.1*fbm(p*8.))); c=mix(vec3(.004,.03,.12),land,l); r=mix(.25,.9,l);
 vec3 w=p*2.6+vec3(uT*.012,0.,0.); float cl=smoothstep(.48,.72,fbm(w+1.6*fbm(w*1.6+4.))); c=mix(c,vec3(.95),cl*.92); r=mix(r,1.,cl); h=l*.3+cl;`,
  moon: `float f=fbm(p*3.); c=vec3(.33)*mix(.45,1.15,smoothstep(.35,.6,f)); for(int i=0;i<3;i++){float s=5.*pow(2.,float(i)); vec3 q=p*s,i3=floor(q); float w=.1+.3*h31(i3+40.); float d=length(fract(q)-.5-(1.-2.*w)*(vec3(h31(i3),h31(i3+9.),h31(i3+21.))-.5)); float k=smoothstep(w,w*.8,d); c*=1.-.25*k; h-=k*.3/float(i+1);} h+=f; r=.95;`,
  mars: `float f=fbm(p*2.4+1.),g=fbm(p*10.); c=mix(vec3(.36,.1,.035),vec3(.62,.27,.12),f*1.3)*(.7+.6*g); c=mix(c,vec3(.85),smoothstep(.9,.95,abs(p.y)+.06*g)); h=g; r=.95;`,
  farearth: `float l=smoothstep(.5,.515,fbm(p*5.+31.)+.1*fbm(p*40.)); vec3 land=mix(vec3(.05,.1,.03),vec3(.3,.22,.1),smoothstep(.35,.65,fbm(p*14.+8.))); c=mix(vec3(.006,.05,.2),land,l); r=mix(.3,.95,l);
 vec3 w=p*vec3(9.,9.,9.)+vec3(uT*.004,0.,0.); float cl=smoothstep(.46,.75,fbm(w+2.2*fbm(w*1.5+4.)))*(.55+.6*fbm(p*70.)); c=mix(c,vec3(.95),clamp(cl,0.,1.)); r=mix(r,1.,cl);`,
  jupiter: `float y=p.y*7.+.9*(fbm(p*vec3(3.,9.,3.)+vec3(uT*.02,0,0))-.5); float b=fbm(vec3(y*1.3,2.,5.)); c=mix(vec3(.42,.21,.1),vec3(.86,.74,.58),smoothstep(.3,.62,b)); c=mix(c,vec3(.95,.88,.78),smoothstep(.6,.75,vn(vec3(y*2.,0.,0.))));
 vec2 s=vec2(atan(p.x,p.z)-.6,(p.y+.33)*2.4); c=mix(c,vec3(.6,.16,.06),smoothstep(.34,.2,length(s))); r=.8;`,
  saturn: `float y=p.y*6.+.25*fbm(p*4.); c=mix(vec3(.55,.42,.25),vec3(.88,.76,.54),vn(vec3(y,1.,1.))); r=.85;`,
  venus: `float f=fbm(p*vec3(2.,5.,2.)+fbm(p*4.)); c=mix(vec3(.55,.33,.12),vec3(.9,.72,.42),f*1.2); r=.8;`,
  neptune: `float f=fbm(p*vec3(1.5,7.,1.5)+fbm(p*3.)*.5); c=mix(vec3(.02,.08,.42),vec3(.16,.42,.85),f*1.2); r=.7;`,
};
const STARS = { sun: '#ffb347', redgiant: '#ff5a2a', bluestar: '#8fb8ff' };

function planet(kind) {
  const g = new THREE.Group(), geo = kind === 'farearth' ? new THREE.SphereGeometry(.5, 320, 220) : new THREE.SphereGeometry(.5, 96, 64);
  if (STARS[kind]) {
    const mat = new THREE.ShaderMaterial({ uniforms: { uT: clock, col: { value: new THREE.Color(STARS[kind]) } }, vertexShader: 'varying vec3 p,n;void main(){p=position*2.;n=normalMatrix*normal;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}',
      fragmentShader: `varying vec3 p,n;uniform float uT;uniform vec3 col;${NOISE}void main(){vec3 q=p*4.;float f=fbm(q+fbm(q*1.7+uT*.12)*1.6+uT*.05);float e=pow(1.-abs(normalize(n).z),2.);gl_FragColor=vec4(col*(.5+2.3*f*f*2.+e*1.6),1.);}` });
    g.add(new THREE.Mesh(geo, mat)); return g;
  }
  const mat = new THREE.MeshStandardMaterial();
  mat.onBeforeCompile = s => {
    s.uniforms.uT = clock;
    s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\nvarying vec3 vP;').replace('#include <begin_vertex>', '#include <begin_vertex>\nvP=normalize(position);');
    s.fragmentShader = s.fragmentShader.replace('#include <common>', `#include <common>\nvarying vec3 vP;uniform float uT;${NOISE}`)
      .replace('#include <color_fragment>', `vec3 p=normalize(vP),c=vec3(.5);float r=.8,h=0.;${PLANETS[kind]}\ndiffuseColor.rgb=c;`)
      .replace('#include <roughnessmap_fragment>', 'float roughnessFactor=r;').replace('#include <normal_fragment_maps>', 'normal=bump(normal,-vViewPosition,h,.05);');
  };
  mat.customProgramCacheKey = () => 'planet' + kind;
  const ball = new THREE.Mesh(geo, mat); ball.castShadow = true; g.add(ball); g.userData.spin = ball;
  if (kind === 'earth' || kind === 'farearth' || kind === 'neptune' || kind === 'venus') g.add(new THREE.Mesh(new THREE.SphereGeometry(kind === 'farearth' ? .508 : .525, 96, 64), new THREE.ShaderMaterial({ transparent: true, blending: THREE.AdditiveBlending, side: THREE.BackSide, depthWrite: false, uniforms: { col: { value: new THREE.Color(kind === 'venus' ? '#ffc77a' : '#4f9dff') } },
    vertexShader: 'varying vec3 n,v;void main(){n=normalMatrix*normal;vec4 m=modelViewMatrix*vec4(position,1.);v=m.xyz;gl_Position=projectionMatrix*m;}', fragmentShader: 'varying vec3 n,v;uniform vec3 col;void main(){float d=abs(dot(normalize(n),normalize(v)));gl_FragColor=vec4(col*pow(smoothstep(0.,.42,d),2.)*.9,1.);}' })));
  if (kind === 'saturn') {
    const c = new OffscreenCanvas(512, 4), x = c.getContext('2d');
    for (let i = 0; i < 512; i++) { const a = i > 300 && i < 325 ? .05 : .35 + .6 * noise2(i * .06, 1); x.fillStyle = `rgba(${200 + 40 * rnd(i >> 3)},${175 + 30 * rnd(i >> 3)},130,${a})`; x.fillRect(i, 0, 1, 4); }
    const rg = new THREE.RingGeometry(.62, 1.15, 128, 1), p = rg.attributes.position, uv = rg.attributes.uv; for (let i = 0; i < p.count; i++) uv.setXY(i, (Math.hypot(p.getX(i), p.getY(i)) - .62) / .53, .5);
    const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace;
    const r = new THREE.Mesh(rg, new THREE.MeshStandardMaterial({ map: t, transparent: true, side: THREE.DoubleSide, roughness: 1 })); r.rotation.x = -1.2; r.rotation.y = .22; g.add(r);
  }
  return g;
}

export const soft = (() => { let t; return () => { if (t) return t; const c = new OffscreenCanvas(64, 64), x = c.getContext('2d'), g = x.createRadialGradient(32, 32, 0, 32, 32, 32); g.addColorStop(0, '#fff'); g.addColorStop(.3, 'rgba(255,255,255,.55)'); g.addColorStop(1, 'rgba(255,255,255,0)'); x.fillStyle = g; x.fillRect(0, 0, 64, 64); return t = new THREE.CanvasTexture(c); }; })();
export function points(n, place, { size = .1, color = '#fff', opacity = 1, add = true, bright = 1 } = {}) {
  const p = new Float32Array(n * 3), c = new Float32Array(n * 3), col = new THREE.Color();
  for (let i = 0; i < n; i++) { const [x, y, z, k] = place(i); p.set([x, y, z], i * 3); col.set(k || color).multiplyScalar(bright).toArray(c, i * 3); }
  const g = new THREE.BufferGeometry(); g.setAttribute('position', new THREE.BufferAttribute(p, 3)); g.setAttribute('color', new THREE.BufferAttribute(c, 3));
  const m = new THREE.Points(g, new THREE.PointsMaterial({ size, map: soft(), vertexColors: true, transparent: true, opacity, depthWrite: false, blending: add ? THREE.AdditiveBlending : THREE.NormalBlending }));
  m.frustumCulled = false; return m;
}
function galaxy() {
  const g = new THREE.Group();
  const p = points(26000, i => {
    const core = rnd(i + .3) < .28, r = core ? Math.abs(rnd(i) + rnd(i + 7) - 1) * .16 : .06 + .44 * rnd(i) ** .8, arm = Math.floor(rnd(i + 11) * 2) * Math.PI, spread = (rnd(i + 5) + rnd(i + 6) - 1) * (core ? 6 : .75);
    const a = arm + r * 13 + spread, c = core ? ['#ffe2b0', '#ffd08a'][i % 2] : ['#8fb4ff', '#b8ccff', '#ff9fc4', '#6f8fff'][Math.floor(rnd(i + 21) * 4)];
    return [Math.cos(a) * r, (rnd(i + 31) + rnd(i + 32) - 1) * (core ? .06 * (1 - r * 4) : .012), Math.sin(a) * r, c];
  }, { size: .012, bright: 1.3, opacity: .8 });
  const core = points(1, () => [0, 0, 0], { size: .3, color: '#ffd9a0', bright: .9 });
  const disc = new THREE.Group(); disc.add(p, core); disc.position.y = .5; disc.rotation.x = .75; g.add(disc); g.userData.spin = p; return g;
}
function pillar() {
  const g = new THREE.Group();
  for (const [r, k, s] of [[.05, 5, 1], [.085, 1.3, 2.1], [.15, .35, 3.7]]) {
    const m = new THREE.Mesh(new THREE.CylinderGeometry(r, r, 60, 48, 1, true), new THREE.ShaderMaterial({ transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, uniforms: { uT: clock, k: { value: k }, s: { value: s } },
      vertexShader: 'varying vec3 n,p;void main(){p=position;n=normalMatrix*normal;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}',
      fragmentShader: `varying vec3 n,p;uniform float uT,k,s;${NOISE}void main(){float e=pow(abs(normalize(n).z),1.6);float f=fbm(vec3(p.x*30.,p.y*5.-uT*3.*s,p.z*30.)*(.6+.2*s));vec3 c=mix(vec3(1.,.22,.03),vec3(1.,.82,.45),smoothstep(.3,.7,f*e*1.4));gl_FragColor=vec4(c*k*e*smoothstep(.18,.75,f+e*.35),1.);}` }));
    g.add(m);
  }
  g.add(points(700, i => { const a = rnd(i) * 6.28, r = .05 + rnd(i + 3) * .35; return [Math.cos(a) * r, rnd(i + 9) * 6 - 2, Math.sin(a) * r]; }, { size: .02, color: '#ffb45a', bright: 3 }));
  g.userData.rise = g.children[3]; return g;
}
function rockCone(color, metal) {
  const geo = new THREE.CylinderGeometry(0, .42, 1, 220, 200, true), p = geo.attributes.position;
  for (let i = 0; i < p.count; i++) {
    const x = p.getX(i), y = p.getY(i) + .5, z = p.getZ(i), a = Math.atan2(z, x), r = .42 * (1 - y) ** 1.25 + .012 * (1 - y);
    const n = ridge(a * 1.9 + 20, y * 2.6) + .35 * ridge(Math.cos(a) * 6 + 40, Math.sin(a) * 6 + y * 5), k = r * (.62 + .62 * n);
    p.setXYZ(i, Math.cos(a) * k, y * 1.0, Math.sin(a) * k);
  }
  geo.computeVertexNormals();
  const n = p.count, col = new Float32Array(n * 3), surf = new Float32Array(n * 4), c = new THREE.Color(color);
  for (let i = 0; i < n; i++) { c.toArray(col, i * 3); surf.set([metal, .45, 4, 1], i * 4); }
  geo.setAttribute('color', new THREE.BufferAttribute(col, 3)); geo.setAttribute('surf', new THREE.BufferAttribute(surf, 4));
  const m = new THREE.Mesh(geo, sculptMaterial('still', 1)); m.castShadow = m.receiveShadow = true; const g = new THREE.Group(); g.add(m); return g;
}
function windowTexture(seed = 0) {
  const c = new OffscreenCanvas(128, 256), x = c.getContext('2d'); x.fillStyle = '#000'; x.fillRect(0, 0, 128, 256);
  for (let j = 0; j < 32; j++) for (let i = 0; i < 12; i++) if (rnd(i * 7 + j * 131 + seed) > .7) { x.fillStyle = ['#ffcf87', '#ffe3b8', '#bcd6ff'][Math.floor(rnd(i + j * 17 + seed) * 3)]; x.globalAlpha = .35 + .65 * rnd(i * 3 + j + seed); x.fillRect(i * 10.6 + 2, j * 8 + 2, 7, 4); }
  const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; t.wrapS = t.wrapT = THREE.RepeatWrapping; return t;
}
function tower() {
  const g = new THREE.Group(), mat = new THREE.MeshStandardMaterial({ color: '#5f7f9c', metalness: .7, roughness: .25, emissive: '#fff', emissiveMap: windowTexture(3), emissiveIntensity: .8 });
  for (let i = 0; i < 9; i++) for (let a = 0; a < 3; a++) { const h = .86 * (1 - i / 12) * (1 - a * .06), r = .012 + i * .0045, t = a * 2.094 + i * .3; const m = new THREE.Mesh(new THREE.CylinderGeometry(.018, .02, h, 10), mat); m.position.set(Math.cos(t) * r, h / 2, Math.sin(t) * r); m.castShadow = true; g.add(m); }
  const s = new THREE.Mesh(new THREE.ConeGeometry(.012, .3, 10), mat); s.position.y = .85; g.add(s); return g;
}


// ---- environments ----
// sky: [zenith, horizon, below], sun: [direction, colour, size], light: key-light colour and strength
const W = {
  sunset: { sky: ['#33222e', '#e8781f', '#5a2a10'], sun: [[-.28, .2, -1], '#ffcf80', .045], clouds: ['#ffb060', .55], key: ['#ffbe78', 2.6, [-6, 7, 9]], rim: ['#ff9a3c', 6], fog: ['#c8701f', 40, 210], ground: 'grass', tint: '#6b3d12', dust: '#ffd08a' },
  mountains: { sky: ['#5b6f8c', '#d9c3a8', '#4a4642'], sun: [[.7, .42, -.6], '#ffe6c0', .035], clouds: ['#fff1de', .6], key: ['#ffe3bd', 3.2, [8, 10, 8]], rim: ['#ffd9a0', 4], fog: ['#a89a8d', 30, 190], ground: 'hills', tint: '#4b4a3c', dust: '#fff0d8' },
  snow: { sky: ['#1f4d8f', '#e8c9c4', '#b8c4d8'], sun: [[-.7, .3, -.7], '#ffe9cf', .035], clouds: ['#ffe8e0', .35], key: ['#fff0dc', 3.4, [-8, 9, 7]], rim: ['#ffd2b8', 4], fog: ['#c5cbdc', 35, 220], ground: 'snow', tint: '#dfe7f5', dust: '#ffffff' },
  city: { sky: ['#070a1e', '#2c2f5e', '#07080f'], sun: [[.5, .5, -.8], '#b8c8ff', .02], clouds: ['#5560a0', .5], stars: .4, key: ['#ffd3a0', 2.8, [6, 7, 10]], rim: ['#6f8cff', 6], fog: ['#161a36', 35, 180], ground: 'city', tint: '#1a1c28', dust: '#ffcf87' },
  forest: { sky: ['#4c4526', '#c79a4a', '#3a3015'], sun: [[0, .22, -1], '#ffe49a', .035], clouds: ['#fff0c0', .3], key: ['#ffe0a0', 2.2, [-5, 8, 8]], rim: ['#ffe9a8', 7], fog: ['#8a6f34', 20, 130], ground: 'forest', tint: '#3d3418', dust: '#fff2b0' },
  desert: { sky: ['#40527c', '#f2b077', '#8a5a34'], sun: [[.6, .18, -.8], '#ffe0b0', .05], clouds: ['#ffd9b8', .3], key: ['#ffd7a0', 3.2, [8, 7, 8]], rim: ['#ffb070', 5], fog: ['#d69a68', 45, 220], ground: 'dunes', tint: '#b97f45', dust: '#ffdcaa' },
  ocean: { sky: ['#2a0f14', '#e2622a', '#200a08'], sun: [[-.3, .1, -1], '#ffc27a', .07], clouds: ['#ff8a50', .55], stars: .2, key: ['#ffc890', 2.8, [-6, 8, 9]], rim: ['#ff8a40', 6], fog: ['#7a3320', 45, 230], ground: 'water', tint: '#0b1c2c', dust: '#ffb878' },
  underwater: { sky: ['#1f8f98', '#0a4a56', '#021318'], sun: [[.1, 1, -.2], '#c8fff4', .12], clouds: ['#5fd8d0', .35], key: ['#c4fff0', 2.6, [3, 14, 7]], rim: ['#4fe0e0', 4], fog: ['#063c48', 22, 120], ground: 'seabed', tint: '#123c3c', dust: '#c8fff0', rays: '#8ff5e8' },
  clouds: { sky: ['#0c2a5c', '#e0a88a', '#b8a8b4'], sun: [[.6, .25, -.8], '#fff0d0', .05], clouds: ['#ffffff', .3], key: ['#ffeacc', 3.4, [7, 9, 8]], rim: ['#ffc9a0', 5], fog: ['#b09aa6', 40, 190], ground: 'puffs', tint: '#ffffff', dust: '#ffffff' },
  orbit: { sky: ['#010206', '#020410', '#010206'], stars: 1, key: ['#fff1dc', 4, [-8, 6, 9]], rim: ['#7fb4ff', 7], fog: null, ground: 'earth', dust: '#bcd4ff' },
  space: { sky: ['#02030a', '#070b20', '#04020c'], stars: 1, nebula: ['#2c3f9a', '#7a2f86', .55], key: ['#ffe9c8', 4, [-8, 6, 9]], rim: ['#8fa8ff', 6], fog: null, ground: null, dust: '#cfdcff' },
  nebula: { sky: ['#0a0418', '#1c0a34', '#060210'], stars: 1, nebula: ['#c0508a', '#4a5ae0', 1.15], key: ['#ffe0c0', 3.8, [-8, 6, 9]], rim: ['#ff9ad0', 7], fog: null, ground: null, dust: '#ffd0ea' },
  temple: { sky: ['#0a0612', '#3c1608', '#0a0504'], sun: [[0, .1, -1], '#ff8a2a', .1], clouds: ['#c04a10', .4], stars: .3, key: ['#ffc27a', 3, [-6, 8, 9]], rim: ['#ff7a20', 8], fog: ['#2c1108', 26, 110], ground: 'temple', tint: '#2a1a12', dust: '#ffae50' },
  riverbank: { sky: ['#22508c', '#e8a868', '#7a6a50'], sun: [[-.42, .17, -1], '#ffdf9a', .06], clouds: ['#fff0d0', .55], key: ['#ffe2b0', 3.1, [-6, 8, 9]], rim: ['#ffc873', 7], fog: ['#c08c5c', 60, 300], ground: 'river', tint: '#6d5c36', dust: '#ffe9b0' },
  ashram: { sky: ['#4f8fc0', '#e6e6b8', '#4a5a30'], sun: [[.5, .45, -1], '#fff2c8', .04], clouds: ['#ffffff', .5], key: ['#fff0cc', 3.2, [6, 10, 8]], rim: ['#fff0b0', 5], fog: ['#b7c79a', 35, 190], ground: 'grove', tint: '#47602a', dust: '#fffbd0' },
  palace: { sky: ['#2a1a2c', '#e09a50', '#2a1408'], sun: [[0, .16, -1], '#ffd490', .07], clouds: ['#ffc080', .5], key: ['#ffe0b0', 3.3, [-6, 9, 10]], rim: ['#ffb050', 7], fog: ['#7a4a26', 40, 170], ground: 'palace', tint: '#8a3a22', dust: '#ffe0a0' },
  heaven: { sky: ['#123c8c', '#e8a878', '#a08890'], sun: [[.42, .3, -1], '#ffe8b8', .05], clouds: ['#ffe8d0', .5], key: ['#fff0d0', 2.7, [-7, 9, 9]], rim: ['#ffe0a0', 7], fog: ['#b88c80', 45, 210], ground: 'heaven', tint: '#f4ead8', dust: '#fff4c0' },
  battlefield: { sky: ['#3a2020', '#d8793a', '#4a2412'], sun: [[-.35, .13, -1], '#ffb060', .07], clouds: ['#ff9a50', .85], key: ['#ffc890', 2.9, [-6, 7, 9]], rim: ['#ff8a40', 8], fog: ['#a8602e', 30, 150], ground: 'field', tint: '#7a4e2c', dust: '#ffc080' },
  dream: { sky: ['#1a0f3a', '#c06a40', '#4a2050'], sun: [[0, .25, -1], '#ffd890', .075], clouds: ['#ffb070', .7], stars: .8, key: ['#ffd9a0', 3, [-6, 8, 9]], rim: ['#ffb050', 8], fog: ['#7a3a50', 40, 180], ground: 'puffs', tint: '#ffffff', dust: '#ffd890' },
  storm: { sky: ['#0a1018', '#4a5a68', '#0c1216'], sun: [[.2, .3, -1], '#8fa6b8', .05], clouds: ['#8898a8', 1], key: ['#c8dcf0', 2.4, [-7, 9, 8]], rim: ['#a8d0ff', 7], fog: ['#2c3842', 25, 130], ground: 'hills', tint: '#262c2e', dust: '#c8dcf0', flash: true },
};

function skyMaterial(w) {
  const v = d => new THREE.Vector3(...d).normalize(), c = x => new THREE.Color(x || '#000');
  return new THREE.ShaderMaterial({ side: THREE.BackSide, depthWrite: false, uniforms: { a: { value: c(w.sky[0]) }, b: { value: c(w.sky[1]) }, g: { value: c(w.sky[2]) }, sd: { value: v(w.sun?.[0] || [0, 1, 0]) }, sc: { value: c(w.sun?.[1]) }, ss: { value: w.sun?.[2] || 0 }, cc: { value: c(w.clouds?.[0]) }, ca: { value: w.clouds?.[1] || 0 }, st: { value: w.stars || 0 }, n1: { value: c(w.nebula?.[0]) }, n2: { value: c(w.nebula?.[1]) }, na: { value: w.nebula?.[2] || 0 } },
    vertexShader: 'varying vec3 d;void main(){d=position;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}',
    fragmentShader: `varying vec3 d;uniform vec3 a,b,g,sd,sc,cc,n1,n2;uniform float ss,ca,st,na;${NOISE}
void main(){vec3 p=normalize(d);float y=p.y;vec3 c=y>0.?mix(b,a,pow(clamp(y*1.35,0.,1.),.62)):mix(b,g,pow(clamp(-y*3.,0.,1.),.5));
float m=max(dot(p,sd),0.);
if(ca>0.&&y>-.02){vec3 q=vec3(p.xz/(y+.16)*1.1,1.);float f=fbm(q+fbm(q*1.7)*.9);float k=smoothstep(.46,.78,f)*ca*smoothstep(-.01,.14,y);float lit=.35+.9*pow(m,3.)+.35*smoothstep(.75,.45,f);c=mix(c,cc*lit,k);}
if(ss>0.){c+=sc*(pow(m,900.*.06/ss)*1.2+pow(m,28.)*.38+pow(m,5.)*.16);c+=sc*4.*smoothstep(1.-ss*ss*.5,1.-ss*ss*.36,m);}
if(na>0.){float f=fbm(p*2.2+fbm(p*3.4)*1.4),e=fbm(p*3.+9.);c+=na*(n1*pow(smoothstep(.42,.8,f),1.4)*1.3+n2*pow(smoothstep(.45,.85,e),1.5)*1.2);c*=.55+.8*fbm(p*7.);}
if(st>0.&&y>-1.){for(int i=0;i<3;i++){float s=i==0?70.:i==1?130.:230.;vec3 q=p*s,i3=floor(q);float r=h31(i3+float(i)*7.);if(r>.965){vec3 o=vec3(h31(i3+1.),h31(i3+2.),h31(i3+3.))*.6+.2;float k=smoothstep(.17,.0,length(fract(q)-o));c+=st*k*(r-.965)*60.*mix(vec3(.65,.78,1.),vec3(1.,.82,.6),h31(i3+5.));}}}
gl_FragColor=vec4(c,1.);}` });
}

export class Stage {
  constructor(width, height, files = {}, models = {}) {
    this.gl = new THREE.WebGLRenderer({ canvas: new OffscreenCanvas(width, height), antialias: false, preserveDrawingBuffer: true, powerPreference: 'high-performance' });
    this.gl.setSize(width, height, false);
    this.gl.shadowMap.enabled = true; this.gl.shadowMap.type = THREE.PCFSoftShadowMap; this.gl.toneMapping = THREE.ACESFilmicToneMapping;
    this.files = files; this.raw = models; this.cache = {}; this.skies = {};
    this.composer = new EffectComposer(this.gl, new THREE.WebGLRenderTarget(width, height, { type: THREE.HalfFloatType, samples: 4 }));
    this.pass = new RenderPass(new THREE.Scene(), new THREE.PerspectiveCamera());
    this.bloom = new UnrealBloomPass(new THREE.Vector2(width / 2, height / 2), .5, .7, .92);
    this.grade = new ShaderPass({ uniforms: { tDiffuse: { value: null }, uT: { value: 0 }, dark: { value: 0 }, blur: { value: 0 } }, vertexShader: 'varying vec2 u;void main(){u=uv;gl_Position=vec4(position.xy,0.,1.);}',
      fragmentShader: `varying vec2 u;uniform sampler2D tDiffuse;uniform float uT,dark,blur;float h(vec2 p){return fract(sin(dot(p,vec2(12.9898,78.233)))*43758.5453);}
void main(){vec2 c=u-.5;vec3 o=vec3(0.);if(blur>.001){for(int i=0;i<10;i++){float k=1.-blur*(float(i)+h(u+uT))*.02;o+=texture2D(tDiffuse,.5+c*k).rgb;}o/=10.;}else o=texture2D(tDiffuse,u).rgb;
float l=dot(o,vec3(.3,.6,.1));o=mix(vec3(l),o,1.08);o*=mix(vec3(.94,.98,1.07),vec3(1.05,1.,.93),smoothstep(.0,.6,l));o*=1.-smoothstep(.28,.95,length(c*vec2(1.05,.95)))*.72;o*=1.-dark;o+=(h(u*7.+fract(uT*3.7))-.5)*.012;gl_FragColor=vec4(max(o,0.),1.);}` });
    this.composer.addPass(this.pass); this.composer.addPass(this.bloom); this.composer.addPass(this.grade); this.composer.addPass(new OutputPass());
  }
  get canvas() { return this.gl.domElement; }

  // Files the user imported: GLB models and pictures are decoded once, before the first frame.
  async load(names) {
    for (const n of names) {
      const f = this.files[n];
      if (!f) throw new Error(`File "${n}" is not in this project. Add it in the Files tab.`);
      if (/\.(glb|gltf)$/i.test(n)) this.cache['file:' + n] = await new GLTFLoader().setMeshoptDecoder(MeshoptDecoder).parseAsync(f.slice(0), '').catch(e => { throw new Error(`Could not read ${n}: ${e.message}. Draco-compressed GLB files are not supported.`); });
      else this.cache['file:' + n] = await createImageBitmap(new Blob([f]), { imageOrientation: 'flipY' }).catch(() => { throw new Error(`${n} is not a picture or GLB model`); });
    }
  }

  // Returns a group whose measured side (height or length) is exactly 1, standing on y = 0.
  model(name) {
    const out = new THREE.Group(); let box, axis = 'height';
    if (name.startsWith('file:')) {
      const f = this.cache[name];
      if (!f) throw new Error(`File "${name.slice(5)}" is not loaded`);
      let o;
      if (f.scene) {
        o = f.scene;
        o.traverse(m => { if (m.isMesh) { m.castShadow = m.receiveShadow = true; m.frustumCulled = false; } });
        if (f.animations?.length) { const mx = new THREE.AnimationMixer(o); mx.clipAction(f.animations[0]).play(); out.userData.mixer = mx; }
      } else {
        const t = new THREE.Texture(f); t.colorSpace = THREE.SRGBColorSpace; t.flipY = false; t.needsUpdate = true; t.anisotropy = 4;
        o = new THREE.Mesh(new THREE.PlaneGeometry(f.width / f.height, 1), new THREE.MeshBasicMaterial({ map: t, transparent: true, alphaTest: .02, side: THREE.DoubleSide, color: '#d8d8d8' }));
        out.userData.billboard = true;
      }
      const b = new THREE.Box3().setFromObject(o), s = b.getSize(new THREE.Vector3()), k = 1 / (s.y || 1), c = b.getCenter(new THREE.Vector3());
      const w = new THREE.Group(); w.add(o); w.scale.setScalar(k); w.position.set(-c.x * k, -b.min.y * k, -c.z * k); out.add(w);
      box = [[-s.x * k / 2, 0, -s.z * k / 2], [s.x * k / 2, 1, s.z * k / 2]];
    } else if (SCULPTS.includes(name)) {
      if (!this.raw[name]) throw new Error(`Model "${name}" was not loaded`);
      const { g, h } = this.cache[name] ??= readSculpt(this.raw[name]);
      const m = new THREE.Mesh(g, sculptMaterial(h.move, 1)); m.castShadow = m.receiveShadow = true; m.frustumCulled = false; out.add(m); box = [h.min, h.max]; axis = h.axis;
    } else if (PLANETS[name] || STARS[name]) { const p = planet(name); p.position.y = .5; out.add(p); out.userData.spin = p.userData.spin; const r = name === 'saturn' ? 1.15 : .5; box = [[-r, 0, -r], [r, 1, r]]; axis = 'diameter'; }
    else if (name === 'galaxy') { const p = galaxy(); out.add(p); out.userData.spin = p.userData.spin; box = [[-.5, .15, -.5], [.5, .85, .5]]; axis = 'diameter'; }
    else if (name === 'pillar') { const p = pillar(); out.add(p); out.userData.rise = p.userData.rise; box = [[-.15, 0, -.15], [.15, 1, .15]]; }
    else if (name === 'tower') { out.add(tower()); box = [[-.08, 0, -.08], [.08, 1, .08]]; }
    else if (name === 'mountain' || name === 'goldmountain') { out.add(name === 'mountain' ? rockCone('#6d6a66', 0) : rockCone('#d99a2e', .85)); box = [[-.42, 0, -.42], [.42, 1, .42]]; }
    else throw new Error(`Model "${name}" does not exist. Use one of: ${[...SCULPTS, ...BUILT].join(', ')} or file:NAME`);
    out.userData.box = box; out.userData.axis = axis; return out;
  }

  // real size in metres of a sculpted thing
  sizeOf(name) { const { h } = this.cache[name] ??= readSculpt(this.raw[name]); return 1 / h.scale; }

  // A person with bones (see actor.js). tint recolours materials, so that one figure can play several people.
  person(model, tint) {
    if (!this.raw[model]) throw new Error(`Model "${model}" was not loaded`);
    const key = 'person:' + model + JSON.stringify(tint || 0); return this.cache[key] ??= readSculpt(this.raw[model], tint);
  }

  sky(name) {
    return this.skies[name] ??= (() => {
      const w = W[name], s = new THREE.Scene(), dome = new THREE.Mesh(new THREE.SphereGeometry(50, 48, 32), skyMaterial(w)); s.add(dome);
      const rt = new THREE.WebGLCubeRenderTarget(1024, { type: THREE.HalfFloatType, generateMipmaps: false }), tm = this.gl.toneMapping; this.gl.toneMapping = THREE.NoToneMapping;
      new THREE.CubeCamera(.1, 100, rt).update(this.gl, s);
      // reflections also need light sources, otherwise gold looks black in dark worlds
      const box = (c, k, p, z) => { const m = new THREE.Mesh(new THREE.PlaneGeometry(z, z * 1.6), new THREE.MeshBasicMaterial({ color: new THREE.Color(c).multiplyScalar(k), side: THREE.DoubleSide })); m.position.set(...p); m.lookAt(0, 0, 0); s.add(m); };
      box(w.key[0], 5, [-14, 9, 14], 9); box(w.rim[0], 4, [15, 6, -9], 9); box('#ffffff', 1.2, [12, 4, 14], 6);
      const pm = new THREE.PMREMGenerator(this.gl), env = pm.fromScene(s, .02, .1, 100).texture; pm.dispose(); this.gl.toneMapping = tm;
      return { bg: rt.texture, env };
    })();
  }

  // Builds an environment. unit = how many scene units one real metre is (keeps buildings and trees to scale).
  world(name, scene, { unit = 1, seed = 1 } = {}) {
    const w = W[name]; if (!w) throw new Error(`World "${name}" does not exist. Use one of: ${WORLDS.join(', ')}`);
    const { bg, env } = this.sky(name); scene.background = bg; scene.environment = env; scene.environmentIntensity = .75;
    if (w.fog) scene.fog = new THREE.Fog(w.fog[0], w.fog[1], w.fog[2]);
    const key = new THREE.DirectionalLight(w.key[0], w.key[1]); key.position.set(...w.key[2]).multiplyScalar(2.5); key.castShadow = true; key.shadow.mapSize.set(2048, 2048); key.shadow.bias = -.0004; key.shadow.normalBias = .04; Object.assign(key.shadow.camera, { left: -13, right: 13, top: 14, bottom: -12, near: 1, far: 70 });
    const rim = new THREE.DirectionalLight(w.rim[0], w.rim[1]); rim.position.set(9, 9, -14);
    const rim2 = new THREE.DirectionalLight(w.rim[0], w.rim[1] * .5); rim2.position.set(-12, 5, -10); scene.add(key, rim, rim2);
    const ticks = [], G = w.ground, add = o => { scene.add(o); return o; };

    const terrain = (size, seg, f, mat) => {
      const g = new THREE.PlaneGeometry(size, size, seg, seg); g.rotateX(-Math.PI / 2); const p = g.attributes.position;
      for (let i = 0; i < p.count; i++) p.setY(i, f(p.getX(i), p.getZ(i))); g.computeVertexNormals();
      const m = add(new THREE.Mesh(g, mat)); m.receiveShadow = true; return m;
    };
    const rough = (color, k = .5, scale = .8, o = {}) => {
      const m = new THREE.MeshStandardMaterial({ color, roughness: 1, ...o });
      m.onBeforeCompile = s => { s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\nvarying vec3 vW;').replace('#include <begin_vertex>', '#include <begin_vertex>\nvW=position;');
        s.fragmentShader = s.fragmentShader.replace('#include <common>', `#include <common>\nvarying vec3 vW;${NOISE}`).replace('#include <color_fragment>', `#include <color_fragment>\nfloat fd=length(vViewPosition),nf=smoothstep(70.,12.,fd); float hh=fbm(vW*${(scale * .35).toFixed(3)})*.6+mix(.5,vn(vW*${(scale * 3).toFixed(3)})*.6+vn(vW*${(scale * 8).toFixed(3)})*.4,nf)*.4; diffuseColor.rgb*=.4+1.2*hh;`).replace('#include <normal_fragment_maps>', `normal=bump(normal,-vViewPosition,hh,${k.toFixed(3)}*nf);`); };
      m.customProgramCacheKey = () => 'rough2' + k + scale; return m;
    };
    const water = (size, y, z) => {
      const m = new THREE.MeshStandardMaterial({ color: G === 'river' ? '#2c4a50' : w.tint, metalness: .35, roughness: .16 });
      m.onBeforeCompile = s => { s.uniforms.uT = clock; s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\nvarying vec3 vW;').replace('#include <begin_vertex>', '#include <begin_vertex>\nvW=position;');
        s.fragmentShader = s.fragmentShader.replace('#include <common>', `#include <common>\nvarying vec3 vW;uniform float uT;${NOISE}`).replace('#include <normal_fragment_maps>', 'float fd=length(vViewPosition);float hh=vn(vec3(vW.xz*vec2(.35,.8)+uT*.12,uT*.4))+.4*vn(vec3(vW.xz*vec2(1.1,2.)-uT*.2,uT*.6))*smoothstep(60.,10.,fd);normal=bump(normal,-vViewPosition,hh,.5*smoothstep(90.,8.,fd));'); };
      m.customProgramCacheKey = () => 'water'; const g = new THREE.PlaneGeometry(...size); g.rotateX(-Math.PI / 2); const o = add(new THREE.Mesh(g, m)); o.position.set(0, y, z); o.receiveShadow = true;
    };
    const flatNear = (x, z, r = 11) => smooth(r, r * 3.2, Math.hypot(x, z));
    if (['grass', 'hills', 'forest', 'dunes', 'snow', 'seabed', 'river', 'grove', 'field'].includes(G)) {
      const amp = { river: 1, grove: 3, field: 3, grass: 2.2, hills: 34, forest: 3, dunes: 9, snow: 42, seabed: 10 }[G];
      const f = (x, z) => (G === 'dunes' ? 1 - Math.abs(Math.sin(x * .03 + noise2(x * .02 + 9, z * .02) * 5)) + .4 * noise2(x * .05, z * .05) : ['grass', 'forest', 'river', 'grove', 'field'].includes(G) ? noise2(x * .03 + 5, z * .03) : (ridge(x * .011 + 13 + seed, z * .011 + 7) ** 2.2 + .22 * ridge(x * .05, z * .05))) * amp * flatNear(x, z, G === 'hills' || G === 'snow' ? 15 : 9) + noise2(x * .5, z * .5) * .14 - .1 - (G === 'hills' || G === 'snow' ? 1.5 * flatNear(x, z) : 0) - (G === 'river' ? 5 * smooth(-11, -20, z) * (1 - smooth(-95, -110, z)) - 12 * smooth(-105, -190, z) * noise2(x * .02 + 4, 3) : 0);
      terrain(420, 230, f, rough(w.tint, G === 'snow' ? .5 : .7, .35));
      if (G === 'river' || G === 'grove' || G === 'field') this.scatter(G, f, add, ticks, rough);
      if (G === 'river') water([500, 100], -1.6, -62);
      if (G === 'grass') {
        const b = new THREE.PlaneGeometry(.05, 1, 1, 3); b.translate(0, .5, 0); const p = b.attributes.position; for (let i = 0; i < p.count; i++) { const y = p.getY(i); p.setX(i, p.getX(i) * (1 - y * .9)); p.setZ(i, y * y * .3); }
        const mat = new THREE.MeshStandardMaterial({ color: '#b8741f', roughness: 1, side: THREE.DoubleSide });
        mat.onBeforeCompile = s => { s.uniforms.uT = clock; s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\nuniform float uT;').replace('#include <begin_vertex>', '#include <begin_vertex>\nvec3 ip=instanceMatrix[3].xyz; transformed.x+=position.y*position.y*.28*sin(uT*1.6+ip.x*.35+ip.z*.2);'); };
        const im = new THREE.InstancedMesh(b, mat, 15000), M = new THREE.Matrix4(), q = new THREE.Quaternion(), e = new THREE.Euler();
        for (let i = 0; i < 15000; i++) { const r = 2.5 + rnd(i) ** .75 * 58, a = rnd(i + 5e4) * 6.283, x = Math.cos(a) * r, z = Math.sin(a) * r, h = .5 + rnd(i + 9e4) * 1.15; M.compose(new THREE.Vector3(x, f(x, z) - .05, z), q.setFromEuler(e.set(0, rnd(i + 3e4) * 3, 0)), new THREE.Vector3(1.3, h, 1.3)); im.setMatrixAt(i, M); }
        im.frustumCulled = false; add(im);
      }
      if (G === 'forest') {
        const t = new THREE.CylinderGeometry(.35, 1, 1, 9, 8); t.translate(0, .5, 0); const p = t.attributes.position; for (let i = 0; i < p.count; i++) { const y = p.getY(i); p.setX(i, p.getX(i) + Math.sin(y * 5) * .4 * y); } t.computeVertexNormals();
        const im = new THREE.InstancedMesh(t, rough('#33291a', .6, 1.2), 420), M = new THREE.Matrix4(), q = new THREE.Quaternion(), e = new THREE.Euler(); let n = 0;
        const H = Math.min(60, Math.max(7, 22 * unit)), T = H * .022;
        for (let i = 0; i < 70; i++) { const a = rnd(i) * 6.283, r = 13 + rnd(i + 40) * 60, x = Math.cos(a) * r, z = Math.sin(a) * r; if (Math.abs(x) < 7 || (z > 2 && Math.abs(x) < z * 1.2 + 6)) continue; const h = H * (.7 + rnd(i + 80) * .7); M.compose(new THREE.Vector3(x, -.3, z), q.identity(), new THREE.Vector3(T * 1.4, h, T * 1.4)); im.setMatrixAt(n++, M);
          for (let b = 0; b < 5; b++) { const y = h * (.4 + rnd(i * 9 + b) * .5); M.compose(new THREE.Vector3(x, y, z), q.setFromEuler(e.set((rnd(i * 5 + b) - .5) * 2.4, rnd(b + i) * 6, (rnd(i * 3 + b) - .5) * 2.6)), new THREE.Vector3(T * .5, h * .3, T * .5)); im.setMatrixAt(n++, M); } }
        im.count = n; im.castShadow = true; im.frustumCulled = false; add(im);
      }
      if (G === 'hills' || G === 'snow') { const m = points(70, i => { const a = rnd(i) * 6.28, r = 30 + rnd(i + 9) * 90; return [Math.cos(a) * r, 1 + rnd(i + 3) * 5, Math.sin(a) * r]; }, { size: 42, color: w.fog[0], opacity: .16, add: false }); m.material.fog = false; add(m); ticks.push(t => { m.rotation.y = t * .012; }); }
    }
    if (G === 'water') water([500, 500], 0, 0);
    if (G === 'temple' || G === 'palace') {
      const m = new THREE.MeshStandardMaterial({ color: G === 'palace' ? '#6a2c1c' : '#150c08', metalness: G === 'palace' ? .25 : .6, roughness: G === 'palace' ? .22 : .13 });
      m.onBeforeCompile = s => { s.uniforms.uT = clock; s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\nvarying vec3 vW;').replace('#include <begin_vertex>', '#include <begin_vertex>\nvW=position;');
        s.fragmentShader = s.fragmentShader.replace('#include <common>', `#include <common>\nvarying vec3 vW;uniform float uT;${NOISE}`).replace('#include <normal_fragment_maps>', 'vec2 tl=abs(fract(vW.xz*.4)-.5);float hh=smoothstep(.5,.485,max(tl.x,tl.y));normal=bump(normal,-vViewPosition,hh+.06*fbm(vW*6.),.03);'); };
      m.customProgramCacheKey = () => 'floor'; const g = new THREE.PlaneGeometry(500, 500); g.rotateX(-Math.PI / 2); add(new THREE.Mesh(g, m)).receiveShadow = true;
    }
    if (G === 'palace' || G === 'heaven') this.hall(G, add, ticks, rough);
    if (G === 'temple') {
      const stone = rough('#5a3a26', .5, 1.4), base = new THREE.CylinderGeometry(1, 1.25, 1, 16);
      for (let i = 0; i < 7; i++) for (const s of [-1, 1]) { const x = s * 12.5, z = 8 - i * 9, p = new THREE.Mesh(new THREE.CylinderGeometry(.85, 1, 22, 20), stone); p.position.set(x, 11, z); p.castShadow = true; add(p); for (const y of [.5, 4, 9, 15]) { const b = new THREE.Mesh(base, stone); b.position.set(x, y, z); b.scale.set(1.25, y === .5 ? 1.3 : .55, 1.25); add(b); } }
      const L = add(points(260, i => { const s = i % 2 ? 1 : -1; return i < 160 ? [s * (8.6 + rnd(i) * 1.6), .22, 10 - (i >> 1) * .8] : [(rnd(i) - .5) * 18, .22, -14 - rnd(i + 4) * 20]; }, { size: .75, color: '#ff9a3a', bright: 3 })); ticks.push(t => { L.material.opacity = .8 + .2 * Math.sin(t * 9) * Math.sin(t * 5.3); });
      const f = new THREE.PointLight('#ff8a30', 260, 60); f.position.set(0, 6, -16); add(f); ticks.push(t => { f.intensity = 260 * (1 + .18 * Math.sin(t * 11) * Math.sin(t * 7.1)); });
    }
    if (G === 'city') {
      const u = Math.min(1, Math.max(.008, unit)), tall = m => Math.min(46, Math.max(1, m * u * 1.6));
      const g = new THREE.BoxGeometry(1, 1, 1); g.translate(0, .5, 0); const mats = [0, 1, 2].map(i => new THREE.MeshStandardMaterial({ color: ['#4a567c', '#5a5068', '#3c5a74'][i], roughness: .45, metalness: .35, emissive: '#ffffff', emissiveMap: windowTexture(i * 50), emissiveIntensity: 1.7 }));
      const N = 900, ims = mats.map(m => add(new THREE.InstancedMesh(g, m, N))), M = new THREE.Matrix4(), n = [0, 0, 0], q = new THREE.Quaternion();
      for (let i = 0; i < N * 2.2; i++) { const a = rnd(i) * 6.283, r = 8.5 + rnd(i + 777) ** .8 * 95, x = Math.cos(a) * r, z = Math.sin(a) * r; if (z > 0 && Math.abs(x) < 7 + z * .55) continue; const h = tall(60 + 330 * rnd(i + 99) ** 2.4) * (r < 14 ? .75 : 1), s = Math.max(.5, Math.min(6, h * .28)) * (.7 + rnd(i + 5) * .6), k = i % 3; if (n[k] >= N) continue; M.compose(new THREE.Vector3(x, 0, z), q, new THREE.Vector3(s, h, s)); ims[k].setMatrixAt(n[k]++, M); }
      ims.forEach((m, k) => { m.count = n[k]; m.castShadow = m.receiveShadow = true; m.frustumCulled = false; });
      const pl = new THREE.PlaneGeometry(420, 420); pl.rotateX(-Math.PI / 2); add(new THREE.Mesh(pl, rough('#16161e', .04, .8, { roughness: .75, envMapIntensity: .25 }))).receiveShadow = true;
      const cars = add(points(360, i => [((i % 6) - 2.5) * .55, .12, rnd(i) * 130 - 90, i % 6 < 3 ? '#ff3a22' : '#fff0c8'], { size: .28, bright: 2.4 })), p0 = cars.geometry.attributes.position.array.slice(); ticks.push(t => { const p = cars.geometry.attributes.position; for (let i = 0; i < p.count; i++) p.setZ(i, ((p0[i * 3 + 2] + 90 + t * (i % 6 < 3 ? -5 : 5) * (1 + rnd(i) * .3)) % 130 + 130) % 130 - 90); p.needsUpdate = true; });
      const glow = add(points(500, i => { const a = rnd(i + 3) * 6.283, r = 14 + rnd(i + 5) * 90; return [Math.cos(a) * r, .3 + rnd(i) * 1.2, Math.sin(a) * r, ['#ffb45a', '#ffd9a0', '#7fa8ff'][i % 3]]; }, { size: .5, bright: 1.6 })); glow.visible = true;
    }
    if (G === 'puffs' || G === 'heaven') { const m = add(points(900, i => { const a = rnd(i) * 6.283, r = 3 + rnd(i + 9) ** .7 * 130, b = .75 + rnd(i + 30) * .25; return [Math.cos(a) * r, -3.2 + rnd(i + 5) * 2.2, Math.sin(a) * r, new THREE.Color().setRGB(b, b * .94, b * .95)]; }, { size: 15, opacity: .5, add: false })); ticks.push(t => { m.rotation.y = t * .015; }); }
    if (G === 'earth') { const e = planet('farearth'); e.scale.setScalar(260); e.position.set(0, -130, 0); e.rotation.x = -.9; add(e); ticks.push(t => { e.rotation.y = 1 + t * .006; }); e.userData.spin.castShadow = false; e.userData.spin.receiveShadow = true; }
    if (w.rays) for (let i = 0; i < 9; i++) { const m = new THREE.Mesh(new THREE.ConeGeometry(2.6 + rnd(i) * 2, 60, 20, 1, true), new THREE.ShaderMaterial({ transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, side: THREE.DoubleSide, uniforms: { uT: clock, c: { value: new THREE.Color(w.rays) }, s: { value: i } }, vertexShader: 'varying vec2 u;varying vec3 n;void main(){u=uv;n=normalMatrix*normal;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}', fragmentShader: 'varying vec2 u;varying vec3 n;uniform vec3 c;uniform float uT,s;void main(){gl_FragColor=vec4(c*.07*pow(abs(normalize(n).z),2.)*u.y*(.6+.4*sin(uT*.7+s*2.)),1.);}' })); m.position.set((rnd(i + 5) - .5) * 60, 22, -12 - rnd(i + 8) * 26); m.rotation.z = (rnd(i + 2) - .5) * .5; add(m); }
    if (w.dust) { const d = add(points(420, i => [(rnd(i) - .5) * 46, rnd(i + 500) * 20 - (G ? 0 : 6), (rnd(i + 900) - .5) * 40], { size: .11, color: w.dust, bright: 1.6, opacity: .7 })), p0 = d.geometry.attributes.position.array.slice(); ticks.push(t => { const p = d.geometry.attributes.position; for (let i = 0; i < p.count; i++) p.setXYZ(i, p0[i * 3] + Math.sin(t * .5 + i) * .8 + t * .25, p0[i * 3 + 1] + Math.sin(t * .37 + i * 2) * .5, p0[i * 3 + 2]); p.needsUpdate = true; }); }
    if (w.flash) ticks.push(t => { const k = Math.max(0, Math.sin(t * 1.7) * Math.sin(t * 13) - .75) * 4; rim.intensity = w.rim[1] * (1 + k * 3); scene.backgroundIntensity = 1 + k * 1.5; });
    ticks.push(t => { scene.backgroundRotation.y = t * .006; });
    return { tick(t) { clock.value = t; for (const f of ticks) f(t); }, key };
  }

  // Trees with leaves, tufts of grass, huts, banners: the places where the epics happen
  scatter(G, f, add, ticks, rough) {
    const M = new THREE.Matrix4(), q = new THREE.Quaternion(), e = new THREE.Euler(), V = (x, y, z) => new THREE.Vector3(x, y, z);
    const leaf = (() => { const c = new OffscreenCanvas(256, 256), x = c.getContext('2d'); for (let i = 0; i < 150; i++) { const a = rnd(i) * 6.28, r = Math.sqrt(rnd(i + 200)) * 108, l = 11 + rnd(i + 400) * 8; x.save(); x.translate(128 + Math.cos(a) * r, 128 + Math.sin(a) * r); x.rotate(rnd(i + 600) * 6.28); const v = 130 + rnd(i + 800) * 125; x.fillStyle = `rgb(${v},${v},${v})`; x.beginPath(); x.ellipse(0, 0, l, l * .42, 0, 0, 7); x.fill(); x.restore(); } const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; return t; })();
    const blow = (m, k) => { m.onBeforeCompile = s => { s.uniforms.uT = clock; s.vertexShader = s.vertexShader.replace('#include <common>', '#include <common>\nuniform float uT;').replace('#include <begin_vertex>', `#include <begin_vertex>\nvec3 ip=instanceMatrix[3].xyz; transformed.x+=${k}*(position.y+.5)*sin(uT*1.5+ip.x*.4+ip.z*.3);`); }; m.customProgramCacheKey = () => 'blow' + k; return m; };
    const col = G === 'field' ? '#8a5a2a' : G === 'river' ? '#6f8a34' : '#5d8a34';
    { const b = new THREE.PlaneGeometry(.06, 1, 1, 3); const p = b.attributes.position; for (let i = 0; i < p.count; i++) { const y = p.getY(i) + .5; p.setX(i, p.getX(i) * (1 - y * .9)); p.setZ(i, y * y * .3); }
      const n = G === 'field' ? 4000 : 13000, im = new THREE.InstancedMesh(b, blow(new THREE.MeshStandardMaterial({ color: col, roughness: 1, side: THREE.DoubleSide }), '.16'), n), c = new THREE.Color(); let k = 0;
      for (let i = 0; i < n; i++) { const r = 1 + rnd(i) ** .7 * 52, a = rnd(i + 5e4) * 6.283, x = Math.cos(a) * r, z = Math.sin(a) * r; if (G === 'river' && z < -12) continue; const near = r < 9 ? .45 : 1, h = (.35 + rnd(i + 9e4) * .8) * near; M.compose(V(x, f(x, z) + h * .45, z), q.setFromEuler(e.set(0, rnd(i + 3e4) * 3, 0)), V(1.2, h, 1.2)); im.setMatrixAt(k, M); im.setColorAt(k++, c.setScalar(.6 + rnd(i + 11) * .7)); }
      im.count = k; im.receiveShadow = true; im.frustumCulled = false; add(im); }
    if (G !== 'field') {
      const T = new THREE.CylinderGeometry(.5, 1, 1, 9, 6), p = T.attributes.position; for (let i = 0; i < p.count; i++) { const y = p.getY(i) + .5; p.setX(i, p.getX(i) + Math.sin(y * 4) * .5 * y); } T.computeVertexNormals();
      const spots = []; for (let i = 0; i < 90 && spots.length < 34; i++) { const a = rnd(i + 3) * 6.283, r = 15 + rnd(i + 41) * 46, x = Math.cos(a) * r, z = Math.sin(a) * r; if (G === 'river' ? z < -11 || Math.abs(x) < 12 : z > 4 && Math.abs(x) < z * 1.1 + 7 || Math.abs(x) < 9 && z > -26) continue; if (spots.every(s => Math.hypot(s[0] - x, s[1] - z) > 6)) spots.push([x, z, 13 + rnd(i + 77) * 10]); }
      const trunk = new THREE.InstancedMesh(T, rough('#5a4028', .6, 1.2), spots.length * 5), L = new THREE.PlaneGeometry(1, 1), leaves = new THREE.InstancedMesh(L, blow(new THREE.MeshStandardMaterial({ map: leaf, alphaTest: .4, roughness: .9, side: THREE.DoubleSide }), '.05'), spots.length * 130), c = new THREE.Color(); let a = 0, b = 0;
      spots.forEach(([x, z, h], i) => { const y = f(x, z); M.compose(V(x, y + h * .3, z), q.identity(), V(h * .035, h * .65, h * .035)); trunk.setMatrixAt(a++, M);
        for (let j = 0; j < 4; j++) { const t = j * 1.6 + i; M.compose(V(x + Math.sin(t) * h * .1, y + h * .58, z + Math.cos(t) * h * .1), q.setFromEuler(e.set(Math.cos(t) * .8, 0, -Math.sin(t) * .8)), V(h * .014, h * .34, h * .014)); trunk.setMatrixAt(a++, M); }
        for (let j = 0; j < 130; j++) { const n = i * 211 + j, t = rnd(n) * 6.283, u = rnd(n + .5) * 2 - 1, r = (.55 + .45 * rnd(n + .7)) * h, s = Math.sqrt(1 - u * u); M.compose(V(x + Math.cos(t) * s * r * .42, y + h * .74 + u * r * .27, z + Math.sin(t) * s * r * .42), q.setFromEuler(e.set(rnd(n + .1) * 3, rnd(n + .2) * 6, rnd(n + .3) * 3)), V(1, 1, 1).multiplyScalar(h * .2)); leaves.setMatrixAt(b, M); const k = .28 + .5 * (u * .5 + .5) + .25 * rnd(n + .9); leaves.setColorAt(b++, c.setRGB(k * .62, k * .85, k * .25)); } });
      trunk.count = a; leaves.count = b; for (const m of [trunk, leaves]) { m.castShadow = m.receiveShadow = true; m.frustumCulled = false; add(m); }
      if (G === 'grove') for (const [x, z] of [[-17, -20], [19, -27]]) { const y = f(x, z), wall = new THREE.Mesh(new THREE.CylinderGeometry(4.6, 4.8, 6, 24), rough('#a87848', .5, 1)), roof = new THREE.Mesh(new THREE.ConeGeometry(7.4, 6.4, 30, 5), rough('#8a6a34', 1, 2.4)), door = new THREE.Mesh(new THREE.BoxGeometry(2.2, 4.4, .5), new THREE.MeshStandardMaterial({ color: '#1c1008' })); wall.position.set(x, y + 3, z); roof.position.set(x, y + 9, z); door.position.set(x - x * .09, y + 2.2, z + 4.5); door.rotation.y = -x * .02; for (const m of [wall, roof]) { m.castShadow = m.receiveShadow = true; add(m); } add(door); }
    } else {
      // banners and spears of two armies
      const pole = new THREE.InstancedMesh(new THREE.CylinderGeometry(.06, .08, 1, 6), new THREE.MeshStandardMaterial({ color: '#2a1810', roughness: .9 }), 260); let k = 0;
      for (let i = 0; i < 230; i++) { const s = i % 2 ? 1 : -1, x = s * (12 + rnd(i) * 40), z = -10 - rnd(i + 60) * 55, h = 9 + rnd(i + 90) * 5; M.compose(V(x, f(x, z) + h / 2 - .4, z), q.setFromEuler(e.set((rnd(i + 5) - .5) * .25, 0, (rnd(i + 6) - .5) * .25)), V(1, h, 1)); pole.setMatrixAt(k++, M); }
      pole.count = k; pole.castShadow = true; pole.frustumCulled = false; add(pole);
      for (let i = 0; i < 16; i++) { const s = i % 2 ? 1 : -1, x = s * (13 + rnd(i + 1) * 26), z = -13 - rnd(i + 21) * 34, h = 15 + rnd(i) * 6, g = new THREE.PlaneGeometry(6, 2.6, 14, 4), p = g.attributes.position; for (let j = 0; j < p.count; j++) p.setY(j, p.getY(j) * (1 - (p.getX(j) + 3) / 9)); g.translate(3, 0, 0);
        const m = new THREE.MeshStandardMaterial({ color: i % 2 ? '#a81c14' : '#e08a1c', side: THREE.DoubleSide, roughness: .8 }); m.onBeforeCompile = o => { o.uniforms.uT = clock; o.vertexShader = o.vertexShader.replace('#include <common>', '#include <common>\nuniform float uT;').replace('#include <begin_vertex>', `#include <begin_vertex>\ntransformed.z+=position.x*.16*sin(uT*5.+position.x*1.3+${i}.);`); }; m.customProgramCacheKey = () => 'flag' + i;
        const P = new THREE.Mesh(new THREE.CylinderGeometry(.1, .13, h, 6), pole.material), F = new THREE.Mesh(g, m); P.position.set(x, f(x, z) + h / 2, z); F.position.set(x, f(x, z) + h - 1.6, z); F.rotation.y = .3; add(P); add(F).castShadow = true; }
      const smoke = add(points(60, i => [(rnd(i) - .5) * 120, 2 + rnd(i + 3) * 9, -20 - rnd(i + 9) * 60], { size: 30, color: '#a8683a', opacity: .13, add: false })); ticks.push(t => { smoke.position.x = Math.sin(t * .05) * 6; });
    }
  }
  hall(G, add, ticks, rough) {
    const sky = G === 'heaven', gold = new THREE.MeshStandardMaterial({ color: '#e8a838', metalness: 1, roughness: .32 }), stone = rough(sky ? '#a89888' : '#b8683a', .25, 1), shaft = new THREE.CylinderGeometry(1, 1.12, 20, 24, 1), p = shaft.attributes.position;
    for (let i = 0; i < 12; i++) { const s = i % 2 ? 1 : -1, z = 4 - (i >> 1) * 9, x = s * 13, put = (g, m, y, k = 1, h = 1) => { const o = new THREE.Mesh(g, m); o.position.set(x, y, z); o.scale.set(k, h, k); o.castShadow = o.receiveShadow = true; add(o); }; put(shaft, stone, 10); for (const [y, k, h] of [[.5, 1.55, .05], [1.5, 1.3, .03], [7, 1.12, .02], [16.5, 1.12, .02], [19.4, 1.7, .07]]) put(shaft, gold, y, k, h); }
    if (sky) return;
    for (const z of [-5, -23, -41]) { const arch = new THREE.Mesh(new THREE.TorusGeometry(13, .9, 10, 48, Math.PI), stone), rim = new THREE.Mesh(new THREE.TorusGeometry(12, .16, 8, 48, Math.PI), gold); arch.position.set(0, 19.5, z); rim.position.set(0, 19.5, z + .4); add(arch).castShadow = true; add(rim); }
    for (let i = 0; i < 6; i++) { const s = i % 2 ? 1 : -1, g = new THREE.PlaneGeometry(4.4, 14, 24, 10), q = g.attributes.position; for (let j = 0; j < q.count; j++) q.setZ(j, .35 * Math.sin(q.getX(j) * 5)); g.computeVertexNormals(); const c = new THREE.Mesh(g, new THREE.MeshStandardMaterial({ color: '#8a1420', roughness: .7, side: THREE.DoubleSide })); c.position.set(s * 12, 12, -.5 - (i >> 1) * 9); c.rotation.y = -s * .9; add(c).castShadow = true; }
    const rug = new THREE.Mesh(new THREE.PlaneGeometry(9, 120), rough('#7a1018', .4, 3)); rug.rotation.x = -Math.PI / 2; rug.position.set(0, .03, -30); add(rug).receiveShadow = true;
    const step = new THREE.Mesh(new THREE.CylinderGeometry(9, 10, 1.4, 40), stone); step.position.set(0, .7, -42); add(step);
    const flames = add(points(40, i => [(i % 2 ? 1 : -1) * 11.2, 5.4 + rnd(i) * .3, 6 - (i >> 1) * 4.5], { size: 1.5, color: '#ffb04a', bright: 3 })); ticks.push(t => { flames.material.opacity = .8 + .2 * Math.sin(t * 9) * Math.sin(t * 5.3); });
  }

  render(scene, camera, { t = 0, dark = 0, blur = 0, bloom = .5 } = {}) {
    clock.value = t; this.pass.scene = scene; this.pass.camera = camera; this.bloom.strength = bloom;
    Object.assign(this.grade.uniforms, { uT: { value: t % 10 }, dark: { value: dark }, blur: { value: blur } });
    this.composer.render(0);
  }
  static free(scene) { scene.traverse(o => { if (o.geometry && !o.geometry.attributes.surf) o.geometry.dispose(); if (o.isInstancedMesh) o.dispose(); if (o.isSkinnedMesh) o.skeleton.dispose(); for (const m of [o.material].flat()) m?.dispose?.(); if (o.shadow?.map) o.shadow.map.dispose(); }); }
}
export const animate = (g, t) => { if (g.userData.spin) g.userData.spin.rotation.y = t * .12; g.userData.mixer?.setTime(t); if (g.userData.rise) g.userData.rise.position.y = (t * .35) % 1.5; };
