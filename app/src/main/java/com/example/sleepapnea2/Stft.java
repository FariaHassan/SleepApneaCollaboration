package com.example.sleepapnea2;

/**
 * Builds a magnitude spectrogram from a 1-second (16000-sample) audio window,
 * matching the notebook's preprocessing exactly:
 *
 *   spectrogram = tf.abs(tf.signal.stft(wav, frame_length=320, frame_step=32))
 *
 * tf.signal.stft defaults to:
 *  - a periodic Hann window of length frame_length
 *  - fft_length = smallest power of two >= frame_length (320 -> 512)
 *  - magnitude bins 0..fft_length/2 inclusive (512/2 + 1 = 257 bins)
 *
 * Output shape: [NUM_FRAMES][NUM_FREQ_BINS][1], matching the model's input tensor.
 */
final class Stft {

    private Stft() {}

    static float[][][] computeSpectrogram(float[] window) {
        int frameLength = SnoringInferenceEngine.STFT_FRAME_LENGTH;
        int frameStep = SnoringInferenceEngine.STFT_FRAME_STEP;
        int fftLength = SnoringInferenceEngine.STFT_FFT_LENGTH;
        int numFrames = SnoringInferenceEngine.NUM_FRAMES;
        int numBins = SnoringInferenceEngine.NUM_FREQ_BINS;

        float[] hann = periodicHannWindow(frameLength);
        float[][][] spectrogram = new float[numFrames][numBins][1];

        double[] real = new double[fftLength];
        double[] imag = new double[fftLength];

        for (int f = 0; f < numFrames; f++) {
            int start = f * frameStep;

            Fft.clear(real);
            Fft.clear(imag);

            for (int n = 0; n < frameLength; n++) {
                int idx = start + n;
                float sample = (idx < window.length) ? window[idx] : 0f;
                real[n] = sample * hann[n];
            }
            // imag[] stays zero for a real-valued input signal; real[frameLength..] stays
            // zero-padded up to fftLength, matching TF's default fft_length behavior.

            Fft.transform(real, imag);

            for (int k = 0; k < numBins; k++) {
                double mag = Math.sqrt(real[k] * real[k] + imag[k] * imag[k]);
                spectrogram[f][k][0] = (float) mag;
            }
        }
        return spectrogram;
    }

    /** Matches tf.signal.hann_window(length, periodic=True). */
    private static float[] periodicHannWindow(int length) {
        float[] w = new float[length];
        for (int n = 0; n < length; n++) {
            w[n] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * n / length));
        }
        return w;
    }
}
