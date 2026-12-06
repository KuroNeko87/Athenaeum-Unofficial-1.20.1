"""Athenaeum A0: class- and method-level inventory of athenaeum-1.12 with consumer usage and 1.14/1.16 counterparts.

Consumers scanned: Pyrotech (behavioural reference) + downstream codetaylor projects (design input only).
Output: <out>/athenaeum/{ath_class_inventory,ath_method_inventory}.csv + ath_inventory.json
"""
import os, re, json, csv, sys
from collections import defaultdict, Counter

HERE = os.path.dirname(os.path.abspath(__file__))
_PROJECT = os.path.basename(os.path.dirname(HERE)) == "audit"          # <Athenaeum>/audit/tools layout
ROOT = os.environ.get("ATH_ROOT", os.path.join(HERE, "..", "..") if _PROJECT else os.path.join(HERE, ".."))
REFD = os.environ.get("ATH_REF", os.path.join(ROOT, "reference"))
DOWN = os.environ.get("ATH_DOWNSTREAM", os.path.join(ROOT, "downstream"))
OUT = os.environ.get("ATH_OUT", os.path.join(ROOT, "audit") if _PROJECT else os.path.join(ROOT, "out", "athenaeum", "audit"))
os.makedirs(OUT, exist_ok=True)

V12 = os.path.join(REFD, "athenaeum-1.12", "src", "main", "java")
V14 = os.path.join(REFD, "athenaeum-1.14", "src", "main", "java")
V16 = os.path.join(REFD, "athenaeum-1.16", "src", "main", "java")
CONSUMERS = {
    # Pyrotech 1.12 source: env override, else reference/pyrotech-1.12, else the sibling Pyrotech project's extracted reference
    "pyrotech": os.environ.get("ATH_PYROTECH_SRC", next((p for p in (os.path.join(REFD, "pyrotech-1.12", "src"),
                os.path.join(ROOT, "..", "Pyrotech", "reference", "pyrotech-1.12", "src")) if os.path.isdir(p)),
                os.path.join(REFD, "pyrotech-1.12", "src"))),
    "artisan_worktables_1.12": os.path.join(DOWN, "artisan-worktables-1.12"),
    "artisan_workstumps_1.12": os.path.join(DOWN, "artisan-workstumps-1.12"),
    "artisan_automation_1.12": os.path.join(DOWN, "artisan-automation-1.12"),
    "watercan_1.12": os.path.join(DOWN, "watercan-1.12"),
    "artisan_worktables_1.16": os.path.join(DOWN, "artisan-worktables-1.16"),
}
ATH_PKG = "com.codetaylor.mc.athenaeum"


def jfiles(root):
    for d, _, fs in os.walk(root):
        for f in fs:
            if f.endswith(".java"):
                yield os.path.join(d, f)


def read(p):
    return open(p, encoding="utf-8", errors="replace").read()


def strip_comments(s):
    s = re.sub(r"/\*.*?\*/", "", s, flags=re.S)
    return re.sub(r"//[^\n]*", "", s)


# ---------------------------------------------------------------- subsystem classification
SUBSYS = [  # (package prefix under athenaeum, subsystem, classification, rationale/modern target)
    ("interaction", "Interaction framework / click zones", "Modernize",
     "Primary requirement (brief §5). Rebuild on VoxelShape/AABB zones, server-authoritative Block#use/attack dispatch, RenderHighlightEvent + BER feedback."),
    ("network.tile", "Tile data sync", "Modernize",
     "Already ported to 1.14/1.16 by upstream (network.spi.tile.*). Port forward to 1.20.1 BlockEntity update tags/packets."),
    ("network", "Packet service", "Replace with native",
     "Forge SimpleChannel. Keep a thin registration helper (as 1.16 network.spi.packet did)."),
    ("spi.packet", "Packet base classes", "Replace with native",
     "SimpleChannel message records/encoders. Thin adapter only."),
    ("inventory", "Inventory & fluid abstractions", "Modernize",
     "Ported in 1.14/1.16 (inventory.spi). Port to 1.20.1 IItemHandler/IFluidHandler."),
    ("registry", "Registration utilities", "Replace with native",
     "DeferredRegister/RegistryObject. Optional helper for model/blockstate datagen is out of scope; registration strategies removed."),
    ("module", "Module management", "Modernize",
     "Lightweight module/feature-toggle manager (config-gated, conditions for recipes/loot) without 1.12 lifecycle-routing; upstream dropped it in 1.16."),
    ("recipe", "Recipe infrastructure", "Modernize",
     "1.12 content is small (CompoundIngredientPublic, IRecipeSingle(Fluid)Output, IngredientFluidStack). Modern Athenaeum recipe module adds generic codecs (FluidIngredient, counted/weighted outputs) + the inheritance engine (from util.RecipeHelper.inherit)."),
    ("parser.recipe.item", "Item-string parser", "Replace with native",
     "ResourceLocation + Ingredient/TagKey codecs; meta parsing obsolete after flattening. Keep a legacy-string adapter for config migration only."),
    ("integration.crafttweaker", "CraftTweaker integration (MTLib helpers)", "Remove",
     "MTLib-era action helpers have no 1.20 equivalent; CT 14 provides IRecipeManager/IRuntimeAction natively. Downstream mods implement their own managers."),
    ("integration.jei", "JEI integration helpers", "Modernize",
     "Optional, generic JEI drawable/category helpers for in-world devices (only if used by consumers); isolated optional package."),
    ("integration.gamestages", "GameStages helper (Stages)", "Modernize",
     "Generic stage-requirement value type + optional provider adapter (GameStages 1.20.1). Keeps Stages logic (and/or trees) used by Pyrotech & Artisan."),
    ("integration", "Integration plugin loader", "Modernize",
     "Optional-integration bootstrap keyed by mod id (ModList + reflective class load)."),
    ("tools", "ZenDoc annotations (CraftTweaker doc export)", "Replace with native",
     "@ZenDoc* annotations + exporter that generated CraftTweaker docs. CraftTweaker 14 has native documentation annotations (@Document) and doc generation; downstream mods annotate their own managers."),
    ("gui", "GUI element library", "Modernize (deferred)",
     "Container-GUI widgets used by Artisan Worktables/Automation (GUI mods); Pyrotech is GUI-less (only GuiHelper used, 1 file). Upstream already ported it to 1.16. Out of A1–A7 scope; candidate optional athenaeum module when a GUI downstream port is authorized."),
    ("packer", "Texture atlas packer (dev tool)", "Remove", "Build-time tool, not runtime library."),
    ("property", "Block property helpers", "Replace with native", "BlockStateProperties / Property<T>."),
    ("reference", "Reference data (EnumMaterial, colours)", "Modernize",
     "Material table with Tier impls (flint, bone, modded metals) – data-driven where possible."),
    ("spi", "Base classes (TileEntityBase, BlockBase, ...)", "Modernize", "BlockEntity/Block base classes."),
    ("tile", "Tile helpers", "Modernize", "BlockEntity helpers."),
    ("util", "General-purpose utilities", "Mixed (per class)", "Per-class decision; see method inventory."),
    ("", "Mod bootstrap/config", "Modernize", "@Mod entry + ForgeConfigSpec."),
]

# per-class overrides for util/* where the right answer is known
UTIL_OVERRIDE = {
    "OreDictHelper": ("Replace with native", "Item tags (TagKey) – ore dictionary removed in 1.13"),
    "ModelRegistrationHelper": ("Replace with native", "JSON models + datagen; ModelLoader registration removed"),
    "StackHelper": ("Modernize", "Spawn/insert helpers over IItemHandler/Containers"),
    "BlockHelper": ("Modernize", "Neighbour/update helpers over Level"),
    "Properties": ("Replace with native", "BlockStateProperties"),
    "EnchantmentHelper": ("Replace with native", "net.minecraft.world.item.enchantment.EnchantmentHelper"),
    "BlockMetaMatcher": ("Replace with native", "BlockStatePredicate / tags"),
    "RandomHelper": ("Preserve", "Trivial; keep or use RandomSource"),
    "MathHelper": ("Replace with native", "Mth"),
    "TooltipHelper": ("Modernize", "Component-based tooltip helpers"),
    "StringHelper": ("Preserve", ""),
    "ArrayHelper": ("Preserve", ""),
    "FluidHelper": ("Modernize", "FluidUtil wrappers"),
    "Injector": ("Replace with native", "Reflection-based static field injection for module classes; replaced by DeferredRegister/RegistryObject"),
    "RecipeHelper": ("Modernize", "inherit(...) is the generic recipe-inheritance primitive used by Pyrotech's 13 inheritance hooks -> athenaeum recipe.inheritance (data-driven rules, DAG check); removeAllRecipes/hasFurnaceFoodRecipe -> RecipeManager queries"),
    "AABBHelper": ("Modernize", "Interaction-zone bounds in pixel units (create(x1..z2)/16) -> AABB/VoxelShape helpers incl. facing rotation"),
    "FacingHelper": ("Modernize", "Direction rotation helpers for oriented zones/models"),
    "TickCounter": ("Preserve", "Small BE timing helper"),
    "WeightedPicker": ("Preserve", "Generic weighted random selection (also needed by Dropt replacement in downstream)"),
    "FluidUtilFix": ("Replace with native", "Workarounds for 1.12 FluidUtil bugs; 1.20.1 FluidUtil.interactWithFluidHandler is fixed – verify in A2"),
    "PacketHelper": ("Replace with native", "FriendlyByteBuf.readUtf/writeUtf"),
    "IngredientHelper": ("Modernize", "NBT-aware ingredient -> Forge StrictNBTIngredient / PartialNBTIngredient"),
    "CloneStateMapper": ("Replace with native", "State mappers removed; blockstate JSON/datagen"),
    "FileHelper": ("Preserve", "closeSilently; trivial"),
    "ParticleHelper": ("Modernize", "Progress particles (client) – part of interaction feedback (A4)"),
    "SoundHelper": ("Modernize", "Server sound playback with pitch helpers – part of interaction feedback (A4)"),
    "RenderHelper": ("Modernize", "Item/model rendering inside BERs (A4) -> ItemRenderer/BakedModel APIs, PoseStack"),
    "MathConstants": ("Preserve", "Constants"),
}


def subsystem_of(pkg_rel):
    for pre, name, cls, why in SUBSYS:
        if pre == "" and pkg_rel == "":
            return name, cls, why
        if pre and (pkg_rel == pre or pkg_rel.startswith(pre + ".")):
            return name, cls, why
    return "Other", "Review", ""


# ---------------------------------------------------------------- parse 1.12 classes
classes = {}
for p in jfiles(V12):
    src = strip_comments(read(p))
    rel = os.path.relpath(p, V12).replace(os.sep, "/")
    pkg = rel.rsplit("/", 1)[0].replace("/", ".")
    name = os.path.basename(p)[:-5]
    km = re.search(r"\b(?:public\s+)?(?:(abstract)\s+)?(?:final\s+)?(class|interface|enum|@interface)\s+" + name + r"\b", src)
    kind = (("abstract " if km and km.group(1) else "") + (km.group(2) if km else "?"))
    ext = re.search(r"\b" + name + r"\b[^{]*?\bextends\s+([\w.<>, ]+?)(?:\s+implements|\s*\{)", src)
    impl = re.search(r"\b" + name + r"\b[^{]*?\bimplements\s+([\w.<>, ]+?)\s*\{", src)
    methods = []
    for m in re.finditer(r"\n\s*public\s+((?:static\s+|final\s+|abstract\s+|synchronized\s+|default\s+)*)(?:<[^>]+>\s+)?([\w.<>\[\], ?]+?)\s+(\w+)\s*\(([^)]*)\)", src):
        if m.group(3) in ("if", "for", "while", "switch", "return", "new"):
            continue
        params = re.sub(r"\s+", " ", m.group(4)).strip()
        params = re.sub(r"@\w+(\([^)]*\))?\s*", "", params)
        methods.append({"name": m.group(3), "static": "static" in m.group(1), "abstract": "abstract" in m.group(1),
                        "returns": m.group(2).strip(), "params": params})
    # constructors
    for m in re.finditer(r"\n\s*(?:public|protected)\s+" + name + r"\s*\(([^)]*)\)", src):
        methods.append({"name": "<init>", "static": False, "abstract": False, "returns": "", "params": re.sub(r"\s+", " ", m.group(1)).strip()})
    nested = re.findall(r"\n\s+(?:public\s+)?(?:static\s+)?(?:abstract\s+)?(?:final\s+)?(?:class|interface|enum)\s+(\w+)", src)
    classes[name if name not in classes else f"{pkg}.{name}"] = {
        "class": name, "package": pkg, "file": rel, "kind": kind, "extends": (ext.group(1).strip() if ext else ""),
        "implements": (impl.group(1).strip() if impl else ""), "lines": src.count("\n") + 1, "methods": methods,
        "nested": [n for n in nested if n != name], "src": src}

names = {c["class"] for c in classes.values()}
fq_of = {c["class"]: f"{ATH_PKG}.{c['package']}.{c['class']}" for c in classes.values()}

# ---------------------------------------------------------------- internal dependency graph (for transitive closure)
deps = defaultdict(set)
for k, c in classes.items():
    toks = set(re.findall(r"\b([A-Z]\w+)\b", c["src"]))
    for t in toks & names:
        if t != c["class"]:
            deps[c["class"]].add(t)

# ---------------------------------------------------------------- consumer usage
usage = {cn: {} for cn in CONSUMERS}
method_usage = {cn: defaultdict(Counter) for cn in CONSUMERS}
for cn, root in CONSUMERS.items():
    if not os.path.isdir(root):
        print("WARN missing consumer", cn, root, file=sys.stderr)
        continue
    per_class = Counter()
    for p in jfiles(root):
        s = read(p)
        imps = set(re.findall(r"import\s+(?:static\s+)?" + re.escape(ATH_PKG) + r"\.([\w.]+?)(?:\.\*)?;", s))
        used = set()
        for imp in imps:
            parts = imp.split(".")
            for i, part in enumerate(parts):
                if part in names:
                    used.add(part)
                    break
        for u in used:
            per_class[u] += 1
            body = strip_comments(s)
            # static calls  Class.method(
            for mm in re.finditer(r"\b" + u + r"\.(\w+)\s*\(", body):
                method_usage[cn][u][mm.group(1)] += 1
            # instance/override use: any method name of that class appearing as .name( or override signature
            body_ns = re.sub(r"\b" + u + r"\.\w+\s*\(", " (", body)  # static calls already counted above
            for meth in {m["name"] for m in classes.get(u, {"methods": []})["methods"]} if u in classes else set():
                if meth == "<init>":
                    n = len(re.findall(r"new\s+" + u + r"\s*[<(]", body))
                else:
                    n = len(re.findall(r"[.\s]" + meth + r"\s*\(", body_ns))
                if n:
                    method_usage[cn][u][meth] += n
            if re.search(r"(extends|implements)\s+[^{]*\b" + u + r"\b", body):
                method_usage[cn][u]["<subclassed>"] += 1
    usage[cn] = per_class

# transitive closure from Pyrotech direct use
direct_pyro = set(usage["pyrotech"])
closure, stack = set(direct_pyro), list(direct_pyro)
while stack:
    c = stack.pop()
    for d in deps.get(c, ()):
        if d not in closure:
            closure.add(d); stack.append(d)

# ---------------------------------------------------------------- 1.14 / 1.16 counterparts
def index(root):
    idx = {}
    for p in jfiles(root):
        n = os.path.basename(p)[:-5]
        s = strip_comments(read(p))
        idx[n] = {"file": os.path.relpath(p, root).replace(os.sep, "/"),
                  "methods": set(re.findall(r"\n\s*public\s+(?:static\s+|final\s+|abstract\s+|default\s+)*(?:<[^>]+>\s+)?[\w.<>\[\], ?]+?\s+(\w+)\s*\(", s))}
    return idx


i14, i16 = index(V14), index(V16)

# ---------------------------------------------------------------- emit
cls_rows, meth_rows = [], []
for k, c in sorted(classes.items(), key=lambda x: (x[1]["package"], x[1]["class"])):
    pr = c["package"].replace("com.codetaylor.mc.athenaeum", "").lstrip(".")
    sub, cl, why = subsystem_of(pr)
    if c["class"] in UTIL_OVERRIDE and pr.startswith("util"):
        cl, why = UTIL_OVERRIDE[c["class"]]
    if c["class"] in ("IntegrationPluginHandler", "ModuleIntegration", "PluginDelegate", "PluginModDelegate"):
        sub, cl, why = ("Integration plugin loader", "Modernize",
                        "Optional-integration plugin loader used by the module system (registerIntegrationPlugin) – lives in the crafttweaker package upstream but is generic")
    if pr.startswith("packer"):
        why = "Runtime/dev texture-atlas packer. Used by Artisan Automation 1.12 only; not needed by Pyrotech. Out of scope; revisit if Artisan Automation is authorized."
    u = {cn: usage[cn].get(c["class"], 0) for cn in CONSUMERS}
    used_by = [cn for cn, v in u.items() if v]
    pyro = u["pyrotech"] > 0
    in_closure = c["class"] in closure
    if not used_by and not in_closure and cl not in ("Remove", "Modernize (deferred)"):
        cl_final, why_final = ("Remove" if sub not in ("Interaction framework / click zones",) else cl,
                               "Not used by Pyrotech (directly or transitively) nor by any surveyed downstream mod" + ("; " + why if why else ""))
    else:
        cl_final, why_final = cl, why
    if cl_final in ("Remove", "Deprecate", "Modernize (deferred)") and pyro:
        cl_final, why_final = "Replace with native", f"Used by Pyrotech ({u['pyrotech']} files) – cannot be dropped silently; consumer migrates to native API. " + why
    cls_rows.append({
        "id": f"ATH-C-{len(cls_rows) + 1:03d}", "package": pr.lstrip(".") or "(root)", "class": c["class"], "kind": c["kind"],
        "extends": c["extends"], "implements": c["implements"], "lines": c["lines"], "public_methods": sum(1 for m in c["methods"] if m["name"] != "<init>"),
        "subsystem": sub, "classification": cl_final, "rationale": why_final,
        "pyrotech_files": u["pyrotech"], "pyrotech_transitive_only": (not pyro) and in_closure,
        "downstream_users": ";".join(f"{cn}({u[cn]})" for cn in used_by if cn != "pyrotech"),
        "in_1.14": i14.get(c["class"], {}).get("file", ""), "in_1.16": i16.get(c["class"], {}).get("file", ""),
        "internal_deps": ";".join(sorted(deps.get(c["class"], ()))), "source": f"athenaeum-1.12/src/main/java/{c['file']}",
        "status": "not_started"})
    for m in c["methods"]:
        mu = {cn: method_usage[cn][c["class"]].get(m["name"], 0) for cn in CONSUMERS}
        meth_rows.append({
            "id": f"ATH-M-{len(meth_rows) + 1:04d}", "class": c["class"], "package": pr.lstrip(".") or "(root)", "method": m["name"],
            "static": m["static"], "abstract": m["abstract"], "returns": m["returns"], "params": m["params"],
            "pyrotech_refs": mu["pyrotech"], "downstream_refs": sum(v for cn, v in mu.items() if cn != "pyrotech"),
            "in_1.16": m["name"] in i16.get(c["class"], {}).get("methods", set()),
            "class_classification": cl_final, "status": "not_started"})

FIELDS_C = ["id", "package", "class", "kind", "extends", "implements", "lines", "public_methods", "subsystem", "classification", "rationale",
            "pyrotech_files", "pyrotech_transitive_only", "downstream_users", "in_1.14", "in_1.16", "internal_deps", "source", "status"]
FIELDS_M = ["id", "class", "package", "method", "static", "abstract", "returns", "params", "pyrotech_refs", "downstream_refs", "in_1.16",
            "class_classification", "status"]
for name, rows, fields in (("ath_class_inventory.csv", cls_rows, FIELDS_C), ("ath_method_inventory.csv", meth_rows, FIELDS_M)):
    with open(os.path.join(OUT, name), "w", newline="", encoding="utf-8") as fh:
        w = csv.DictWriter(fh, fieldnames=fields); w.writeheader(); [w.writerow(r) for r in rows]

# 1.16-only classes (new upstream work)
only16 = sorted(set(i16) - names)
stats = {}
for label, root in (("1.12.2", V12), ("1.14 (develop/1.14)", V14), ("1.16.4", V16)):
    fs = list(jfiles(root))
    stats[label] = {"java_files": len(fs), "lines": sum(read(p).count("\n") + 1 for p in fs)}
summary = {
    "stats": stats,
    "classes_1.12": len(cls_rows), "public_methods_1.12": sum(r["public_methods"] for r in cls_rows),
    "pyrotech_direct_classes": len(direct_pyro), "pyrotech_closure_classes": len(closure),
    "classification": dict(Counter(r["classification"] for r in cls_rows)),
    "classification_by_lines": {k: sum(r["lines"] for r in cls_rows if r["classification"] == k) for k in set(r["classification"] for r in cls_rows)},
    "subsystems": {s: {"classes": sum(1 for r in cls_rows if r["subsystem"] == s),
                       "lines": sum(r["lines"] for r in cls_rows if r["subsystem"] == s),
                       "pyrotech_closure": sum(1 for r in cls_rows if r["subsystem"] == s and (r["pyrotech_files"] or r["pyrotech_transitive_only"])),
                       "in_1.16": sum(1 for r in cls_rows if r["subsystem"] == s and r["in_1.16"])} for s in sorted(set(r["subsystem"] for r in cls_rows))},
    "consumer_class_counts": {cn: len(v) for cn, v in usage.items()},
    "consumer_file_usages": {cn: sum(v.values()) for cn, v in usage.items()},
    "only_in_1.16": only16,
    "pyrotech_methods_used": sum(1 for r in meth_rows if r["pyrotech_refs"]),
    "subsystem_rationale": {n: f"{c_} – {w}" for _, n, c_, w in SUBSYS},
}
json.dump(summary, open(os.path.join(OUT, "ath_inventory_summary.json"), "w"), indent=1, sort_keys=True)
print(json.dumps(summary, indent=1, sort_keys=True))
