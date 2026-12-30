import sys,os,math,json,random
R="/Users/bothyna.hakroush/Documents/GitHub/ludo_spider/tools/blender"; sys.path.insert(0,R); sys.dont_write_bytecode=True
import bpy; from mathutils import Vector,Matrix,noise
import queen as Q
out,W,H,N=sys.argv[-4],int(sys.argv[-3]),int(sys.argv[-2]),int(sys.argv[-1])
S="/private/tmp/claude-501/s/415588742864/scratchpad"; B=json.load(open(S+"/board.json")); random.seed(3)
for o in list(bpy.data.objects): bpy.data.objects.remove(o,do_unlink=True)
def lin(h): return Q.linear(h)
COL={"d63031":"ff1f2e","279b4a":"16d07a","e6b414":"ff9d14","2864d2":"2f7bff"}
def mat(name,base,rough=.5,metal=0,emit=None,power=0,bump=0,scale=8,vary=0,coat=0):
    m=bpy.data.materials.new(name); m.use_nodes=True; nt=m.node_tree; p=nt.nodes["Principled BSDF"]
    p.inputs["Base Color"].default_value=(*base,1); p.inputs["Roughness"].default_value=rough; p.inputs["Metallic"].default_value=metal; p.inputs["Coat Weight"].default_value=coat; p.inputs["Coat Roughness"].default_value=.12
    if emit: p.inputs["Emission Color"].default_value=(*emit,1); p.inputs["Emission Strength"].default_value=power
    if bump or vary:
        g=nt.nodes.new("ShaderNodeNewGeometry"); n=nt.nodes.new("ShaderNodeTexNoise"); n.inputs["Scale"].default_value=scale; n.inputs["Detail"].default_value=9; n.inputs["Roughness"].default_value=.62; nt.links.new(g.outputs["Position"],n.inputs["Vector"])
        b=nt.nodes.new("ShaderNodeBump"); b.inputs["Strength"].default_value=bump; b.inputs["Distance"].default_value=.05; nt.links.new(n.outputs[0],b.inputs["Height"]); nt.links.new(b.outputs[0],p.inputs["Normal"])
        r=nt.nodes.new("ShaderNodeMapRange"); r.inputs["From Min"].default_value=.3; r.inputs["From Max"].default_value=.7; r.inputs["To Min"].default_value=max(.05,rough-vary); r.inputs["To Max"].default_value=min(1,rough+vary); nt.links.new(n.outputs[0],r.inputs["Value"]); nt.links.new(r.outputs[0],p.inputs["Roughness"])
    return m
def chitin(name,glow,power,base=(.012,.010,.011)):
    m=mat(name,base,.34,0,bump=.35,scale=60,vary=.16,coat=.35); nt=m.node_tree; p=nt.nodes["Principled BSDF"]
    v=nt.nodes.new("ShaderNodeVertexColor"); v.layer_name="skin"; sp=nt.nodes.new("ShaderNodeSeparateColor"); nt.links.new(v.outputs[0],sp.inputs[0])
    r=nt.nodes.new("ShaderNodeMapRange"); r.inputs["From Min"].default_value=.17; r.inputs["From Max"].default_value=.42; r.inputs["To Max"].default_value=power; nt.links.new(sp.outputs[0],r.inputs["Value"]); p.inputs["Emission Color"].default_value=(*glow,1); nt.links.new(r.outputs[0],p.inputs["Emission Strength"]); return m
def put(o,m): o.data.materials.clear(); o.data.materials.append(m); return o
def box(x,y,z,sx,sy,sz,m,bev=.03):
    bpy.ops.mesh.primitive_cube_add(size=1,location=(x,y,z)); o=bpy.context.object; o.scale=(sx,sy,sz); bpy.ops.object.transform_apply(location=False,scale=True)
    if bev: b=o.modifiers.new("b","BEVEL"); b.width=bev; b.segments=3
    return put(o,m)
def bristles(o,n,length,seed=1):
    rnd=random.Random(seed); me=o.data; ps=list(me.polygons); w=[p.area for p in ps]; vs,fs=[],[]
    for p in rnd.choices(ps,w,k=n):
        c=[me.vertices[i].co for i in p.vertices]; a,b=rnd.random(),rnd.random(); q=c[0].lerp(c[1],a).lerp(c[-1].lerp(c[2] if len(c)>3 else c[1],a),b); nn=p.normal
        d=(nn+Vector((rnd.uniform(-.35,.35),-.55+rnd.uniform(-.3,.3),rnd.uniform(-.3,.3)))).normalized(); L=length*rnd.uniform(.5,1.3); t=d.cross(Vector((.3,.2,1))).normalized()*L*.035; i=len(vs); vs+= [q-t,q+t,q+d*L]; fs.append((i,i+1,i+2))
    m=bpy.data.meshes.new("br"); m.from_pydata([tuple(v) for v in vs],[],fs); h=bpy.data.objects.new("br",m); bpy.context.collection.objects.link(h); return h
body,up,lo,eyes=Q.body(),Q.upper(),Q.lower(),Q.eyes()
for o in (body,up,lo): 
    s=o.modifiers.new("s","SUBSURF"); s.levels=s.render_levels=1
hb,hu,hl=bristles(body,9000,.034),bristles(up,900,.028,2),bristles(lo,900,.024,3)
base=[body,up,lo,eyes,hb,hu,hl]
def spider(at,scale,turn,glow,power,pose=0,rear=0,hair=True,eye=None):
    small=scale<3; skin=chitin("sk",glow,power,tuple(.035+c*.16 for c in glow) if small else (.030,.022,.022)); fur=mat("fur",tuple(.05+c*.35 for c in glow) if small else (.10,.055,.035),.5); em=mat("eye",(.004,.004,.004),.05,0,eye or glow,.25 if not eye else 1.6,coat=1)
    M=Matrix.Translation(at)@Matrix.Rotation(math.radians(turn),4,"Z")@Matrix.Scale(scale,4)
    T=M@Matrix.Translation((0,0,.02+rear*.10))@Matrix.Rotation(math.radians(rear*20),4,"X")
    def add(src,m,mt): o=src.copy(); o.data=src.data.copy(); o.matrix_world=mt; bpy.context.collection.objects.link(o); put(o,m)
    add(body,skin,T); add(eyes,em,T)
    if hair: add(hb,fur,T)
    for s in (1,-1):
        for i,(x,y,yaw) in enumerate(Q.HIPS):
            rnd=random.Random(i*7+s+pose); lift=(32 if rear and i==0 else 0)+rnd.uniform(-5,5); a=yaw+rnd.uniform(-7,7); a=a if s>0 else 180-a
            hip=T@Matrix.Translation((x*s,y,Q.HIP_HEIGHT))@Matrix.Rotation(math.radians(a),4,"Z")@Matrix.Rotation(math.radians(-lift),4,"Y"); knee=hip@Matrix.Translation(Q.KNEE)@Matrix.Rotation(math.radians(lift*(.4 if rear else 1)),4,"Y")
            add(up,skin,hip); add(lo,skin,knee)
            if hair: add(hu,fur,hip); add(hl,fur,knee)
# --- board
stone=mat("stone",(.016,.015,.017),.34,bump=.35,scale=2.2,vary=.2); tile=mat("tile",(.030,.028,.031),.30,bump=.25,scale=3.5,vary=.18); gold=mat("gold",lin("c99a4a"),.28,1,bump=.15,scale=30,vary=.12); web=mat("web",(.6,.55,.45),.4,emit=lin("ffd9a0"),power=.8)
hard=B["HARD"]; lo_,hi=-2,16; box(0,0,-.55,20.4,20.4,1.0,stone,.12); box(0,0,-.10,19.6,19.6,.12,mat("slab",(.010,.010,.011),.22,bump=.3,scale=1.6,vary=.12),.05)
for k in (9.86,): 
    for a,b,sx,sy in ((0,k,2*k+.05,.05),(0,-k,2*k+.05,.05),(k,0,.05,2*k+.05),(-k,0,.05,2*k+.05)): box(a,b,-.02,sx,sy,.05,gold,.01)
tint={h:mat("t"+h,tuple(c*.10+.004 for c in lin(g)),.3,emit=lin(g),power=.10,bump=.2,scale=4,vary=.15) for h,g in COL.items()}; line={h:mat("l"+h,(0,0,0),.4,emit=lin(g),power=5) for h,g in COL.items()}
def frame(x,y,r,z,w,m):
    for a,b,sx,sy in ((0,r,2*r+w,w),(0,-r,2*r+w,w),(r,0,w,2*r-w),(-r,0,w,2*r-w)): box(x+a,y+b,z,sx,sy,.02,m,0)
for x,y,c,mark,t,turn in hard:
    X,Y=x-7,7-y; k=c or t; dz=random.uniform(-.012,.012); box(X,Y,.02+dz,.93,.93,.12,tint.get(k,tile),.035); frame(X,Y,.40,.082+dz,.012,line[k] if k in line else gold)
    if mark!="NONE":
        for a in range(4):
            o=box(X,Y,.085+dz,.62,.012,.012,web,0); o.rotation_euler.z=a*math.pi/4
        for r in (.12,.22,.30):
            bpy.ops.mesh.primitive_circle_add(vertices=8,radius=r,location=(X,Y,.09+dz)); o=bpy.context.object; bpy.ops.object.convert(target="CURVE"); o.data.bevel_depth=.007; put(o,web)
for x,y,c in B["castles"]:
    X,Y=x-7.5,7.5-y; box(X,Y,.05,4.0,4.0,.16,stone,.06); frame(X,Y,1.88,.135,.03,line[c]); frame(X,Y,1.74,.135,.012,gold)
    for a,b in ((-.85,.85),(.85,.85),(-.85,-.85),(.85,-.85)):
        bpy.ops.mesh.primitive_cylinder_add(vertices=48,radius=.66,depth=.08,location=(X+a,Y+b,.15)); put(bpy.context.object,tile); bpy.ops.mesh.primitive_torus_add(major_radius=.64,minor_radius=.014,major_segments=64,location=(X+a,Y+b,.19)); put(bpy.context.object,line[c]); 
        spider(Vector((X+a,Y+b,.18)),1.62,math.degrees(math.atan2(-Y-b,-X-a))-90+random.uniform(-15,15),lin(COL[c]),5,pose=int(a*10+b*100))
for x,y,c,t in ((.0,-4,"d63031",0),(-4,1,"2864d2",-80),(1,4,"279b4a",170)): spider(Vector((x,y,.09)),1.75,t,lin(COL[c]),5,pose=x)
# die: black stone with gold pips
d=Vector((2.0,-1.0,.62)); o=box(*d,.95,.95,.95,mat("die",(.018,.016,.018),.18,bump=.12,scale=9,vary=.08,coat=.6),.11); o.rotation_euler.z=.5; rot=Matrix.Translation(d)@Matrix.Rotation(.5,4,"Z")
for face,pips in ((Vector((0,0,1)),[(-1,-1),(1,1),(0,0),(-1,1),(1,-1)]),(Vector((0,-1,0)),[(-1,1),(1,-1)]),(Vector((1,0,0)),[(0,0)]),(Vector((-1,0,0)),[(-1,-1),(-1,1),(1,-1),(1,1)])):
    u=Vector((1,0,0)) if abs(face.x)<.5 else Vector((0,1,0)); v=face.cross(u)
    for a,b in pips: bpy.ops.mesh.primitive_uv_sphere_add(radius=.075,location=rot@(face*.45+u*a*.24+v*b*.24)); put(bpy.context.object,mat("pip",lin("ffcf7a"),.25,1,lin("ffb040"),1.2))
spider(Vector((8.3,6.6,.0)),7.6,140,lin("ff3a12"),1.6,rear=1,eye=lin("ff2a08"))
# --- place: wet floor, pillars, lanterns, mist, embers
bpy.ops.mesh.primitive_plane_add(size=120,location=(0,10,-1.05)); put(bpy.context.object,mat("floor",(.012,.012,.014),.22,bump=.6,scale=.8,vary=.2))
pil=mat("pillar",(.030,.026,.024),.7,bump=.9,scale=1.4,vary=.2)
for x,y,h in ((-15,13,16),(-6,19,17),(17,16,16),(6,24,18),(-19,2,14),(21,3,14),(-16,26,18),(16,30,18)):
    bpy.ops.mesh.primitive_cylinder_add(vertices=24,radius=1.15,depth=h,location=(x,y,h/2-1)); put(bpy.context.object,pil); box(x,y,-.5,3.4,3.4,1.2,pil,.15)
for x,y in ((-12.2,9.5),(-12.6,-6),(13,-5)):
    box(x,y,.0,.9,.9,2.0,pil,.1); box(x,y,1.45,.8,.8,.7,mat("fl",(1,.4,.1),.5,emit=lin("ff8a2a"),power=14),.05); box(x,y,1.95,1.5,1.5,.18,pil,.05); bpy.ops.object.light_add(type="POINT",location=(x*.93,y*.95,1.9)); l=bpy.context.object.data; l.energy=420; l.color=lin("ff9a45"); l.shadow_soft_size=.4
rnd=random.Random(5)
for _ in range(150):
    bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=1,radius=rnd.uniform(.015,.04),location=(rnd.uniform(-16,16),rnd.uniform(-8,18),rnd.uniform(.4,9))); put(bpy.context.object,line["e6b414"])
v=bpy.data.materials.new("mist"); v.use_nodes=True; nt=v.node_tree; nt.nodes.clear(); vs=nt.nodes.new("ShaderNodeVolumePrincipled"); vs.inputs["Color"].default_value=(.75,.72,.8,1); vs.inputs["Density"].default_value=.012; e=nt.nodes.new("ShaderNodeOutputMaterial"); nt.links.new(vs.outputs[0],e.inputs["Volume"])
def area(loc,to,e,c,s):
    bpy.ops.object.light_add(type="AREA",location=loc); o=bpy.context.object; o.data.energy=e; o.data.color=lin(c); o.data.size=s; o.rotation_euler=(Vector(to)-Vector(loc)).to_track_quat("-Z","Y").to_euler()
area((-13,16,17),(0,0,0),5200,"ffc78a",5); area((15,17,10),(3,3,1),6500,"8fa4ff",5); area((-16,-4,8),(0,0,0),1500,"ffb070",3); area((2,-17,13),(0,-1,0),1100,"ffd9b8",9)
w=bpy.context.scene.world or bpy.data.worlds.new("w"); bpy.context.scene.world=w; w.use_nodes=True; w.node_tree.nodes["Background"].inputs[0].default_value=(.006,.007,.012,1)
for o in base: o.hide_render=True
sc=bpy.context.scene; a=math.radians(47); dist=36
bpy.ops.object.camera_add(location=(.9,-dist*math.cos(a)-.6,dist*math.sin(a))); cam=bpy.context.object; cam.rotation_euler=(Vector((.9,.9,0))-cam.location).to_track_quat("-Z","Y").to_euler(); cam.data.lens_unit="FOV"; cam.data.angle=math.radians(47); sc.camera=cam
sc.render.engine="CYCLES"; pr=bpy.context.preferences.addons["cycles"].preferences; pr.compute_device_type="METAL"; pr.get_devices(); [setattr(x,"use",x.type=="METAL") for x in pr.devices]; sc.cycles.device="GPU"; sc.cycles.samples=N; sc.cycles.max_bounces=5; sc.cycles.use_denoising=True; sc.cycles.volume_step_rate=4
sc.render.resolution_x,sc.render.resolution_y=W,H; sc.view_settings.view_transform="AgX"; sc.view_settings.look="AgX - Medium High Contrast"; sc.view_settings.exposure=.5
sc.render.filepath=out; sc.render.image_settings.file_format="PNG"; bpy.ops.render.render(write_still=True); print("DONE")
