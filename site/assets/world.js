// The world behind the page: a message bubble hovering over water, drawn in one WebGL shader.
// `noise` runs from 1 (a storm of sound rings) to 0 (a mirror-flat sea). As it goes quiet the
// bubble's mouth disappears and its eyes close, which is exactly the app icon.
(() => {
  const FRAG = `
precision highp float;
uniform vec2 R; uniform float T,N,F,E,D,H,X,Y,W,Z; uniform vec2 G; uniform vec4 P[4];
const float FOC=2.25;
float sat(float x){return clamp(x,0.,1.);}
float hash(vec2 p){vec3 q=fract(vec3(p.xyx)*.1031);q+=dot(q,q.yzx+33.33);return fract((q.x+q.y)*q.z);}
float vn(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);
  return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),mix(hash(i+vec2(0,1)),hash(i+vec2(1,1)),f.x),f.y);}
float smin(float a,float b,float k){float h=sat(.5+.5*(b-a)/k);return mix(b,a,h)-k*h*(1.-h);}
mat2 rot(float a){float c=cos(a),s=sin(a);return mat2(c,-s,s,c);}

vec3 C;
// Storm sky: rings of sound spreading from the bubble. Quiet sky: the same rings, at rest, as a halo.
vec3 sky(vec3 rd,float lite){
  float y=max(rd.y,0.);
  vec3 calm=mix(vec3(.26,.64,.90),vec3(.16,.35,.82),smoothstep(0.,.13,y));
  calm=mix(calm,vec3(.085,.135,.60),smoothstep(.08,.36,y));
  calm=mix(calm,vec3(.035,.05,.31),smoothstep(.3,.95,y));
  vec3 dawn=mix(vec3(1.,.87,.76),vec3(1.,.64,.66),smoothstep(0.,.2,y));
  dawn=mix(dawn,vec3(.55,.52,.88),smoothstep(.15,.5,y));
  dawn=mix(dawn,vec3(.17,.26,.72),smoothstep(.42,1.,y));
  vec3 q=vec3(0.);
  vec2 s=rd.xy/max(rd.z,.2);
  vec2 c0=vec2(C.x,C.y-Z)/D;
  vec2 v=s-c0; float r=length(v);
  vec3 col=mix(calm,dawn,W);
  if(N>.004){
    float a=atan(v.y,v.x);
    float warp=vn(v*5.5+vec2(T*.25,-T*.2))*1.35+(lite>.5?0.:vn(v*13.-T*.5)*.55);
    float ph=r*15.-T*.9+warp*2.0;
    float b=fract(ph), id=floor(ph);
    float e=lite>.5?.2:.035;
    float k=mod(id,4.);
    vec3 c1=vec3(.86,.10,.27),c2=vec3(1.,.36,.22),c3=vec3(1.,.67,.15),c4=vec3(.50,.03,.27);
    vec3 A=k<.5?c1:k<1.5?c2:k<2.5?c3:c4, B=k<.5?c2:k<1.5?c3:k<2.5?c4:c1;
    vec3 st=mix(A,B,smoothstep(1.-e,1.,b));
    st*=.86+.2*b;
    st=mix(st,vec3(1.,.55,.2),.45*exp(-r*2.2));
    st=mix(st,vec3(.34,.02,.22),smoothstep(.24,.62,r)*.80);
    float open=pow(1.-N,1.35)*1.05-.05; float edge=r+(vn(v*3.2+T*.15)-.5)*.42*N; float soft=lite>.5?.10:.018;
    float storm=smoothstep(open-soft,open+soft,edge);
    col=mix(col+exp(-abs(edge-open)*26.)*vec3(1.,.93,.86)*.55*smoothstep(1.,.93,N),st,storm);
  }
  float q0=1.-N;
  float hr=r*(8.);
  q0=smoothstep(.15,1.,q0); float ring=smoothstep(.055,.0,abs(fract(hr-.42)-.5))*exp(-r*2.6)*step(.5,hr);
  col+=q0*ring*.20*mix(vec3(.7,.95,1.),vec3(1.,.9,.85),W);
  col+=q0*mix(vec3(.45,.75,1.),vec3(1.,.8,.7),W)*.34*exp(-r*r*11.);
  if(lite<.5&&q0>.3){
    vec2 g=s*34.; vec2 gi=floor(g); float h=hash(gi);
    if(h>.86){vec2 o=vec2(hash(gi+7.),hash(gi+3.))*.7+.15; float d=length(fract(g)-o);
      float tw=.6+.4*sin(T*(.5+h*2.)+h*90.);
      col+=smoothstep(.09*(h-.8)*5.,0.,d)*tw*q0*(1.-W*.85)*smoothstep(.1,.4,y)*vec3(.95,.97,1.);}
  }
  return col;
}

// The logo's own bubble, from the same model as the app icon: a pillowed slab with three round corners
// and one square one, turned a little, with sleeping eyes pressed in and filled with dark enamel.
vec3 loc(vec3 p){p-=C;p.xz*=rot(-.24-G.x);p.yz*=rot(.10-G.y);p.xy*=rot(-.095);return p;}
float smx(float a,float b,float k){float h=sat(.5+.5*(a-b)/k);return mix(b,a,h)+k*h*(1.-h);}
float slab(vec2 p){float r=p.x>0.||p.y>0.?.52:.13;vec2 q=abs(p)-vec2(1.,.82)+r;return min(smx(q.x,q.y,.22),0.)+length(max(q,0.))-r;}
float front(vec2 p){vec2 q=p/vec2(1.08,.92);q=max(1.-q*q,0.);return .30+.20*q.x*q.y;}
// Distance to an eye's centre line: an arc when shut, an upright stroke when open.
float eye(vec2 p){
  p.x=abs(p.x)-.40; p.y-=.05; const float w=.205,d=.135; float x=clamp(p.x,-w,w);
  for(int i=0;i<2;i++){float y=-d*(.65-x*x/(w*w)),s=2.*d*x/(w*w);x=clamp(x-((x-p.x)+(y-p.y)*s)/(1.+s*s),-w,w);}
  float shut=length(p-vec2(x,-d*(.65-x*x/(w*w))));
  vec2 o=p-vec2(0.,.01); o.y-=clamp(o.y,-.135*E,.135*E);
  return mix(shut,length(o),smoothstep(0.,.30,E));
}
float mouth(vec2 p){return max(length((p-vec2(0.,-.30))*vec2(1.,.92))-.055,0.);}
// x: distance, y: 0 porcelain, 1 eye enamel, 2 mouth enamel
vec2 map(vec3 p){
  p=loc(p); float z=-p.z,f=front(p.xy),zz=z>0.?z*.30/f:z,a=slab(p.xy)+.285,b=abs(zz)-.015;
  float body=min(max(a,b),0.)+length(max(vec2(a,b),0.))-.285;
  if(body>.12||z<0.)return vec2(body,0.);
  float e=eye(p.xy),h=z-f; vec2 m=vec2(smx(body,.068-length(vec2(e,h)),.035),0.);
  float en=length(vec2(e,h+.034))-.052; if(en<m.x)m=vec2(en,1.);
  float M=1.-smoothstep(.15,.8,F);
  if(M>.01){float o=mouth(p.xy)+.09*(1.-M);m.x=smx(m.x,.070-length(vec2(o,h)),.035);float om=length(vec2(o,h+.040))-.052;if(om<m.x)m=vec2(om,2.);}
  return m;
}
// Wide samples round the porcelain off softly; fine ones keep the pressed-in features sharp.
vec3 nrm(vec3 p){vec3 q=loc(p); float s=min(eye(q.xy),mouth(q.xy)+.2*smoothstep(.15,.8,F)); s=mix(.0025,.055,smoothstep(.10,.26,s)); vec2 e=vec2(s,-s);
  return normalize(e.xyy*map(p+e.xyy).x+e.yyx*map(p+e.yyx).x+e.yxy*map(p+e.yxy).x+e.xxx*map(p+e.xxx).x);}

vec3 shade(vec3 p,vec3 rd,float id){
  vec3 n=nrm(p),l=loc(p),v=-rd;
  // The icon's light: warm key from the upper left, a pink rim from the right, a cyan bounce from below.
  vec3 key=normalize(vec3(-.42,.62,-.72)),rim=normalize(vec3(.86,-.10,-.36)),low=normalize(vec3(-.30,-.82,-.40));
  vec3 kc=mix(mix(vec3(1.,.965,.93),vec3(1.,.94,.88),W),vec3(1.,.80,.62),N);
  vec3 rc=mix(mix(vec3(1.,.50,.62),vec3(.72,.62,1.),W),vec3(1.,.42,.12),N);
  vec3 lc=mix(mix(vec3(.24,.78,1.),vec3(1.,.74,.52),W),vec3(1.,.30,.16),N);
  vec3 sk=mix(mix(vec3(.52,.58,1.),vec3(.86,.72,1.),W),vec3(.90,.28,.30),N);
  float t=.5+.5*(l.y*.75-l.x*.45);
  vec3 alb=mix(mix(vec3(.76,.80,1.),vec3(.965,.95,1.),smoothstep(0.,.42,t)),vec3(1.),smoothstep(.42,1.,t));
  if(id<.5&&l.z<0.){vec2 c=vec2((abs(l.x)-.665)/.17,(l.y+.20)/.125);alb=mix(alb,vec3(1.,.42,.50),.72*exp(-dot(c,c)*1.2));}
  float gloss=.30,tight=70.;
  if(id>.5){alb=id<1.5?vec3(.055,.085,.40):mix(vec3(.055,.085,.40),vec3(.56,.03,.14),N);gloss=.85;tight=130.;}
  float kd=sat(dot(n,key)*.72+.28),rd2=sat(dot(n,rim)),ld=sat(dot(n,low)*1.05+.05);
  float ao=sat(.42+.58*map(p+n*.11).x/.11);
  vec3 c=alb*(kc*kd*.90+rc*rd2*.40+lc*ld*ld*.95+sk*.24+vec3(.10))*ao;
  float fre=pow(1.-sat(dot(n,v)),3.2);
  c+=mix(sk,vec3(1.),.35)*fre*(id<.5?.30:.55)*ao;
  // Soft-box reflections with a crisp edge, as glazed porcelain shows them.
  vec3 r=reflect(rd,n);
  c+=kc*smoothstep(.90,.985,dot(r,key))*gloss*.85+mix(rc,vec3(1.),.45)*smoothstep(.975,.996,dot(r,rim))*gloss*1.5*(id<.5?smoothstep(.14,.42,1.+n.z):1.);
  c+=kc*pow(sat(dot(normalize(key+v),n)),tight)*gloss*.6;
  return c*mix(mix(.95,.89,W),1.,N);
}
// Returns colour and coverage of the bubble along a ray.
vec4 bubble(vec3 ro,vec3 rd,float px,float tmax){
  vec3 o=ro-C; float b=dot(o,rd),c=dot(o,o)-1.72; float h=b*b-c; if(h<0.)return vec4(0.);
  h=sqrt(h); float t=max(-b-h,0.),te=min(-b+h,tmax),md=1e3,mt=t; vec2 m=vec2(1e3,0.);
  for(int i=0;i<46;i++){ m=map(ro+rd*t); float w=m.x/(px*max(t,.5)); if(w<md){md=w;mt=t;} if(m.x<.0012||t>te)break; t+=m.x*.92; }
  if(t>=tmax)return vec4(0.);
  if(m.x<.004)return vec4(shade(ro+rd*t,rd,m.y),1.);
  float a=sat(1.-md); if(a<.02)return vec4(0.);
  vec3 p=ro+rd*mt; return vec4(shade(p,rd,map(p).y),a);
}

void main(){
  float S=min(R.x,R.y*.5);
  vec2 uv=(gl_FragCoord.xy-vec2(R.x*.5,R.y*H))/S;
  vec3 rd=normalize(vec3(uv,FOC)),ro=vec3(0.,Z,-D);
  C=vec3(X,1.34+Y+sin(T*.9)*.035+N*sin(T*7.)*.012,0.);
  float px=1./(S*FOC)*1.2; vec3 col;
  float tw=1e4;
  if(rd.y<-.0004){
    tw=-ro.y/rd.y; vec3 p=ro+rd*tw; float fade=1./(1.+tw*tw*.010);
    float amp=mix(.012,.34,N);
    vec2 g=vec2(0.); vec2 w=p.xz;
    float hz=1./(1.+tw*.12);
    g+=vec2(vn(w*1.6+vec2(T*.5,T*.2))-.5,vn(w*1.6+vec2(9.-T*.4,T*.3))-.5)*1.1;
    g+=vec2(vn(w*4.3+vec2(-T*.9,4.))-.5,vn(w*4.3+vec2(2.,T*1.1))-.5)*.6*hz;
    g*=amp;
    for(int i=0;i<4;i++){ vec4 r=P[i]; if(r.w>.001){ vec2 v=w-r.xy; float d=length(v)+1e-3; float x=d-r.z*.95;
      g+=v/d*sin(x*17.)*exp(-abs(x)*4.5)*r.w*exp(-r.z*.9)*.30; } }
    vec3 n=normalize(vec3(-g.x,1.,-g.y*1.6));
    vec3 rr=reflect(rd,n); rr.y=abs(rr.y)+.001; rr=normalize(rr);
    col=sky(rr,1.);
    vec4 b=bubble(p+vec3(0.,.002,0.),rr,px*2.2,60.);
    col=mix(col,b.rgb,b.a*.94);
    float fr=.10+.90*pow(1.-sat(dot(n,-rd)),3.2);
    vec3 deep=mix(mix(vec3(.047,.078,.44),vec3(.36,.40,.80),W),vec3(.42,.02,.20),N);
    col=mix(deep,col,clamp(fr+.10,0.,1.));
    float haze=exp(-abs(rd.y)*42.); vec3 hc=mix(mix(vec3(.36,.78,.94),vec3(1.,.90,.80),W),vec3(1.,.62,.24),N);
    col=mix(col,hc,haze*.75);
    // the sea closes over into flat lapis, so the next section can continue it
    col=mix(col,vec3(.047,.078,.44),smoothstep(-.12,-.29,uv.y*S/R.y)*(1.-N)*(1.-W));
    col=mix(col,vec3(1.,.885,.85),smoothstep(-.09,-.20,uv.y*S/R.y)*W*.9);
  }else{
    col=sky(rd,0.);
    float haze=exp(-abs(rd.y)*30.); vec3 hc=mix(mix(vec3(.36,.78,.94),vec3(1.,.90,.80),W),vec3(1.,.62,.24),N);
    col=mix(col,hc,haze*.6);
  }
  vec4 b=bubble(ro,rd,px,tw);
  col=mix(col,b.rgb,b.a);
  col+=(hash(gl_FragCoord.xy+fract(T)*61.)-.5)*.022;
  gl_FragColor=vec4(col,1.);
}`;

  class World {
    constructor(canvas) {
      this.canvas = canvas;
      this.s = { N: 1, F: 0, E: 1, D: 6.2, H: 0.3, X: 0, Y: 0, W: 0, Z: 0.42, G: [0, 0] };
      this.ripples = [[0, 0, 9, 0], [0, 0, 9, 0], [0, 0, 9, 0], [0, 0, 9, 0]];
      this.next = 0; this.time = 3; this.quality = Math.min(devicePixelRatio || 1, 1.6); this.slow = 0;
      const gl = canvas.getContext("webgl", { antialias: false, alpha: false, powerPreference: "high-performance" });
      if (!gl) return;
      const make = (type, src) => {
        const sh = gl.createShader(type); gl.shaderSource(sh, src); gl.compileShader(sh);
        if (!gl.getShaderParameter(sh, gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(sh));
        return sh;
      };
      try {
        const p = gl.createProgram();
        gl.attachShader(p, make(gl.VERTEX_SHADER, "attribute vec2 a;void main(){gl_Position=vec4(a,0.,1.);}"));
        gl.attachShader(p, make(gl.FRAGMENT_SHADER, FRAG));
        gl.linkProgram(p); gl.useProgram(p);
        gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer());
        gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
        gl.enableVertexAttribArray(0); gl.bindAttribLocation(p, 0, "a"); gl.vertexAttribPointer(0, 2, gl.FLOAT, false, 0, 0);
        this.u = {}; for (const n of ["R", "T", "N", "F", "E", "D", "H", "X", "Y", "W", "Z", "G", "P"]) this.u[n] = gl.getUniformLocation(p, n);
        this.gl = gl;
      } catch (error) { console.warn("world:", error.message); }
      canvas.addEventListener("webglcontextlost", () => { this.gl = null; document.documentElement.classList.remove("gl"); });
      addEventListener("resize", () => this.resize()); this.resize();
    }
    resize() {
      const c = this.canvas, w = Math.round(c.clientWidth * this.quality), h = Math.round(c.clientHeight * this.quality);
      if (c.width !== w || c.height !== h) { c.width = w; c.height = h; this.gl?.viewport(0, 0, w, h); }
    }
    ripple(x, z, amp = 1) { this.ripples[this.next] = [x, z, 0, amp]; this.next = (this.next + 1) % 4; }
    draw(dt) {
      const { gl, u, s } = this; if (!gl) return;
      this.time += dt; for (const r of this.ripples) r[2] += dt;
      // Keep the frame rate on slower phones by drawing fewer pixels, never by dropping the scene.
      if (dt > 0.045) { if (++this.slow > 24 && this.quality > 0.75) { this.quality *= 0.82; this.slow = 0; this.resize(); } } else if (this.slow > 0) this.slow -= 0.5;
      gl.uniform2f(u.R, this.canvas.width, this.canvas.height); gl.uniform1f(u.T, this.time);
      for (const k of ["N", "F", "E", "D", "H", "X", "Y", "W", "Z"]) gl.uniform1f(u[k], s[k]);
      gl.uniform2f(u.G, s.G[0], s.G[1]); gl.uniform4fv(u.P, new Float32Array(this.ripples.flat()));
      gl.drawArrays(gl.TRIANGLES, 0, 3);
    }
  }
  window.World = World;
})();
