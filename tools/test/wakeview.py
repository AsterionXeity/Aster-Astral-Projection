# wakeview.py [old wake.fsh]: draws the first-person boost streaks through a turn outside the game as pages in build/t/web (serve that folder, open wake.html)
import os, sys, json
R = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..')); D = R + '/common-res/assets/asterian_astral/shaders/gpu/'
def src(p):
    return ''.join(src(D + l[11:].strip()) + '\n' if l.startswith('//#include ') else l for l in open(p, encoding='utf-8'))
page = r'''<body style="margin:0;background:#000"><script>
const FS=__FS__,STEER=__STEER__;
const W=640,H=360,COL=3,c=document.createElement('canvas');c.width=W*COL;c.height=H*3;document.body.append(c);
const g=c.getContext('webgl2',{preserveDrawingBuffer:true});
function sh(t,s){const o=g.createShader(t);g.shaderSource(o,s);g.compileShader(o);if(!g.getShaderParameter(o,g.COMPILE_STATUS))document.title='BAD '+g.getShaderInfoLog(o);return o}
const P=g.createProgram();g.attachShader(P,sh(g.VERTEX_SHADER,'#version 300 es\nout vec2 uv;void main(){uv=vec2((gl_VertexID<<1)&2,gl_VertexID&2);gl_Position=vec4(uv*2.-1.,0,1);}'));
g.attachShader(P,sh(g.FRAGMENT_SHADER,FS));g.linkProgram(P);g.useProgram(P);
const U=(n,f,...a)=>{const l=g.getUniformLocation(P,n);if(l)g['uniform'+f](l,...a)};
// pictures: a dusk sky over dark ground, which stands 7 blocks off as far as the depth says
function tex(unit,fn){const t=g.createTexture(),d=new Uint8Array(64*64*4);for(let y=0;y<64;y++)for(let x=0;x<64;x++)d.set(fn(x,y),(y*64+x)*4);g.activeTexture(g.TEXTURE0+unit);g.bindTexture(g.TEXTURE_2D,t);g.texImage2D(g.TEXTURE_2D,0,g.RGBA,64,64,0,g.RGBA,g.UNSIGNED_BYTE,d);g.texParameteri(g.TEXTURE_2D,g.TEXTURE_MIN_FILTER,g.LINEAR);g.texParameteri(g.TEXTURE_2D,g.TEXTURE_MAG_FILTER,g.LINEAR);g.texParameteri(g.TEXTURE_2D,g.TEXTURE_WRAP_S,g.CLAMP_TO_EDGE);g.texParameteri(g.TEXTURE_2D,g.TEXTURE_WRAP_T,g.CLAMP_TO_EDGE)}
tex(0,(x,y)=>y<30?[16,20,26,255]:[60-(y-30)*1,46-(y-30)*.5,62,255]);tex(1,(x,y)=>y<30?[253,0,0,255]:[255,0,0,255]);tex(3,()=>[255,255,255,255]);
U('Scene','1i',0);U('Depth','1i',1);U('Hand','1i',3);
const n=.05,f=600,th=Math.tan(55*Math.PI/180),as=W/H;
const V3={s:(a,k)=>a.map(x=>x*k),a:(a,b)=>a.map((x,i)=>x+b[i]),d:(a,b)=>a[0]*b[0]+a[1]*b[1]+a[2]*b[2],l:a=>Math.hypot(...a)};const nz=a=>V3.s(a,1/V3.l(a));
// column major; the view turned by yaw (to the right), looking along -z at 0
function mats(yaw){const C=Math.cos(yaw),S=Math.sin(yaw),r=[C,0,S],u=[0,1,0],F=[S,0,-C];
 const A=-(f+n)/(f-n),B=-2*f*n/(f-n),sx=1/(th*as),sy=1/th;
 const pv=[];for(let i=0;i<3;i++)pv.push(r[i]*sx,u[i]*sy,-F[i]*A,F[i]);pv.push(0,0,B,0);
 const iv=[r[0]/sx,r[1]/sx,r[2]/sx,0,u[0]/sy,u[1]/sy,u[2]/sy,0,0,0,0,1/B,F[0],F[1],F[2],A/B];return[pv,iv]}
function draw(i,yaw,S,t){const[pv,iv]=mats(yaw);g.viewport((i%COL)*W,H*(2-(i/COL|0)),W,H);g.uniformMatrix4fv(g.getUniformLocation(P,'ProjView'),false,pv);g.uniformMatrix4fv(g.getUniformLocation(P,'InvProjView'),false,iv);
 U('At','3f',0,0,0);U('Time','1f',t);U('Dir','3f',...S.dir);U('Fast','1f',1);U('Long','1f',14);U('Mine','1f',1);U('Hot','3f',.66,.8,1);U('Warm','3f',.46,.24,1);
 const d=S.dir,pr=v=>V3.a(v,V3.s(d,-V3.d(v,d)));let inn=pr(V3.a(S.lag,S.lead)),le=pr(S.lead);if(V3.l(inn)>.6)inn=V3.s(nz(inn),.6);
 U('Veer','3f',...inn);U('Bend','3f',0,0,0);U('Carve','1f',Math.min(1,V3.l(le)/.26));const right=nz([-d[2],0,d[0]]);U('Roll','1f',V3.d(le,right)/.26*.16);g.drawArrays(g.TRIANGLES,0,3);
 const far=nz(V3.a(d,inn)),F=[Math.sin(yaw),0,-Math.cos(yaw)],a=v=>Math.atan2(v[0],-v[2])*57.3;S.out.push([t.toFixed(2),'look',(yaw*57.3).toFixed(0),'flight',(a(d)).toFixed(0),'far end',(a(far)).toFixed(0)].join(' '))}
const S={dir:[0,0,-1],lag:[0,0,0],lead:[0,0,0],sway:[0,0,0],out:[]};let yaw=0,face=[0,0,-1],k=0;const dt=1/120;
for(let t=0;t<STEER.end+1e-6;t+=dt){for(const[a,b,r]of STEER.turns)if(t>=a&&t<b)yaw+=r/57.3*dt;
 const F=[Math.sin(yaw),0,-Math.cos(yaw)],rate=V3.s(V3.a(F,V3.s(face,-1)),1/dt),w=V3.l(rate),keep=Math.exp(-dt/.16);face=F;
 S.dir=nz(V3.a(S.dir,V3.s(V3.a(F,V3.s(S.dir,-1)),1-Math.exp(-dt/.16))));
 S.lag=V3.a(V3.s(S.lag,keep),V3.s(rate,.16*(1-keep)));const want=V3.s(rate,.13/Math.cbrt(1+(w/2)**3));
 const m=Math.ceil(dt/.008),h=dt/m;for(let i=0;i<m;i++){S.sway=V3.s(V3.a(S.sway,V3.s(V3.a(want,V3.s(S.lead,-1)),210*h)),1/(1+17*h));S.lead=V3.a(S.lead,V3.s(S.sway,h))}
 while(k<9&&t>=STEER.at[k]-1e-6)draw(k++,yaw,S,t+3)}
const e=g.getError();document.body.append(Object.assign(document.createElement('pre'),{id:'o',textContent:S.out.join('\n')+'\ngl '+e+' '+document.title}));
</script></body>'''
runs = {'wake': (D + 'wake.fsh', dict(turns=[[0.3, 1.5, 90]], at=[0.25, 0.4, 0.5, 0.7, 1.4, 1.6, 1.7, 1.9, 2.3], end=2.4)),
        'wake_flick': (D + 'wake.fsh', dict(turns=[[0.3, 0.5, 350], [1.3, 1.5, -350]], at=[0.25, 0.36, 0.42, 0.5, 0.6, 0.75, 0.95, 1.4, 1.5], end=1.6))}
if len(sys.argv) > 1: runs['wake_old'] = (sys.argv[1], runs['wake'][1])
O = R + '/build/t/web/'
for n, (p, steer) in runs.items():
    s = src(p).replace('#version 150', '#version 300 es\nprecision highp float;precision highp int;precision highp sampler2D;')
    open(O + n + '.html', 'w', encoding='utf-8').write(page.replace('__FS__', json.dumps(s)).replace('__STEER__', json.dumps(steer)))
