package de.exit.jdmx.service;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.win32.W32APIOptions;

import java.util.function.BooleanSupplier;

/**
 * Natives Windows WASAPI Loopback-Capture über JNA ({@code ole32.dll}).
 * Erfasst den aktuellen PC-Sound (Default Render Endpoint) ohne aktivierten Stereo-Mix.
 */
public final class WindowsWasapiLoopback {

    /** Callback für erfasste Mono-PCM-Samples (-1.0 .. 1.0). */
    @FunctionalInterface
    public interface SampleConsumer {
        /**
         * Verarbeitet einen Block Mono-Samples.
         *
         * @param samples    Mono-Samples (-1.0 .. 1.0)
         * @param sampleRate Abtastrate in Hz
         */
        void accept(float[] samples, double sampleRate);
    }

    private interface Ole32 extends StdCallLibrary {
        Ole32 INSTANCE = Native.load("ole32", Ole32.class, W32APIOptions.DEFAULT_OPTIONS);

        int CoInitializeEx(Pointer pvReserved, int dwCoInit);

        void CoUninitialize();

        int CoCreateInstance(byte[] rclsid, Pointer pUnkOuter, int dwClsContext, byte[] riid, PointerByReference ppv);

        void CoTaskMemFree(Pointer pv);
    }

    /** WAVEFORMATEX-Struktur zur Auswertung der Mix-Format-Parameter. */
    @Structure.FieldOrder({"wFormatTag", "nChannels", "nSamplesPerSec", "nAvgBytesPerSec", "nBlockAlign", "wBitsPerSample", "cbSize"})
    public static class WaveFormatEx extends Structure {
        public short wFormatTag;
        public short nChannels;
        public int nSamplesPerSec;
        public int nAvgBytesPerSec;
        public short nBlockAlign;
        public short wBitsPerSample;
        public short cbSize;

        /**
         * Erstellt eine {@link WaveFormatEx}-Instanz aus einem nativen Pointer.
         *
         * @param p nativer Speicherzeiger
         */
        public WaveFormatEx(Pointer p) {
            super(p);
            read();
        }
    }

    private static final int COINIT_MULTITHREADED = 0x0;
    private static final int CLSCTX_ALL = 23;
    private static final int AUDCLNT_SHAREMODE_SHARED = 0;
    private static final int AUDCLNT_STREAMFLAGS_LOOPBACK = 0x00020000;
    private static final int E_RENDER = 0;
    private static final int E_CONSOLE = 0;

    // CLSID_MMDeviceEnumerator: {BCDE0395-E52F-467C-8E3D-C4579291692E}
    private static final byte[] CLSID_MMDEVICE_ENUMERATOR = guid(0xBCDE0395, 0xE52F, 0x467C, 0x8E, 0x3D, 0xC4, 0x57, 0x92, 0x91, 0x69, 0x2E);
    // IID_IMMDeviceEnumerator: {A95664D2-9614-4F35-A746-DE8DB63617E6}
    private static final byte[] IID_IMMDEVICE_ENUMERATOR = guid(0xA95664D2, 0x9614, 0x4F35, 0xA7, 0x46, 0xDE, 0x8D, 0xB6, 0x36, 0x17, 0xE6);
    // IID_IAudioClient: {1CB9AD4C-DBFA-4C32-B178-C2F568A703B2}
    private static final byte[] IID_IAUDIO_CLIENT = guid(0x1CB9AD4C, 0xDBFA, 0x4C32, 0xB1, 0x78, 0xC2, 0xF5, 0x68, 0xA7, 0x03, 0xB2);
    // IID_IAudioCaptureClient: {C8ADBD64-E71E-48A0-A4DE-185C395CD317}
    private static final byte[] IID_IAUDIO_CAPTURE_CLIENT = guid(0xC8ADBD64, 0xE71E, 0x48A0, 0xA4, 0xDE, 0x18, 0x5C, 0x39, 0x5C, 0xD3, 0x17);

    private WindowsWasapiLoopback() {
    }

    /**
     * Startet eine blockierende WASAPI-Loopback-Schleife, solange {@code running.getAsBoolean()} wahr ist.
     *
     * @param running  Abbruchbedingung
     * @param consumer Empfänger der Mono-Samples
     */
    public static void captureLoop(BooleanSupplier running, SampleConsumer consumer) {
        int hrInit = Ole32.INSTANCE.CoInitializeEx(null, COINIT_MULTITHREADED);
        Pointer enumerator = null;
        Pointer device = null;
        Pointer audioClient = null;
        Pointer captureClient = null;
        Pointer mixFormatPtr = null;

        try {
            PointerByReference enumRef = new PointerByReference();
            int hr = Ole32.INSTANCE.CoCreateInstance(CLSID_MMDEVICE_ENUMERATOR, null, CLSCTX_ALL, IID_IMMDEVICE_ENUMERATOR, enumRef);
            if (hr < 0) {
                return;
            }
            enumerator = enumRef.getValue();

            // IMMDeviceEnumerator::GetDefaultAudioEndpoint (vtable index 4)
            PointerByReference devRef = new PointerByReference();
            hr = comCall(enumerator, 4, E_RENDER, E_CONSOLE, devRef);
            if (hr < 0) {
                return;
            }
            device = devRef.getValue();

            // IMMDevice::Activate (vtable index 3)
            PointerByReference clientRef = new PointerByReference();
            Memory iidClientMem = new Memory(16);
            iidClientMem.write(0, IID_IAUDIO_CLIENT, 0, 16);
            hr = comCall(device, 3, iidClientMem, CLSCTX_ALL, null, clientRef);
            if (hr < 0) {
                return;
            }
            audioClient = clientRef.getValue();

            // IAudioClient::GetMixFormat (vtable index 8)
            PointerByReference fmtRef = new PointerByReference();
            hr = comCall(audioClient, 8, fmtRef);
            if (hr < 0) {
                return;
            }
            mixFormatPtr = fmtRef.getValue();
            WaveFormatEx fmt = new WaveFormatEx(mixFormatPtr);
            int channels = Math.max(1, fmt.nChannels);
            double sampleRate = fmt.nSamplesPerSec > 0 ? fmt.nSamplesPerSec : 44100.0;
            int bitsPerSample = fmt.wBitsPerSample > 0 ? fmt.wBitsPerSample : 32;
            boolean isFloat = (fmt.wFormatTag == 3) || (fmt.wFormatTag == -2 && bitsPerSample == 32);

            // IAudioClient::Initialize (vtable index 3): 100ns units -> 100ms = 1_000_000
            hr = comCall(audioClient, 3, AUDCLNT_SHAREMODE_SHARED, AUDCLNT_STREAMFLAGS_LOOPBACK, 1_000_000L, 0L, mixFormatPtr, null);
            if (hr < 0) {
                return;
            }

            // IAudioClient::GetService (vtable index 14)
            PointerByReference capRef = new PointerByReference();
            Memory iidCapMem = new Memory(16);
            iidCapMem.write(0, IID_IAUDIO_CAPTURE_CLIENT, 0, 16);
            hr = comCall(audioClient, 14, iidCapMem, capRef);
            if (hr < 0) {
                return;
            }
            captureClient = capRef.getValue();

            // IAudioClient::Start (vtable index 10)
            hr = comCall(audioClient, 10);
            if (hr < 0) {
                return;
            }

            PointerByReference dataRef = new PointerByReference();
            IntByReference framesRef = new IntByReference();
            IntByReference flagsRef = new IntByReference();
            IntByReference packetSizeRef = new IntByReference();

            while (running.getAsBoolean() && !Thread.currentThread().isInterrupted()) {
                // IAudioCaptureClient::GetNextPacketSize (vtable index 5)
                hr = comCall(captureClient, 5, packetSizeRef);
                if (hr < 0) {
                    break;
                }
                int packetFrames = packetSizeRef.getValue();
                if (packetFrames == 0) {
                    Thread.sleep(10);
                    continue;
                }

                while (packetFrames > 0 && running.getAsBoolean()) {
                    // IAudioCaptureClient::GetBuffer (vtable index 3)
                    hr = comCall(captureClient, 3, dataRef, framesRef, flagsRef, null, null);
                    if (hr < 0) {
                        break;
                    }
                    int numFrames = framesRef.getValue();
                    int flags = flagsRef.getValue();
                    Pointer dataPtr = dataRef.getValue();

                    if (numFrames > 0) {
                        float[] mono = new float[numFrames];
                        if ((flags & 0x2) == 0 && dataPtr != null) { // AUDCLNT_BUFFERFLAGS_SILENT = 0x2
                            extractMono(dataPtr, numFrames, channels, bitsPerSample, isFloat, mono);
                        }
                        consumer.accept(mono, sampleRate);
                    }

                    // IAudioCaptureClient::ReleaseBuffer (vtable index 4)
                    comCall(captureClient, 4, numFrames);

                    hr = comCall(captureClient, 5, packetSizeRef);
                    if (hr < 0) {
                        packetFrames = 0;
                    } else {
                        packetFrames = packetSizeRef.getValue();
                    }
                }
            }

            // IAudioClient::Stop (vtable index 11)
            comCall(audioClient, 11);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } catch (Throwable ignored) {
        } finally {
            if (mixFormatPtr != null) {
                Ole32.INSTANCE.CoTaskMemFree(mixFormatPtr);
            }
            release(captureClient);
            release(audioClient);
            release(device);
            release(enumerator);
            if (hrInit >= 0) {
                Ole32.INSTANCE.CoUninitialize();
            }
        }
    }

    private static void extractMono(Pointer ptr, int frames, int channels, int bitsPerSample, boolean isFloat, float[] out) {
        if (isFloat && bitsPerSample == 32) {
            int total = frames * channels;
            float[] raw = ptr.getFloatArray(0, total);
            for (int f = 0; f < frames; f++) {
                float sum = 0f;
                int base = f * channels;
                for (int c = 0; c < channels; c++) {
                    sum += raw[base + c];
                }
                out[f] = sum / channels;
            }
        } else if (bitsPerSample == 16) {
            int total = frames * channels;
            short[] raw = ptr.getShortArray(0, total);
            for (int f = 0; f < frames; f++) {
                float sum = 0f;
                int base = f * channels;
                for (int c = 0; c < channels; c++) {
                    sum += raw[base + c] / 32768.0f;
                }
                out[f] = sum / channels;
            }
        }
    }

    private static int comCall(Pointer comObj, int vtableIndex, Object... args) {
        Pointer vtable = comObj.getPointer(0);
        Pointer fnPtr = vtable.getPointer((long) vtableIndex * Native.POINTER_SIZE);
        com.sun.jna.Function fn = com.sun.jna.Function.getFunction(fnPtr, com.sun.jna.Function.ALT_CONVENTION);
        Object[] fullArgs = new Object[args.length + 1];
        fullArgs[0] = comObj;
        System.arraycopy(args, 0, fullArgs, 1, args.length);
        return fn.invokeInt(fullArgs);
    }

    private static void release(Pointer comObj) {
        if (comObj != null) {
            try {
                comCall(comObj, 2); // IUnknown::Release
            } catch (Throwable ignored) {
            }
        }
    }

    private static byte[] guid(int d1, int d2, int d3, int... d4) {
        byte[] b = new byte[16];
        b[0] = (byte) (d1);
        b[1] = (byte) (d1 >>> 8);
        b[2] = (byte) (d1 >>> 16);
        b[3] = (byte) (d1 >>> 24);
        b[4] = (byte) (d2);
        b[5] = (byte) (d2 >>> 8);
        b[6] = (byte) (d3);
        b[7] = (byte) (d3 >>> 8);
        for (int i = 0; i < 8; i++) {
            b[8 + i] = (byte) d4[i];
        }
        return b;
    }
}
