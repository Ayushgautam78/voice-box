package com.voicelab.nanotest

import kotlin.math.*

/** Changing how finished speech is delivered: speed, pitch, intonation, whispering. The same steps as the PC version (shape.py). */
object Shape {
    private const val SR = Nano.SR
    private const val HOP = SR / 100
    private const val LO = SR / 420
    private const val HI = SR / 65

    private fun mid(a: List<Double>) = a.sorted().let { if (it.size % 2 == 1) it[it.size / 2] else (it[it.size / 2 - 1] + it[it.size / 2]) / 2 }

    /** Pitch period in samples for every 10 ms, 0 where there is none. */
    fun pitch(x: FloatArray): DoubleArray {
        val n = x.size / HOP + 1
        val w = 2 * HI
        val p = DoubleArray(x.size + 4 * HI + HOP).also { for (i in x.indices) it[HI + i] = x[i].toDouble() }
        val out = DoubleArray(n)
        val energy = DoubleArray(n)
        val nc = DoubleArray(HI + 1)
        val cum = DoubleArray(w + HI + 1)
        for (i in 0 until n) {
            val at = i * HOP
            for (k in 0 until w + HI) cum[k + 1] = cum[k] + p[at + k] * p[at + k]
            energy[i] = cum[w] / w
            if (energy[i] < 1e-7) continue
            var best = -1.0
            for (lag in LO - 1..HI) {
                var r = 0.0
                for (k in 0 until w) r += p[at + k] * p[at + k + lag]
                nc[lag] = r / sqrt(cum[w] * (cum[w + lag] - cum[lag]) + 1e-12)
                if (lag >= LO) best = max(best, nc[lag])
            }
            if (best < 0.6) continue
            for (k in LO until HI) if (nc[k] >= 0.88 * best && nc[k] >= nc[k - 1] && nc[k] >= nc[k + 1]) { out[i] = k.toDouble(); break }
        }
        val top = energy.maxOrNull() ?: 0.0
        for (i in 0 until n) if (energy[i] < top * 1e-4) out[i] = 0.0
        val v = out.filter { it > 0 }
        if (v.isEmpty()) return out
        val m = mid(v)
        for (i in 0 until n) if (out[i] > m * 1.9 || out[i] < m / 2.2) out[i] = 0.0
        for (i in 0 until n) if (out[i] > 0) out[i] = mid((max(0, i - 2)..min(n - 1, i + 2)).map { out[it] }.filter { it > 0 })
        for (i in 1 until n - 1) {
            if (out[i] == 0.0 && out[i - 1] > 0 && out[i + 1] > 0) out[i] = (out[i - 1] + out[i + 1]) / 2
            else if (out[i] > 0 && out[i - 1] == 0.0 && out[i + 1] == 0.0) out[i] = 0.0
        }
        return out
    }

    /** Pitch-synchronous overlap-add. [spread] > 1 widens the ups and downs of the voice, < 1 flattens them, [shake] trembles. */
    fun shape(x: FloatArray, speed: Double, semis: Double, spread: Double, shake: Double = 0.0): FloatArray {
        if ((abs(speed - 1) < 0.01 && abs(semis) < 0.05 && abs(spread - 1) < 0.01 && shake == 0.0) || x.size < SR / 5) return x
        val t = pitch(x)
        val voiced = t.filter { it > 0 }
        val med = if (voiced.isEmpty()) 200.0 else exp(voiced.sumOf { ln(it) } / voiced.size)
        val marks = ArrayList<Double>()
        val per = ArrayList<Double>()
        val voc = ArrayList<Boolean>()
        var at = 0.0
        var tracking = false
        while (at < x.size) {
            val k = t[min(t.size - 1, at.toInt() / HOP)]
            val step: Double
            if (k > 0) {
                if (tracking) { // line up with the previous grain
                    val a = marks.last().toInt(); val h = k.toInt() / 2
                    val lo = (at - 0.25 * k).toInt(); val hi = (at + 0.25 * k).toInt()
                    if (a - h >= 0 && lo - h >= 0 && hi + h + 1 < x.size) {
                        var best = -1e9
                        for (c in lo..hi) {
                            var dot = 0.0; var e = 1e-9
                            for (q in -h until h) { val b = x[c + q].toDouble(); dot += b * x[a + q]; e += b * b }
                            val s = dot / sqrt(e)
                            if (s > best) { best = s; at = c.toDouble() }
                        }
                    }
                } else {
                    val lo = at.toInt(); val hi = min(x.size, (at + k).toInt())
                    if (hi > lo) at = (lo until hi).maxByOrNull { abs(x[it]) }!!.toDouble()
                }
                step = k; tracking = true
            } else { step = HOP / 2.0; tracking = false }
            if (marks.isNotEmpty() && at <= marks.last()) { at = marks.last() + step; if (at >= x.size) break }
            marks.add(at); per.add(step); voc.add(k > 0)
            at += step
        }
        val total = (x.size / speed).toInt()
        val out = DoubleArray(total + 2 * HI)
        val norm = DoubleArray(total + 2 * HI)
        var u = 0.0
        var i = 0
        var prev = -1
        var flip = false
        while (u < total) {
            while (i + 1 < marks.size && abs(marks[i + 1] - u * speed) < abs(marks[i] - u * speed)) i++
            var step = per[i]
            var half = step.toInt()
            if (voc[i]) {
                val ratio = 2.0.pow((semis + shake * sin(2 * PI * 5.8 * u / SR)) / 12) * (med / per[i]).pow(spread - 1)
                step = per[i] / ratio.coerceIn(0.55, 1.8)
            } else half = HOP
            val c = marks[i].toInt()
            flip = i == prev && !voc[i] && !flip // a repeated hiss must not buzz
            val o = u.toInt() - half
            for (q in 0 until 2 * half) {
                val d = o + q
                if (d < 0 || d >= out.size) continue
                val w = 0.5 - 0.5 * cos(PI * (q + 0.5) / half)
                val s = c - half + if (flip) 2 * half - 1 - q else q
                if (s in x.indices) out[d] += x[s] * w
                norm[d] += w
            }
            prev = i
            u += step
        }
        return FloatArray(total) { (out[it] / max(norm[it], 0.35)).toFloat() }
    }

    /** The buzz of the vocal cords replaced by breath: spectral envelope kept, noise as the source. */
    fun whisper(x: FloatArray): FloatArray {
        val n = 1024; val h = 256
        val rng = java.util.Random(1)
        val win = DoubleArray(n) { sqrt(0.5 - 0.5 * cos(2 * PI * it / n)) }
        val p = DoubleArray(x.size + 2 * n + h).also { for (i in x.indices) it[n + i] = x[i].toDouble() }
        val noise = DoubleArray(p.size) { rng.nextGaussian() }
        val out = DoubleArray(p.size)
        val tilt = DoubleArray(n / 2 + 1) { val f = it * SR.toDouble() / n; (f / 700).coerceIn(0.12, 1.0) * 10.0.pow(((f - 1000) / 5000).coerceIn(0.0, 1.0) * 9 / 20) }
        val fft = Fft(n)
        val re = DoubleArray(n); val a = DoubleArray(n); val b = DoubleArray(n); val zr = DoubleArray(n); val zi = DoubleArray(n); val zero = DoubleArray(n)
        var i = 0
        while (i < p.size - n) {
            for (k in 0 until n) re[k] = p[i + k] * win[k]
            fft.forward(re, zero, a, b)
            for (k in 0 until n) re[k] = ln(hypot(a[k], b[k]) + 1e-7)
            fft.forward(re, zero, a, b) // real and symmetric: forward = inverse * n
            for (k in 0 until n) re[k] = if (k in 48 until n - 47) 0.0 else a[k] / n
            val env = DoubleArray(n).also { fft.forward(re, zero, it, b) }
            for (k in 0 until n) re[k] = noise[i + k] * win[k]
            fft.forward(re, zero, zr, zi)
            for (k in 0 until n) { val g = exp(env[k]) * tilt[min(k, n - k)]; zr[k] *= g; zi[k] *= -g }
            fft.forward(zr, zi, a, b) // conjugated: the real part is the inverse * n
            for (k in 0 until n) out[i + k] += a[k] * win[k]
            i += h
        }
        var ex = 0.0; var ey = 1e-12
        for (k in x.indices) { ex += x[k] * x[k]; ey += out[n + k] * out[n + k] }
        val g = sqrt(ex / ey)
        return FloatArray(x.size) { (out[n + it] * g).toFloat() }
    }
}
