# Draws the steel lock for the app. Run with Blender 5:
#   blender -b --factory-startup -P art/lock.py -- <left|right|both> <out.png> <pixels> <samples> [gap] [how much wall to show]
import bpy, sys, math, bmesh

arg = sys.argv[sys.argv.index("--") + 1:]
part, out, size, samples = arg[0], arg[1], int(arg[2]), int(arg[3])
gap = float(arg[4]) if len(arg) > 4 else 0
wall = len(arg) > 5
VIEW = 2.08  # how much of the world the picture covers; the disc is 2 wide

bpy.ops.wm.read_factory_settings(use_empty=True)
sc = bpy.context.scene
sc.render.engine = "CYCLES"
try:
    prefs = bpy.context.preferences.addons["cycles"].preferences
    prefs.compute_device_type = "METAL"
    prefs.get_devices()
    for d in prefs.devices: d.use = True
    sc.cycles.device = "GPU"
except Exception as e:
    print("Using the processor:", e)
sc.cycles.samples = samples
sc.cycles.use_denoising = True
sc.cycles.max_bounces = 6
sc.render.resolution_x = sc.render.resolution_y = size
sc.render.film_transparent = not wall
sc.view_settings.view_transform = "Standard"

def add(o):
    sc.collection.objects.link(o)
    return o

def metal(name, base, rough, turned=False):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    n, l = m.node_tree.nodes, m.node_tree.links
    b = n["Principled BSDF"]
    b.inputs["Base Color"].default_value = (*base, 1)
    b.inputs["Metallic"].default_value = 1
    b.inputs["Roughness"].default_value = rough
    if turned:  # brushed in rings, as if cut on a lathe
        b.inputs["Anisotropic"].default_value = .75
        t = n.new("ShaderNodeTangent"); t.direction_type = "RADIAL"; t.axis = "Y"
        l.new(t.outputs[0], b.inputs["Tangent"])
        tc = n.new("ShaderNodeTexCoord"); s = n.new("ShaderNodeSeparateXYZ"); l.new(tc.outputs["Object"], s.inputs[0])
        c = n.new("ShaderNodeCombineXYZ"); l.new(s.outputs[0], c.inputs[0]); l.new(s.outputs[2], c.inputs[1])
        v = n.new("ShaderNodeVectorMath"); v.operation = "LENGTH"; l.new(c.outputs[0], v.inputs[0])
        c2 = n.new("ShaderNodeCombineXYZ"); l.new(v.outputs["Value"], c2.inputs[0])
        x = n.new("ShaderNodeTexNoise"); x.inputs["Scale"].default_value = 90; x.inputs["Detail"].default_value = 6
        l.new(c2.outputs[0], x.inputs["Vector"])
        r = n.new("ShaderNodeMapRange"); r.inputs[3].default_value = rough - .07; r.inputs[4].default_value = rough + .1
        l.new(x.outputs[0], r.inputs[0]); l.new(r.outputs[0], b.inputs["Roughness"])
        bp = n.new("ShaderNodeBump"); bp.inputs["Strength"].default_value = .05; bp.inputs["Distance"].default_value = .01
        l.new(x.outputs[0], bp.inputs["Height"]); l.new(bp.outputs[0], b.inputs["Normal"])
    return m

steel = metal("steel", (.30, .31, .33), .27, True)
screw = metal("screw", (.62, .60, .57), .2)

# The outline that is spun round to make the disc: (distance from the middle, depth).
P = [(0, -.20), (.30, -.20), (.315, -.215), (.36, -.215), (.375, -.20), (.375, -.165), (.80, -.165), (.80, -.225), (.815, -.24), (.975, -.24), (1, -.215), (1, 0)]
N = 192
for side in {"left": (-1,), "right": (1,), "both": (-1, 1)}[part]:
    bm = bmesh.new()
    rings = []
    for i in range(N + 1):
        a = -math.pi / 2 + math.pi * i / N
        rings.append([bm.verts.new((side * r * math.cos(a), y, r * math.sin(a))) for r, y in P[1:]])
    front, back = bm.verts.new((0, P[0][1], 0)), bm.verts.new((0, 0, 0))
    for A, B in zip(rings, rings[1:]):
        for j in range(len(A) - 1): bm.faces.new((A[j], A[j + 1], B[j + 1], B[j]))
        bm.faces.new((front, A[0], B[0])); bm.faces.new((back, B[-1], A[-1]))
    for v in rings[0] + rings[-1]: v.co.x = 0
    bm.faces.new([front] + rings[0] + [back] + rings[-1][::-1])
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    me = bpy.data.meshes.new("half"); bm.to_mesh(me)
    for p in me.polygons: p.use_smooth = True
    o = add(bpy.data.objects.new("half", me)); o.data.materials.append(steel); o.location.x = side * gap / 2
    b = o.modifiers.new("b", "BEVEL"); b.width = .008; b.segments = 3; b.limit_method = "ANGLE"; b.angle_limit = .6
    o.modifiers.new("w", "WEIGHTED_NORMAL")
    for k in range(6):
        a = math.radians(-75 + 30 * k)
        bpy.ops.mesh.primitive_cylinder_add(radius=.026, depth=.03, location=(side * (.895 * math.cos(a) + gap / 2), -.238, .895 * math.sin(a)), rotation=(math.pi / 2, 0, 0), vertices=48)
        q = bpy.context.object; q.data.materials.append(screw)
        m = q.modifiers.new("b", "BEVEL"); m.width = .005; m.segments = 2

if wall:  # only for the app icon: the wall, and the light behind the gap
    bpy.ops.mesh.primitive_plane_add(size=14, rotation=(math.pi / 2, 0, 0), location=(0, .01, 0))
    bpy.context.object.data.materials.append(metal("wall", (.028, .029, .032), .5))
    bpy.ops.mesh.primitive_circle_add(radius=.93, fill_type="NGON", rotation=(math.pi / 2, 0, 0), location=(0, -.004, 0), vertices=128)
    m = bpy.data.materials.new("light"); m.use_nodes = True; t = m.node_tree; t.nodes.clear()
    e = t.nodes.new("ShaderNodeEmission"); e.inputs[0].default_value = (1, .075, .008, 1); e.inputs[1].default_value = 3
    t.links.new(e.outputs[0], t.nodes.new("ShaderNodeOutputMaterial").inputs[0]); bpy.context.object.data.materials.append(m)
    for z in (-.58, -.29, .29, .58):
        bpy.ops.mesh.primitive_cylinder_add(radius=.042, depth=gap + .1, location=(0, -.1, z), rotation=(0, math.pi / 2, 0), vertices=64)
        bpy.context.object.data.materials.append(screw); bpy.ops.object.shade_smooth_by_angle()

def area(loc, rot, w, h, power, colour):
    d = bpy.data.lights.new("a", "AREA"); d.energy = power; d.color = colour; d.shape = "RECTANGLE"; d.size = w; d.size_y = h
    o = add(bpy.data.objects.new("a", d)); o.location = loc; o.rotation_euler = [math.radians(x) for x in rot]
area((-2.2, -3, 2.8), (52, 0, -36), 1.2, 3, 230, (.86, .93, 1))
area((2.8, -2.4, .6), (82, 0, 50), .5, 3, 80, (1, .95, .9))
area((0, -3.2, -2.6), (130, 0, 0), 3, .5, 45, (.8, .88, 1))
w = bpy.data.worlds.new("w"); sc.world = w; w.use_nodes = True
w.node_tree.nodes["Background"].inputs[0].default_value = (.012, .013, .016, 1)

view = float(arg[5]) if wall else VIEW  # the icon says how much wall to show
c = bpy.data.cameras.new("c"); c.lens = 70
cam = add(bpy.data.objects.new("c", c)); cam.rotation_euler = (math.pi / 2, 0, 0); sc.camera = cam
cam.location = (0, -(view * 70 / 36 + .24), 0)
sc.render.filepath = out
sc.render.image_settings.file_format = "PNG"
sc.render.image_settings.color_mode = "RGB" if wall else "RGBA"
bpy.ops.render.render(write_still=True)
