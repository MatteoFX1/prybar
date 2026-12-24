"""Films the steel lock. Run with Blender 5:
  blender -b --factory-startup -P art/lock.py -- MODE FOLDER SIZE SAMPLES 0,2,4...
MODE open: frame 0 to 40 is how far open the lock is. The dial turns, the halves part, the bolts let go.
MODE light: frame 0 to 24 is where the lamp is on its way round the closed lock.
Then art/pack.py turns the frames into the app's pictures."""
import bpy,sys,math,bmesh,os
from mathutils import Vector
mode,out,SZ,SP,which=sys.argv[sys.argv.index('--')+1:]
SZ,SP=int(SZ),int(SP)
bpy.ops.wm.read_factory_settings(use_empty=True)
sc=bpy.context.scene;C=sc.cycles;sc.render.engine='CYCLES';C.samples=SP;C.use_denoising=True;C.max_bounces=5;C.glossy_bounces=4;C.caustics_reflective=False;C.use_adaptive_sampling=True;C.adaptive_threshold=.03
try:
    P_=bpy.context.preferences.addons['cycles'].preferences;P_.compute_device_type='METAL';P_.get_devices()
    for d in P_.devices:d.use=True
    C.device='GPU'
except Exception as e:print('Using the processor:',e)
sc.render.resolution_x=sc.render.resolution_y=SZ;sc.view_settings.view_transform='Standard';sc.render.use_persistent_data=True;sc.render.image_settings.file_format='PNG'
link=lambda o:(sc.collection.objects.link(o),o)[1]
def metal(n,base,r,aniso=0,rings=0,met=1):
    m=bpy.data.materials.new(n);m.use_nodes=True;N=m.node_tree.nodes;L=m.node_tree.links;p=N['Principled BSDF'];p.inputs['Base Color'].default_value=(*base,1);p.inputs['Metallic'].default_value=met;p.inputs['Roughness'].default_value=r
    if aniso:
        p.inputs['Anisotropic'].default_value=aniso;t=N.new('ShaderNodeTangent');t.direction_type='RADIAL';t.axis='Y';L.new(t.outputs[0],p.inputs['Tangent'])
    if rings:
        tc=N.new('ShaderNodeTexCoord');s=N.new('ShaderNodeSeparateXYZ');L.new(tc.outputs['Object'],s.inputs[0]);c=N.new('ShaderNodeCombineXYZ');L.new(s.outputs[0],c.inputs[0]);L.new(s.outputs[2],c.inputs[1]);v=N.new('ShaderNodeVectorMath');v.operation='LENGTH';L.new(c.outputs[0],v.inputs[0]);k=N.new('ShaderNodeCombineXYZ');L.new(v.outputs['Value'],k.inputs[0])
        x=N.new('ShaderNodeTexNoise');x.inputs['Scale'].default_value=rings;x.inputs['Detail'].default_value=6;L.new(k.outputs[0],x.inputs['Vector']);q=N.new('ShaderNodeMapRange');q.inputs[3].default_value=r-.06;q.inputs[4].default_value=r+.09;L.new(x.outputs[0],q.inputs[0]);L.new(q.outputs[0],p.inputs['Roughness'])
        bp=N.new('ShaderNodeBump');bp.inputs['Strength'].default_value=.05;bp.inputs['Distance'].default_value=.01;L.new(x.outputs[0],bp.inputs['Height']);L.new(bp.outputs[0],p.inputs['Normal'])
    return m
steel=metal('steel',(.42,.43,.45),.25,.7,90);satin=metal('satin',(.55,.56,.58),.3);wallm=metal('wall',(.035,.037,.041),.48);black=metal('black',(.035,.036,.04),.3,.5,120);dark=metal('dk',(.10,.10,.11),.4);boltm=metal('bolt',(.75,.73,.70),.18)
def em(n):
    m=bpy.data.materials.new(n);m.use_nodes=True;nt=m.node_tree;nt.nodes.clear();e=nt.nodes.new('ShaderNodeEmission');o=nt.nodes.new('ShaderNodeOutputMaterial');nt.links.new(e.outputs[0],o.inputs[0]);e.inputs[0].default_value=(1,.10,.012,1);return m,e
glow,ge=em('glow');mark,me_=em('mark');me_.inputs[1].default_value=1.1
def smooth(o,w=.008,seg=3):
    if w:
        q=o.modifiers.new('b','BEVEL');q.width=w;q.segments=seg;q.limit_method='ANGLE';q.angle_limit=.6
    for p in o.data.polygons:p.use_smooth=True
    o.modifiers.new('w','WEIGHTED_NORMAL');return o
def lathe(P,m,half=0,n=144,w=.008):
    """profile (r,y) spun round Y. half=+1/-1 gives a closed half"""
    bm=bmesh.new();rings=[];cnt=n+1 if half else n
    for i in range(cnt):
        t=-math.pi/2+math.pi*i/n if half else 2*math.pi*i/n;s=half or 1
        rings.append([bm.verts.new((s*r*math.cos(t),y,r*math.sin(t))) for r,y in P])
    k=len(P)
    for i in range(n):
        A,B=rings[i],rings[(i+1)%cnt]
        for j in range(k if half==0 else k-1):bm.faces.new((A[j],A[(j+1)%k],B[(j+1)%k],B[j]))
    if half:
        # inner wall joins last to first profile point, cut faces close the ends
        for i in range(n):bm.faces.new((rings[i][-1],rings[i][0],rings[i+1][0],rings[i+1][-1]))
        for R in(rings[0],rings[-1]):bm.faces.new(R)
        for v in rings[0]+rings[-1]:v.co.x=0
    bmesh.ops.recalc_face_normals(bm,faces=bm.faces);me=bpy.data.meshes.new('l');bm.to_mesh(me);me.materials.append(m);return smooth(link(bpy.data.objects.new('l',me)),w)
def cyl(r,d,loc,m,axis='Y',w=.004,v=48):
    rot={'Y':(math.pi/2,0,0),'X':(0,math.pi/2,0)}[axis];bpy.ops.mesh.primitive_cylinder_add(radius=r,depth=d,location=loc,rotation=rot,vertices=v);o=bpy.context.object;o.data.materials.append(m);return smooth(o,w,2)
# back wall with a well, and the fixed collar with engraved ticks
lathe([(1.045,.88),(1.045,-.02),(1.06,-.05),(1.17,-.05),(1.19,-.03),(1.19,.0),(6,.0),(6,.88)],wallm,w=.006)
lathe([(1.05,-.02),(1.05,-.075),(1.062,-.088),(1.135,-.088),(1.15,-.07),(1.15,-.02)],dark,w=.004)
for i in range(72):
    t=2*math.pi*i/72;big=i%6==0;L=.05 if big else .028
    bpy.ops.mesh.primitive_cube_add(size=1,location=(1.1*math.cos(t),-.089,1.1*math.sin(t)),rotation=(0,-t,0));o=bpy.context.object;o.scale=(L,.004,.0065 if big else .004);o.data.materials.append(satin)
nt=glow.node_tree;tc=nt.nodes.new('ShaderNodeTexCoord');vl=nt.nodes.new('ShaderNodeVectorMath');vl.operation='LENGTH';nt.links.new(tc.outputs['Object'],vl.inputs[0]);cr=nt.nodes.new('ShaderNodeValToRGB');nt.links.new(vl.outputs['Value'],cr.inputs[0]);nt.links.new(cr.outputs[0],ge.inputs[0])
el=cr.color_ramp.elements;el[0].position=0;el[0].color=(1,.34,.07,1);el[1].position=1;el[1].color=(.16,.006,.001,1);q=el.new(.22);q.color=(1,.15,.018,1);q=el.new(.6);q.color=(.80,.055,.006,1)
for rr,yy in((.86,.50),(.66,.62),(.46,.72)):lathe([(rr,yy),(rr,yy-.06),(rr+.02,yy-.07),(rr+.05,yy-.07),(rr+.06,yy)],dark,w=.004)
bpy.ops.mesh.primitive_circle_add(radius=1.0,vertices=96,fill_type='NGON',rotation=(math.pi/2,0,0),location=(0,.85,0));bpy.context.object.data.materials.append(glow)
halves={1:[],-1:[]}
for s in(1,-1):
    H=halves[s]
    H.append(lathe([(.335,-.17),(.35,-.185),(.40,-.185),(.415,-.17),(.415,-.135),(.80,-.10),(.80,-.175),(.815,-.19),(1.0,-.19),(1.02,-.17),(1.02,.26),(.335,.26)],steel,s))
    H.append(lathe([(.001,-.12),(.334,-.12),(.334,.26),(.001,.26)],dark,s,w=.003))
    for k in range(5):
        t=math.radians(-72+36*k);H.append(cyl(.03,.03,(s*.908*math.cos(t),-.188,.908*math.sin(t)),satin));H.append(cyl(.015,.012,(s*.908*math.cos(t),-.2,.908*math.sin(t)),dark,v=6))
# dial: knurled, with a grip bar; cut by the seam
def dial():
    bm=bmesh.new();n=240;f=[];g=[]
    for i in range(n):
        t=2*math.pi*i/n;r=.318+.007*max(-.4,math.cos(t*40));f.append(bm.verts.new((r*math.cos(t),-.255,r*math.sin(t))));g.append(bm.verts.new((r*math.cos(t),-.13,r*math.sin(t))))
    bm.faces.new(f);bm.faces.new(g[::-1])
    for i in range(n):j=(i+1)%n;bm.faces.new((f[j],f[i],g[i],g[j]))
    bmesh.ops.recalc_face_normals(bm,faces=bm.faces);me=bpy.data.meshes.new('d');bm.to_mesh(me);me.materials.append(black);return link(bpy.data.objects.new('dial',me))
def bar():
    bpy.ops.mesh.primitive_cube_add(size=1);o=bpy.context.object;o.scale=(.56,.10,.105);bpy.ops.object.transform_apply(location=False,rotation=False,scale=True)
    q=o.modifiers.new('b','BEVEL');q.width=.032;q.segments=5;bpy.ops.object.modifier_apply(modifier='b');o.data.transform(__import__('mathutils').Matrix.Translation((0,-.295,0)));o.data.materials.append(satin);return o
def tip():
    bpy.ops.mesh.primitive_cube_add(size=1);o=bpy.context.object;o.data.transform(__import__('mathutils').Matrix.Diagonal((.07,.006,.014,1)));o.data.transform(__import__('mathutils').Matrix.Translation((.215,-.347,0)));o.data.materials.append(mark);return o
dials=[];boxes={}
for s in(1,-1):
    bpy.ops.mesh.primitive_cube_add(size=1);B=bpy.context.object;B.scale=(1,2,2);B.hide_render=True;boxes[s]=B
    for mk in(dial,bar,tip):
        o=mk();q=o.modifiers.new('c','BOOLEAN');q.operation='INTERSECT';q.object=B;q.solver='EXACT'
        r=o.modifiers.new('b','BEVEL');r.width=.004;r.segments=2;r.limit_method='ANGLE';r.angle_limit=.7
        for p in o.data.polygons:p.use_smooth=True
        o.modifiers.new('w','WEIGHTED_NORMAL');dials.append((s,o))
bolts=[]
for z in(-.62,-.5,.5,.62):bolts.append((z,cyl(.036,1,(0,.02,z),boltm,'X',.006,64)))
def area(loc,sx,sy,p,c,tgt=(0,0,0)):
    d=bpy.data.lights.new('a','AREA');d.energy=p;d.color=c;d.shape='RECTANGLE';d.size=sx;d.size_y=sy;o=link(bpy.data.objects.new('a',d));o.location=loc;o.rotation_euler=(Vector(tgt)-Vector(loc)).to_track_quat('-Z','Y').to_euler();return o
key=area((-2.3,-3,2.7),1.1,3,280,(.88,.94,1));area((3,-2.2,.4),.4,3.2,130,(1,.95,.9));area((.2,-2.8,-3),3,.4,50,(.8,.88,1));area((0,-1.2,3.2),2.4,.3,45,(1,1,1))
w=bpy.data.worlds.new('w');sc.world=w;w.use_nodes=True;w.node_tree.nodes['Background'].inputs[0].default_value=(.016,.018,.022,1)
cd=bpy.data.cameras.new('c');cd.lens=61;cam=link(bpy.data.objects.new('c',cd));cam.location=(-.95,-4.75,.62);cam.rotation_euler=(Vector((0,-.05,0))-cam.location).to_track_quat('-Z','Y').to_euler();sc.camera=cam
E_=lambda x:(lambda t:t*t*(3-2*t))(max(0,min(1,x)))
def pose(u):
    th=E_(u/.35)*math.pi/2                       # dial turns until its bar lines up with the seam
    gap=.17*E_((u-.35)/.25)+.42*E_((u-.72)/.28)  # some give at u=.6, open at u=1
    keep=1-E_((u-.6)/.14)                        # bolts slide back
    for s in(1,-1):
        for o in halves[s]:o.delta_location.x=s*gap/2
        boxes[s].location=(s*(.5+gap/2+.0005),0,0)
    for s,o in dials:o.rotation_euler=(0,th,0);o.location=(s*gap/2,0,0)
    for z,o in bolts:
        L=.34;o.scale=(1,1,L);o.location.x=(gap/2+L/2+.02)*(1-keep)
    ge.inputs[1].default_value=3.0*E_(gap/.05)
for i in map(int,which.split(',')):
    if mode=='open':pose(i/40)
    else:
        pose(0);t=2*math.pi*i/24;key.location=(-2.3*math.cos(t)-2.7*math.sin(t),-3,2.7*math.cos(t)-2.3*math.sin(t));key.rotation_euler=(-Vector(key.location)).to_track_quat('-Z','Y').to_euler()
    sc.render.filepath=f'{out}/{mode}_{i:02d}.png';bpy.ops.render.render(write_still=True)
