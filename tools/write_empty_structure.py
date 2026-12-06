"""Writes a gzip'd NBT structure template (N x N x N of air, default 3) for Forge GameTests.
Usage: python write_empty_structure.py <out.nbt> [size]"""
import gzip, struct, sys

def s(v): b = v.encode("utf-8"); return struct.pack(">H", len(b)) + b
def tag(t, name, payload): return bytes([t]) + s(name) + payload
def int_(v): return struct.pack(">i", v)
def list_(elem_type, items): return bytes([elem_type]) + struct.pack(">i", len(items)) + b"".join(items)
def compound(entries): return b"".join(entries) + b"\x00"

DATA_VERSION_1_20_1 = 3465
N = int(sys.argv[2]) if len(sys.argv) > 2 else 3
blocks = [compound([tag(9, "pos", list_(3, [int_(x), int_(y), int_(z)])), tag(3, "state", int_(0))])
          for y in range(N) for z in range(N) for x in range(N)]
root = compound([
    tag(3, "DataVersion", int_(DATA_VERSION_1_20_1)),
    tag(9, "size", list_(3, [int_(N), int_(N), int_(N)])),
    tag(9, "palette", list_(10, [compound([tag(8, "Name", s("minecraft:air"))])])),
    tag(9, "blocks", list_(10, blocks)),
    tag(9, "entities", list_(10, [])),
])
data = tag(10, "", root)
with gzip.open(sys.argv[1], "wb") as fh:
    fh.write(data)
