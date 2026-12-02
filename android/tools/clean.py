"""Neural noise removal (DPDFNet-2 48 kHz, Apache-2.0) and DNSMOS scoring (signal / background / overall, 1-5)."""
import numpy as np, librosa, onnxruntime as ort
DN = ort.InferenceSession("tools/dpdfnet2_48k.onnx", providers=["CPUExecutionProvider"]); MD = DN.get_modelmeta().custom_metadata_map
N, H = 960, 480
WIN = np.sin(np.pi / 2 * np.sin(np.pi * (np.arange(N) + .5) / N) ** 2).astype(np.float32)
def denoise(x24, strength=1.0):
    """strength 0..1 blends the cleaned and original spectra."""
    x = librosa.resample(np.asarray(x24, np.float32), orig_sr=24000, target_sr=48000)
    n0 = len(x); x = np.pad(x, (N // 2, N // 2 + 5 * H), mode="constant")
    st = np.zeros(int(MD["state_size"]), np.float32); e = np.array(MD["erb_norm_init"].split(","), np.float32); s = np.array(MD["spec_norm_init"].split(","), np.float32)
    k = int(MD["erb_norm_state_size"]); st[:len(e)] = e; st[k:k + len(s)] = s
    out = np.zeros(len(x) + N); F = (len(x) - N) // H + 1; specs = []
    for i in range(F):
        X = np.fft.rfft(x[i * H:i * H + N] * WIN); specs.append(X)
        y, st = DN.run(None, {"spec": np.stack([X.real, X.imag], -1)[None, None].astype(np.float32), "state_in": st})
        Y = y[0, 0, :, 0] + 1j * y[0, 0, :, 1]
        if i >= 4: out[(i - 4) * H:(i - 4) * H + N] += np.fft.irfft(strength * Y + (1 - strength) * specs[i - 4]) * WIN
    return librosa.resample(out[N // 2:N // 2 + n0].astype(np.float32), orig_sr=48000, target_sr=24000)
MOS = ort.InferenceSession("tools/sig_bak_ovr.onnx", providers=["CPUExecutionProvider"])
PS, PB, PO = np.poly1d([-0.08397278, 1.22083953, 0.0052439]), np.poly1d([-0.13166888, 1.60915514, -0.39604546]), np.poly1d([-0.06766283, 1.11546468, 0.04602535])
def mos(x24):
    w = librosa.resample(np.asarray(x24, np.float32), orig_sr=24000, target_sr=16000); L = 144160
    while len(w) < L: w = np.concatenate([w, w])
    r = [MOS.run(None, {"input_1": w[i:i + L][None].astype(np.float32)})[0][0] for i in range(0, len(w) - L + 1, 16000)]
    s, b, o = np.mean(r, 0); return PS(s), PB(b), PO(o)
def floor(x):
    """Level in the quietest 10% of 20 ms frames inside the speech, relative to speech, dB."""
    x = np.asarray(x); f = x[:len(x) // 480 * 480].reshape(-1, 480); e = 10 * np.log10((f ** 2).mean(1) + 1e-12); return np.percentile(e, 10) - np.percentile(e, 90)
