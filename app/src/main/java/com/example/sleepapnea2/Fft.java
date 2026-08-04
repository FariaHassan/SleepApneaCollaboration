package com.example.sleepapnea2;

import java.util.Arrays;

/**
 * In-place iterative radix-2 Cooley-Tukey FFT.
 * Length must be a power of two (we use 512, matching STFT_FFT_LENGTH).
 */
final class Fft {

    private Fft() {}

    static void transform(double[] real, double[] imag) {
        int n = real.length;
        if (n == 0 || (n & (n - 1)) != 0) {
            throw new IllegalArgumentException("FFT length must be a power of two, got " + n);
        }

        // Bit-reversal permutation
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                double tr = real[i]; real[i] = real[j]; real[j] = tr;
                double ti = imag[i]; imag[i] = imag[j]; imag[j] = ti;
            }
        }

        // Iterative Cooley-Tukey
        for (int len = 2; len <= n; len <<= 1) {
            double angStep = -2 * Math.PI / len;
            double wReal = Math.cos(angStep);
            double wImag = Math.sin(angStep);
            for (int i = 0; i < n; i += len) {
                double curReal = 1.0, curImag = 0.0;
                for (int k = 0; k < len / 2; k++) {
                    int a = i + k;
                    int b = i + k + len / 2;
                    double bReal = real[b] * curReal - imag[b] * curImag;
                    double bImag = real[b] * curImag + imag[b] * curReal;
                    real[b] = real[a] - bReal;
                    imag[b] = imag[a] - bImag;
                    real[a] += bReal;
                    imag[a] += bImag;
                    double nextReal = curReal * wReal - curImag * wImag;
                    double nextImag = curReal * wImag + curImag * wReal;
                    curReal = nextReal;
                    curImag = nextImag;
                }
            }
        }
    }

    /** Convenience: zero out a buffer before reuse across frames. */
    static void clear(double[] a) {
        Arrays.fill(a, 0.0);
    }
}
