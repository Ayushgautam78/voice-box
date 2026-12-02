import numpy as np, onnx, onnxruntime as ort, psutil, time, sys
print("onnxruntime", ort.__version__)
from onnxruntime.quantization.matmul_nbits_quantizer import MatMulNBitsQuantizer, DefaultWeightOnlyQuantConfig
for bits, acc in ((8, 4), (8, 0), (4, 4)):
    c = DefaultWeightOnlyQuantConfig(block_size=32, is_symmetric=True, accuracy_level=acc or None, bits=bits)
    q = MatMulNBitsQuantizer(onnx.load("onnx/turbo/step.onnx"), algo_config=c, bits=bits); q.process(); q.model.save_model_to_file(f"onnx/turbo/step.q{bits}_{acc}.onnx", use_external_data_format=False)
R = np.load("turbo_ref.npz"); x, ref, n = R["x"], R["l"], int(R["n"]); P = x.shape[1] - n
for f in ("turbo_step.fp16.onnx", "step.q8_4.onnx", "step.q8_0.onnx", "step.q4_4.onnx"):
    r0 = psutil.Process().memory_info().rss; so = ort.SessionOptions(); so.intra_op_num_threads = 4; so.enable_cpu_mem_arena = False
    s = ort.InferenceSession("onnx/turbo/" + f, so); pk = pv = np.zeros((24, 1, 16, 0, 64), np.float32); kl = []; top = []
    lg, pk, pv = s.run(None, {"inputs_embeds": x[:, :P + 1], "past_k": pk, "past_v": pv}); t0 = time.time()
    for j in range(n):
        q = lg[0] - lg[0].max(); q = q - np.log(np.exp(q).sum()); kl.append((np.exp(ref[j]) * (ref[j] - q)).sum()); top.append(q.argmax() == ref[j].argmax())
        if j < n - 1: lg, pk, pv = s.run(None, {"inputs_embeds": x[:, P + 1 + j:P + 2 + j], "past_k": pk, "past_v": pv})
    import os
    print(f"{f:22} {os.path.getsize('onnx/turbo/'+f)/1e6:5.0f} MB  memory +{(psutil.Process().memory_info().rss-r0)/1e6:5.0f}  {(time.time()-t0)/(n-1)*1000:.0f} ms/token  KL {np.mean(kl):.4f}  top-1 {100*np.mean(top):.0f}%", flush=True); del s
