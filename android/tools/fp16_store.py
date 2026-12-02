"""Store an ONNX graph's large float weights as fp16 and cast them back to fp32 at load: half the file, same maths.

  python fp16_store.py in.onnx out.onnx
"""
import sys
import numpy as np
import onnx
from onnx import TensorProto, helper, numpy_helper


def convert(src, dst, min_numel=1024):
    m = onnx.load(src)
    g, casts, seen = m.graph, [], {}
    inits = []
    for t in g.initializer:
        if t.data_type != TensorProto.FLOAT or np.prod(t.dims) < min_numel:
            inits.append(t)
            continue
        a = numpy_helper.to_array(t)
        assert np.abs(a).max() < 65504, t.name
        key = (a.shape, hash(a.tobytes()))  # unrolled steps may hold the same weight twice
        if key not in seen:
            seen[key] = t.name
            inits.append(numpy_helper.from_array(a.astype(np.float16), t.name + "_f16"))
            casts.append(helper.make_node("Cast", [t.name + "_f16"], [t.name], to=TensorProto.FLOAT))
        else:
            casts.append(helper.make_node("Identity", [seen[key]], [t.name]))
    del g.initializer[:]
    g.initializer.extend(inits)
    nodes = list(g.node)
    del g.node[:]
    g.node.extend(casts + nodes)
    onnx.save(m, dst)


if __name__ == "__main__":
    convert(sys.argv[1], sys.argv[2])
