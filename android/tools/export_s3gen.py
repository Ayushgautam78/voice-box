"""Export Nano's speech-token -> waveform half (flow + HiFT vocoder) to ONNX, then int8 the flow.

  python export_s3gen.py models/nano-in onnx/nano-in

flow.onnx:  tokens[1,N] (voice prompt tokens + new tokens), prompt_feat[1,M,80], xvector[1,192], noise[1,80,2N]
            -> mel[1,80,2N-M]   (2 meanflow Euler steps, no padding, batch 1)
hift.onnx:  mel[1,80,F], phase[1,9,1], noise[1,9,480F] -> wav[1,480F]
Random numbers are inputs so the graphs are deterministic and the app owns the RNG.
torch.stft/istft do not export, so both are rewritten as (transposed) convolutions with a fixed DFT basis.
"""
import sys
from pathlib import Path

import numpy as np
import onnxruntime as ort
import torch
import torch.nn.functional as F
from torch import nn

from bench import load

N_FFT, HOP = 16, 4
UP = 480  # waveform samples per mel frame: 8*5*3 upsampling * hop 4


def dft_bases(window: torch.Tensor) -> tuple[torch.Tensor, torch.Tensor]:
    n = torch.arange(N_FFT, dtype=torch.float64)
    k = torch.arange(N_FFT // 2 + 1, dtype=torch.float64)
    ang = 2 * torch.pi * k[:, None] * n[None] / N_FFT
    w = window.double()
    fwd = torch.cat([torch.cos(ang) * w, -torch.sin(ang) * w])[:, None]  # (18,1,16)
    # inverse: column j = irfft of a unit spectrum, times the synthesis window
    inv = []
    for j in range(2 * (N_FFT // 2 + 1)):
        spec = torch.zeros(N_FFT // 2 + 1, dtype=torch.complex128)
        spec[j % 9] = 1 if j < 9 else 1j
        inv.append(torch.fft.irfft(spec, n=N_FFT) * w)
    return fwd.float(), torch.stack(inv)[:, None].float()  # (18,1,16)


class Stft(nn.Module):
    def __init__(self, window: torch.Tensor) -> None:
        super().__init__()
        fwd, inv = dft_bases(window)
        self.register_buffer("fwd", fwd)
        self.register_buffer("inv", inv)
        self.register_buffer("win_sq", (window ** 2)[None, None])

    def stft(self, x: torch.Tensor) -> torch.Tensor:  # x (1,L) -> (1,18,frames) real|imag
        x = F.pad(x[:, None], (N_FFT // 2, N_FFT // 2), mode="reflect")
        return F.conv1d(x, self.fwd, stride=HOP)

    def istft(self, spec: torch.Tensor) -> torch.Tensor:  # spec (1,18,frames) -> (1,L)
        y = F.conv_transpose1d(spec, self.inv, stride=HOP)
        env = F.conv_transpose1d(torch.ones_like(spec[:, :1]), self.win_sq, stride=HOP)
        y = y / env.clamp(min=1e-11)
        return y[:, 0, N_FFT // 2: y.shape[-1] - N_FFT // 2]


class Flow(nn.Module):
    def __init__(self, flow) -> None:
        super().__init__()
        self.f = flow

    def forward(self, tokens, prompt_feat, xvector, noise):
        f = self.f
        spk = f.spk_embed_affine_layer(F.normalize(xvector, dim=1))
        h, _ = f.encoder(f.input_embedding(tokens), torch.tensor([tokens.shape[1]]))
        mu = f.encoder_proj(h).transpose(1, 2)
        T, M = mu.shape[2], prompt_feat.shape[1]
        cond = torch.cat([prompt_feat, torch.zeros(1, T - M, 80)], dim=1).transpose(1, 2)
        mask = torch.ones(1, 1, T)
        x = noise
        est = f.decoder.estimator
        for t, r in ((0.0, 0.5), (0.5, 1.0)):
            tt, rr = torch.tensor([t]), torch.tensor([r])
            x = x + (r - t) * est(x, mask=mask, mu=mu, t=tt, spks=spk, cond=cond, r=rr)
        return x[:, :, M:]


class Hift(nn.Module):
    def __init__(self, g) -> None:
        super().__init__()
        self.g = g
        self.st = Stft(g.stft_window)
        sg = g.m_source.l_sin_gen
        self.sr, self.amp, self.nstd, self.thr = sg.sampling_rate, sg.sine_amp, sg.noise_std, sg.voiced_threshold
        self.register_buffer("harm", torch.arange(1, sg.harmonic_num + 2, dtype=torch.float32)[None, :, None])

    def forward(self, mel, phase, noise):
        g = self.g
        f0 = g.f0_predictor(mel)[:, None]  # (1,1,F)
        f0 = f0.repeat_interleave(UP, dim=2)  # nearest upsample, same as nn.Upsample
        theta = 2 * torch.pi * torch.remainder(torch.cumsum(f0 * self.harm / self.sr, dim=-1), 1.0)
        uv = (f0 > self.thr).float()
        sine = self.amp * torch.sin(theta + phase) * uv + (uv * self.nstd + (1 - uv) * self.amp / 3) * noise
        s = g.m_source.l_tanh(g.m_source.l_linear(sine.transpose(1, 2))).transpose(1, 2)  # (1,1,L)
        s_stft = self.st.stft(s[:, 0])
        x = g.conv_pre(mel)
        for i in range(g.num_upsamples):
            x = g.ups[i](F.leaky_relu(x, g.lrelu_slope))
            if i == g.num_upsamples - 1:
                x = g.reflection_pad(x)
            x = x + g.source_resblocks[i](g.source_downs[i](s_stft))
            x = sum(g.resblocks[i * g.num_kernels + j](x) for j in range(g.num_kernels)) / g.num_kernels
        x = g.conv_post(F.leaky_relu(x))
        mag = torch.exp(x[:, :9]).clamp(max=1e2)
        ph = torch.sin(x[:, 9:])
        wav = self.st.istft(torch.cat([mag * torch.cos(ph), mag * torch.sin(ph)], dim=1))
        return wav.clamp(-g.audio_limit, g.audio_limit)


def reference_hift(g, mel, phase, noise):
    """The original vocoder with its random draws replaced by our inputs."""
    sg = g.m_source.l_sin_gen
    orig_randn, orig_sample = torch.randn_like, torch.distributions.Uniform.sample
    torch.randn_like = lambda t: noise
    torch.distributions.Uniform.sample = lambda self, sample_shape: phase.clone()
    try:
        import chatterbox.models.s3gen.hifigan as h
        h.torch.randn_like = torch.randn_like
        wav, _ = g.inference(mel)
    finally:
        torch.randn_like, torch.distributions.Uniform.sample = orig_randn, orig_sample
    return wav


def main(model_dir: Path, out: Path) -> None:
    out.mkdir(parents=True, exist_ok=True)
    torch.manual_seed(0)
    m = load(model_dir)
    s = m.s3gen.eval()
    ref = m.conds.gen  # built-in voice: prompt_token, prompt_feat, embedding
    new = torch.randint(0, 6561, (1, 60))
    tokens = torch.cat([ref["prompt_token"], new], dim=1)
    noise = torch.randn(1, 80, 2 * tokens.shape[1])
    flow_in = (tokens, ref["prompt_feat"].detach(), ref["embedding"].detach(), noise)

    flow, hift = Flow(s.flow).eval(), Hift(s.mel2wav).eval()
    with torch.no_grad():
        import chatterbox.models.s3gen.flow_matching as fm
        orig = fm.torch.randn_like
        fm.torch.randn_like = lambda t: noise.clone()  # original draws its own prompt-region noise
        try:
            mel_ref = s.flow.inference(token=new, token_len=torch.tensor([60]), finalize=True, n_timesteps=2,
                                       meanflow=True, noised_mels=noise[:, :, 2 * ref["prompt_token"].shape[1]:],
                                       **{k: v for k, v in ref.items()})[0]
        finally:
            fm.torch.randn_like = orig
        print(f"flow wrapper vs original (pytorch): {(flow(*flow_in) - mel_ref).abs().max():.2e}")
        torch.onnx.export(flow, flow_in, out / "flow.onnx", opset_version=17,
                          input_names=["tokens", "prompt_feat", "xvector", "noise"], output_names=["mel"],
                          dynamic_axes={"tokens": {1: "N"}, "prompt_feat": {1: "M"}, "noise": {2: "T"}, "mel": {2: "F"}})

        mel = mel_ref
        Fr = mel.shape[2]
        phase = torch.rand(1, 9, 1) * 2 * torch.pi - torch.pi
        phase[:, 0] = 0
        hnoise = torch.randn(1, 9, Fr * UP)
        wav_ref = reference_hift(s.mel2wav, mel, phase, hnoise)
        print(f"hift wrapper vs original (pytorch): {(hift(mel, phase, hnoise) - wav_ref).abs().max():.2e}")
        torch.onnx.export(hift, (mel, phase, hnoise), out / "hift.onnx", opset_version=17,
                          input_names=["mel", "phase", "noise"], output_names=["wav"],
                          dynamic_axes={"mel": {2: "F"}, "noise": {2: "L"}, "wav": {1: "L"}})

    so = ort.SessionOptions()
    fs = ort.InferenceSession(str(out / "flow.onnx"), so, providers=["CPUExecutionProvider"])
    mel_onnx = fs.run(None, {k: v.detach().numpy() for k, v in zip(["tokens", "prompt_feat", "xvector", "noise"], flow_in)})[0]
    print(f"flow onnx vs original: {np.abs(mel_onnx - mel_ref.numpy()).max():.2e}")
    hs = ort.InferenceSession(str(out / "hift.onnx"), so, providers=["CPUExecutionProvider"])
    wav_onnx = hs.run(None, {"mel": mel.numpy(), "phase": phase.numpy(), "noise": hnoise.numpy()})[0]
    print(f"hift onnx vs original: {np.abs(wav_onnx - wav_ref.numpy()).max():.2e}")

    import onnx
    from onnxruntime.quantization import QuantType, quantize_dynamic
    from onnxruntime.quantization.shape_inference import quant_pre_process
    # The two unrolled Euler steps share weights through Identity nodes, which the quantizer skips; fold them first.
    quant_pre_process(str(out / "flow.onnx"), str(out / "flow.pre.onnx"), skip_symbolic_shape=True)
    quantize_dynamic(out / "flow.pre.onnx", out / "flow.int8.onnx", weight_type=QuantType.QInt8,
                     op_types_to_quantize=["MatMul", "Gemm"],
                     extra_options={"DefaultTensorType": onnx.TensorProto.FLOAT})
    fq = ort.InferenceSession(str(out / "flow.int8.onnx"), so, providers=["CPUExecutionProvider"])
    mel_q = fq.run(None, {k: v.detach().numpy() for k, v in zip(["tokens", "prompt_feat", "xvector", "noise"], flow_in)})[0]
    print(f"flow int8 vs original: mean abs {np.abs(mel_q - mel_ref.numpy()).mean():.3f} (mel range {mel_ref.min():.1f}..{mel_ref.max():.1f})")
    # flow.onnx (fp32) kept for A/B checks
    (out / "flow.pre.onnx").unlink()


if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]))
